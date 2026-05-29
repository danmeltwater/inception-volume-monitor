# inception-volume-monitor

Hourly Meltwater Search API ingestion-volume monitor with REST + MCP query API,
PostgreSQL storage, alerting on volume drops, and Prometheus metrics.

## Architecture

```
            ┌──────────────────┐
            │   Meltwater      │
            │  Search API      │
            └────────▲─────────┘
                     │ POST /v1/search
                     │ (hourly, per provider×mediaType)
                     │ splits on 400/2001
            ┌────────┴─────────┐
            │ monitor-collector│  Resilience4j retry, bounded concurrency
            └────────┬─────────┘
                     │ upsert
            ┌────────▼─────────┐
            │   PostgreSQL     │  volume_hourly, alert_state (Flyway-managed)
            └────────▲─┬───────┘
                     │ │
       reads         │ │ reads
       ┌─────────────┘ └────────────┐
       │                            │
┌──────┴──────┐  evaluates  ┌───────┴────────┐
│ monitor-api │             │ monitor-alerts │  Slack + generic webhook
│  REST 8080  │             │ (15-min cron)  │
└──────┬──────┘             └────────────────┘
       │
┌──────┴──────┐
│ monitor-mcp │  Spring AI MCP server, port 8081 (stdio/SSE)
└─────────────┘

Management (actuator, Prometheus, health):  port 8082
```

## Modules

| Module              | Responsibility                                                   | Docs                                  |
|---------------------|------------------------------------------------------------------|---------------------------------------|
| `monitor-core`      | JPA entities, repositories, Flyway migrations, provider config   | [README](monitor-core/README.md)      |
| `monitor-collector` | Meltwater client, hourly scheduler, split-on-2001, backfill API  | [README](monitor-collector/README.md) |
| `monitor-api`       | REST endpoints with springdoc OpenAPI                            | [README](monitor-api/README.md)       |
| `monitor-alerts`    | Rule evaluator + Slack/webhook dispatchers, 15-min cron          | [README](monitor-alerts/README.md)    |
| `monitor-mcp`       | Spring AI MCP tools exposing the query API                       | [README](monitor-mcp/README.md)       |
| `monitor-app`       | Spring Boot entry point + `application.yml`                      | [README](monitor-app/README.md)       |

## Build

```bash
mvn -B verify
```

Requires JDK 25 (preview enabled) and Docker (Testcontainers). When restarting
the jar by hand, invoke `"$JAVA_HOME/bin/java"` explicitly — the system `java`
on `PATH` is usually older and will fail with `UnsupportedClassVersionError`.
See [ADR 0006](docs/adr/0006-jdk-25-preview-features.md).

## Architecture decisions

Substantive design choices are recorded as ADRs in [`docs/adr/`](docs/adr/).
Highlights:

- [0002 — Top-Drops includes brand-new providers](docs/adr/0002-top-drops-includes-new-providers.md)
- [0003 — 90-day self-healing backfill with per-tuple cursor](docs/adr/0003-90-day-self-healing-backfill.md)
- [0004 — Drop the INCEPTION_ADMIN_TOKEN gate](docs/adr/0004-drop-admin-token-gate.md)
- [0005 — Admin-managed Meltwater API key + placeholder blacklist](docs/adr/0005-admin-managed-api-key.md)

## Credentials

`MELTWATER_API_KEY` is the **only** credential the service consumes. The
`INCEPTION_ADMIN_TOKEN` gate has been removed (see ADR 0004). The key can be
provided two ways, resolved in this order:

1. **Admin UI / API** — `PUT /api/v1/admin/meltwater-key { "apiKey": "…" }`
   writes a DB override (`app_setting` table). Reflected immediately, no
   restart.
2. **Environment** — `MELTWATER_API_KEY=…` at process start.

A placeholder blacklist (`dummy`, `placeholder`, `fake`, `test-`, `your-`,
`changeme`, `todo`, `<…>`) is rejected at every layer so a junk value cannot
trigger upstream calls. When unconfigured, every scheduler logs `SKIPPED` and
the search client refuses to issue HTTP. See ADR 0005.

> **Note:** the admin endpoint is unauthenticated at the application layer.
> Production deployments must protect it at the network layer (private network,
> auth proxy, VPN, IAP, mTLS).

## Cron schedule

| Job                     | Cron (Spring)        | Module             | Behaviour when key unconfigured |
|-------------------------|----------------------|--------------------|---------------------------------|
| Hourly volume collector | `0 5 * * * *`        | `monitor-collector`| Skips, logs warning             |
| 90-day backfill tick    | `0 15 * * * *`       | `monitor-collector`| Skips, cursors not advanced     |
| Alert evaluation        | `0 */15 * * * *`     | `monitor-alerts`   | Runs (no upstream calls)        |

All three are overridable via `inception.collector.cron`,
`inception.backfill.scheduler.cron`, and `inception.alerts.cron` respectively.

## Local dev

```bash
docker compose up --build
```

This brings up Postgres + the app. With `MELTWATER_API_KEY` unset the collector
calls will fail-fast — set it in `.env` or shell:

```bash
export MELTWATER_API_KEY=...
docker compose up --build
```

App ports:
- `8080` REST + backfill
- `8081` MCP server
- `8082` actuator (`/actuator/health`, `/actuator/prometheus`)

OpenAPI UI: <http://localhost:8080/swagger-ui.html>

## Example queries

```bash
# hourly volume for youtube/vi over last day
curl 'http://localhost:8080/api/v1/volumes?provider=youtube&mediaType=vi&from=2025-05-27T00:00:00Z&to=2025-05-28T00:00:00Z&granularity=hour'

# day-over-day delta for facebook
curl 'http://localhost:8080/api/v1/volumes/delta?provider=facebook&window=24h&compareTo=previous'

# top 5 drops over last 24h
curl 'http://localhost:8080/api/v1/volumes/top-drops?window=24h&limit=5'

# list providers
curl 'http://localhost:8080/api/v1/providers'

# trigger a backfill
curl -X POST 'http://localhost:8080/api/v1/backfill?from=2025-05-01T00:00:00Z&to=2025-05-02T00:00:00Z'
```

## Adding a new provider

Edit the providers section in `application.yml` (or the ConfigMap in
`deploy/k8s/inception-volume-monitor.yaml`) and restart:

```yaml
inception:
  providers:
    - name: tiktok
      providerType: ir
      sourceId: social:tiktok
      mediaTypes: [vi, cm]
```

The hourly scheduler picks up new providers on next tick; use the `/backfill`
endpoint to populate history.

## Backfill

Two paths cover historical ingestion:

**Self-healing scheduler (default).** `BackfillScheduler` runs every hour at
`:15` and walks each `(provider, source, mediaType)` tuple forward from its
last completed hour, capped at 90 days lookback and 60 hours per tick. State
lives in the `backfill_cursor` table (migration `V3__backfill_cursor.sql`) so
progress survives restarts and the job never re-fetches a window it already
persisted. See [ADR 0003](docs/adr/0003-90-day-self-healing-backfill.md).

Tunables under `inception.backfill.scheduler`:

| Property            | Default        | Notes                                  |
|---------------------|----------------|----------------------------------------|
| `enabled`           | `true`         | Master switch                          |
| `cron`              | `0 15 * * * *` | 15 minutes past the hour               |
| `lookbackDays`      | `90`           | How far back a brand-new cursor starts |
| `maxHoursPerTick`   | `60`           | Bounds per-tick work per tuple         |

Inspect progress via `GET /api/v1/backfill/cursors` (also surfaced on the web
`/cron` page).

**Ad-hoc API.** For targeted catch-up windows:

```bash
curl -X POST 'http://localhost:8080/api/v1/backfill?from=2025-01-01T00:00:00Z&to=2025-01-08T00:00:00Z'
# optional filters: &provider=youtube&mediaType=vi
```

`GET /api/v1/backfill/jobs` and `GET /api/v1/backfill/jobs/{id}` return job
status.

The CronJob `inception-volume-monitor-backfill` in
`deploy/k8s/inception-volume-monitor.yaml` is suspended by default; un-suspend
it and adjust the `FROM`/`TO` env vars to schedule recurring catch-up jobs.

## MCP server (Claude Desktop config)

Add to `~/Library/Application Support/Claude/claude_desktop_config.json`:

```json
{
  "mcpServers": {
    "inception-volume-monitor": {
      "transport": "sse",
      "url": "http://localhost:8081/sse"
    }
  }
}
```

Or for stdio (run the app in stdio mode with `--spring.ai.mcp.server.stdio=true`):

```json
{
  "mcpServers": {
    "inception-volume-monitor": {
      "command": "java",
      "args": ["--enable-preview", "-jar", "/path/to/inception-volume-monitor.jar",
               "--spring.ai.mcp.server.stdio=true"]
    }
  }
}
```

Tools exposed:
- `getVolume(provider, source, mediaType, from, to, granularity)`
- `getDelta(provider, source, mediaType, window, compareTo)`
- `getTopDrops(window, limit)`
- `listProviders()`
- `describeIncident(provider, source, from, to)` — templated written summary
  using stored numbers; calling LLM can use it as structured context.

## Alerts

Rules evaluated every 15 minutes:

| Rule              | Severity | Default threshold                                                  |
|-------------------|----------|--------------------------------------------------------------------|
| `hourly_drop_pct` | HIGH     | current hour < 50% of same hour yesterday                          |
| `daily_drop_pct`  | MEDIUM   | today running total < 60% of 7-day same-time-of-day average        |
| `sustained_low`   | CRITICAL | 3 consecutive hours below 60% of same-hour-yesterday baseline      |

Configure in `application.yml` under `inception.alerts`. Per-provider overrides
under `inception.alerts.overrides` keyed by `"provider"` or
`"provider|sourceId|mediaType"`.

De-duplication via the `alert_state` table with a configurable `cooldown` (default 1h).

## Observability

Prometheus metrics (port 8082, `/actuator/prometheus`):

- `inception_collector_duration_seconds{provider,source,mediaType}` (timer)
- `inception_collector_docs_total{provider,source,mediaType}` (gauge of latest hour)
- `inception_collector_errors_total{provider,source,mediaType,reason}` (counter)
- `inception_alerts_fired_total{severity,provider}` (counter)

A sample Grafana dashboard is in `grafana/inception-volume-monitor.json`.

## Kubernetes

```bash
kubectl apply -f deploy/k8s/inception-volume-monitor.yaml
```

Deploys: `Namespace`, `ConfigMap`, `Secret`, `Deployment` (2 replicas),
`Service`, `HorizontalPodAutoscaler`, `ServiceMonitor` (Prometheus operator)
and a suspended `CronJob` for backfills.

## Testing

```bash
mvn -B verify
```

- Unit tests: collector splitter, alert evaluator, window parsing.
- Integration test (`monitor-app/src/test/.../MonitorApplicationIT`):
  spins up Postgres (Testcontainers) + WireMock stub of the Meltwater API,
  exercises the 400/2001 split flow, and asserts the REST endpoints work
  end-to-end through Flyway-migrated tables.

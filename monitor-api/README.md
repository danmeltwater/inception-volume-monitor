# monitor-api

Read-side REST API over the volumes stored by `monitor-collector`. JSON only,
OpenAPI 3 served by springdoc.

Base path: `/api/v1`. Swagger UI: `/swagger-ui.html`.

## Endpoints

### `GET /volumes`

Aggregated time series.

| Param         | Required | Notes                                          |
|---------------|----------|------------------------------------------------|
| `provider`    | no       | Filter; omit for all                           |
| `source`      | no       | Maps to `source_id`                            |
| `mediaType`   | no       | e.g. `vi`, `cm`                                |
| `from`, `to`  | yes      | ISO-8601 instants                              |
| `granularity` | yes      | `hour`, `day`, `week`, `month`                 |

Returns `VolumeSeries`: list of `{bucket, docCount}`.

Implementation: SQL `date_trunc(:granularity, hour_bucket)` + `SUM(doc_count)`.

### `GET /volumes/delta`

Same-window delta.

| Param        | Required | Notes                                |
|--------------|----------|--------------------------------------|
| `provider`   | yes      |                                      |
| `source`     | no       |                                      |
| `mediaType`  | no       |                                      |
| `window`     | yes      | `1h`, `24h`, `7d`, `30d`             |
| `compareTo`  | yes      | `previous` or `same_day_last_week`   |

Returns `VolumeDelta`: `{current, baseline, deltaAbs, deltaPct}`.

### `GET /volumes/top-drops`

Biggest drops over a window. Returns **every** active
`(provider, source, mediaType)` tuple with at least one bucket in the current
window — including brand-new providers that have no prior bucket.

| Param   | Default | Notes                |
|---------|---------|----------------------|
| `window`| `24h`   | `1h`, `24h`, `7d`, `30d`, `90d` |
| `limit` | `10`    | Max rows             |

For tuples with no prior bucket, `prevCount = 0` and `dropPct = null`. Clients
must handle null `dropPct` (the web table renders `—` and sorts nulls last).
See [ADR 0002](../docs/adr/0002-top-drops-includes-new-providers.md).

### `GET /providers`

Lists everything configured under `inception.providers`. Mutation endpoints
(`POST`, `PUT /{name}`, `DELETE /{name}`) allow the UI Provider dialog to add
or remove provider entries at runtime.

### `POST /providers/validate`

Validates a provider definition against the Meltwater API before persisting.
Used by the Provider dialog. No-ops cleanly when the API key is unconfigured.

### `POST /backfill` and friends

Backfill control surface (in `monitor-collector` but documented here because it
shares the REST base path):

| Verb   | Path                              | Purpose                                                 |
|--------|-----------------------------------|---------------------------------------------------------|
| `POST` | `/api/v1/backfill`                | Schedule an ad-hoc range (`from`, `to`, optional filters) |
| `GET`  | `/api/v1/backfill/jobs`           | Recent ad-hoc jobs                                      |
| `GET`  | `/api/v1/backfill/jobs/{id}`      | Job status                                              |
| `GET`  | `/api/v1/backfill/cursors`        | Per-tuple `last_completed_hour` + `hoursBehind` (powers the web `/cron` page) |

### `/api/v1/admin/meltwater-key`

API-key admin surface — `GET`, `PUT`, `DELETE`. **Unauthenticated** at the
application layer (see [ADR 0004](../docs/adr/0004-drop-admin-token-gate.md));
protect at the network layer in production.

## Health / metrics

Actuator on port `8082`:
- `GET /actuator/health`
- `GET /actuator/prometheus`
- `GET /actuator/info`

## Tests

- `VolumeQueryServiceWindowTest` — verifies `window` string parsing
  (`1h` / `24h` / `7d` / `30d`).
- End-to-end coverage via `MonitorApplicationIT` in `monitor-app`.

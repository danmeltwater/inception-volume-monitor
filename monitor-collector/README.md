# monitor-collector

Polls the Meltwater Search API hourly for ingestion counts per
`(provider, source, mediaType)` and upserts them into `volume_hourly`.

## Scheduling

Two schedulers run in this module:

- **`HourlyCollectorJob`** — cron `0 5 * * * *` (5 minutes past the hour),
  processes the *previous* full hour. Each `(provider × mediaType)` tuple is
  dispatched onto a virtual-thread executor, gated by `Semaphore(4)` to bound
  concurrent outbound calls.
- **`BackfillScheduler`** — cron `0 15 * * * *`. Walks each tuple forward from
  `backfill_cursor.last_completed_hour` toward `now`, bounded by
  `inception.backfill.scheduler.{lookbackDays:90, maxHoursPerTick:60}`. See
  [ADR 0003](../docs/adr/0003-90-day-self-healing-backfill.md).

Both jobs **skip silently** when `MeltwaterApiKeyResolver.isConfigured()`
returns `false`, logging a `SKIPPED` warning and (for the backfill) noting
that cursors are not advanced.

A manual REST trigger lives at `POST /api/v1/backfill?from=...&to=...` for
historical catch-up; the K8s `CronJob` in `deploy/k8s/` calls this.

## API key resolution

`MeltwaterApiKeyResolver` is the single source of truth for the effective key:

1. DB override (`app_setting.key = 'meltwater.apiKey'`, migration
   `V4__app_setting.sql`), if present and non-placeholder.
2. `MELTWATER_API_KEY` env var, if present and non-placeholder.
3. Otherwise: unconfigured → schedulers skip, `MeltwaterSearchClient` refuses
   outbound calls and prints a startup banner pointing operators to the admin
   UI.

`MeltwaterProperties.keyIsConfigured(String)` holds the placeholder blacklist
(case-insensitive prefix): `dummy`, `your-`, `placeholder`, `<`, `todo`,
`changeme`, `fake`, `test-`. Three-layer defence in depth is intentional —
see [ADR 0005](../docs/adr/0005-admin-managed-api-key.md).

Admin endpoints (unauthenticated; protect at the network layer):

| Verb     | Path                              | Body                  |
|----------|-----------------------------------|-----------------------|
| `GET`    | `/api/v1/admin/meltwater-key`     | —                     |
| `PUT`    | `/api/v1/admin/meltwater-key`     | `{ "apiKey": "…" }`   |
| `DELETE` | `/api/v1/admin/meltwater-key`     | —                     |

`GET` returns `{configured, source (env|override), preview, updatedAt}`.

## Meltwater request

`MeltwaterSearchClient` builds:

```
POST {baseUrl}/v1/search?apikey={MELTWATER_API_KEY}
X-Client-Name: consoltools
Content-Type: application/json
```

with the body specified in the project brief (term filters on
`metaData.provider.type`, `metaData.source.id`, `metaData.mediaType`, a 365-day
`body.publishDate.date` range, and the `metaData.indexingTime` window for the
slice being collected). It reads `views.docCount.totalCount`.

## Split-on-2001

Meltwater returns `HTTP 400` with `errorCode: 2001` ("too many documents") when
a window is too large. `VolumeCollectorService.collectWithSplit` catches
`TooManyDocumentsException` and recursively halves/thirds the window:

| Depth | Slices       |
|-------|--------------|
| 0     | 1 × 60 min   |
| 1     | 2 × 30 min   |
| 2     | 4 × 15 min   |
| 3     | 12 × 5 min   |

`inception.collector.max-split-depth` (default `3`) bounds recursion; beyond
that the 2001 is re-thrown and surfaces as an error metric.

The persisted row is always one per *hour* — slices are summed before upsert.

## Resilience

- `RestClient` with 60s per-call timeout (`MeltwaterClientConfig`).
- `@Retry(name="meltwater")` (Resilience4j) — 3 attempts, exponential backoff.
  Configured under `resilience4j.retry.instances.meltwater` in `application.yml`.
- 2001 is treated as a *signal to split*, not an error; it does **not** consume
  retry budget.

## Metrics

| Metric                                                          | Type    |
|-----------------------------------------------------------------|---------|
| `inception_collector_duration_seconds{provider,source,mediaType}` | Timer   |
| `inception_collector_docs_total{provider,source,mediaType}`       | Gauge (latest hour) |
| `inception_collector_errors_total{provider,source,mediaType,reason}` | Counter |

## Configuration

```yaml
inception:
  collector:
    base-url: https://mi.content.fairhair.ai
    client-name: consoltools
    max-split-depth: 3
    concurrency: 4
    timeout: PT60S
```

Plus `MELTWATER_API_KEY` (env / K8s Secret).

## Tests

- `VolumeCollectorServiceTest` — drives a fake client through one 2001
  followed by 7 successful slice calls and asserts the summed total + that
  max-depth is respected.

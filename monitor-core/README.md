# monitor-core

Domain layer for `inception-volume-monitor`. Owns the JPA entities, repositories,
Flyway migrations and the typed provider configuration. Every other module
depends on this one.

## Contents

| Type            | Class                                                           | Purpose                                              |
|-----------------|-----------------------------------------------------------------|------------------------------------------------------|
| Entity          | `VolumeHourly`                                                  | One row per `(provider, sourceId, mediaType, hourBucket)` with `docCount` |
| Entity          | `AlertState`                                                    | Open/closed alert tracking keyed by `alertKey`       |
| Repository      | `VolumeHourlyRepository`                                        | Native SQL upsert + `date_trunc` rollups + top-drops |
| Repository      | `AlertStateRepository`                                          | Cooldown lookups for dedup                           |
| Config record   | `ProvidersConfig`, `ProvidersConfig.Provider`                   | Bound from `inception.providers` in `application.yml`/ConfigMap |
| Auto-config     | `CoreAutoConfiguration`                                         | `@EnableJpaRepositories` + `@EntityScan` + `@ConfigurationProperties` |

## Schema (`db/migration/V1__init.sql`)

```sql
CREATE TABLE volume_hourly (
  provider     TEXT        NOT NULL,
  source_id    TEXT        NOT NULL,
  media_type   TEXT        NOT NULL,
  hour_bucket  TIMESTAMPTZ NOT NULL,
  doc_count    BIGINT      NOT NULL,
  collected_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (provider, source_id, media_type, hour_bucket)
);
CREATE INDEX idx_volume_provider_hour ON volume_hourly (provider, hour_bucket);
CREATE INDEX idx_volume_source_hour   ON volume_hourly (source_id, hour_bucket);

CREATE TABLE alert_state (
  alert_key         TEXT PRIMARY KEY,
  severity          TEXT        NOT NULL,
  opened_at         TIMESTAMPTZ NOT NULL,
  last_notified_at  TIMESTAMPTZ,
  resolved_at       TIMESTAMPTZ
);
```

## Key SQL

- **Upsert** uses Postgres `INSERT ... ON CONFLICT (provider, source_id, media_type, hour_bucket) DO UPDATE`.
- **Aggregation** uses `date_trunc(:granularity, hour_bucket)` so `hour|day|week|month`
  rollups are computed on demand — no materialised aggregates.
- **Top drops** compares each bucket to `LAG(doc_count) OVER (PARTITION BY ... ORDER BY hour_bucket)`.

## Migrations

| File                                       | Adds                                                  |
|--------------------------------------------|-------------------------------------------------------|
| `V1__init.sql`                             | `volume_hourly`, `alert_state`                        |
| `V2__provider_config_and_backfill_jobs.sql`| Runtime provider config + ad-hoc backfill job history |
| `V3__backfill_cursor.sql`                  | `backfill_cursor` for the 90-day self-healing scheduler ([ADR 0003](../docs/adr/0003-90-day-self-healing-backfill.md)) |
| `V4__app_setting.sql`                      | Generic key/value `app_setting` table — currently stores `meltwater.apiKey` override ([ADR 0005](../docs/adr/0005-admin-managed-api-key.md)) |

## Adding a migration

Drop a new file into `src/main/resources/db/migration/` following the
`V{n}__{description}.sql` convention. Flyway runs on app start.

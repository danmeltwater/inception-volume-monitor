CREATE TABLE IF NOT EXISTS volume_hourly (
    provider      TEXT        NOT NULL,
    source_id     TEXT        NOT NULL,
    media_type    TEXT        NOT NULL,
    hour_bucket   TIMESTAMPTZ NOT NULL,
    doc_count     BIGINT      NOT NULL,
    collected_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (provider, source_id, media_type, hour_bucket)
);

CREATE INDEX IF NOT EXISTS idx_volume_hourly_provider_hour
    ON volume_hourly (provider, hour_bucket);

CREATE INDEX IF NOT EXISTS idx_volume_hourly_source_hour
    ON volume_hourly (source_id, hour_bucket);

CREATE INDEX IF NOT EXISTS idx_volume_hourly_media_hour
    ON volume_hourly (media_type, hour_bucket);

CREATE TABLE IF NOT EXISTS alert_state (
    alert_key         TEXT        PRIMARY KEY,
    severity          TEXT        NOT NULL,
    opened_at         TIMESTAMPTZ NOT NULL,
    last_notified_at  TIMESTAMPTZ,
    resolved_at       TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_alert_state_open
    ON alert_state (resolved_at) WHERE resolved_at IS NULL;

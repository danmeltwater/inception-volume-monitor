CREATE TABLE IF NOT EXISTS provider_config (
    name           TEXT        PRIMARY KEY,
    provider_type  TEXT        NOT NULL,
    source_id      TEXT        NOT NULL,
    media_types    TEXT[]      NOT NULL,
    enabled        BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_provider_config_enabled
    ON provider_config (enabled);

CREATE TABLE IF NOT EXISTS backfill_job (
    id                UUID         PRIMARY KEY,
    from_ts           TIMESTAMPTZ  NOT NULL,
    to_ts             TIMESTAMPTZ  NOT NULL,
    provider          TEXT,
    media_type        TEXT,
    total_hours       INTEGER      NOT NULL,
    scheduled_hours   INTEGER      NOT NULL DEFAULT 0,
    completed_hours   INTEGER      NOT NULL DEFAULT 0,
    failed_hours      INTEGER      NOT NULL DEFAULT 0,
    status            TEXT         NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_backfill_job_status
    ON backfill_job (status, created_at DESC);

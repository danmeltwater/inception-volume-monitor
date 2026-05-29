CREATE TABLE IF NOT EXISTS backfill_cursor (
    provider            TEXT        NOT NULL,
    source_id           TEXT        NOT NULL,
    media_type          TEXT        NOT NULL,
    last_completed_hour TIMESTAMPTZ NOT NULL,
    validated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (provider, source_id, media_type)
);

CREATE INDEX IF NOT EXISTS idx_backfill_cursor_validated
    ON backfill_cursor (validated_at);

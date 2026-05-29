CREATE TABLE IF NOT EXISTS app_setting (
    key        TEXT        PRIMARY KEY,
    value      TEXT        NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

COMMENT ON TABLE  app_setting IS 'Generic key/value runtime overrides for application settings.';
COMMENT ON COLUMN app_setting.key   IS 'Setting key, e.g. meltwater.apiKey';
COMMENT ON COLUMN app_setting.value IS 'Setting value. Sensitive — store outside the DB for production.';

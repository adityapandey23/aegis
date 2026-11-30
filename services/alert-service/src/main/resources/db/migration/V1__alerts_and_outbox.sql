-- Logical identity of an alert occurrence is (source, source_alert_id, occurrence_key).
-- Retries of the same firing hit the unique constraint; a re-fire gets a new occurrence_key.
CREATE TABLE alerts (
    id              UUID PRIMARY KEY,
    source          TEXT        NOT NULL,
    source_alert_id TEXT        NOT NULL,
    occurrence_key  TEXT        NOT NULL,
    status          TEXT        NOT NULL CHECK (status IN ('FIRING', 'RESOLVED')),
    severity        TEXT        NOT NULL CHECK (severity IN ('INFO', 'WARNING', 'CRITICAL')),
    name            TEXT        NOT NULL,
    environment     TEXT        NOT NULL,
    service         TEXT        NOT NULL,
    resource        TEXT        NOT NULL,
    labels          JSONB       NOT NULL DEFAULT '{}'::jsonb,
    starts_at       TIMESTAMPTZ NOT NULL,
    ends_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT alerts_occurrence_uk UNIQUE (source, source_alert_id, occurrence_key)
);

CREATE INDEX alerts_env_service_starts_idx ON alerts (environment, service, starts_at);

CREATE TABLE alert_outbox (
    event_id     UUID PRIMARY KEY,
    event_type   TEXT        NOT NULL,
    message_key  TEXT        NOT NULL,
    payload      JSONB       NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ
);

-- The relay only ever scans unpublished rows.
CREATE INDEX alert_outbox_pending_idx ON alert_outbox (created_at, event_id) WHERE published_at IS NULL;

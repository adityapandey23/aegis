-- W3C trace context (e.g. traceparent) captured when the event was written, so the relay can
-- publish it as part of the original trace instead of starting a disconnected one.
ALTER TABLE alert_outbox ADD COLUMN trace_headers JSONB NOT NULL DEFAULT '{}'::jsonb;

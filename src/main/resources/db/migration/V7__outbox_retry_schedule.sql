ALTER TABLE outbox_event ADD COLUMN next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW();
ALTER TABLE outbox_event ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();
CREATE INDEX idx_outbox_event_due ON outbox_event(next_attempt_at, created_at) WHERE status = 'PENDING';

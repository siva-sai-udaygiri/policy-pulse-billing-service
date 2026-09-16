CREATE TABLE outbox_event (
                              id BIGSERIAL PRIMARY KEY,

                              event_id UUID NOT NULL UNIQUE,

                              aggregate_type VARCHAR(50) NOT NULL,
                              aggregate_id BIGINT NOT NULL,

                              event_type VARCHAR(100) NOT NULL,
                              event_version INTEGER NOT NULL,

                              payload JSONB NOT NULL,

                              status VARCHAR(20) NOT NULL DEFAULT 'PENDING',

                              retry_count INTEGER NOT NULL DEFAULT 0,
                              last_error TEXT,

                              created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                              published_at TIMESTAMPTZ
);

CREATE INDEX idx_outbox_event_status_created_at
    ON outbox_event(status, created_at);
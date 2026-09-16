CREATE TABLE stripe_webhook_event (
                                      id BIGSERIAL PRIMARY KEY,
                                      event_id VARCHAR(255) NOT NULL UNIQUE,
                                      event_type VARCHAR(100) NOT NULL,
                                      status VARCHAR(30) NOT NULL,
                                      created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                                      processed_at TIMESTAMPTZ
);
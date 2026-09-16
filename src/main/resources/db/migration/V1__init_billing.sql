CREATE TABLE premium_payment (
                                 id BIGSERIAL PRIMARY KEY,
                                 policy_id BIGINT NOT NULL,
                                 amount NUMERIC(12,2) NOT NULL,
                                 due_date DATE NOT NULL,
                                 status VARCHAR(30) NOT NULL,
                                 created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                                 updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                                 version BIGINT NOT NULL DEFAULT 0
);
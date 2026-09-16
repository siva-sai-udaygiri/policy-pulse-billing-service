ALTER TABLE premium_payment
    ADD COLUMN idempotency_key VARCHAR(100);

CREATE UNIQUE INDEX ux_premium_payment_idempotency_key
    ON premium_payment(idempotency_key);
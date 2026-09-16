ALTER TABLE premium_payment
    ADD COLUMN gateway_transaction_id VARCHAR(100),
ADD COLUMN failure_reason VARCHAR(255);
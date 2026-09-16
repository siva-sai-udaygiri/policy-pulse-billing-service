ALTER TABLE premium_payment
    ADD COLUMN retry_count INTEGER NOT NULL DEFAULT 0;
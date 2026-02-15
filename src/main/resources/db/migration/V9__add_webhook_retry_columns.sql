-- V9: Add retry tracking columns to webhooks table
ALTER TABLE webhooks ADD COLUMN max_retries INT NOT NULL DEFAULT 5;
ALTER TABLE webhooks ADD COLUMN next_retry_at TIMESTAMP WITH TIME ZONE;

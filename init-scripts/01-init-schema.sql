-- FluxPay Engine - Complete Schema
-- Consolidated from V1~V9 migrations

-- Enable pgcrypto extension for gen_random_uuid()
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- ==============================================================================
-- 1. Core Tables
-- ==============================================================================

-- Orders Table
CREATE TABLE IF NOT EXISTS orders (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id VARCHAR(100) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    total_amount DECIMAL(15, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'KRW',
    metadata JSONB,
    tenant_id VARCHAR(50) NOT NULL DEFAULT 'default',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    paid_at TIMESTAMP WITH TIME ZONE,
    completed_at TIMESTAMP WITH TIME ZONE,

    CONSTRAINT chk_order_status CHECK (status IN ('PENDING', 'PAID', 'COMPLETED', 'CANCELLED', 'FAILED'))
);

-- Order Line Items Table
CREATE TABLE IF NOT EXISTS order_line_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    product_id VARCHAR(100) NOT NULL,
    product_name VARCHAR(255) NOT NULL,
    quantity INT NOT NULL DEFAULT 1,
    unit_price DECIMAL(15, 2) NOT NULL,
    total_price DECIMAL(15, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'KRW',
    tenant_id VARCHAR(50) NOT NULL DEFAULT 'default',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_quantity_positive CHECK (quantity > 0),
    CONSTRAINT chk_price_positive CHECK (unit_price >= 0 AND total_price >= 0)
);

-- Payments Table
CREATE TABLE IF NOT EXISTS payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL REFERENCES orders(id),
    amount DECIMAL(19, 4) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'KRW',
    status VARCHAR(20) NOT NULL DEFAULT 'READY',
    payment_method_type VARCHAR(30),
    payment_method_display_name VARCHAR(100),
    pg_transaction_id VARCHAR(100),
    pg_payment_key VARCHAR(100),
    failure_reason TEXT,
    tenant_id VARCHAR(50) NOT NULL DEFAULT 'default',
    approved_at TIMESTAMP WITH TIME ZONE,
    confirmed_at TIMESTAMP WITH TIME ZONE,
    failed_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    version BIGINT DEFAULT 0,

    CONSTRAINT chk_payment_status CHECK (status IN ('READY', 'PROCESSING', 'APPROVED', 'CONFIRMED', 'FAILED', 'REFUNDED')),
    CONSTRAINT chk_payment_currency CHECK (currency IN ('KRW', 'USD', 'EUR', 'JPY')),
    CONSTRAINT chk_payment_amount_positive CHECK (amount > 0)
);

-- ==============================================================================
-- 2. Idempotency Keys Table (V5)
-- ==============================================================================

CREATE TABLE IF NOT EXISTS idempotency_keys (
    id              BIGSERIAL PRIMARY KEY,
    tenant_id       VARCHAR(50) NOT NULL,
    endpoint        VARCHAR(200) NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL,
    payload_hash    VARCHAR(64) NOT NULL,
    response        TEXT NOT NULL,
    http_status     INT NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    expires_at      TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT uk_idempotency UNIQUE (tenant_id, endpoint, idempotency_key)
);

-- ==============================================================================
-- 3. Saga Tables (V6)
-- ==============================================================================

CREATE TABLE IF NOT EXISTS saga_instances (
    id              BIGSERIAL PRIMARY KEY,
    saga_id         VARCHAR(50) NOT NULL UNIQUE,
    saga_type       VARCHAR(50) NOT NULL,
    correlation_id  VARCHAR(100) NOT NULL,
    tenant_id       VARCHAR(50) NOT NULL,
    status          VARCHAR(20) NOT NULL,
    current_step    INT NOT NULL DEFAULT 0,
    context_data    TEXT,
    error_message   TEXT,
    started_at      TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    completed_at    TIMESTAMP WITH TIME ZONE,
    updated_at      TIMESTAMP WITH TIME ZONE DEFAULT NOW(),

    CONSTRAINT uk_saga_correlation UNIQUE (tenant_id, correlation_id)
);

CREATE TABLE IF NOT EXISTS saga_steps (
    id              BIGSERIAL PRIMARY KEY,
    saga_id         VARCHAR(50) NOT NULL REFERENCES saga_instances(saga_id) ON DELETE CASCADE,
    step_order      INT NOT NULL,
    step_name       VARCHAR(50) NOT NULL,
    status          VARCHAR(20) NOT NULL,
    executed_at     TIMESTAMP WITH TIME ZONE,
    compensated_at  TIMESTAMP WITH TIME ZONE,
    error_message   TEXT,
    step_data       TEXT,

    CONSTRAINT uk_saga_step UNIQUE (saga_id, step_order)
);

-- ==============================================================================
-- 4. Refund & Webhook Tables (V7 + V9)
-- ==============================================================================

CREATE TABLE IF NOT EXISTS refunds (
    id              BIGSERIAL PRIMARY KEY,
    refund_id       VARCHAR(50) NOT NULL UNIQUE,
    tenant_id       VARCHAR(50) NOT NULL,
    payment_id      VARCHAR(50) NOT NULL,
    amount          DECIMAL(19, 4) NOT NULL,
    currency        VARCHAR(3) NOT NULL,
    reason          VARCHAR(500),
    status          VARCHAR(20) NOT NULL,
    pg_refund_id    VARCHAR(100),
    requested_at    TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    completed_at    TIMESTAMP WITH TIME ZONE,
    error_message   TEXT,

    CONSTRAINT ck_refund_status CHECK (status IN ('REQUESTED', 'PROCESSING', 'COMPLETED', 'FAILED')),
    CONSTRAINT ck_refund_amount CHECK (amount > 0)
);

CREATE TABLE IF NOT EXISTS webhooks (
    id              BIGSERIAL PRIMARY KEY,
    webhook_id      VARCHAR(50) NOT NULL UNIQUE,
    tenant_id       VARCHAR(50) NOT NULL,
    event_type      VARCHAR(100) NOT NULL,
    payload         TEXT NOT NULL,
    target_url      VARCHAR(500) NOT NULL,
    status          VARCHAR(20) NOT NULL,
    retry_count     INT NOT NULL DEFAULT 0,
    max_retries     INT NOT NULL DEFAULT 5,
    last_attempt_at TIMESTAMP WITH TIME ZONE,
    next_retry_at   TIMESTAMP WITH TIME ZONE,
    delivered_at    TIMESTAMP WITH TIME ZONE,
    error_message   TEXT,
    created_at      TIMESTAMP WITH TIME ZONE DEFAULT NOW(),

    CONSTRAINT ck_webhook_status CHECK (status IN ('PENDING', 'SENDING', 'DELIVERED', 'FAILED', 'RETRYING'))
);

CREATE TABLE IF NOT EXISTS webhook_secrets (
    id          BIGSERIAL PRIMARY KEY,
    tenant_id   VARCHAR(50) NOT NULL UNIQUE,
    secret_key  VARCHAR(100) NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    rotated_at  TIMESTAMP WITH TIME ZONE
);

-- ==============================================================================
-- 5. Outbox Tables (V8)
-- ==============================================================================

CREATE TABLE IF NOT EXISTS outbox_events (
    id              BIGSERIAL PRIMARY KEY,
    event_id        VARCHAR(50) NOT NULL UNIQUE,
    tenant_id       VARCHAR(50) NOT NULL,
    aggregate_type  VARCHAR(50) NOT NULL,
    aggregate_id    VARCHAR(50) NOT NULL,
    event_type      VARCHAR(100) NOT NULL,
    payload         JSONB NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    retry_count     INT NOT NULL DEFAULT 0,
    created_at      TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    published_at    TIMESTAMP WITH TIME ZONE,
    error_message   TEXT,

    CONSTRAINT ck_outbox_status CHECK (status IN ('PENDING', 'PROCESSING', 'PUBLISHED', 'FAILED'))
);

CREATE TABLE IF NOT EXISTS processed_events (
    id           BIGSERIAL PRIMARY KEY,
    event_id     VARCHAR(50) NOT NULL UNIQUE,
    processed_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

-- ==============================================================================
-- 6. Indexes
-- ==============================================================================

-- Orders
CREATE INDEX idx_orders_user_id ON orders(user_id);
CREATE INDEX idx_orders_status ON orders(status);
CREATE INDEX idx_orders_created_at ON orders(created_at);
CREATE INDEX idx_orders_tenant_id ON orders(tenant_id);
CREATE INDEX idx_orders_tenant_status ON orders(tenant_id, status);
CREATE INDEX idx_orders_tenant_created_at ON orders(tenant_id, created_at);

-- Order Line Items
CREATE INDEX idx_order_line_items_order_id ON order_line_items(order_id);
CREATE INDEX idx_order_line_items_tenant_id ON order_line_items(tenant_id);

-- Payments
CREATE INDEX idx_payments_status ON payments(status);
CREATE INDEX idx_payments_pg_payment_key ON payments(pg_payment_key) WHERE pg_payment_key IS NOT NULL;
CREATE INDEX idx_payments_created_at ON payments(created_at);
CREATE UNIQUE INDEX idx_payments_order_id_unique ON payments(order_id);
CREATE INDEX idx_payments_tenant_id ON payments(tenant_id);
CREATE INDEX idx_payments_tenant_status ON payments(tenant_id, status);
CREATE INDEX idx_payments_tenant_created_at ON payments(tenant_id, created_at);

-- Idempotency Keys
CREATE INDEX idx_idempotency_expires ON idempotency_keys(expires_at);
CREATE INDEX idx_idempotency_tenant_id ON idempotency_keys(tenant_id);

-- Saga
CREATE INDEX idx_saga_status ON saga_instances(status);
CREATE INDEX idx_saga_tenant ON saga_instances(tenant_id, started_at);
CREATE INDEX idx_saga_correlation ON saga_instances(tenant_id, correlation_id);
CREATE INDEX idx_saga_steps_saga ON saga_steps(saga_id);

-- Refunds
CREATE INDEX idx_refunds_payment ON refunds(payment_id);
CREATE INDEX idx_refunds_tenant ON refunds(tenant_id, requested_at);
CREATE INDEX idx_refunds_status ON refunds(status);

-- Webhooks
CREATE INDEX idx_webhooks_status ON webhooks(status, created_at) WHERE status = 'PENDING';
CREATE INDEX idx_webhooks_tenant ON webhooks(tenant_id, created_at);

-- Outbox
CREATE INDEX idx_outbox_pending ON outbox_events(status, created_at) WHERE status = 'PENDING';
CREATE INDEX idx_outbox_tenant ON outbox_events(tenant_id, created_at);
CREATE INDEX idx_outbox_aggregate ON outbox_events(aggregate_type, aggregate_id);

-- Processed Events
CREATE INDEX idx_processed_events_time ON processed_events(processed_at);

-- ==============================================================================
-- 7. Triggers
-- ==============================================================================

CREATE OR REPLACE FUNCTION update_updated_at_column()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = NOW();
    RETURN NEW;
END;
$$ language 'plpgsql';

CREATE TRIGGER update_orders_updated_at
    BEFORE UPDATE ON orders
    FOR EACH ROW
    EXECUTE FUNCTION update_updated_at_column();

CREATE TRIGGER update_payments_updated_at
    BEFORE UPDATE ON payments
    FOR EACH ROW
    EXECUTE FUNCTION update_updated_at_column();

-- ==============================================================================
-- 8. Row Level Security (RLS)
-- ==============================================================================

-- Enable RLS
ALTER TABLE orders ENABLE ROW LEVEL SECURITY;
ALTER TABLE order_line_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE payments ENABLE ROW LEVEL SECURITY;
ALTER TABLE idempotency_keys ENABLE ROW LEVEL SECURITY;
ALTER TABLE saga_instances ENABLE ROW LEVEL SECURITY;
ALTER TABLE saga_steps ENABLE ROW LEVEL SECURITY;
ALTER TABLE refunds ENABLE ROW LEVEL SECURITY;
ALTER TABLE webhooks ENABLE ROW LEVEL SECURITY;
ALTER TABLE webhook_secrets ENABLE ROW LEVEL SECURITY;

-- Force RLS even for table owners
ALTER TABLE orders FORCE ROW LEVEL SECURITY;
ALTER TABLE order_line_items FORCE ROW LEVEL SECURITY;
ALTER TABLE payments FORCE ROW LEVEL SECURITY;
ALTER TABLE idempotency_keys FORCE ROW LEVEL SECURITY;
ALTER TABLE saga_instances FORCE ROW LEVEL SECURITY;
ALTER TABLE saga_steps FORCE ROW LEVEL SECURITY;
ALTER TABLE refunds FORCE ROW LEVEL SECURITY;
ALTER TABLE webhooks FORCE ROW LEVEL SECURITY;
ALTER TABLE webhook_secrets FORCE ROW LEVEL SECURITY;

-- Tenant isolation policies
CREATE POLICY tenant_isolation_orders ON orders
    FOR ALL
    USING (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__no_tenant__'))
    WITH CHECK (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__no_tenant__'));

CREATE POLICY tenant_isolation_order_line_items ON order_line_items
    FOR ALL
    USING (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__no_tenant__'))
    WITH CHECK (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__no_tenant__'));

CREATE POLICY tenant_isolation_payments ON payments
    FOR ALL
    USING (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__no_tenant__'))
    WITH CHECK (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__no_tenant__'));

CREATE POLICY tenant_isolation_idempotency ON idempotency_keys
    FOR ALL
    USING (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__default__'))
    WITH CHECK (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__default__'));

CREATE POLICY tenant_isolation_saga ON saga_instances
    FOR ALL
    USING (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__default__'))
    WITH CHECK (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__default__'));

CREATE POLICY tenant_isolation_steps ON saga_steps
    FOR ALL
    USING (saga_id IN (
        SELECT saga_id FROM saga_instances
        WHERE tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__default__')
    ))
    WITH CHECK (saga_id IN (
        SELECT saga_id FROM saga_instances
        WHERE tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__default__')
    ));

CREATE POLICY tenant_isolation_refunds ON refunds
    FOR ALL
    USING (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__default__'))
    WITH CHECK (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__default__'));

CREATE POLICY tenant_isolation_webhooks ON webhooks
    FOR ALL
    USING (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__default__'))
    WITH CHECK (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__default__'));

CREATE POLICY tenant_isolation_secrets ON webhook_secrets
    FOR ALL
    USING (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__default__'))
    WITH CHECK (tenant_id = COALESCE(NULLIF(current_setting('app.tenant_id', true), ''), '__default__'));

-- Note: No RLS on outbox_events/processed_events - infrastructure-level tables

-- ==============================================================================
-- 9. Admin Role
-- ==============================================================================

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'fluxpay_admin') THEN
        CREATE ROLE fluxpay_admin WITH LOGIN BYPASSRLS;
    END IF;
END
$$;

GRANT ALL ON orders TO fluxpay_admin;
GRANT ALL ON order_line_items TO fluxpay_admin;
GRANT ALL ON payments TO fluxpay_admin;
GRANT ALL ON idempotency_keys TO fluxpay_admin;
GRANT USAGE, SELECT ON SEQUENCE idempotency_keys_id_seq TO fluxpay_admin;
GRANT ALL ON saga_instances TO fluxpay_admin;
GRANT USAGE, SELECT ON SEQUENCE saga_instances_id_seq TO fluxpay_admin;
GRANT ALL ON saga_steps TO fluxpay_admin;
GRANT USAGE, SELECT ON SEQUENCE saga_steps_id_seq TO fluxpay_admin;
GRANT ALL ON refunds TO fluxpay_admin;
GRANT USAGE, SELECT ON SEQUENCE refunds_id_seq TO fluxpay_admin;
GRANT ALL ON webhooks TO fluxpay_admin;
GRANT USAGE, SELECT ON SEQUENCE webhooks_id_seq TO fluxpay_admin;
GRANT ALL ON webhook_secrets TO fluxpay_admin;
GRANT USAGE, SELECT ON SEQUENCE webhook_secrets_id_seq TO fluxpay_admin;
GRANT ALL ON outbox_events TO fluxpay_admin;
GRANT USAGE, SELECT ON SEQUENCE outbox_events_id_seq TO fluxpay_admin;
GRANT ALL ON processed_events TO fluxpay_admin;
GRANT USAGE, SELECT ON SEQUENCE processed_events_id_seq TO fluxpay_admin;

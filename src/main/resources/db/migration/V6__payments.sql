CREATE TABLE payments (
    id                 UUID PRIMARY KEY,
    order_id           UUID           NOT NULL REFERENCES orders (id),
    customer_id        UUID           NOT NULL REFERENCES customers (id),
    amount             NUMERIC(19, 4) NOT NULL,
    currency           CHAR(3)        NOT NULL,
    status             VARCHAR(28)    NOT NULL,
    provider           VARCHAR(32)    NOT NULL,
    provider_reference VARCHAR(128)   NULL,
    idempotency_key    VARCHAR(128)   NOT NULL,
    version            BIGINT         NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ    NOT NULL,
    updated_at         TIMESTAMPTZ    NOT NULL,
    CONSTRAINT ck_payments_amount CHECK (amount > 0),
    CONSTRAINT ck_payments_status CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'REQUIRES_RECONCILIATION')),
    CONSTRAINT uq_payments_order_key UNIQUE (order_id, idempotency_key),
    CONSTRAINT uq_payments_provider_reference UNIQUE (provider, provider_reference)
);

CREATE INDEX ix_payments_status_updated ON payments (status, updated_at);

CREATE TABLE payment_attempts (
    id                 UUID PRIMARY KEY,
    payment_id         UUID         NOT NULL REFERENCES payments (id) ON DELETE CASCADE,
    attempt_number     INTEGER      NOT NULL,
    outcome            VARCHAR(16)  NULL,
    provider_reference VARCHAR(128) NULL,
    failure_code       VARCHAR(64)  NULL,
    started_at         TIMESTAMPTZ  NOT NULL,
    finished_at        TIMESTAMPTZ  NULL,
    CONSTRAINT uq_payment_attempts_number UNIQUE (payment_id, attempt_number),
    CONSTRAINT ck_payment_attempts_outcome CHECK (outcome IN ('SUCCEEDED', 'DECLINED', 'UNKNOWN', 'ERROR'))
);

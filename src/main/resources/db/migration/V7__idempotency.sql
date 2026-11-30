CREATE TABLE idempotency_records (
    id                  UUID PRIMARY KEY,
    customer_id         UUID         NOT NULL,
    operation           VARCHAR(32)  NOT NULL,
    idempotency_key     VARCHAR(128) NOT NULL,
    request_fingerprint CHAR(64)     NOT NULL,
    status              VARCHAR(16)  NOT NULL,
    order_id            UUID         NULL,
    payment_id          UUID         NULL,
    response_status     INTEGER      NULL,
    response_payload    TEXT         NULL,
    claim_expires_at    TIMESTAMPTZ  NOT NULL,
    attempt_count       INTEGER      NOT NULL DEFAULT 1,
    version             BIGINT       NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ  NOT NULL,
    updated_at          TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_idempotency_scope UNIQUE (customer_id, operation, idempotency_key),
    CONSTRAINT ck_idempotency_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'FAILED')),
    CONSTRAINT ck_idempotency_attempts CHECK (attempt_count >= 1)
);

CREATE INDEX ix_idempotency_created ON idempotency_records (created_at);

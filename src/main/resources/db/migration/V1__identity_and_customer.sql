CREATE TABLE accounts (
    id                 UUID PRIMARY KEY,
    email              VARCHAR(254) NOT NULL,
    password_hash      VARCHAR(255) NOT NULL,
    status             VARCHAR(16)  NOT NULL,
    failed_login_count INTEGER      NOT NULL DEFAULT 0,
    locked_until       TIMESTAMPTZ  NULL,
    version            BIGINT       NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ  NOT NULL,
    updated_at         TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_accounts_email UNIQUE (email),
    CONSTRAINT ck_accounts_status CHECK (status IN ('ACTIVE', 'LOCKED', 'DISABLED')),
    CONSTRAINT ck_accounts_failed CHECK (failed_login_count >= 0)
);

CREATE TABLE account_roles (
    account_id UUID        NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    role       VARCHAR(32) NOT NULL,
    PRIMARY KEY (account_id, role),
    CONSTRAINT ck_account_roles_role CHECK (role IN ('CUSTOMER', 'ADMIN'))
);

CREATE TABLE refresh_tokens (
    id            UUID PRIMARY KEY,
    account_id    UUID        NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    token_hash    CHAR(64)    NOT NULL,
    family_id     UUID        NOT NULL,
    issued_at     TIMESTAMPTZ NOT NULL,
    expires_at    TIMESTAMPTZ NOT NULL,
    revoked_at    TIMESTAMPTZ NULL,
    superseded_by UUID        NULL REFERENCES refresh_tokens (id),
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash)
);

CREATE INDEX ix_refresh_tokens_account_family ON refresh_tokens (account_id, family_id);
CREATE INDEX ix_refresh_tokens_expires_at ON refresh_tokens (expires_at);

CREATE TABLE customers (
    id           UUID PRIMARY KEY,
    account_id   UUID         NOT NULL REFERENCES accounts (id),
    email        VARCHAR(254) NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    phone        VARCHAR(32)  NULL,
    status       VARCHAR(16)  NOT NULL,
    version      BIGINT       NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_customers_account UNIQUE (account_id),
    CONSTRAINT uq_customers_email UNIQUE (email),
    CONSTRAINT ck_customers_status CHECK (status IN ('ACTIVE', 'DEACTIVATED'))
);

CREATE TABLE categories (
    id         UUID PRIMARY KEY,
    name       VARCHAR(100) NOT NULL,
    parent_id  UUID         NULL REFERENCES categories (id),
    status     VARCHAR(16)  NOT NULL,
    version    BIGINT       NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_categories_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT ck_categories_not_self_parent CHECK (parent_id IS NULL OR parent_id <> id)
);

CREATE UNIQUE INDEX uq_categories_name ON categories (lower(name));

CREATE TABLE products (
    id          UUID PRIMARY KEY,
    name        VARCHAR(200)   NOT NULL,
    description TEXT           NULL,
    category_id UUID           NOT NULL REFERENCES categories (id),
    unit_price  NUMERIC(19, 4) NOT NULL,
    currency    CHAR(3)        NOT NULL,
    status      VARCHAR(16)    NOT NULL,
    version     BIGINT         NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ    NOT NULL,
    updated_at  TIMESTAMPTZ    NOT NULL,
    CONSTRAINT ck_products_price CHECK (unit_price > 0),
    CONSTRAINT ck_products_status CHECK (status IN ('DRAFT', 'ACTIVE', 'INACTIVE'))
);

CREATE INDEX ix_products_category_status ON products (category_id, status);
CREATE INDEX ix_products_status_created ON products (status, created_at DESC);
CREATE INDEX ix_products_name_lower ON products (lower(name));

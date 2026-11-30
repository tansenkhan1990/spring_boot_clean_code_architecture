CREATE TABLE shopping_carts (
    id                   UUID PRIMARY KEY,
    customer_id          UUID        NOT NULL REFERENCES customers (id),
    status               VARCHAR(16) NOT NULL,
    checked_out_order_id UUID        NULL,
    currency             CHAR(3)     NULL,
    version              BIGINT      NOT NULL DEFAULT 0,
    created_at           TIMESTAMPTZ NOT NULL,
    updated_at           TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_carts_status CHECK (status IN ('ACTIVE', 'CHECKED_OUT'))
);

-- At most one ACTIVE cart per customer; the database resolves the concurrent-creation race.
CREATE UNIQUE INDEX uq_carts_active_customer ON shopping_carts (customer_id) WHERE status = 'ACTIVE';

CREATE TABLE cart_items (
    id           UUID PRIMARY KEY,
    cart_id      UUID           NOT NULL REFERENCES shopping_carts (id) ON DELETE CASCADE,
    product_id   UUID           NOT NULL,
    product_name VARCHAR(200)   NOT NULL,
    unit_price   NUMERIC(19, 4) NOT NULL,
    currency     CHAR(3)        NOT NULL,
    quantity     INTEGER        NOT NULL,
    version      BIGINT         NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ    NOT NULL,
    updated_at   TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uq_cart_items_product UNIQUE (cart_id, product_id),
    CONSTRAINT ck_cart_items_quantity CHECK (quantity BETWEEN 1 AND 99),
    CONSTRAINT ck_cart_items_price CHECK (unit_price > 0)
);

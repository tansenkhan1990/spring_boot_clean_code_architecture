CREATE TABLE orders (
    id             UUID PRIMARY KEY,
    customer_id    UUID           NOT NULL REFERENCES customers (id),
    status         VARCHAR(20)    NOT NULL,
    currency       CHAR(3)        NOT NULL,
    total_amount   NUMERIC(19, 4) NOT NULL,
    payment_id     UUID           NULL,
    placed_at      TIMESTAMPTZ    NOT NULL,
    paid_at        TIMESTAMPTZ    NULL,
    cancelled_at   TIMESTAMPTZ    NULL,
    cancel_reason  VARCHAR(64)    NULL,
    version        BIGINT         NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ    NOT NULL,
    updated_at     TIMESTAMPTZ    NOT NULL,
    CONSTRAINT ck_orders_status CHECK (status IN ('PENDING_PAYMENT', 'PAID', 'CANCELLED', 'PAYMENT_FAILED')),
    CONSTRAINT ck_orders_total CHECK (total_amount >= 0),
    CONSTRAINT ck_orders_cancelled_not_paid CHECK (NOT (status = 'CANCELLED' AND paid_at IS NOT NULL)),
    CONSTRAINT ck_orders_paid_has_timestamp CHECK (NOT (status = 'PAID' AND paid_at IS NULL))
);

CREATE INDEX ix_orders_customer_placed ON orders (customer_id, placed_at DESC);
CREATE INDEX ix_orders_status_placed ON orders (status, placed_at);

CREATE TABLE order_items (
    id           UUID PRIMARY KEY,
    order_id     UUID           NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    product_id   UUID           NOT NULL,
    product_name VARCHAR(200)   NOT NULL,
    unit_price   NUMERIC(19, 4) NOT NULL,
    quantity     INTEGER        NOT NULL,
    line_total   NUMERIC(19, 4) NOT NULL,
    CONSTRAINT uq_order_items_product UNIQUE (order_id, product_id),
    CONSTRAINT ck_order_items_quantity CHECK (quantity BETWEEN 1 AND 99),
    CONSTRAINT ck_order_items_price CHECK (unit_price > 0),
    CONSTRAINT ck_order_items_line_total CHECK (line_total > 0)
);

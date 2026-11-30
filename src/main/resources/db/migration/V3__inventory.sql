CREATE TABLE inventory_items (
    id                UUID PRIMARY KEY,
    product_id        UUID    NOT NULL REFERENCES products (id),
    on_hand_quantity  INTEGER NOT NULL,
    reserved_quantity INTEGER NOT NULL DEFAULT 0,
    version           BIGINT  NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ NOT NULL,
    updated_at        TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_inventory_product UNIQUE (product_id),
    CONSTRAINT ck_inventory_on_hand CHECK (on_hand_quantity >= 0),
    CONSTRAINT ck_inventory_reserved CHECK (reserved_quantity >= 0),
    CONSTRAINT ck_inventory_not_oversold CHECK (reserved_quantity <= on_hand_quantity)
);

CREATE TABLE stock_reservations (
    id          UUID PRIMARY KEY,
    order_id    UUID        NOT NULL,
    product_id  UUID        NOT NULL REFERENCES products (id),
    quantity    INTEGER     NOT NULL,
    status      VARCHAR(16) NOT NULL,
    expires_at  TIMESTAMPTZ NOT NULL,
    version     BIGINT      NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_reservations_quantity CHECK (quantity > 0),
    CONSTRAINT ck_reservations_status CHECK (status IN ('ACTIVE', 'COMMITTED', 'RELEASED', 'EXPIRED')),
    CONSTRAINT uq_reservations_order_product UNIQUE (order_id, product_id)
);

CREATE INDEX ix_reservations_expiry ON stock_reservations (status, expires_at);
CREATE INDEX ix_reservations_order ON stock_reservations (order_id);

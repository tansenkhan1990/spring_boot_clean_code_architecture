# PostgreSQL Logical Schema

PostgreSQL is the source of truth (ADR-006). Mapping is explicit: domain aggregate → persistence
mapper → JPA entity → Spring Data repository → SQL. Schema changes only via Flyway (ADR-008);
`spring.jpa.hibernate.ddl-auto=validate` everywhere, including tests.

Conventions: `id UUID PRIMARY KEY`, `version BIGINT NOT NULL DEFAULT 0`, `created_at`/`updated_at`
`TIMESTAMPTZ NOT NULL`, money `NUMERIC(19,4)`, currency `CHAR(3)`, statuses as `VARCHAR(32)` with
`CHECK` constraints (not PostgreSQL enums — enums complicate forward migrations), soft delete only
where the domain says so (`products.status`).

## 1. Tables

### Identity

```text
accounts
  id UUID PK
  email               VARCHAR(254) NOT NULL          -- stored lowercase
  password_hash       VARCHAR(255) NOT NULL          -- Argon2id encoded string
  status              VARCHAR(16)  NOT NULL          -- ACTIVE | LOCKED | DISABLED
  failed_login_count  INTEGER      NOT NULL DEFAULT 0
  locked_until        TIMESTAMPTZ  NULL
  version             BIGINT       NOT NULL DEFAULT 0
  created_at, updated_at TIMESTAMPTZ NOT NULL
  CONSTRAINT uq_accounts_email UNIQUE (email)
  CONSTRAINT ck_accounts_status CHECK (status IN ('ACTIVE','LOCKED','DISABLED'))
  CONSTRAINT ck_accounts_failed CHECK (failed_login_count >= 0)

roles              (id UUID PK, name VARCHAR(32) UNIQUE NOT NULL)   -- seeded: CUSTOMER, ADMIN
account_roles      (account_id UUID → accounts, role_id UUID → roles, PK (account_id, role_id))

refresh_tokens
  id UUID PK
  account_id     UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE
  token_hash     CHAR(64) NOT NULL        -- SHA-256 of the opaque token, never the token
  family_id      UUID NOT NULL            -- rotation family for reuse detection
  issued_at      TIMESTAMPTZ NOT NULL
  expires_at     TIMESTAMPTZ NOT NULL
  revoked_at     TIMESTAMPTZ NULL
  superseded_by  UUID NULL REFERENCES refresh_tokens(id)
  UNIQUE (token_hash)
  INDEX ix_refresh_account_family (account_id, family_id)
```

### Customer

```text
customers
  id UUID PK
  account_id  UUID NOT NULL REFERENCES accounts(id)   -- one profile per account
  email       VARCHAR(254) NOT NULL
  display_name VARCHAR(100) NOT NULL
  phone        VARCHAR(32) NULL
  status      VARCHAR(16) NOT NULL          -- ACTIVE | DEACTIVATED
  version, created_at, updated_at
  UNIQUE (account_id)
  UNIQUE (email)
```

### Catalogue

```text
categories
  id UUID PK, name VARCHAR(100) NOT NULL, parent_id UUID NULL REFERENCES categories(id),
  status VARCHAR(16) NOT NULL, version, created_at, updated_at
  UNIQUE (lower(name))            -- functional unique index
  CHECK (id <> parent_id)

products
  id UUID PK
  name           VARCHAR(200) NOT NULL
  description    TEXT NULL
  category_id    UUID NOT NULL REFERENCES categories(id)
  unit_price     NUMERIC(19,4) NOT NULL
  currency       CHAR(3) NOT NULL
  status         VARCHAR(16) NOT NULL       -- DRAFT | ACTIVE | INACTIVE
  search_vector  tsvector                   -- generated from name/description
  version, created_at, updated_at
  CHECK (unit_price > 0)
  CHECK (status IN ('DRAFT','ACTIVE','INACTIVE'))
  INDEX ix_products_category_status (category_id, status)
  INDEX ix_products_search ON products USING GIN (search_vector)
  INDEX ix_products_active_created (created_at DESC) WHERE status = 'ACTIVE'
```

### Inventory

```text
inventory_items
  id UUID PK
  product_id        UUID NOT NULL REFERENCES products(id)
  on_hand_quantity  INTEGER NOT NULL
  reserved_quantity INTEGER NOT NULL DEFAULT 0
  version, created_at, updated_at
  UNIQUE (product_id)
  CHECK (on_hand_quantity >= 0)
  CHECK (reserved_quantity >= 0)
  CHECK (reserved_quantity <= on_hand_quantity)   -- last line of defence against oversell

stock_reservations
  id UUID PK
  inventory_item_id UUID NOT NULL REFERENCES inventory_items(id)
  order_id          UUID NOT NULL REFERENCES orders(id)
  quantity          INTEGER NOT NULL
  status            VARCHAR(16) NOT NULL      -- ACTIVE | COMMITTED | RELEASED | EXPIRED
  expires_at        TIMESTAMPTZ NOT NULL
  version, created_at, updated_at
  CHECK (quantity > 0)
  INDEX ix_reservations_status_expiry (status, expires_at) WHERE status = 'ACTIVE'
  INDEX ix_reservations_order (order_id)
  UNIQUE (order_id, inventory_item_id)
```

Only one `ACTIVE` reservation per `(order_id, inventory_item_id)`; historical reservations are kept
for audit.

### Cart

```text
shopping_carts
  id UUID PK, customer_id UUID NOT NULL REFERENCES customers(id),
  status VARCHAR(16) NOT NULL,          -- ACTIVE | CHECKED_OUT
  checked_out_order_id UUID NULL,
  currency CHAR(3) NULL,
  version, created_at, updated_at
  -- at most one ACTIVE cart per customer:
  CREATE UNIQUE INDEX uq_carts_active_customer ON shopping_carts (customer_id) WHERE status = 'ACTIVE';

cart_items
  id UUID PK, cart_id UUID NOT NULL REFERENCES shopping_carts(id) ON DELETE CASCADE,
  product_id UUID NOT NULL, product_name VARCHAR(200) NOT NULL,
  unit_price NUMERIC(19,4) NOT NULL, currency CHAR(3) NOT NULL,
  quantity INTEGER NOT NULL, version, created_at, updated_at
  UNIQUE (cart_id, product_id)
  CHECK (quantity BETWEEN 1 AND 99)
  CHECK (unit_price > 0)
```

### Order

```text
orders
  id UUID PK
  customer_id     UUID NOT NULL REFERENCES customers(id)
  status          VARCHAR(20) NOT NULL   -- PENDING_PAYMENT | PAID | CANCELLED | PAYMENT_FAILED
  currency        CHAR(3) NOT NULL
  total_amount    NUMERIC(19,4) NOT NULL
  payment_id      UUID NULL
  placed_at       TIMESTAMPTZ NOT NULL
  paid_at         TIMESTAMPTZ NULL
  cancelled_at    TIMESTAMPTZ NULL
  cancel_reason   VARCHAR(64) NULL
  version, created_at, updated_at
  CHECK (total_amount >= 0)
  CHECK (NOT (status = 'CANCELLED' AND paid_at IS NOT NULL))
  CHECK (NOT (status = 'PAID' AND paid_at IS NULL))
  INDEX ix_orders_customer_placed (customer_id, placed_at DESC)
  INDEX ix_orders_status_placed (status, placed_at)   -- reconciliation / expiry scans

order_items
  id UUID PK, order_id UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
  product_id UUID NOT NULL,
  product_name VARCHAR(200) NOT NULL,          -- snapshot
  unit_price NUMERIC(19,4) NOT NULL,           -- snapshot
  quantity INTEGER NOT NULL, line_total NUMERIC(19,4) NOT NULL,
  CHECK (quantity BETWEEN 1 AND 99), CHECK (unit_price > 0), CHECK (line_total > 0)
  UNIQUE (order_id, product_id)
```

Order items are immutable after insert: no `UPDATE` in the adapter, enforced by review and by a
persistence test asserting no update statements for that table.

### Payment

```text
payments
  id UUID PK
  order_id     UUID NOT NULL REFERENCES orders(id)
  customer_id  UUID NOT NULL REFERENCES customers(id)
  amount       NUMERIC(19,4) NOT NULL
  currency     CHAR(3) NOT NULL
  status       VARCHAR(28) NOT NULL  -- PENDING | SUCCEEDED | FAILED | REQUIRES_RECONCILIATION
  provider     VARCHAR(32) NOT NULL
  provider_reference VARCHAR(128) NULL
  idempotency_key    VARCHAR(128) NOT NULL
  version, created_at, updated_at
  UNIQUE (order_id, idempotency_key)
  UNIQUE (provider, provider_reference)          -- NULLs allowed, one row per provider charge
  CHECK (amount > 0)
  INDEX ix_payments_status_updated (status, updated_at)   -- reconciliation scan

payment_attempts
  id UUID PK, payment_id UUID NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
  attempt_number INTEGER NOT NULL,
  outcome VARCHAR(16) NOT NULL,     -- SUCCEEDED | DECLINED | UNKNOWN | ERROR
  provider_reference VARCHAR(128) NULL, failure_code VARCHAR(64) NULL,
  started_at TIMESTAMPTZ NOT NULL, finished_at TIMESTAMPTZ NULL
  UNIQUE (payment_id, attempt_number)
```

### Checkout / idempotency

```text
idempotency_records
  id UUID PK
  customer_id      UUID NOT NULL
  operation        VARCHAR(32) NOT NULL       -- CHECKOUT, CANCEL_ORDER, ...
  idempotency_key  VARCHAR(128) NOT NULL
  request_fingerprint CHAR(64) NOT NULL       -- SHA-256 of canonicalised request
  status           VARCHAR(16) NOT NULL       -- IN_PROGRESS | COMPLETED | FAILED
  order_id         UUID NULL
  payment_id       UUID NULL
  response_status  INTEGER NULL               -- stored HTTP status for replay
  response_payload JSONB NULL                 -- stored response body for replay
  claim_expires_at TIMESTAMPTZ NOT NULL       -- stale-claim takeover
  attempt_count    INTEGER NOT NULL DEFAULT 1
  version, created_at, updated_at
  UNIQUE (customer_id, operation, idempotency_key)   -- durable idempotency guarantee
  CHECK (attempt_count >= 1)
  INDEX ix_idempotency_expiry (created_at)          -- retention cleanup
```

### Outbox / inbox / audit

```text
outbox_events
  id UUID PK
  aggregate_type VARCHAR(64) NOT NULL, aggregate_id UUID NOT NULL,
  event_type VARCHAR(96) NOT NULL, event_version INTEGER NOT NULL,
  topic VARCHAR(128) NOT NULL,
  partition_key VARCHAR(64) NOT NULL,          -- aggregate id, ordering key
  payload JSONB NOT NULL,
  headers JSONB NOT NULL,                      -- correlationId, causationId, traceparent
  status VARCHAR(16) NOT NULL,                 -- PENDING | PUBLISHED | DEAD
  attempt_count INTEGER NOT NULL DEFAULT 0,
  next_attempt_at TIMESTAMPTZ NOT NULL,
  last_error VARCHAR(512) NULL,
  created_at TIMESTAMPTZ NOT NULL, published_at TIMESTAMPTZ NULL
  UNIQUE (id)
  INDEX ix_outbox_dispatch (status, next_attempt_at) WHERE status = 'PENDING'
  CHECK (event_version >= 1)

inbox_messages
  consumer_name VARCHAR(64) NOT NULL,
  event_id      UUID NOT NULL,
  event_type    VARCHAR(96) NOT NULL,
  processed_at  TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (consumer_name, event_id)        -- see ADR-018
  INDEX ix_inbox_processed_at (processed_at)   -- retention cleanup

audit_logs
  id UUID PK, actor_id UUID NULL, actor_type VARCHAR(16) NOT NULL,
  action VARCHAR(64) NOT NULL, target_type VARCHAR(64) NULL, target_id UUID NULL,
  outcome VARCHAR(16) NOT NULL, correlation_id UUID NULL, trace_id VARCHAR(32) NULL,
  details JSONB NULL,                  -- redacted, no secrets/tokens
  occurred_at TIMESTAMPTZ NOT NULL
  INDEX ix_audit_occurred (occurred_at DESC), ix_audit_target (target_type, target_id)
```

## 2. Indexing rationale

| Index | Query it serves | Why it exists |
|---|---|---|
| `uq_carts_active_customer` (partial) | `GET /cart`, checkout `FOR UPDATE` | Guarantees one active cart without a table-wide lock |
| `ix_products_active_created` (partial) | default product listing | Keeps the hot listing path small as INACTIVE rows accumulate |
| `ix_products_search` GIN | `?q=` search | `ILIKE` alone cannot use a btree; `tsvector` keeps search indexable |
| `ix_outbox_dispatch` (partial) | dispatcher claim | Partial index keeps the claim query on a tiny working set |
| `ix_reservations_status_expiry` (partial) | expiry worker | Avoids scanning all historical reservations |
| `ix_orders_status_placed` | reconciliation/expiry scans | Bounded scan for stale PENDING_PAYMENT orders |
| `ix_idempotency_expiry` | retention cleanup | Makes batch delete cheap |

Every index above must be justified by a query in the code; unused indexes are removed (they cost
write throughput). `EXPLAIN (ANALYZE, BUFFERS)` evidence is recorded in the Phase 5 doc for each
hot query.

## 3. Concurrency and locking strategy

| Operation | Strategy |
|---|---|
| Stock reservation | `SELECT … FOR UPDATE` on `inventory_items` ordered by `id ASC` (deadlock avoidance), inside a short tx; retry only on `40P01`/`40001` with bounded attempts |
| Stock add/adjust | `FOR UPDATE` on the single row |
| Cart item mutation | `FOR UPDATE` on `shopping_carts` row (serialises concurrent adds of the same product) |
| Order/payment transitions | Optimistic `@Version`; on `OptimisticLockException` the webhook handler retries once, then 409/500 as appropriate |
| Outbox claim | `SELECT … ORDER BY next_attempt_at FOR UPDATE SKIP LOCKED LIMIT n` inside the claim tx |
| Idempotency claim | `INSERT … ON CONFLICT DO NOTHING` then read the winning row `FOR UPDATE` |
| Reservation expiry | `FOR UPDATE SKIP LOCKED` batches of 200 |

Transaction isolation stays at `READ COMMITTED` for everything: the invariants that matter are
enforced with explicit row locks or optimistic versioning, and `SERIALIZABLE` would trade
throughput for a class of anomalies we do not have. Rationale and alternatives: ADR-012.

## 4. Migration plan (Phase 7 deliverable shape)

```text
V1__baseline_identity_customer.sql
V2__catalogue.sql
V3__inventory_and_reservations.sql
V4__cart.sql
V5__orders.sql
V6__payments.sql
V7__checkout_idempotency.sql
V8__outbox_inbox_audit.sql
V9__indexes_and_search.sql
```

Rules: expand → migrate → contract for anything destructive; each migration is idempotent-safe to
re-run in a fresh container; `flyway.validate` runs in CI against a container; no `ddl-auto`; a
migration that drops or rewrites a column ships separately from the release that stops using it.
Rollback strategy is forward-fix by default; a documented down-script exists only for the
non-destructive migrations.

## 5. Read models considered and rejected (for now)

- Full CQRS with separate read tables: rejected — catalogue reads are simple, indexes and a cache
  are enough; CQRS would duplicate write-path invariants.
- Materialised view for order history: rejected until measurement shows the join cost matters
  (`order_items` is fetched by `order_id` index).
- `jsonb` event sourcing of aggregates: rejected — we need current state plus an outbox, not full
  event sourcing; the audit table covers the compliance need.

# Bounded Contexts and Module Boundaries

## 1. Modules

Each module is a package under `com.example.ecommerce` with four internal layers
(`api`, `domain`, `application`, `infrastructure`). Modules are the unit of ownership: one
aggregate family, one set of domain invariants, one published contract.

| Module | Owns | Aggregates | Publishes (sync API) | Publishes (integration events) |
|--------|------|-----------|----------------------|-------------------------------|
| `identity` | Accounts, credentials, roles, tokens | `Account` | — (no sibling module calls identity; its HTTP adapter lives in `identity/infrastructure/web`) | `identity.account.registered.v1` |
| `customer` | Customer profile, contact details | `Customer` | `CustomerDirectory` (`exists`, `profileOf`, `ensureForAccount`) | `customer.customer.registered.v1` |
| `catalogue` | Products, categories, prices, status | `Product`, `Category` | `ProductCatalogue` (`purchasableSnapshot(ProductId)`, price/status reads) | `catalogue.product.created.v1`, `catalogue.product.price-changed.v1`, `catalogue.product.deactivated.v1` |
| `inventory` | Stock levels, reservations, expiry | `InventoryItem` | `StockService` (`reserve`, `release`, `commit`, `available`) | `inventory.stock.reserved.v1`, `inventory.reservation.released.v1`, `inventory.reservation.committed.v1` |
| `cart` | Customer cart and items | `ShoppingCart` | `CartOperations` (`snapshot`, `markCheckedOut`, `reactivate`) | `cart.checkout-started.v1` |
| `order` | Orders and order item snapshots | `Order` | `OrderLifecycle` (`createPending`, `markPaid`, `cancel`, `get`, `listForCustomer`) | `order.order.created.v1`, `order.order.paid.v1`, `order.order.cancelled.v1` |
| `payment` | Payments, attempts, provider state | `Payment` | `PaymentOperations` (`createPending`, `authorize`, `confirmFromProvider`, `reconcile`) | `payment.payment.succeeded.v1`, `payment.payment.failed.v1`, `payment.payment.requires-reconciliation.v1` |
| `checkout` | Orchestration, idempotency, checkout result | `CheckoutSession` (process state, thin) | `CheckoutUseCase` (called by HTTP only) | `checkout.checkout.completed.v1` |
| `shared` | Money, ids, errors, clock port, event envelope contracts | — | — | — |
| `bootstrap` | Application class, Spring config, scheduler/worker wiring | — | — | — |

`notification` and `reporting` are planned; they will consume integration events only and expose no
synchronous API into other modules.

## 2. Allowed dependency matrix

Rows depend on columns. `✔` = compile-time allowed, `api` = only the target's `api` package,
`–` = forbidden (enforced by ArchUnit).

| from \ to | shared | identity | customer | catalogue | inventory | cart | order | payment | checkout | bootstrap |
|---|---|---|---|---|---|---|---|---|---|---|
| shared | ✔ | – | – | – | – | – | – | – | – | – |
| identity | api | ✔ | api | – | – | – | – | – | – | – |
| customer | api | api | ✔ | – | – | – | – | – | – | – |
| catalogue | api | – | – | ✔ | – | – | – | – | – | – |
| inventory | api | – | – | api | ✔ | – | – | – | – | – |
| cart | api | – | – | api | – | ✔ | – | – | – | – |
| order | api | – | api | api | api | – | ✔ | – | – | – |
| payment | api | – | – | api | – | – | api | ✔ | – | – |
| checkout | api | api | api | api | api | api | api | api | ✔ | – |
| bootstrap | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ |

Notes:

- Only `checkout` orchestrates across many modules; that is its whole purpose.
- `payment` may read `order` only through `order.api.OrderLifecycle` (parity/amount confirmation),
  never through order persistence.
- `cart` needs catalogue only to validate availability and price at read time; the authoritative
  price at checkout is re-read by `checkout` inside the checkout transaction.
- `bootstrap` is allowed to touch all modules because it is the composition root; it contains no
  business rules.

## 3. Contract rules

1. A module's `api` package contains **only**: interfaces used by other modules, immutable
   `record` DTOs, and integration-event payload types. No entities, no ports owned by the module
   itself, no Spring types.
2. Other modules may never import `..domain..`, `..application..` (non-`api`), or
   `..infrastructure..` of a sibling module.
3. No cycles between modules. `checkout` is the only module permitted to depend on more than two
   peers, and it depends on none of them from its `domain` package — only from `application`.
4. Synchronous calls between modules are allowed only where a business invariant cannot tolerate
   staleness (inventory reservation, order creation, cart marking). Everything else is an event.
5. Integration events are the only channel from a module to consumers that do not need an answer.
6. A published `api` record is a contract: changing it is an API change, documented and versioned
   when it crosses the Kafka boundary.

### Why synchronous where we use it

Inventory reservation must be decided by the single authority on stock, inside the same database
transaction that creates the order — an event would make "reserve then fail" a distributed
problem. Order creation similarly must share the transaction with reservation so a partial
checkout cannot commit. The alternative (all-event choreography) is rejected in ADR-001/ADR-017.

## 4. Module internals (identity, as the reference shape)

```
identity/
├── domain/                  # no api/: identity is driven by its own web adapter, not by peers
│   ├── Account.java         # aggregate root, state machine
│   ├── AccountId.java       # typed id
│   ├── EmailAddress.java    # value object, normalisation + validation
│   ├── PasswordHash.java    # value object, never logs its value
│   ├── Role.java            # enum CUSTOMER, ADMIN
│   ├── AccountStatus.java   # enum ACTIVE, LOCKED, DISABLED
│   └── event/AccountRegistered.java
├── application/
│   ├── usecase/RegisterCustomer.java, AuthenticateCustomer.java, RefreshToken.java, Logout.java
│   ├── port/AccountRepository.java, PasswordHasher.java, TokenService.java,
│   │        RefreshTokenRepository.java, RateLimiter.java
│   └── IdentityErrors.java
└── infrastructure/
    ├── persistence/         # JPA entity, mapper, Spring Data repo, adapter
    ├── security/            # Argon2 adapter, JWT issuer/decoder, refresh rotation store
    └── web/                 # AuthController, request/response DTOs, error mapping
```

Each module repeats this shape. Nothing in `domain` or `application` imports anything from
`infrastructure`, and nothing in `domain` imports anything from `application`.

## 5. Failure isolation between modules

| Failure | Blast radius | Behaviour |
|---|---|---|
| `catalogue` read path degraded (Redis down) | Product reads slower | Fall through to PostgreSQL; no correctness change (ADR-015) |
| `inventory` lock contention | Checkout p95 rises | Bounded pessimistic lock, short tx, 409 `INSUFFICIENT_STOCK` on true shortage |
| `payment` provider unreachable | Checkout | Order stays `PENDING_PAYMENT`, HTTP 202, reconciliation scheduled |
| Kafka unavailable | No cross-module async effects | Outbox accumulates, API stays available, alert on depth |
| Outbox dispatcher down | Downstream events delayed | Depth alert; consumers are idempotent so replay is safe |
| Consumer repeatedly fails | One event stream | Retry topics → DLQ → operator replay; no request-path impact |

Because all modules share one database, a database outage is total. That is an accepted monolith
trade-off (ADR-001) and is listed in the gap register with the RDS multi-AZ mitigation.

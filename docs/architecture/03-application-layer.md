# Application Layer: Use Cases, Ports, Results, Transactions

The application layer is framework-free Java. It orchestrates domain behaviour, port calls and
transaction boundaries, and returns typed outcomes. It never returns HTTP types, never touches
`Environment`, never opens sockets.

## 1. Use case catalogue

Each use case is a single class with one public `execute` method, constructor-injected ports.
`@Service`/`@Component` annotations are **forbidden** here (ADR-010); `bootstrap` wires them as beans.

### Identity

| Use case | Input | Output | Business errors |
|---|---|---|---|
| `RegisterCustomer` | email, rawPassword, displayName | `RegisteredAccount(accountId, customerId, email)` | `EMAIL_ALREADY_REGISTERED` |
| `AuthenticateCustomer` | email, rawPassword, clientInfo | `IssuedTokens(accessToken, refreshToken, expiresIn)` | `INVALID_CREDENTIALS`, `ACCOUNT_LOCKED`, `ACCOUNT_DISABLED`, `TOO_MANY_ATTEMPTS` |
| `RefreshAccessToken` | refreshToken | `IssuedTokens` | `INVALID_REFRESH_TOKEN`, `REFRESH_TOKEN_REUSED` |
| `Logout` | refreshToken or customerId | `void` | — |
| `GetCurrentCustomer` | customerId | `CustomerProfileView` | `CUSTOMER_NOT_FOUND` |

### Catalogue

`CreateProduct` (`PRODUCT_NAME_TAKEN`, `CATEGORY_NOT_FOUND`, `INVALID_PRICE`), `UpdateProduct`
(`PRODUCT_NOT_FOUND`, `PRODUCT_INACTIVE`), `ChangeProductPrice` (`INVALID_PRICE`), `DeactivateProduct`,
`GetProduct` (`PRODUCT_NOT_FOUND`), `ListProducts` (page, size, sort, category, status, search →
`PageOf<ProductSummary>`), `CreateCategory`, `ListCategories`.

### Inventory

`AddStock` (`PRODUCT_NOT_FOUND`, `INVALID_QUANTITY`), `ReserveStock` (`INSUFFICIENT_STOCK`,
`INVENTORY_NOT_FOUND`), `ReleaseReservation` (`RESERVATION_NOT_ACTIVE`), `CommitReservation`
(`RESERVATION_NOT_ACTIVE`, `RESERVATION_EXPIRED`), `ReleaseExpiredReservations` (worker).

### Cart

`GetCart` (`CART_EMPTY` is not an error here — returns an empty view), `AddCartItem`
(`PRODUCT_NOT_FOUND`, `PRODUCT_NOT_PURCHASABLE`, `INVALID_QUANTITY`, `QUANTITY_EXCEEDS_AVAILABLE`,
`CURRENCY_MISMATCH`), `UpdateCartItem`, `RemoveCartItem`, `ClearCart`.

### Order

`CreateOrder` (internal, invoked by checkout inside its transaction), `GetOrder`
(`ORDER_NOT_FOUND`, `ACCESS_DENIED`), `ListCustomerOrders` (paged), `CancelOrder`
(`ORDER_NOT_FOUND`, `ORDER_ALREADY_PAID`, `ORDER_CANCELLED`, `ACCESS_DENIED`).

### Payment

`PaymentOperationsService` implements the published `PaymentOperations` contract; the provider
round-trip is isolated in `AuthorizePayment` (`ORDER_NOT_FOUND`, `PAYMENT_NOT_FOUND`,
`PAYMENT_ALREADY_FINAL`, `ACCESS_DENIED`). `HandlePaymentWebhook` and `ReconcilePayments` live in
`checkout` because applying an outcome spans payment, order, stock and cart. Reads for HTTP go
through `PaymentOperations.requireForCustomer`, which enforces ownership in the module.

### Checkout

`Checkout` (cartId implicit from customer, `IdempotencyKey`, request fingerprint) →
`CheckoutOutcome`, `ReplayCheckout` (returns stored outcome — same code path, different branch).

### Messaging

`DispatchOutbox` (worker, batch), `ProcessIntegrationEvent` (per-consumer handlers),
`ExpireAbandonedCheckouts` (worker), `CleanupExpiredIdempotencyRecords` (worker).

## 2. Ports

Ports are interfaces declared by the application, implemented by infrastructure. Names describe
capabilities, not storage (blueprint §12).

### Persistence ports

| Port | Key methods | Notes |
|---|---|---|
| `AccountRepository` | `save`, `findById`, `findByEmail`, `existsByEmail` | Returns domain `Account` |
| `CustomerRepository` | `save`, `findById`, `findByAccountId`, `existsById`, `findProfile` | |
| `ProductRepository` | `save`, `findById`, `findByIds(Set)`, `search(criteria, page, sort)`, `existsActiveInCategory` | `search` returns a port-owned page record |
| `CategoryRepository` | `save`, `findById`, `findAll`, `existsByName` | |
| `InventoryRepository` | `save`, `findByProductId`, `findByProductIdForUpdate`, `findByProductIdsForUpdate(orderedIds)`, `findReservation(id)` | `ForUpdate` = `SELECT … FOR UPDATE` |
| `CartRepository` | `save`, `findActiveByCustomerIdForUpdate`, `findByCustomerId`, `findById` | |
| `OrderRepository` | `save`, `findById`, `findByIdForUpdate`, `findPageByCustomer`, `findStalePending(olderThan, limit)` | |
| `PaymentRepository` | `save`, `findById`, `findByIdForUpdate`, `findByProviderReference`, `findPendingOlderThan` | |

Repositories return aggregates with their owned children loaded, never half-initialised graphs.
No `BaseRepository`, no generic CRUD interface: each port describes the queries its use cases need.

### Infrastructure ports

| Port | Contract |
|---|---|
| `PaymentGateway` | `AuthorizationResult authorize(AuthorizationRequest)` where result is `Approved(providerReference)`, `Declined(code)`, `Ambiguous(reason)`; must be called outside any transaction |
| `EventPublisher` | `publish(IntegrationEvent)` — Kafka adapter; failure ⇒ outbox row stays PENDING |
| `OutboxRepository` | `append(DomainEvent)`, `claimBatch(limit, now)`, `markPublished(ids, now)`, `markFailed(id, nextAttemptAt, error)` |
| `InboxStore` | `tryRecord(consumerName, eventId, now)` → `boolean` (false = duplicate) — **must run inside the consumer's business transaction** |
| `IdempotencyStore` | `tryClaim(scope)`, `complete(scope, result)`, `fail(scope, error)`, `find(scope)` |
| `Cache` | `get(key)`, `put(key, value, ttl)`, `evict(key)`, `tryLock(key, ttl)` — typed per use, not `Object` maps for domain types |
| `RateLimiter` | `tryAcquire(bucketKey, limit, window)` → `RateLimitDecision(allowed, remaining, retryAfter)` |
| `Clock` | `Instant now()` |
| `IdGenerator` | `UUID nextId()` |
| `PasswordHasher` | `PasswordHash hash(String raw)`, `boolean matches(String raw, PasswordHash hash)` |
| `TokenService` | `IssuedAccessToken issue(AccountId, Set<Role>)`, `ValidatedToken validate(String)` returning subject/roles/expiry |
| `RefreshTokenStore` | `issue`, `rotate`, `revokeFamily`, `findByHash` |
| `UnitOfWork` | `executeInTransaction(Supplier<T>)` and `executeInTransaction(Runnable)` — the only transaction primitive the application knows |

`UnitOfWork` is implemented with `TransactionTemplate` in infrastructure; the application makes the
boundary explicit and visible, and no `@Transactional` annotation appears outside adapters.

## 3. Result and error model

Expected business failures are a sealed hierarchy; unexpected failures are exceptions.

```java
public sealed interface UseCaseResult<T> permits Success, Failure {
    record Success<T>(T value) implements UseCaseResult<T> {}
    record Failure<T>(ErrorCode code, String detail, Map<String,String> context)
            implements UseCaseResult<T> {}
}
```

- `ErrorCode` is an enum of stable machine codes (`PRODUCT_NOT_FOUND`, `INSUFFICIENT_STOCK`,
  `INVALID_QUANTITY`, `ORDER_ALREADY_PAID`, `ORDER_CANCELLED`, `PAYMENT_DECLINED`,
  `INVALID_CREDENTIALS`, `ACCESS_DENIED`, `CHECKOUT_IN_PROGRESS`,
  `IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_REQUEST`, `CURRENCY_MISMATCH`, `CART_EMPTY`, …).
- Each `ErrorCode` carries a default HTTP status and Problem Details `type` URI — mapping lives in the
  HTTP adapter, not in the application.
- A `Failure` is never logged as an error; it is counted as a metric with a bounded label set.
- Anything else (DB down, provider 5xx-after-retries, serialization error, bug) propagates as an
  exception, is logged with correlation id, and maps to 5xx. It is never converted into a `Failure`.

Rejected alternative: a generic `Either`/`Result` monad library — more ceremony, no gain, and hard
to read when nested. Rejected alternative: exceptions for business outcomes — encourages
try/catch-driven flow and makes outcome handling optional.

## 4. Ownership policy

`AccessPolicy` (shared/application) answers: may actor A act on resource R owned by customer C?

- `ADMIN` may read any resource; `ADMIN` may mutate catalogue and stock only.
- `CUSTOMER` may act only on resources whose `customerId` equals the token subject.
- Ownership is always taken from the security context (token), never from a request body or query
  parameter. A request that carries a `customerId` field is rejected at validation.

## 5. Transaction boundaries (contract)

| Use case | Boundary |
|---|---|
| `RegisterCustomer` | 1 tx: account + customer + outbox (two aggregates, same module pair, one transaction) |
| `AuthenticateCustomer` | 1 short tx for account mutation; hashing and token issuance outside |
| Catalogue writes | 1 tx each, plus cache eviction after commit |
| Cart writes | 1 tx; `findActiveByCustomerIdForUpdate` to serialise duplicate-add races |
| `Checkout` | tx1 (write) → provider call (no tx) → tx2 (write); see §7 |
| `CancelOrder` | 1 tx: order + reservation release (cross-module via `inventory.api`) + outbox |
| `HandlePaymentWebhook` | 1 tx: inbox + payment + order + inventory + outbox |
| `DispatchOutbox` | claim tx → publish → mark tx |
| Consumer handler | 1 tx: inbox + business effect + outbox, then offset commit |
| Workers | 1 tx per batch item (bounded), never one tx per whole batch |

Rules: no HTTP, Kafka, or Redis call inside a database transaction. Cache writes are best-effort
and always after commit. Any `UnitOfWork` block must be short and must not contain loops over
unbounded collections.

## 6. Application-level policies

| Policy | Rule |
|---|---|
| `CheckoutPricingPolicy` | Re-price every line from the catalogue inside tx1; if the price or purchasability changed, fail with `PRICE_CHANGED` (409) and do not create the order |
| `CheckoutEligibilityPolicy` | Cart must be ACTIVE and non-empty; customer ACTIVE; all products purchasable; single currency |
| `OrderCancellationPolicy` | Allowed from `PENDING_PAYMENT`/`PAYMENT_FAILED`; requires an ACTIVE reservation to release |
| `ReservationExpiryPolicy` | Reservation TTL 15 min; expiry releases stock and cancels the order if still `PENDING_PAYMENT` |
| `IdempotencyPolicy` | Key scoped to `(customerId, operation)`; fingerprint = canonical hash of normalised request; same key + different fingerprint ⇒ 409 |
| `WebhookVerificationPolicy` | HMAC over raw body + timestamp header, tolerance ±300 s, event id deduplicated |

## 7. Checkout use case — orchestration shape (no code)

1. Validate idempotency header format and fingerprint; `IdempotencyStore.tryClaim`.
   Existing `COMPLETED` ⇒ replay stored outcome. Existing `IN_PROGRESS` and not stale ⇒ 409
   `CHECKOUT_IN_PROGRESS`. Stale claim ⇒ takeover with a new attempt counter.
2. **Tx1** (`UnitOfWork`): load cart `FOR UPDATE` (must be ACTIVE), re-price via
   `catalogue.api.ProductCatalogue`, reserve stock via `inventory.api.StockService` (ordered ids,
   one call), create `Order` PENDING_PAYMENT, attach `PaymentId`, create `Payment` PENDING, mark cart
   CHECKED_OUT, append outbox events. Commit.
3. Outside any transaction: `PaymentGateway.authorize` with provider idempotency key = `paymentId`,
   and a bounded timeout (Resilience4j time limiter + circuit breaker).
4. **Tx2**: `Approved` ⇒ payment SUCCEEDED, order PAID, reservations COMMITTED, outbox. `Declined` ⇒
   payment FAILED, order CANCELLED, reservations RELEASED, cart reactivated, outbox. `Ambiguous` ⇒
   payment REQUIRES_RECONCILIATION, order stays PENDING_PAYMENT, outbox + reconciliation schedule.
5. `IdempotencyStore.complete` with the final outcome inside tx2 (same transaction as the effects,
   so the stored result can never disagree with committed state).
6. Return `CheckoutOutcome(orderId, paymentId, status)`.

If step 4 itself fails technically, the order remains `PENDING_PAYMENT` with a SUCCEEDED provider
charge at the provider — reconciliation detects this by provider reference and completes tx2. This
is the one unavoidable window; it is detected within one reconciliation cycle (≤ 60 s) and is
listed in the gap register as an operational alert.

# Domain Model

Pragmatic DDD: aggregates protect invariants, value objects make illegal states unrepresentable,
domain events record facts. No Spring, JPA, Jackson, Kafka, `UUID.randomUUID()`, `Instant.now()`,
`System.getenv()` inside `domain` — verified by ArchUnit.

## 1. Shared kernel (`shared/domain`)

| Type | Kind | Contract |
|---|---|---|
| `Money` | record | `Money(BigDecimal amount, Currency currency)`; scale normalised to the currency's scale; rejects negative amounts for price-like use; `plus`, `minus`, `times(int)`, `compareTo` require equal currency; `allocate` splits without losing a minor unit |
| `Currency` | enum | ISO-4217 subset (`EUR`, `USD`, `GBP`), each with `scale`; `Money` rounding is `HALF_EVEN` at currency scale |
| `DomainError` | sealed interface | `code(): String`, `message(): String`; permitted: `BusinessRuleViolation`, `InvariantViolation` |
| `InvariantViolation` | final class | Programming error inside a domain method — never mapped directly to a 4xx; surfaces as 500 with a correlation id and an alert |
| `AggregateRoot<ID>` | abstract class | Holds collected `DomainEvent`s; `pullEvents()` returns and clears — events are never published from the domain |
| `TypedId` | marker interface | `UUID value()` |
| Typed ids | records | `AccountId`, `CustomerId`, `ProductId`, `CategoryId`, `InventoryId`, `ReservationId`, `CartId`, `CartItemId`, `OrderId`, `OrderItemId`, `PaymentId` |

### Identity and time policy

Aggregates never invent identifiers or read the clock. Factory methods take both explicitly:

```java
Product created(ProductId id, String name, CategoryId category, Money price, Instant now);
Order  pending(OrderId id, CustomerId customer, List<OrderItemDraft> items, Instant now);
```

The application generates the id through the `IdGenerator` port and passes `clock.now()` from the
`Clock` port. Consequences: deterministic unit tests, no hidden coupling, ids can be pre-allocated
before a transaction (needed for outbox correlation). Rejected alternative: an injected
`Clock`/`IdGenerator` dependency inside each aggregate — more wiring, no additional safety.

## 2. Aggregates

### Account (identity)

Fields: `id`, `email`, `passwordHash`, `roles`, `status`, `failedLoginCount`, `lockedUntil`, `version`, `createdAt`, `updatedAt`.

Behaviour: `register(...)` (factory, status ACTIVE, role CUSTOMER), `verifyCredentials(PasswordHash candidate)`
returns a sealed `CredentialCheck` (`Match` / `Mismatch` / `Locked`), `recordFailedLogin(now)`,
`resetFailedLogins()`, `lockUntil(now, duration)`, `grantRole`, `disable`.

Invariants: email unique and normalised lowercase; a locked account cannot authenticate even with a
correct password; roles never empty; `DISABLED` is terminal.

### Customer (customer)

Fields: `id`, `accountId`, `email`, `displayName`, `phone?`, `status`, `version`, `createdAt`.
Behaviour: `registerFor(accountId, email, displayName, now)`, `updateContact(...)`, `deactivate()`.
`Customer` never stores credentials and holds only `AccountId` — no object reference across contexts.

### Product / Category (catalogue)

`Product`: `id`, `name`, `description`, `categoryId`, `price`, `status` (`DRAFT`, `ACTIVE`, `INACTIVE`), `version`, timestamps.
Behaviour: `publish`, `updateDetails`, `changePrice(Money newPrice, Instant now)`, `deactivate`, `isPurchasable()`.

Invariants: name 1–200 chars after trim; price > 0 with scale = currency scale; price changes on an
`INACTIVE` product are rejected; `INACTIVE` ⇒ `isPurchasable() == false`; currency of a product is
immutable after creation (changing currency is a new product).

`Category`: `id`, `name` (unique, case-insensitive), `parentId?`, `status`. Invariants: no cycles in
parent chain, depth ≤ 3, cannot deactivate a category that has ACTIVE products (checked in the use
case via `ProductRepository.existsActiveInCategory`, since it spans aggregates).

### InventoryItem (inventory)

Fields: `id`, `productId` (unique), `onHand`, `reserved`, `version`, timestamps.
Derived: `available() = onHand - reserved`.

Behaviour: `receive(int qty)`, `reserve(int qty, ReservationId id, Instant now, Duration ttl)`
returns `StockReservation`, `release(ReservationId)`, `commit(ReservationId)`, `adjust(int delta, String reason)`.

Invariants: `onHand ≥ 0`, `reserved ≥ 0`, `reserved ≤ onHand`; `qty > 0`; a reservation can be
committed only while `ACTIVE`; `COMMITTED`, `RELEASED`, `EXPIRED` are terminal; committing moves
units from `reserved` to `onHand` (stock leaves the system).

`StockReservation` (entity inside the aggregate): `id`, `orderId`, `quantity`, `status`, `expiresAt`,
`createdAt`, `version`. Terminal transitions are idempotent no-ops only for the same target state
and otherwise raise `ReservationNotActive`.

### ShoppingCart (cart)

Fields: `id`, `customerId` (unique per ACTIVE cart), `status` (`ACTIVE`, `CHECKED_OUT`), `items`, `version`, timestamps.
`CartItem`: `id`, `productId`, `productName` (display snapshot), `unitPrice`, `quantity`.

Behaviour: `addItem(productId, name, unitPrice, qty)`, `changeQuantity(itemId, qty)`,
`removeItem(itemId)`, `recalculate(Money)`, `markCheckedOut(orderId, now)`, `reactivate()`.

Invariants: `1 ≤ quantity ≤ 99`; one line per product (adding an existing product increases
quantity, capped at 99); all lines share one currency; `CHECKED_OUT` cart is read-only until
`reactivate()`; totals are computed from lines, never stored as a mutable field on the aggregate
(`CartTotals` is a computed value, returned to callers).

### Order (order)

Fields: `id`, `customerId`, `status` (`PENDING_PAYMENT`, `PAID`, `CANCELLED`, `PAYMENT_FAILED`), `currency`,
`total`, `items`, `paymentId?`, `placedAt`, `paidAt?`, `cancelledAt?`, `cancelReason?`, `version`.

`OrderItem`: `id`, `productId`, `productName`, `unitPrice`, `quantity`, `lineTotal` — an immutable
purchase-time snapshot; it must never be re-read from the catalogue.

Behaviour: `placePending(...)`, `attachPayment(paymentId)`, `markPaid(now)` (from `PENDING_PAYMENT`
only), `markPaymentFailed(now)`, `cancel(reason, now)` (allowed only from `PENDING_PAYMENT` /
`PAYMENT_FAILED`), `total()`.

Invariants: `PAID` is terminal for payment but not for future fulfilment states; a `CANCELLED` order
can never become `PAID`; a `PAID` order cannot be cancelled via `cancel`; item list non-empty; all
items share the order currency; `total = Σ lineTotal` and is recomputed on creation only.

### Payment (payment)

Fields: `id`, `orderId`, `customerId`, `amount`, `currency`, `status`, `provider`, `providerReference?`,
`idempotencyKey`, `attempts`, `version`, timestamps.
`PaymentAttempt`: `id`, `paymentId`, `attemptNumber`, `outcome` (`SUCCEEDED`, `DECLINED`, `UNKNOWN`, `ERROR`),
`providerReference`, `failureCode?`, `startedAt`, `finishedAt`.

Behaviour: `createPending(...)`, `startAttempt(ProviderReference, now)`, `succeed(reference, now)`,
`decline(code, now)`, `requireReconciliation(reason, now)`, `fail(reason, now)`.

Invariants: `PENDING → SUCCEEDED | FAILED | REQUIRES_RECONCILIATION`; `FAILED` cannot move to
`SUCCEEDED` (a new attempt with a new `Payment` is the only route); `SUCCEEDED` is terminal for
`confirm`; amount must equal the order total at creation and is immutable afterwards.

### CheckoutSession (checkout)

A deliberately thin process record: `id` (equals `IdempotencyKey` scope row reference), `customerId`,
`cartId`, `cartVersion`, `orderId?`, `paymentId?`, `phase`
(`STARTED`, `ORDER_PLACED`, `PENDING_PROVIDER`, `COMPLETED`, `FAILED`, `RECONCILIATION_REQUIRED`),
`expiresAt`, `version`. It holds no business rules — only orchestration progress (see
`08-checkout-payment.md` §5 for why this state is embedded in the order/payment/idempotency rows).

## 3. Domain events

`shared/domain` defines `DomainEvent { UUID eventId(); Instant occurredAt(); String aggregateType(); UUID aggregateId(); }`.
Domain events are in-process facts. They are **not** Kafka messages; the infrastructure adapter maps
them into integration events (§`07-redis-kafka-eventing.md`).

| Event | Aggregate | Trigger |
|---|---|---|
| `AccountRegistered` | Account | registration |
| `CustomerRegistered` | Customer | profile creation |
| `ProductCreated` / `ProductPriceChanged` / `ProductDeactivated` | Product | catalogue mutations |
| `InventoryReserved` / `InventoryReservationReleased` / `InventoryReservationCommitted` / `InventoryReservationExpired` | InventoryItem | stock transitions |
| `CartCheckedOut` | ShoppingCart | checkout tx1 |
| `OrderCreated` / `OrderPaid` / `OrderCancelled` / `OrderPaymentFailed` | Order | lifecycle |
| `PaymentSucceeded` / `PaymentFailed` / `PaymentRequiresReconciliation` | Payment | provider outcome |
| `CheckoutCompleted` | CheckoutSession | checkout tx2 |

Rules: events are collected by the aggregate and pulled by the use case; the use case (or the
outbox adapter it calls) decides persistence and transport. Events carry no framework types and no
mutable collections. Duplicate delivery is assumed everywhere.

## 4. Invariant → enforcement map

| Invariant | Domain enforcement | Database enforcement |
|---|---|---|
| Price > 0, correct scale | `Money` factory + `Product` | `CHECK (unit_price > 0)` |
| Available stock ≥ 0 | `InventoryItem.reserve` | `CHECK (reserved_quantity <= on_hand_quantity)`, `CHECK (on_hand_quantity >= 0)` |
| Single reservation state machine | `StockReservation` | `CHECK (status IN (...))` |
| One line per product per cart | `ShoppingCart` | `UNIQUE (cart_id, product_id)` |
| Quantity 1…99 | `CartItem`, `OrderItem` | `CHECK (quantity BETWEEN 1 AND 99)` |
| Order total = Σ line totals | `Order` | Recalculated in adapter before insert; `CHECK (total_amount >= 0)` |
| Paid order not cancellable | `Order.cancel` | `CHECK (NOT (status = 'CANCELLED' AND paid_at IS NOT NULL))` |
| Reservation committed only once | `StockReservation` | `UNIQUE (id)` + status check + `version` |
| Idempotency key unique per customer+operation | `CheckoutSession` | `UNIQUE (customer_id, operation, idempotency_key)` |
| No duplicate consumer effect | — (application concern) | `PRIMARY KEY (consumer_name, event_id)` |

Database constraints are the last line of defence; the domain is the first and is where the
behaviour is tested.

## 5. Value-object validation contract

Every value object validates in its canonical constructor and throws `IllegalArgumentException`
with a stable message key (`email.invalid`, `money.negative`, `quantity.out-of-range`). The
application maps these into business errors where the input is user-controlled; unexpected ones
become 500 with a correlation id. This is a 400-class failure, never a silent correction —
except email normalisation (trim + lowercase), which is documented as intent, not leniency.

## 6. Known modelling trade-offs

| Decision | Alternative | Why |
|---|---|---|
| `OrderItem` snapshot duplicates catalogue data | Reference product and join at read time | Historical orders must survive price/name changes; reporting must be stable |
| `StockReservation` inside the `InventoryItem` aggregate (bounded 1 reservation per product) | Separate reservation aggregate | Reservation must mutate `reserved` synchronously with the availability check; size is naturally bounded |
| `Payment` separate from `Order` | Payment as part of Order | Different lifecycles, different provider interactions, different retry semantics; keeps Order small |
| `Cart` holds a price snapshot | Recompute from catalogue on each read | UX stability (price shown when added) — checkout always re-validates and re-prices authoritatively |
| Currency fixed per product | Per-line currency | Cross-currency carts/orders need FX policy that is out of scope; keeping one currency per aggregate makes totals exact |

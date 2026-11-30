# Checkout, Payment, Compensation and Reconciliation

Checkout is the only workflow that spans three aggregates, an external provider, and asynchronous
recovery. It is therefore the most carefully specified part of the system.

## 1. What makes it hard

1. **Two systems, one business fact.** The database and the payment provider must agree on whether
   money moved. There is no distributed transaction between PostgreSQL and a PSP, and there must not
   be one.
2. **Ambiguity is a first-class outcome.** A timeout after a successful charge looks exactly like a
   timeout after a failed charge. Treating timeouts as failures refunds nothing and loses money;
   treating them as success ships goods for free.
3. **Retries are inevitable.** Users double-click, mobile networks drop responses after the server
   committed, and load balancers retry. Duplicate orders and duplicate charges must be impossible.
4. **Stock must not be held by abandoned carts.** Reservations need an expiry.

## 2. State machines

```
Order:    PENDING_PAYMENT ──paid──▶ PAID
              │  ▲
     decline  │  │ (new payment attempt, new order allowed)
              ▼  │
        PAYMENT_FAILED ──cancel──▶ CANCELLED
              │
              └──expire/abandon────▶ CANCELLED
   CANCELLED and PAID are terminal for this phase.

Payment:  PENDING ──approved──▶ SUCCEEDED
             │──declined──────▶ FAILED
             │──timeout/5xx───▶ REQUIRES_RECONCILIATION ──provider says approved──▶ SUCCEEDED
             └────────────────────────────────────────────provider says declined─▶ FAILED
   FAILED never becomes SUCCEEDED; a retry is a new Payment row (new idempotency key).

Reservation: ACTIVE ──commit──▶ COMMITTED
                │──release───▶ RELEASED
                └──expire────▶ EXPIRED
   terminal states are immutable; release/expire are idempotent no-ops for the same target.
```

Transitions are domain methods; each rejects invalid predecessors with `InvariantViolation` (a bug)
or a business error (expected), never a silent no-op unless explicitly documented as idempotent.

## 3. Happy path (single database, two transactions)

```
POST /checkout  (Idempotency-Key: K, fingerprint F)
  │
  ├─ claim idempotency (K, customer, CHECKOUT)   → existing COMPLETED ⇒ replay stored response
  │                                              → existing IN_PROGRESS (fresh) ⇒ 409 CHECKOUT_IN_PROGRESS
  ├─ TX1  cart FOR UPDATE (ACTIVE, version == expectedCartVersion?)
  │       re-price lines from catalogue.api      → mismatch ⇒ 409 PRICE_CHANGED (tx rolls back)
  │       inventory.api.reserve(orderedProductIds) → shortage ⇒ 409 INSUFFICIENT_STOCK
  │       order.pending(...)  (snapshot lines)
  │       payment.pending(orderId, amount)       (provider idempotency key = paymentId)
  │       cart.markCheckedOut(orderId)
  │       outbox: OrderCreated, InventoryReserved, PaymentPending
  │       idempotency: status COMPLETED, orderId, paymentId, response 202   (provisional)
  ├─ COMMIT
  ├─ provider.authorize(paymentId, amount, currency)  ← OUTSIDE any transaction, 5 s timeout,
  │                                                     Resilience4j circuit breaker
  │                                                     (ResilientPaymentGateway decorator)
  └─ TX2  approved  → payment.succeed(ref), order.markPaid, reservation.commit, outbox → 201 PAID
          declined  → payment.decline(code), order.cancel("PAYMENT_DECLINED"),
                      reservation.release, cart.reactivate, outbox           → 402
          ambiguous → payment.requireReconciliation(reason) + record the provider reference
                      (without it reconciliation can never resolve the payment), outbox → 202
          update idempotency stored response to the final status/body
          COMMIT
```

The timeout and circuit breaker are applied by `ResilientPaymentGateway`, a decorator around the
provider implementation, so the policy is identical for every provider and the provider itself stays
free of resilience concerns. A timeout or an open circuit is reported as `Ambiguous`, never as a
decline: a decline triggers compensation that releases stock and cancels an order that may already
be paid for.

Why the provisional `COMPLETED` in TX1: it guarantees that a crash before TX2 still leaves exactly one
order and one payment for the key, and a replay returns "order pending" rather than creating a second
order. The stored response is updated in TX2 in the same transaction as the effects, so the replay
body always matches committed state (or honestly says "pending").

## 4. Failure scenarios and required behaviour

| # | Failure | Detection | Behaviour | Money/stock outcome |
|---|---|---|---|---|
| 1 | Crash after TX1, before provider call | Order PENDING_PAYMENT older than 2 min | Reconciliation worker queries provider by `paymentId`; no charge ⇒ mark payment FAILED, cancel order, release stock, reactivate cart | Nothing charged, stock freed |
| 2 | Provider charged, crash before TX2 | Payment REQUIRES_RECONCILIATION or PENDING with provider ref | Reconciliation finds approved charge ⇒ run TX2 success branch; order PAID | Charged once, fulfilled |
| 3 | Provider timeout (ambiguous) | Timeout exception | Payment REQUIRES_RECONCILIATION, 202 to client, reconciliation within 60 s | Unknown until reconciled |
| 4 | Provider 5xx after retries | Circuit breaker open | 202, order PENDING_PAYMENT, payment REQUIRES_RECONCILIATION | No charge assumed; verified by reconciliation |
| 5 | Decline | Synchronous response or webhook | TX2 decline branch: cancel, release, reactivate cart, 402 | Nothing charged |
| 6 | Duplicate webhook | `inbox_messages` unique violation | Second delivery skipped, 200 | No double effect |
| 7 | Webhook for unknown payment | Lookup miss | 200 (do not leak), audit + metric | — |
| 8 | Webhook after cancellation | Payment SUCCEEDED but order CANCELLED | Detect state conflict ⇒ payment → REQUIRES_RECONCILIATION, alert; refund workflow (gap register) | Requires manual/auto refund |
| 9 | Concurrent duplicate checkout (same key) | Redis claim + DB unique constraint | One proceeds, other 409 CHECKOUT_IN_PROGRESS or replays | One order, one charge |
| 10 | Same key, different fingerprint | Fingerprint compare | 409 IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_REQUEST | Nothing happens |
| 11 | Different key, same cart (user retries with new key) | Cart already CHECKED_OUT | 409 CART_NOT_ACTIVE | No second order |
| 12 | Stock oversold mid-checkout | `FOR UPDATE` serialisation + DB check | Second request gets INSUFFICIENT_STOCK before any order exists | No oversell |
| 13 | Reservation expires during provider call | Expiry worker (15 min) | Provider call has 5 s timeout, so this is a bug indicator; expiry worker skips reservations belonging to a PENDING payment in REQUIRES_RECONCILIATION within the grace window | Alert + reconcile |
| 14 | Kafka down during TX2 | Outbox insert still commits | Events dispatch later; API unaffected | Correct, delayed |
| 15 | DB down during TX2 | Exception | Client sees 500/503; order stays pending; reconciliation completes | Correct after recovery |

Scenario 13's grace window: reservations are only expired when `expires_at < now - 60 s` **and** no
payment for that order is in `REQUIRES_RECONCILIATION`; the reconciliation worker has priority.

## 5. Where orchestration state lives (decision under review)

No separate saga-state table. The authoritative orchestration state is readable from three existing
rows: `idempotency_records` (claim + stored response), `orders.status`, `payments.status` +
`payments.provider_reference`, plus `stock_reservations.status`. Each reconciliation query is a simple
join on `order_id`.

- Chosen because: one less table to keep consistent, no dual-write, and the state we need is exactly
  the state the business already owns.
- Alternative rejected: a `checkout_sessions` step table with an explicit step column — clearer for a
  10-step distributed saga, but here it duplicates states that must stay consistent anyway.
- Revisit if checkout grows more steps (shipping quote, tax, promotion) — then an explicit process
  manager earns its table.

## 6. Idempotency (ADR-019)

Scope: `(customerId, operation, idempotencyKey)`. Fingerprint: SHA-256 over canonical JSON of the
normalised request body + cart id + customer id. Storage: PostgreSQL unique constraint (durable) with
a Redis `SET NX` fast path (optimisation only).

| Situation | Response |
|---|---|
| No record | Claim, execute |
| COMPLETED, same fingerprint | Replay stored status + body with `replayed: true` |
| COMPLETED, different fingerprint | 409 IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_REQUEST |
| IN_PROGRESS, claim fresh (< 60 s) | 409 CHECKOUT_IN_PROGRESS + `Retry-After: 1` |
| IN_PROGRESS, claim stale | Take over via `FOR UPDATE`, `attempt_count++`, execute; the previous attempt's effects are detected by the existing order row for that key |
| FAILED (technical) | Re-execute (same key, same fingerprint) — safe because effects are in one transaction |

Retention: 7 days after completion (documented, enforced by a cleanup worker). After that, the same
key can be reused — accepted, because the client contract says keys are unique per logical attempt.

Provider idempotency is separate: the PSP's key is `paymentId`, so even a duplicate authorize for the
same payment cannot double-charge.

## 7. Reconciliation worker

Runs every 60 s, batch 100, `SKIP LOCKED`:

1. Payments `PENDING`/`REQUIRES_RECONCILIATION` older than 2 min ⇒ `gateway.fetchStatus(paymentId)`.
2. Approved ⇒ TX2 success branch. Declined ⇒ TX2 decline branch. Unknown/not-found ⇒ increment
   `reconciliation_attempt_count`, backoff; after 10 attempts (`~1 h`) ⇒ alert, keep pending
   (never assume failure; never release stock for a possibly-charged order).
3. Orders `PENDING_PAYMENT` older than 30 min with no live payment ⇒ cancel + release.

Every run emits `reconciliation_runs_total{result}` and `reconciliation_backlog`.

## 8. Webhook path

```
POST /api/v1/payments/webhooks/{provider}
  → raw body captured by filter
  → HMAC verify + timestamp window           (401 INVALID_SIGNATURE)
  → parse envelope, extract provider event id
  → TX: inbox insert (dup ⇒ 200 early) + payment.transition + order update
        + reservation commit/release + outbox
  → 200 always for well-formed verified events (even if already processed)
```

Signature failures return 401 and are rate limited; they are never retried by us. Provider retries of
a 200 stop, which is why "already processed" must return 200.

## 9. Cart handoff semantics

`CHECKED_OUT` cart keeps its items and is read-only. Consequences:

- No "restore cart" compensation code: a decline simply calls `reactivate()` (idempotent, one row
  update) and the customer sees the same cart, same quantities.
- After a successful payment the cart stays `CHECKED_OUT`; the next `GET /cart` creates a new ACTIVE
  cart. One active cart per customer is a partial unique index, so the race is resolved by the DB.
- Cart lines are never deleted by checkout, so a failed reverse-engineering attempt by a client cannot
  corrupt order snapshots (orders hold their own copies).

Alternative rejected: deleting cart items at checkout and rebuilding on failure — reconstructs state
from mutable catalogue data and loses user intent on partial failure.

## 10. Costs, trade-offs, and what a production team would add

| Aspect | This design | Production addition |
|---|---|---|
| Provider calls | Synchronous with 5 s timeout inside the request | Authorize + capture split, 3DS redirect flow, `payment_intent` pattern |
| Refunds | Not implemented | Refund aggregate, idempotent refunds, provider reconciliation of refunds |
| Multi-currency | Single currency per order | FX policy, per-line currency, rounding policy |
| Tax/shipping | Absent | Priced before reservation, part of the order snapshot |
| Order fulfilment | Absent | `FULFILLED`/`SHIPPED` states driven by warehouse events |
| Chargeback handling | Absent | Dispute aggregate + case management |
| Money in the DB | `NUMERIC(19,4)` + currency code | Same, plus an immutable ledger table for double-entry accounting |

None of these omissions changes the correctness argument for what *is* implemented: exactly one
order, at most one charge, stock never oversold, and every ambiguous outcome eventually resolved to a
provider-verified truth.

# Redis, Kafka, Transactional Outbox, Durable Inbox

Redis and Kafka are supporting infrastructure. PostgreSQL remains the source of truth (ADR-006).

## Part A — Redis

### A1. Documented uses

| Use | Why Redis | TTL | Invalidation | Stale acceptable? |
|---|---|---|---|---|
| Product detail cache | 95 %+ of traffic is reads of few products | 60 s + jitter ±10 s | write-through evict on update/price change/delete, after commit | Yes, bounded by TTL |
| Product listing page 0 | hot first page | 30 s | evict all listing keys on any catalogue write (namespace version bump) | Yes |
| Category list | tiny, rarely changing | 300 s | evict on category write | Yes |
| Login/register rate limit | must be shared across instances | window length | automatic | No — fail-closed |
| Checkout idempotency *claim* (fast path) | avoid DB round-trip on obvious duplicates | 10 min | overwritten by DB truth | No — DB is authoritative |
| Admin stock report throttle (later) | cheap coordination | 60 s | automatic | Yes |

Key naming: `prod:catalogue:product:{id}`, `prod:catalogue:list:{filterHash}`, `prod:ratelimit:{route}:{principal}`,
`prod:checkout:claim:{customerId}:{key}`. Never keys without a namespace prefix; never unbounded key sets.

### A2. Atomicity rules

- Claims use `SET key value NX PX ttl` (single atomic command) — not check-then-set.
- Rate limits use one Lua script per bucket type (`INCR`+`EXPIRE` or token bucket refill) so counting
  is atomic under concurrency.
- Cache population uses `SET` with TTL; no `KEYS`, no `SCAN` on the request path — invalidation uses
  deterministic keys plus a version counter for listing namespaces.

### A3. Failure modes

| Failure | Behaviour |
|---|---|
| Redis unavailable, cache read | Log at WARN once per interval, serve from PostgreSQL, metric `cache_degraded_total` |
| Redis unavailable, cache write | Ignore, count metric — never fail the write path |
| Redis unavailable, login rate limit | **Fail closed**: 503 with `Retry-After: 5`; brute-force protection is a security control |
| Redis unavailable, checkout claim | Continue with the PostgreSQL idempotency record only (Redis is an optimisation here) |
| Redis restarted/empty | Cold cache; correctness unaffected; brief read latency rise |
| Clock skew between app and Redis | TTLs are relative (`PX`), so no dependency on wall clock |

Every one of these paths gets an integration test (Phase 10) using a stopped container, not a mock.

### A4. What we will not do with Redis

No distributed locks for correctness (Redlock-style) — the DB row lock or the unique constraint is the
authority. No session storage (stateless JWT). No Redis as primary storage for any business state. No
`EvictionPolicy: noeviction` surprises: cache keys are always TTL'd so memory is bounded.

## Part B — Kafka

### B1. Teaching scope

Topics, partitions, consumer groups, offsets, ordering, retention, lag, rebalancing, delivery
guarantees, retry/DLQ topics, replay, idempotent producers (blueprint §23). Each item gets a
section in the Phase 11/12 material with a corresponding test.

### B2. Topics

| Topic | Key | Partitions (dev) | Producer | Consumers |
|---|---|---|---|---|
| `customer.events.v1` | customerId | 3 | customer | notification (later) |
| `catalogue.events.v1` | productId | 6 | catalogue | reporting (later), cache invalidator |
| `inventory.events.v1` | inventoryItemId | 3 | inventory | reporting (later) |
| `order.events.v1` | orderId | 6 | order | notification, reporting |
| `payment.events.v1` | paymentId | 6 | payment | reconciliation, notification |
| `<topic>.retry.1..3` | as source | same | retry infrastructure | same consumer |
| `<topic>.dlq` | as source | same | retry infrastructure | operator tooling |

Partition key = aggregate id ⇒ all events for one aggregate are ordered. Cross-aggregate ordering is
**not** guaranteed and must never be relied on.

Retention: 7 days on business topics, 14 days on retry, 30 days on DLQ. Compaction is deliberately
not used for event topics (we need the full history for replay).

### B3. Event envelope (versioned contract)

```json
{
  "eventId": "9f1c…",
  "eventType": "order.order.paid.v1",
  "eventVersion": 1,
  "aggregateType": "order",
  "aggregateId": "…",
  "occurredAt": "2026-11-30T10:15:30.123Z",
  "producer": "ecommerce-backend",
  "correlationId": "b1e7…",
  "causationId": "…",
  "payload": { }
}
```

Kafka headers: `traceparent` (W3C), `correlationId`, `eventType`, `eventVersion`, `producer`.
`payload` is the only part that differs per event type; `eventType` + `eventVersion` fully describe
its schema. Serialisation: JSON (Jackson) with explicit `@JsonPropertyOrder`, tolerant reader
(unknown fields ignored on consume), no Java type metadata in the payload. Avro/Schema Registry is
documented as the production-scale alternative (ADR-016).

Compatibility rules: additive fields only within a version; breaking change ⇒ new event type
version (`.v2`) published in parallel, consumers migrated, old version retired after one release.

### B4. Producer settings

`acks=all`, `enable.idempotence=true`, `max.in.flight.requests.per.connection=5`,
`delivery.timeout.ms=120s`, `compression.type=lz4`, bounded `buffer.memory`. Idempotent producer
prevents broker-side duplicates from retries **only** — it does not make business processing
exactly-once (blueprint §23 explicitly calls this out).

### B5. Consumer settings

`enable.auto.commit=false`, manual ack after the business transaction commits, `max.poll.records=50`,
`max.poll.interval.ms=300000`, `session.timeout.ms=45000`, `isolation.level=read_committed`,
`auto.offset.reset=earliest` (business topics) with explicit handling for an empty new group.
Error handling: `DefaultErrorHandler` with `FixedBackOff(1s, 3)` + `@RetryableTopic` ladder
(1s, 5s, 30s) then DLQ; deserialisation errors go straight to DLQ (never retried forever).
Poison-message protection: a message that fails deterministically is dead-lettered after N attempts
and surfaced via `kafka_dlq_total`.

Rebalance behaviour: handlers are idempotent and stateless, so a rebalance (including a stop-the-world
one) only costs re-processing, which the inbox absorbs. Cooperative sticky assignor to reduce pauses.

### B6. Replay

DLQ replay is an operator action with a documented procedure: inspect envelope, fix the cause, republish
to the source topic with the **same `eventId`** (inbox dedupe makes this safe), monitor consumer lag.
Nothing replays automatically; automatic infinite replay is how poison messages become outages.

## Part C — Transactional outbox (ADR-017)

### C1. The problem it solves

Publishing to Kafka and committing to PostgreSQL are two systems; a crash between them either loses
an event (DB commit, no publish) or publishes a phantom event (publish, rollback). The outbox turns
the publish into a database fact written in the same transaction as the state change.

### C2. Write path

```
use case tx:  mutate aggregate → append outbox_events row(s) → COMMIT
dispatcher:   claim PENDING batch (FOR UPDATE SKIP LOCKED) → publish → mark PUBLISHED
```

`append` happens through `OutboxRepository` inside the same `UnitOfWork` block; the domain event is
mapped to an integration event by the infrastructure mapper (payload + envelope + topic + key).
Payload is stored as JSONB so the row is self-contained and replayable even if code changes.

### C3. Dispatcher design

- `@Scheduled(fixedDelay=500ms)` worker (Phase 15 moves it to a dedicated executor with graceful
  shutdown), batch 100, `SKIP LOCKED` so N instances can run concurrently without coordination.
- Backoff: `next_attempt_at = now + min(2^attempt * 1s, 5min)` with jitter; `attempt_count` capped at
  12 ⇒ `status = 'DEAD'`, metric + alert. Dead events are recoverable by an operator UPDATE back to
  PENDING.
- Ordering guarantee: per aggregate, events are written in one transaction and dispatched in
  `created_at, id` order within the same batch; a failed publish blocks that aggregate's later
  events from being marked published only if we dispatch strictly in order (we do: claim is ordered
  and we stop the batch at the first hard failure for that partition key). Cross-aggregate order is
  not guaranteed.
- Marking published is a separate small transaction; a crash between publish and mark causes a
  duplicate publish on the next cycle ⇒ consumers must be idempotent (Part D). This window is
  inherent to at-least-once outbox and is documented, not "fixed".

### C4. Observability

`outbox_pending_count`, `outbox_oldest_age_seconds`, `outbox_dispatched_total{result}`,
`outbox_dead_count`. Alerts: pending > 1 000 for 5 min, oldest age > 60 s, dead > 0.

## Part D — Durable inbox (ADR-018)

### D1. Why

At-least-once delivery plus crash-between-publish-and-mark means duplicates are normal. Business
effects must be applied once. An in-memory `Set` is wrong (lost on restart, not shared across
instances); a Redis `SETNX` shortens but does not close the window between dedupe and commit.

### D2. Contract

```sql
inbox_messages (consumer_name, event_id) PRIMARY KEY
```

Consumer workflow, all in one PostgreSQL transaction:

1. `INSERT INTO inbox_messages ... ON CONFLICT DO NOTHING`
2. If 0 rows inserted ⇒ duplicate ⇒ skip the business effect, commit, ack.
3. Else apply the business effect (which may append outbox rows), commit.
4. Acknowledge the offset only after commit.

The insert and the effect share a transaction, so a crash before commit leaves neither; a crash after
commit leaves both, and a redelivery is deduplicated. This is the correct ordering; the reverse
(effect then insert) is a bug.

The blueprint sketches `event_id PRIMARY KEY` with a `consumer_name` column. That would let one
consumer's record block another consumer's processing of the same event, so the composite primary
key is used instead — a deliberate correction, recorded in ADR-018.

### D3. Retention and growth

Inbox rows are retained 30 days (longer than the 7-day topic retention, so no redelivery can escape
dedupe) and purged in batches of 1 000 by a scheduled worker. Row growth is bounded by event volume.

Idempotency records are retained for the published `Idempotency-Key` window (7 days, see the API
contract) and purged by the same worker. Without that purge the table grows without bound: every
checkout leaves a row that is never read again once the client's retry window has passed.

Both purges are implemented in `PurgeRetentionRecords` and driven by `ScheduledWorkers`; each table
is deleted in a bounded batch so the statement never holds a long lock. The retention periods are
`app.checkout.idempotency-ttl` and `app.messaging.inbox-retention`.

### D4. Failure handling

| Situation | Behaviour |
|---|---|
| Business error (transient, e.g. lock timeout) | Exception ⇒ tx rolls back ⇒ retry topic ladder |
| Business error (permanent, e.g. unknown aggregate) | Exception ⇒ retries exhausted ⇒ DLQ + metric + alert |
| Deserialisation failure | No transaction opened ⇒ straight to DLQ |
| Consumer down | Lag grows; alert at lag > 10 000 for 10 min |
| Duplicate delivery | Second attempt skips effect; recorded as `inbox_duplicate_total` |
| Rebalance mid-batch | Uncommitted offsets re-delivered; inbox absorbs |

## Part E — End-to-end consistency story

| Guarantee | Mechanism |
|---|---|
| DB and event are atomic | Outbox written in the same transaction |
| Event eventually published | Scheduled dispatcher with bounded retries |
| Duplicate publish harmless | Inbox dedupe in the consumer's transaction |
| Ordering per aggregate | Partition key = aggregate id, ordered claim |
| No lost event on consumer crash | Offset committed after business commit |
| Poison message cannot block a partition forever | Retry topics + DLQ after bounded attempts |
| Trace continuity | `traceparent` in headers, propagated to consumer spans |

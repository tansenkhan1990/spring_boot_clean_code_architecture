# Phase 0 — Architecture and Design Overview

**Status:** Implemented. The design below is realised in `src/main/java`; the remaining
production-readiness gaps are tracked in `10-gap-register.md`.
**Scope of this phase:** requirements, bounded contexts, domain model, application layer, ports,
API contracts, database schema, transaction boundaries, security, Redis, Kafka/outbox/inbox,
checkout design, observability, testing, infrastructure, directory structure, ADRs, gap register.

This document is the entry point. Everything below is a design decision; where the implementation
deviates, the deviation is called out in the gap register rather than silently absorbed.

## 1. Document map

| # | Document | Contents |
|---|----------|----------|
| 00 | `00-overview.md` | Scope, requirements, NFRs, quality gates, roadmap, risks |
| 01 | `01-bounded-contexts.md` | Modules, allowed dependency matrix, cross-module contracts |
| 02 | `02-domain-model.md` | Aggregates, value objects, invariants, domain events, ID/clock policy |
| 03 | `03-application-layer.md` | Use cases, ports, result/error model, transaction boundaries |
| 04 | `04-api-contracts.md` | REST resources, status codes, pagination, error contract |
| 05 | `05-database-schema.md` | Logical schema, constraints, indexes, precision, locking columns |
| 06 | `06-security.md` | JWT/OIDC, Argon2id, refresh rotation, rate limiting, webhooks |
| 07 | `07-redis-kafka-eventing.md` | Redis usage rules, topics, envelope, outbox, inbox |
| 08 | `08-checkout-payment.md` | Checkout saga, compensation, reconciliation, idempotency |
| 09 | `09-observability-testing-infra.md` | Logging, metrics, tracing, test strategy, Docker, CI, AWS, Terraform, k6 |
| 10 | `gap-register.md` | What is deliberately not production-ready yet |
| — | `../adr/README.md` | ADR-001 … ADR-028 |
| — | `../../README.md` | Project intro and phase status |

## 2. Product scope

### In scope (this project)

- Customer registration, login, refresh, logout, current-customer lookup.
- Product and category catalogue with search and pagination; admin write operations.
- Inventory with stock, reservations, commitment, release and expiry.
- Shopping cart with quantity updates, totals, availability validation.
- Checkout orchestration with durable idempotency, inventory reservation, payment attempt.
- Payment state machine with synchronous provider call, webhook confirmation, reconciliation.
- Order lifecycle: creation from cart snapshot, history, cancellation rules.
- Asynchronous integration via transactional outbox → Kafka → idempotent consumers (durable inbox).
- Administrative operations for catalogue, stock, and order inspection.
- Observability: structured logs, Prometheus metrics, OpenTelemetry traces.

### Explicitly out of scope for the first implementation pass

- Notifications module (email), reporting module — later phases.
- Shipping, fulfilment, returns/RMA, tax engine, promotions/discounts, multi-warehouse transfer.
- Refunds beyond the modelled workflow, multi-currency FX conversion.
- Real payment provider onboarding (a local provider simulator adapter is used until Phase 14 hardening).
- Microservice extraction, EKS/Kubernetes.

Every exclusion above is tracked in `10-gap-register.md` so it is never mistaken for a capability.

## 3. Functional requirements

| ID | Requirement |
|----|-------------|
| FR-01 | A customer can register with email + password; password stored only as an adaptive hash. |
| FR-02 | A customer can authenticate and receive a short-lived access token and a rotating refresh token. |
| FR-03 | A customer can log out, revoking the active refresh token family. |
| FR-04 | An administrator can create, update, deactivate products and manage categories. |
| FR-05 | Any caller can list products with pagination/filtering and read a single product. |
| FR-06 | An authenticated customer can add/update/remove cart items and view cart totals. |
| FR-07 | Cart operations reject inactive products and quantities beyond current availability. |
| FR-08 | Checkout requires `Idempotency-Key`; identical replay returns the original outcome. |
| FR-09 | Checkout reserves inventory atomically; no product can be oversold. |
| FR-10 | Inventory reservations expire and are released automatically if payment does not complete. |
| FR-11 | A successful payment marks the order paid and commits the reservation in one transaction. |
| FR-12 | A declined payment cancels the order, releases inventory, and re-activates the cart. |
| FR-13 | An ambiguous payment outcome leaves the order pending and is resolved by webhook or reconciliation. |
| FR-14 | A customer can list and read only their own orders; admins can read any order. |
| FR-15 | A customer can cancel an unpaid order; paid orders cannot be cancelled by this operation. |
| FR-16 | Domain facts are published to Kafka exactly once from the outbox, at-least-once to consumers. |
| FR-17 | Consumers deduplicate by `(consumer, eventId)` in the same transaction as the business effect. |
| FR-18 | Duplicate or replayed provider webhooks produce no duplicate business effect. |
| FR-19 | Business errors map to documented HTTP status codes and RFC 9457 problem details. |
| FR-20 | Health, readiness, liveness and Prometheus endpoints are exposed and protected appropriately. |

## 4. Non-functional requirements

| ID | Requirement | Target |
|----|-------------|--------|
| NFR-01 | Read latency, catalogue endpoints | p95 ≤ 150 ms server-side at 200 rps sustained |
| NFR-02 | Write latency, cart endpoints | p95 ≤ 250 ms at 100 rps |
| NFR-03 | Checkout latency excluding provider time | p95 ≤ 800 ms |
| NFR-04 | Correctness under contention | Zero oversells in a 1 000-concurrent-buyer k6 scenario |
| NFR-05 | Idempotency | Same key + same fingerprint ⇒ ≤ 1 order, always |
| NFR-06 | Availability (design target) | 99.9 % monthly; checkout degrades to 202 rather than failing hard |
| NFR-07 | Durability | RPO ≤ 5 min (RDS PITR), RTO ≤ 1 h |
| NFR-08 | Security | No critical/high dependency findings; no secret in source; OWASP ASVS L2 subset |
| NFR-09 | Architecture | Zero ArchUnit violations in CI; dependency rule machine-enforced |
| NFR-10 | Test coverage of business logic | Domain + application logic ≥ 85 % line coverage; no mocked SQL semantics |
| NFR-11 | Observability | Every request traceable end-to-end including Kafka hop |
| NFR-12 | Reproducibility | Clean checkout → `./mvnw verify` green with only Docker installed |

## 5. Architecture in one page

```
            bootstrap (composition root, Spring config, wiring)
                              │
                              ▼
                   infrastructure (adapters)
        JPA · REST · Security · Redis · Kafka · HTTP clients
                              │ implements ports declared inward
                              ▼
                     application (use cases, ports, policies)
                              │
                              ▼
                     domain (aggregates, VOs, events, invariants)
```

Rules that are machine-enforced from Phase 2 onward:

- `domain` → only JDK + `shared/domain`. No Spring, JPA, Jackson, Kafka, HTTP, clock, random UUID, env.
- `application` → `domain` + `application`. No Spring, JPA, Jackson, HTTP types, env access.
- `infrastructure` → `application` + `domain` + its own package. Never `bootstrap`.
- `bootstrap` → everything inward.
- Cross-module access only via `<module>/api` (published interfaces, records, integration events).

Rationale and rejected alternatives: ADR-001, ADR-002, ADR-003, ADR-010.

### Why a modular monolith first

One deployable, one database, one transaction manager: checkout can be made correct with an
ordinary ACID transaction plus an outbox, instead of a distributed saga across services. Module
boundaries are enforced by ArchUnit so the extraction path to services stays open. Microservices
would add network partitions, distributed tracing burden, eventual consistency in places we do not
need it, and six CI pipelines — for a single-team learning project that is cost without benefit.
See ADR-001.

## 6. Transaction boundary summary

| Workflow | Transaction 1 (single DB tx) | Outside any tx | Transaction 2 (single DB tx) |
|---|---|---|---|
| Checkout | order PENDING_PAYMENT + reservations + payment PENDING + cart CHECKED_OUT + idempotency COMPLETED(pending result) + outbox | provider `authorize` call | finalize: payment SUCCEEDED/FAILED + order PAID/CANCELLED + reservation COMMIT/RELEASE + outbox |
| Order cancel | order CANCELLED + reservation RELEASE + outbox | — | — |
| Payment webhook | inbox insert + payment transition + order update + reservation commit/release + outbox | — | — |
| Outbox dispatch | claim batch (`FOR UPDATE SKIP LOCKED`) | Kafka publish | mark published |
| Kafka consume | inbox insert + business effect + outbox | offset commit after tx | — |

Detail and failure analysis: `03-application-layer.md` §7, `08-checkout-payment.md`.

## 7. Quality gates (apply to every phase)

A phase is done only when all hold:

1. `./mvnw -q verify` passes (compilation, formatting, static analysis, unit + integration + architecture tests).
2. ArchUnit/module tests green — architecture violations fail CI.
3. Flyway migration reviewed against a real PostgreSQL container.
4. New failure modes documented (this doc set or ADR) before code is merged.
5. README phase status updated; ADRs added/amended for every significant decision.
6. No new entry in the gap register left undocumented.

## 8. Roadmap and exit criteria

| Phase | Focus | Exit criterion |
|---|---|---|
| 0 | Architecture | This document set reviewed and approved |
| 1 | Java foundations + domain model | Domain unit tests green, zero framework imports in `domain` |
| 2 | Clean architecture skeleton | Use case + port skeleton, ArchUnit rules active, fakes in tests |
| 3 | Spring Boot fundamentals | Context boots, beans wired in `bootstrap` only |
| 4 | REST API | Auth + catalogue endpoints with MockMvc contract tests |
| 5 | PostgreSQL | Schema, indexes, constraints, query plans examined |
| 6 | JPA/Hibernate | Adapters + mappers, N+1 and locking verified |
| 7 | Flyway | Migrations test on Testcontainers PostgreSQL |
| 8 | Transactions | Transaction boundaries proven by real DB tests |
| 9 | Security | JWT + rotation + ownership policies + rate limit |
| 10 | Redis | Cache, idempotency claim, rate limiter with failure-mode tests |
| 11 | Kafka | Producer/consumer with Testcontainers, retry + DLQ |
| 12 | Outbox | Crash-between-publish-and-mark proven harmless |
| 13 | Inbox | Duplicate delivery produces one business effect |
| 14 | Checkout + payment | Success, decline, timeout, replay all covered |
| 15 | Workers | Graceful shutdown, bounded concurrency, metrics |
| 16 | Observability | Traces span HTTP → DB → provider → Kafka → consumer |
| 17 | Testcontainers everywhere | No mocked infrastructure in integration tests |
| 18 | k6 | NFR latency + zero-oversell scenario measured |
| 19 | Docker | Multi-stage non-root image + compose stack healthy |
| 20 | CI/CD | Full pipeline incl. architecture + migration verification |
| 21 | AWS | Deployed to ECS Fargate with RDS/ElastiCache/MSK |
| 22 | Terraform | Reproducible infra, remote state, no hardcoded secret |
| 23 | Hardening | Security/reliability/performance review closed |
| 24 | Interview prep | All 28 questions in the blueprint answerable from this code |

Phases advance only on explicit instruction; each phase is delivered in the
14-section format (objectives → homework) from blueprint §42.

## 9. Top risks and trade-offs

| Risk | Impact | Mitigation | Residual |
|---|---|---|---|
| Payment provider called in-tx | Locks held for seconds, pool exhaustion, deadlock | Provider call strictly outside any transaction; enforced by an ArchUnit rule on the adapter package | None if reviewed |
| Oversell under concurrency | Financial + trust damage | `SELECT … FOR UPDATE` ordered by id + DB `CHECK (reserved <= on_hand)` | Contention shows as p95 rise under high demand |
| Duplicate charge on retry | Money loss | API idempotency record + provider idempotency key = payment id | Provider-side misbehaviour |
| Outbox backlog | Stale downstream state | Depth metric + alert, bounded batches, DLQ state | Manual replay needed |
| Ambiguous payment timeouts | Orders stuck PENDING_PAYMENT | Reconciliation worker + webhook; never assume failure | Window until reconciliation runs |
| Local JWT auth vs OIDC | Security surface | Argon2id, short tokens, rotation, reuse detection; OIDC swap documented (ADR-013) | MFA/product decisions deferred |
| Modular monolith erosion | Becomes a big ball of mud | ArchUnit + Modulith verification in CI | Requires discipline in reviews |
| Java 25 / Boot 4.2 ecosystem gaps | Build friction | Boot BOM pins; fall back to 21 LTS if a dependency blocks (ADR-004) | Version floor change |

## 10. What review should decide

1. Approve or amend the aggregate boundaries in `02-domain-model.md` (especially Payment vs Order ownership).
2. Approve the checkout HTTP semantics (201 / 202 / 402 / 409) in `04-api-contracts.md` §4.5.
3. Approve the decision to carry checkout orchestration state in `idempotency_records` + `orders` + `payments` rather than a separate saga table (`08-checkout-payment.md` §5).
4. Approve the inbox primary key `(consumer_name, event_id)` — a deliberate correction of the blueprint sketch (ADR-018).
5. Approve deferring notifications/reporting to later phases.

Until these are confirmed, no implementation begins.

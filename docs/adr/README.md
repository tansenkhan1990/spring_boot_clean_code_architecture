# Architecture Decision Records (ADR-001 … ADR-028)

Format: Context → Decision → Alternatives rejected → Consequences / trade-offs → Enforcement.
Status of all records below: **Accepted** (Phase 0). Any change requires a new ADR or an explicit
amendment here plus an architecture-test update (blueprint §44).

---

## ADR-001 — Modular monolith

**Context.** One team, one deployable, one database, a checkout flow that must be transactionally sound.
**Decision.** Single Spring Boot application; modules are packages with enforced boundaries (`api` is the
only cross-module surface); one PostgreSQL database; one schema.
**Alternatives.** Microservices per module (network failures, sagas everywhere, six pipelines);
layered monolith with no module boundaries (erodes fastest).
**Consequences.** Cross-module calls are in-process and can share a transaction; no distributed tracing
needed for internal calls. Costs: single deploy unit, shared failure domain, one DB is a shared bottleneck.
Extraction path preserved by ArchUnit rules and by modules exposing only `api` types.
**Enforcement.** `ApplicationModules.verify()`, ArchUnit slice rules, dependency matrix in `01-bounded-contexts.md`.

## ADR-002 — Clean Architecture (pragmatic)

**Context.** Framework leakage into business rules is the main long-term risk.
**Decision.** Four layers per module: `domain` ← `application` ← `infrastructure` ← `bootstrap`.
Dependencies point inward only.
**Alternatives.** Classic layered (controllers→services→repositories) with framework types everywhere;
hexagonal with a port per repository method (over-abstraction); vertical slices without a domain layer
(anemic).
**Consequences.** Domain unit tests run in milliseconds with no Spring; swapping JPA for JDBC touches
adapters only. Costs: mapping code (domain↔entity↔DTO), more classes, discipline required.
**Enforcement.** ArchUnit: no Spring/JPA/Jackson in `domain`, no Spring in `application`, no `infrastructure`
import from `application`.

## ADR-003 — Package by feature, layers inside

**Context.** Package-by-layer spreads one business change across seven packages.
**Decision.** Top-level packages are business modules; each contains its own `api/domain/application/infrastructure`.
**Alternatives.** Package by layer (`controllers`, `services`, `repositories`) — rejected for coupling and
review friction. Package by aggregate only — too fine.
**Consequences.** Changes are localised, module ownership is obvious, ArchUnit slices are natural. Costs:
some duplication of technical helpers across modules (accepted; shared code only when truly shared).
**Enforcement.** Module cycle check; no sibling-internal imports.

## ADR-004 — Java 25 LTS, Spring Boot 4.2.x, Maven Wrapper

**Context.** Blueprint requires modern LTS + Boot BOM, one reproducible build tool.
**Decision.** Java 25 (LTS) with Boot 4.2.x patch latest at bootstrap time, versions from the Boot BOM,
Maven Wrapper committed. Fallback to Java 21 LTS only if a required library (bytecode/ASM/Hibernate)
blocks 25 — recorded as an amendment, not a silent downgrade.
**Alternatives.** Java 21 from the start (safe, one LTS behind); Gradle (fine, blueprint says Maven).
**Consequences.** Virtual threads available but not enabled by default. Costs: toolchain must exist in CI
and images; some annotation processors lag.
**Enforcement.** `maven-enforcer-plugin` requires the JDK version; CI matrix pins 25.

## ADR-005 — Spring MVC, not WebFlux

**Context.** JPA is blocking; the workload is DB- and provider-bound, not connection-bound.
**Decision.** Spring MVC on the servlet stack.
**Alternatives.** WebFlux (reactive end-to-end requires R2DBC and reactive Kafka — large complexity for no
measured gain here); MVC + virtual threads (deferred to ADR/phase 18 evaluation).
**Consequences.** Simple mental model, thread-per-request, bounded by DB pool — which is the real limit.
Costs: thread-per-request ceiling; must size pools and provider timeouts carefully.
**Enforcement.** No `spring-boot-starter-webflux` dependency (dependency-review check).

## ADR-006 — PostgreSQL as source of truth

**Context.** Redis and Kafka are supporting infrastructure; correctness must survive their loss.
**Decision.** All business state in PostgreSQL; Redis for cache/rate limits/fast-path claims; Kafka for
integration only. No business decision is ever taken based solely on Redis or Kafka state.
**Alternatives.** Redis as primary store (durability/config trade-offs); event-sourced Kafka log as truth
(operationally heavy, not needed for this domain yet).
**Consequences.** Correctness reasoning is ACID reasoning. Costs: DB is the scaling bottleneck until
replicas/partitioning; cache invalidation must be explicit.
**Enforcement.** Review rule: a use case that reads business state only from Redis is rejected.

## ADR-007 — Spring Data JPA + Hibernate behind adapters

**Context.** CRUD-heavy domain with real invariants; team knows JPA; need mapping discipline.
**Decision.** JPA for aggregate persistence, hidden behind application ports; explicit mappers; no JPA
types outside `infrastructure.persistence`; `ddl-auto=validate`.
**Alternatives.** Plain JDBC/jOOQ for everything (more control, more code); Hibernate with domain classes
annotated directly (fast, leaks persistence into the domain); MyBatis.
**Consequences.** Mature tooling, dirty checking, `@Version` locking. Costs: N+1 traps, persistence-context
subtleties, mapping boilerplate; bulk ops bypass lifecycle.
**Enforcement.** ArchUnit: `@Entity` only in `..infrastructure.persistence..`; statement-count tests for hot queries.

## ADR-008 — Flyway for migrations

**Context.** Schema must be versioned, reviewable, reproducible.
**Decision.** Flyway with `V<n>__description.sql`, run at startup in dev/test, as a one-off task in prod,
`validate` in CI against a real container.
**Alternatives.** Liquibase (XML/YAML abstraction, more features than needed); `ddl-auto=update` (unacceptable).
**Consequences.** Schema is code and reviewed. Costs: expand/contract discipline, no destructive edits to
applied migrations, rollback is forward-fix.

## ADR-009 — Domain model separate from persistence model

**Context.** JPA entities cannot express invariants safely (no-arg constructors, lazy proxies, setters).
**Decision.** Separate `Product` (domain) and `ProductJpaEntity` (+ mapper).
**Alternatives.** Annotated domain entities with `@Entity` (tempting, fast — and the reason most "clean
architecture" projects silently fail); record-based persistence (JPA needs mutability).
**Consequences.** Real encapsulation and testable invariants. Costs: mapping code, risk of drift (mitigated
by round-trip persistence tests).

## ADR-010 — Application-owned ports; framework-free application layer

**Context.** Use cases must be testable without Spring and independent of infrastructure choice.
**Decision.** Ports are interfaces in `application/port`; implementations in `infrastructure`; beans wired in
`bootstrap`; no `@Service`/`@Transactional` in `application`.
**Alternatives.** `@Service` classes with `@Transactional` (idiomatic Boot, faster to write, couples use cases
to the framework); Spring Data repositories used directly as ports.
**Consequences.** Fast application tests with fakes; transactions visible in the use case. Costs: explicit
wiring config, more interfaces to maintain.
**Enforcement.** ArchUnit bans `org.springframework..` in `application`; no `@Transactional` outside `infrastructure`.

## ADR-011 — Explicit transaction boundaries via `UnitOfWork`

**Context.** Hidden `@Transactional` proxies make boundaries invisible and self-invocation bug-prone.
**Decision.** Application calls `UnitOfWork.executeInTransaction(...)`; implementation is
`TransactionTemplate` with `PROPAGATION_REQUIRED`, read-only flagged for queries.
**Alternatives.** Annotations on use cases (proxy pitfalls, framework in application); Open Session in View
(disabled — it hides lazy-loading bugs).
**Consequences.** Boundaries are explicit and testable; the fake `UnitOfWork` in tests can record and assert
them. Costs: a little verbosity; nested propagation must be deliberate.
**Enforcement.** ArchUnit ban on `@Transactional` outside `infrastructure`; `spring.jpa.open-in-view=false`.

## ADR-012 — Optimistic by default, pessimistic for stock

**Context.** Most rows have low contention; stock rows are hot at launch.
**Decision.** `@Version` optimistic locking everywhere; `SELECT … FOR UPDATE` (ordered by id) only for
inventory reservation/release and cart mutation; isolation `READ COMMITTED`.
**Alternatives.** Pessimistic everywhere (throughput collapse, deadlock risk); `SERIALIZABLE` everywhere
(retry storms); Redis distributed locks (extra failure mode, weaker guarantees than the DB).
**Consequences.** No oversell, minimal lock time, DB check constraint as backstop. Costs: 409/retry paths
must be handled; lock waits under flash demand.
**Enforcement.** Concurrency integration tests (multi-threaded, real PostgreSQL) on reservation.

## ADR-013 — Local JWT issuer now, OIDC-compatible later

**Context.** The project must teach token validation; a real deployment should not hand-roll auth.
**Decision.** RS256 JWTs from the `identity` module, validated by Spring Security Resource Server with
`iss`/`aud`/`exp`/`alg` checks; refresh tokens opaque, hashed, rotating, with reuse detection; the
resource-server config is provider-agnostic so an OIDC issuer can replace the local one.
**Alternatives.** Symmetric HMAC (shared secret leaks everywhere, no key rotation story); opaque sessions
(stateful, harder to scale); full external IdP from day one (better in production, less educational here).
**Consequences.** Token standards are exercised end-to-end. Costs: we own key management, rotation,
revocation — listed as gaps G-10/G-27.

## ADR-014 — Argon2id for password hashing

**Context.** OWASP recommends an adaptive memory-hard hash for new systems.
**Decision.** `Argon2PasswordEncoder` (m=19456 KiB, t=2, p=1), parameters embedded in the encoded value,
rehash-on-login when cost increases; behind a `PasswordHasher` port.
**Alternatives.** BCrypt (acceptable, weaker memory hardness, 72-byte limit); PBKDF2 (weaker against GPUs);
scrypt (good, less tooling in Spring Security).
**Consequences.** Strong resistance to offline cracking. Costs: ~50 ms CPU and 19 MB RAM per hash —
login is rate limited and hashing runs off the request-critical path where possible.

## ADR-015 — Redis only for cache, rate limit, fast-path claims

**Context.** Redis is tempting for "coordination"; most such uses weaken correctness.
**Decision.** Documented uses only (see `07-redis-kafka-eventing.md`), TTL always, fail-closed for auth rate
limits, fail-open for cache, no distributed locks for correctness, DB remains authoritative for idempotency.
**Alternatives.** No Redis (fewer moving parts, worse read latency and no shared rate limit); Redis as the
idempotency authority (fast, but a Redis loss would allow duplicate checkout).
**Consequences.** Correct behaviour when Redis dies. Costs: two code paths (cache hit/miss and degraded) to test.

## ADR-016 — Kafka with JSON envelope, at-least-once

**Context.** Asynchronous integration must be reliable and understandable; exactly-once is not achievable
end-to-end with an external provider.
**Decision.** JSON payloads with a versioned envelope, `acks=all` + idempotent producer, manual ack after
commit, retry topics + DLQ, partition key = aggregate id, schema evolution by `.vN` event types.
**Alternatives.** Avro + Schema Registry (stronger contracts, extra infra — recommended at scale); Kafka
Transactions for read-process-write (still cannot cover the external provider; adds latency);
exactly-once semantics claims (false comfort).
**Consequences.** Simple tooling, replayable payloads in the outbox. Costs: larger messages, manual schema
discipline, consumer idempotency is mandatory (ADR-018).

## ADR-017 — Transactional outbox

**Context.** Dual-write between PostgreSQL and Kafka loses or invents events on crash.
**Decision.** `outbox_events` written in the business transaction; a dispatcher claims with
`FOR UPDATE SKIP LOCKED`, publishes, marks published; bounded exponential backoff; `DEAD` state with operator replay.
**Alternatives.** Publish-then-commit (phantom events); commit-then-publish (lost events); CDC/Debezium
(great at scale, more infra and a different operational model); Kafka transactions (do not span PostgreSQL).
**Consequences.** No lost events; duplicates possible (absorbed by inbox). Costs: a table that grows, a
dispatcher to operate, ordering only per aggregate.

## ADR-018 — Durable inbox with composite key

**Context.** At-least-once delivery plus outbox duplicates require consumer-side dedupe that survives crashes.
**Decision.** `inbox_messages (consumer_name, event_id)` primary key, inserted in the same transaction as the
business effect, offset acknowledged after commit, 30-day retention.
**Alternatives.** Blueprint sketch with `event_id` alone as PK (blocks other consumers of the same event —
corrected here); in-memory set (lost on restart); Redis `SETNX` (window between dedupe and commit);
naturally idempotent handlers only (fragile as the domain grows).
**Consequences.** Exactly-once business effect. Costs: one insert per message, a growing table, and the
discipline of never doing work outside the dedupe transaction.

## ADR-019 — Checkout idempotency in PostgreSQL, Redis as fast path

**Context.** Retries must not create duplicate orders or charges.
**Decision.** `idempotency_records` unique on `(customer_id, operation, idempotency_key)` with a request
fingerprint, `IN_PROGRESS`/`COMPLETED` states, stale-claim takeover, stored response for replay; provider
idempotency key = `paymentId`.
**Alternatives.** Redis-only keys (fast, non-durable); client-generated order ids (shifts the problem);
no idempotency (unacceptable).
**Consequences.** Replays are exact and durable. Costs: a write per checkout, retention policy, and a
fingerprint canonicalisation that must be stable.

## ADR-020 — Payment compensation and reconciliation, not distributed transactions

**Context.** The provider is outside our transaction; ambiguous outcomes are inevitable.
**Decision.** Persist pending state before the call, call outside any transaction with a timeout and
circuit breaker, resolve to SUCCEEDED/FAILED/REQUIRES_RECONCILIATION, compensate on decline, reconcile on
ambiguity, webhooks for authoritative updates, never assume failure on timeout.
**Alternatives.** Two-phase commit with the PSP (does not exist); assume-failure-then-refund (refunds cost
money and time, and can fail); blocking retry inside the request (timeouts pile up).
**Consequences.** No double charge, no stuck money without detection. Costs: a reconciliation worker, a
webhook endpoint, an alert on backlog, and a documented manual procedure.

## ADR-021 — Observability first-class

**Context.** A distributed-ish workflow (HTTP → DB → provider → Kafka → consumer) is undebuggable without correlation.
**Decision.** Structured JSON logs with correlation id, Micrometer metrics with bounded labels, OpenTelemetry
traces propagated through Kafka headers, health/liveness/readiness split.
**Alternatives.** Logs only (cannot answer "where did it slow down"); APM-only vendor agent (fine, but
vendor lock and cost); metrics without traces (no request-level causality).
**Consequences.** Incidents become trace lookups. Costs: instrumentation discipline, cardinality control,
collector to operate.

## ADR-022 — Testcontainers for real infrastructure

**Context.** Mocked SQL semantics produce false confidence; locking and constraints cannot be faked.
**Decision.** Real PostgreSQL/Redis/Kafka containers in integration tests, reused JVM-wide, Flyway applied
from real migrations; no Mockito for persistence behaviour.
**Alternatives.** H2 (different SQL, no MVCC/locking fidelity — rejected); embedded Kafka (version drift);
mocks (cannot test constraints).
**Consequences.** Tests catch real constraint/locking/migration bugs. Costs: slower CI, Docker requirement.

## ADR-023 — ArchUnit + Spring Modulith as executable architecture

**Context.** Documents do not enforce boundaries; reviewers miss drift.
**Decision.** ArchUnit for layer/annotation/package rules, Spring Modulith for module verification and
documentation, both in CI, plus a meta-test proving a violation fails the build.
**Alternatives.** Review-only discipline (drifts within weeks); separate modules/Maven multi-module build
(stronger, heavier — revisit if the monolith grows).
**Consequences.** Architecture violations break CI immediately. Costs: rule maintenance, occasional
false positives to refine.

## ADR-024 — Docker for local parity and CI

**Context.** "Works on my machine" is the top onboarding cost.
**Decision.** Multi-stage build, non-root runtime, immutable tags, compose stack with healthchecks and
profiles, the same image promoted to staging/production.
**Alternatives.** JAR + systemd on a VM (fine, less parity); Jib (good, less control over runtime layers).
**Consequences.** Reproducible environments. Costs: image build time, container hygiene to maintain.

## ADR-025 — ECS Fargate, not EKS

**Context.** A single stateless service with two managed dependencies does not need Kubernetes.
**Decision.** ALB + ECS Fargate (2+ tasks, multi-AZ), RDS PostgreSQL Multi-AZ, ElastiCache Redis, MSK
Serverless, Secrets Manager, CloudWatch, ECR, IAM task roles.
**Alternatives.** EKS (operational overhead, no benefit at this scale); EC2 + ASG (patching burden);
Lambda (cold starts, JPA/connection-pool mismatch).
**Consequences.** Minimal ops surface, fast deploys, predictable cost. Costs: less ecosystem tooling than
K8s; scaling is task-count-based.

## ADR-026 — Terraform with per-environment state

**Context.** Manual console changes are unreviewable and drift-prone.
**Decision.** Modules per concern, environments per directory, remote state in S3 with locking, plan in PR,
apply on main with approval, drift detection scheduled, no secrets in tfvars.
**Alternatives.** CDK (good, narrower audience); CloudFormation (verbose); console-only (unacceptable).
**Consequences.** Reviewable infra, reproducible environments. Costs: state management discipline, module
versioning.

## ADR-027 — RFC 9457 problem details with stable codes

**Context.** Clients need machine-readable, non-leaking errors.
**Decision.** `application/problem+json` with `type`, `title`, `status`, `detail`, `instance`, `code`,
`correlationId`, optional `errors[]`; `ErrorCode` enum owns the type/status mapping; no stack traces,
SQL, or internal names ever.
**Alternatives.** Ad-hoc `{error, message}` (ambiguous); Spring's default error body (leaks, inconsistent);
GraphQL-style error arrays (wrong tool).
**Consequences.** One mapping table, testable contract. Costs: a second representation of business errors
(the sealed `Failure`) must stay in sync — enforced by a mapping test over every `ErrorCode`.

## ADR-028 — Connection pool and timeout strategy

**Context.** Pool exhaustion is the most common self-inflicted outage in Spring/JPA services.
**Decision.** HikariCP `maximumPoolSize` ≈ 10–20 per instance (sized to DB max, not to Tomcat threads),
`connectionTimeout` 2 s, `leakDetectionThreshold` 10 s (non-prod), statement/query timeouts, Tomcat threads
bounded, provider call timeout 5 s outside any transaction, `open-in-view=false`.
**Alternatives.** Large pools (thrash the DB, worse p99); pool-per-request frameworks (worse); no timeouts
(thread pile-up).
**Consequences.** Fast failure instead of slow collapse; queueing visible as p95 rise. Costs: capacity
planning per instance count and DB `max_connections`.

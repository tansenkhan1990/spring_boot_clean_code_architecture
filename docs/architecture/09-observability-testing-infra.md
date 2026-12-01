# Observability, Testing, Infrastructure, Project Structure

## Part A — Observability (ADR-021)

### A1. Structured logging

JSON via Logback encoder in all profiles except local (pattern for humans locally). Every line carries:
`timestamp`, `level`, `service`, `env`, `version`, `traceId`, `spanId`, `correlationId`, `logger`,
`message`, plus MDC keys per operation (`useCase`, `orderId` where safe, `durationMs`, `outcome`,
`errorCode`).

- `correlationId` from `X-Correlation-Id` (validated as UUID, else generated) → MDC → response header
  → outbox headers → Kafka headers → consumer MDC.
- Never logged: `Authorization` header, tokens, `password`, `passwordHash`, card data, webhook secret,
  full request bodies for auth endpoints, email addresses in URL paths.
- Redaction is centralised in a Logback `MaskingPatternLayout`/custom converter so a careless
  `log.info` cannot leak a token; sensitive DTO `toString()` methods are overridden to mask.
- Log levels: `INFO` for state changes and operations, `WARN` for degraded dependencies and business
  rejections exceeding a threshold, `ERROR` only for unexpected failures (with exception + correlation).
  Business `Failure` results are not logged as errors; they are metrics.

### A2. Metrics (Micrometer → Prometheus)

| Metric | Type | Labels (bounded) |
|---|---|---|
| `http_server_requests_seconds` | timer | method, uri (templated), status |
| `checkout_total` | counter | result: `paid\|pending\|declined\|insufficient_stock\|price_changed\|replayed\|error` |
| `checkout_duration_seconds` | timer | result |
| `payment_gateway_seconds` | timer | provider, operation |
| `payment_gateway_failures_total` | counter | provider, reason (`timeout\|5xx\|declined`) |
| `inventory_reservation_total` | counter | result (`reserved\|released\|committed\|expired\|rejected`) |
| `outbox_pending_count`, `outbox_oldest_age_seconds`, `outbox_dead_count` | gauge | — |
| `outbox_dispatched_total` | counter | result |
| `kafka_consumer_lag` | gauge | topic, group (from Kafka client metrics) |
| `inbox_duplicate_total`, `inbox_processed_total` | counter | consumer |
| `cache_requests_total`, `cache_degraded_total` | counter | cache, result |
| `rate_limiter_degraded_total` | counter | route |
| `db_connections_active`, `db_connections_pending`, `db_pool_utilization` | gauge | pool |
| `reconciliation_backlog`, `reconciliation_runs_total` | gauge/counter | result |

Forbidden labels: customer id, order id, email, IP, raw URI, exception message. Cardinality review is
part of every phase that adds a metric.

### A3. Tracing

OpenTelemetry Java agent (or the Boot-managed starter when stable) with OTLP export. Automatic
instrumentation covers Spring MVC, JDBC, Redis, Kafka. Manual spans for `checkout.tx1`,
`checkout.provider-authorize`, `checkout.tx2`, `outbox.dispatch`, `consumer.process`. Trace context
propagates into Kafka headers (`traceparent`) and out of the webhook filter. Sampling: 10 % baseline,
100 % on error via tail-based sampling at the collector (Phase 16).

### A4. Health

`/actuator/health` (DB + disk), `/readiness` (DB writable, Flyway applied, Kafka admin reachable when
messaging enabled), `/liveness` (JVM only — never a dependency, so a dependency outage cannot trigger
a restart storm). Details hidden from anonymous callers (`management.endpoint.health.show-details=when-authorized`).

### A5. Dashboards and alerts (Phase 16, Prometheus + Grafana)

Golden signals per endpoint group; checkout funnel (attempts → paid → declined → pending); dependency
health (DB pool saturation, Redis latency, Kafka lag, provider error rate); outbox health; error budget.
Alerts: outbox oldest age > 60 s, DLQ > 0, checkout error rate > 2 % for 5 min, p95 > 1 s for 10 min,
pool utilisation > 90 %, reservation expiry backlog > 100, payment reconciliation backlog > 20.

## Part B — Testing strategy

### B1. Levels and ownership

| Level | Tooling | Scope | Speed budget |
|---|---|---|---|
| Domain unit | JUnit 5 + AssertJ, no mocks of domain | Invariants, state machines, `Money`, id/VO validation | ms |
| Application | JUnit 5 + hand-written fakes of ports | Orchestration, transaction boundaries (fake `UnitOfWork`), idempotency, compensation | ms |
| Persistence integration | Testcontainers PostgreSQL + Flyway | Mapping, constraints, optimistic/pessimistic locking, pagination, N+1 (statement count) | s |
| Redis integration | Testcontainers Redis | Atomic claim, TTL, rate limit, degradation | s |
| Kafka integration | Testcontainers Kafka | Produce/consume, retry ladder, DLQ, duplicate delivery, ack semantics | s |
| HTTP | `@SpringBootTest` + MockMvc | Routing, validation, 401/403, problem details, serialisation, security config | s |
| Architecture | ArchUnit + Spring Modulith | Dependency rules, annotation bans, module cycles | ms |
| End-to-end | Boot + containers | register → browse → cart → checkout (simulator) → order history | ~30 s |
| Load | k6 | NFR latency, zero-oversell, pool saturation | manual/nightly |

Rules:

- Never mock PostgreSQL transaction semantics or JPA locking — use a real container.
- There is no in-memory database in this project. `mvn test` starts `postgres:17-alpine` through
  Testcontainers (`PostgresTestContainer`) and applies the real Flyway migrations, so the schema
  under test is the schema that ships. Docker must be running for the suite.
- Fakes implement the port interfaces and live in `test/support`; no Mockito for application tests
  except to assert an interaction that is itself a business rule (rare).
- No `Thread.sleep` in tests: awaitility for async, test clock/fixed `Clock` for domain.
- Every bug fix adds a failing test first (documented in the PR description).
- `@SpringBootTest` tests share one container instance (`@Import(PostgresTestContainer.class)`) so
  the suite pays the startup cost once.

### B2. Mandatory cases per area

| Area | Must be tested |
|---|---|
| Money | scale normalisation, currency mismatch rejection, allocation without cent loss, rounding |
| Inventory | concurrent reserve of last unit (exactly one wins), commit/release idempotency, expiry |
| Cart | quantity merge cap, one line per product, currency mismatch, checked-out immutability |
| Order | snapshot immutability after price change, paid-cannot-cancel, total = Σ lines |
| Payment | no FAILED→SUCCEEDED, duplicate confirm no-op, REQUIRES_RECONCILIATION resolution |
| Checkout | success/decline/timeout/replay/concurrent-same-key/different-key/stock-out/price-change |
| Idempotency | same key+fingerprint replay, different fingerprint 409, stale claim takeover |
| Outbox | written in same tx as aggregate (rollback removes it), claim with SKIP LOCKED, backoff, DEAD |
| Inbox | duplicate delivery ⇒ one effect, crash-before-commit ⇒ reprocessed |
| Security | token validation matrix, ownership 404/403, rate limit 429, webhook signature, no secret in logs |
| Architecture | all rules in Part C fail when deliberately violated (meta-test) |

### B3. Coverage policy

≥ 85 % line coverage on `domain` + `application`, measured per package; no coverage target on DTOs or
generated code. Coverage is a diagnostic, not a gate on its own — a missing checkout failure-path test
is a review blocker regardless of the percentage.

## Part C — Architecture tests

Implemented in `src/test/java/com/example/ecommerce/ArchitectureTest.java` (9 rules, all green):

```java
// domain purity
noClasses().that().resideInAPackage("..domain..")
    .should().dependOnClassesThat().resideInAnyPackage(
        "org.springframework..", "jakarta.persistence..", "com.fasterxml.jackson..",
        "org.hibernate..", "org.apache.kafka..", "org.slf4j..", "jakarta.validation..")
    .check();

// no non-determinism in domain
noClasses().that().resideInAPackage("..domain..")
    .should().callMethod(UUID.class, "randomUUID")
    .orShould().callMethod(Instant.class, "now")
    .orShould().callMethod(LocalDateTime.class, "now")
    .orShould().callMethod(System.class, "currentTimeMillis")
    .check();

// application purity
noClasses().that().resideInAPackage("..application..")
    .should().dependOnClassesThat().resideInAnyPackage("..infrastructure..", "org.springframework..")
    .check();

// no @Service/@Component/@Configuration in application
// @Transactional only in ..infrastructure..
// cross-module dependencies must target `..api..` only (bootstrap, the composition root, is exempt)
// inbound web adapters live in each module's ..infrastructure.web.. and must not reach persistence
// or gateway adapters
slices().matching("com.example.ecommerce.(*)..").should().beFreeOfCycles().check();
```

A meta-test (`domainPurityRuleRejectsADeliberateViolation`) imports a deliberately violating class
from `com.example.ecommerce.archtestfixture.domain` and asserts the rule throws, so a misconfigured
rule cannot silently pass everything (closes G-31).

Enforced since the last hardening pass: `@Entity` classes only in `..infrastructure..` (shared
infrastructure keeps its inbox/outbox/idempotency entities beside their adapters); `@RestController`
classes only in `..infrastructure.web..`; web adapters never reach persistence or gateways;
`api` packages contain only interfaces/records/enums and never reference module internals; the
`shared` library never depends on a business module; `application` makes no outbound HTTP calls; and
`ModularityTest` runs Spring Modulith `ApplicationModules.of(...).verify()` over the eight business
modules, with each `api` package published as a `@NamedInterface`.

A meta-test asserts that an intentionally violating class (in a test-only package) is rejected — so a
misconfigured rule cannot silently pass everything.

## Part D — Infrastructure

### D1. Local development (`compose.yaml`)

| Service | Image | Purpose | Healthcheck |
|---|---|---|---|
| `postgres` | `postgres:17-alpine` | primary DB | `pg_isready` |
| `redis` | `redis:7-alpine` (appendonly yes) | cache/rate limit | `redis-cli ping` |
| `kafka` | `apache/kafka:3.9` (KRaft, single broker) | messaging | broker-api-versions + topic check |
| `prometheus` | `prom/prometheus` | metrics scrape | `/-/healthy` |
| `grafana` | `grafana/grafana` | dashboards (provisioned) | `/api/health` |
| `app` | built image, non-root, `prod`-like profile | the API | `/actuator/health/readiness` |

Profiles: `infra` (DB+Redis only, for fast Phase 1–9 work) and `full` (adds Kafka+observability), so
early learning phases do not require Kafka to boot. `depends_on: condition: service_healthy`, named
volumes, no secrets baked into images, `.env` for local values only.

### D2. Container image

Multi-stage: `maven:3.9-eclipse-temurin-25` build with dependency-layer caching → `eclipse-temurin:25-jre-alpine`
runtime, non-root UID 10001, read-only root filesystem, `-XX:MaxRAMPercentage=75`, container-aware JVM,
`exec java` (PID 1 signal handling), healthcheck, no shell utilities installed. `JAVA_TOOL_OPTIONS` for
the OTel agent. Image tags by git SHA; `latest` never deployed.

### D3. CI/CD (GitHub Actions, ADR-024)

```
1  checkout + setup-java 25 + maven cache
2  ./mvnw -B -DskipTests compile
3  formatting verification (spotless:check)
4  static analysis (spotbugs + error-prone or sonar)
5  architecture tests (ArchUnit + Modulith)
6  unit tests
7  integration tests (Testcontainers; Docker available on ubuntu-latest)
8  Flyway migration verification against a fresh postgres service
9  security: OWASP dependency-check + trivy fs
10 docker build + trivy image scan (fail on HIGH/CRITICAL)
11 publish test reports, jacoco, module docs
```

Then, on `main` only: image push to GHCR/ECR, optional staging deploy with manual approval, smoke tests,
automated rollback trigger on failed health check. Any architecture violation, failing test, or
HIGH/CRITICAL vulnerability fails the pipeline. Tests are never weakened to make CI green.

### D4. AWS target (ADR-025)

```
Route53 → ALB (TLS, WAF optional) → ECS Fargate service (2+ tasks, multi-AZ)
                                     ├── RDS PostgreSQL (Multi-AZ, PITR, private subnets)
                                     ├── ElastiCache Redis (cluster mode off, TLS, AUTH)
                                     ├── Amazon MSK Serverless (or MSK) for Kafka
                                     ├── Secrets Manager (DB creds, JWT keys, provider keys)
                                     ├── CloudWatch (logs, alarms) + ADOT collector → X-Ray/Prometheus
                                     └── ECR (images), IAM roles per task (no static keys)
```

Deployment: rolling with 200 % min-healthy for stateless API; migrations run as a one-off ECS task
before the new task set (expand-only migrations so old and new code coexist). No EKS — managed
services are cheaper to operate here (ADR-025).

### D5. Terraform (ADR-026)

```
infra/terraform/
  modules/{networking,ecs,database,redis,messaging,monitoring,iam}
  environments/{dev,staging,production}/{main.tf,backend.tf,terraform.tfvars}
```

Remote state in S3 with DynamoDB locking (or S3 native locking), one state per environment, no secrets
in tfvars (Secrets Manager references), `terraform plan` in PRs, `apply` gated to `main` with approval,
drift detection scheduled. Modules expose outputs, never cross-reference each other's resources.

### D6. Load testing (k6, Phase 18)

Scripts: product read mix (70 %), auth (5 %), cart writes (15 %), checkout (10 %). Scenarios: ramp to
200 rps reads / 20 rps checkout, soak 30 min, and a **contention scenario** (1 000 VUs buying the last
unit) asserting exactly one success and stock never negative as seen by the DB. Thresholds: `p(95)<150ms`
reads, `p(95)<800ms` checkout, `http_req_failed<0.5%`. Results committed as `load-tests/results/*.md`
with JVM, pool, and DB metrics captured at the same time — no optimisation claim without them.

## Part E — Project structure

```
ecommerce-backend/
├── src/main/java/com/example/ecommerce/
│   ├── EcommerceApplication.java           # @SpringBootApplication (bootstrap-owned)
│   ├── identity/{api,domain,application,infrastructure}
│   ├── customer/{api,domain,application,infrastructure}
│   ├── catalogue/{api,domain,application,infrastructure}
│   ├── inventory/{api,domain,application,infrastructure}
│   ├── cart/{api,domain,application,infrastructure}
│   ├── order/{api,domain,application,infrastructure}
│   ├── payment/{api,domain,application,infrastructure}
│   ├── checkout/{api,domain,application,infrastructure}
│   ├── shared/{domain,application,infrastructure}
│   └── bootstrap/{configuration,security,persistence,messaging,observability,web}
├── src/main/resources/
│   ├── application.yml, application-test.yml, application-prod.yml
│   ├── db/migration/V1__…sql
│   └── logback-spring.xml
├── src/test/java/com/example/ecommerce/
│   ├── unit/, application/, integration/, architecture/, e2e/, support/
├── infra/terraform/{modules,environments}
├── docker/                                  # compose overrides, grafana provisioning, otel config
├── load-tests/
├── .github/workflows/
├── Dockerfile, compose.yaml, pom.xml, mvnw, mvnw.cmd
├── .env.example, .gitignore, README.md
└── docs/{architecture,adr}
```

Rules: create a package only when its module is implemented (blueprint §34); `shared` may hold only
Money/ids/errors/clock/event contracts — anything else that lands there is a review failure. No
`util` package, ever.

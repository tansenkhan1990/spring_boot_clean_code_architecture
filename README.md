# E-commerce Backend — Spring Boot, Clean Architecture

Production-oriented e-commerce backend built as a **modular monolith** with **Clean Architecture** and
pragmatic **DDD**: PostgreSQL as source of truth, Redis for cache/rate limiting, Kafka behind a
transactional outbox with a durable inbox, and an orchestrated checkout with payment compensation and
reconciliation.

> **Current status: implemented and runnable.**
> All bounded contexts, persistence adapters, use cases, REST endpoints, security and the outbox
> dispatcher are wired and verified end-to-end. Open items in the gap register are hardening work,
> not missing functionality.

## Documentation

| Document | Contents |
|---|---|
| [`docs/architecture/00-overview.md`](docs/architecture/00-overview.md) | Scope, functional/NFRs, quality gates, roadmap, risks |
| [`docs/architecture/01-bounded-contexts.md`](docs/architecture/01-bounded-contexts.md) | Modules, dependency matrix, cross-module contracts |
| [`docs/architecture/02-domain-model.md`](docs/architecture/02-domain-model.md) | Aggregates, value objects, invariants, domain events |
| [`docs/architecture/03-application-layer.md`](docs/architecture/03-application-layer.md) | Use cases, ports, results, transaction boundaries |
| [`docs/architecture/04-api-contracts.md`](docs/architecture/04-api-contracts.md) | REST endpoints, status codes, problem details |
| [`docs/architecture/05-database-schema.md`](docs/architecture/05-database-schema.md) | Tables, constraints, indexes, locking |
| [`docs/architecture/06-security.md`](docs/architecture/06-security.md) | JWT/OIDC, Argon2id, refresh rotation, rate limits |
| [`docs/architecture/07-redis-kafka-eventing.md`](docs/architecture/07-redis-kafka-eventing.md) | Redis rules, topics, envelope, outbox, inbox |
| [`docs/architecture/08-checkout-payment.md`](docs/architecture/08-checkout-payment.md) | Checkout saga, compensation, reconciliation |
| [`docs/architecture/09-observability-testing-infra.md`](docs/architecture/09-observability-testing-infra.md) | Logs, metrics, traces, tests, Docker, CI, AWS, Terraform |
| [`docs/architecture/10-gap-register.md`](docs/architecture/10-gap-register.md) | What is not production-ready yet |
| [`docs/adr/README.md`](docs/adr/README.md) | ADR-001 … ADR-028 |

## Core principles

- Dependency direction: `bootstrap → infrastructure → application → domain`, never outward.
- `domain` and `application` contain no Spring, JPA, Kafka, Redis, HTTP, clock, or `UUID.randomUUID()`.
- Explicit transaction boundaries through a `UnitOfWork` port; the payment provider is never called
  inside a database transaction.
- Idempotent business operations: durable idempotency records for checkout, outbox for publishing,
  inbox for consuming.
- Architecture rules are executable (ArchUnit + Spring Modulith) and fail CI.

## Stack (target)

Java 25 LTS · Spring Boot 4.2.x · Maven Wrapper · Spring MVC · Spring Security (OAuth2 Resource
Server) · Spring Data JPA/Hibernate · PostgreSQL · Flyway · Redis · Spring Kafka · Resilience4j ·
JUnit 5 · AssertJ · Mockito · Testcontainers · MockMvc · ArchUnit · Spring Modulith · Micrometer ·
OpenTelemetry · Prometheus/Grafana · Springdoc OpenAPI · Docker/Compose · GitHub Actions · AWS
(ECS Fargate, RDS, ElastiCache, MSK) · Terraform · k6.

## Running locally

The database is always PostgreSQL from Docker. There is no in-memory database in this project, so
what you run locally is the same engine, schema and migrations that run in production.

Start the infrastructure only (PostgreSQL, Redis, Kafka) and run the application from the IDE or
Maven against it:

```bash
docker compose up -d postgres redis kafka
mvn spring-boot:run
```

Or run everything, including the application, in containers:

```bash
docker compose up --build
```

The API is published on `http://localhost:8080`. Override local ports or credentials through `.env`,
for example:

```bash
cp .env.example .env
docker compose up --build
```

Tests also run against PostgreSQL: `mvn test` starts a `postgres:17-alpine` container through
Testcontainers and applies the real Flyway migrations, so a test can never pass on a dialect that
production does not use. Docker must be running for the test suite.

Useful commands:

```bash
docker compose ps
docker compose logs -f app
docker compose down
docker compose down -v
```

## Source bundle

`project-full-source.txt` is a single self-contained dump of the whole project — every tracked file,
in full, with a directory tree, a file inventory and per-file sections. Regenerate it after any
change:

```bash
python3 tools/generate-source-bundle.py
```

It reads the git file list (falling back to a directory walk outside a repository) and excludes
build output, VCS metadata, IDE state and the local Maven distribution. Binary files are listed in
the inventory but not inlined.

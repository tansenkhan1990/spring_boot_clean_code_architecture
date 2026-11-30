# Gap Register

Nothing in this project is production-ready until the corresponding row is closed **and verified**.
Compiling, passing tests, and a green pipeline are not evidence of production readiness.
Status values: `open` (not started), `planned` (phase identified), `partial`, `closed`.

| # | Gap | Impact if unaddressed | Status | Target phase |
|---|-----|----------------------|--------|--------------|
| G-01 | Real payment provider integration (only a simulator adapter) | Cannot take real money | open | 14 → 23 |
| G-02 | Webhook signature scheme matched to the real provider | Forged payment events | planned | 14 |
| G-03 | Automated payment reconciliation against production provider API | Stuck orders / silent revenue loss | planned | 14–15 |
| G-04 | Refund workflow (full/partial) and refund reconciliation | Cannot reverse a charge | open | post-23 |
| G-05 | Chargeback / dispute handling | Financial exposure | open | post-23 |
| G-06 | MFA (TOTP/WebAuthn) for customers and admins | Account takeover risk | open | post-23 |
| G-07 | Password recovery + email verification | Users locked out; unverified emails | open | notification phase |
| G-08 | Account deletion, data export, PII retention policy (GDPR) | Legal non-compliance | open | post-23 |
| G-09 | Distributed rate limiting verified under multi-instance load | Brute force at scale | partial (design in ADR-015) | 10 |
| G-10 | Secrets rotation automation + `kid` rollover runbook | Key compromise becomes an outage | open | 23 |
| G-11 | Kafka integration tests incl. DLQ replay in CI | Silent messaging regressions | planned | 11–13, 17 |
| G-12 | Operational dashboards + alert routing (paging) | Incidents found by customers | planned | 16 |
| G-13 | Audit log retention/export job and tamper evidence | Compliance failure | open | 23 |
| G-14 | Backup/restore drills, verified PITR, documented RTO/RPO | Data loss on incident | open | 21–23 |
| G-15 | Migration rollback / forward-fix runbook tested on staging | Botched release unrecoverable | open | 20–23 |
| G-16 | Disaster recovery plan (region/AZ failure) | Extended outage | open | 23 |
| G-17 | Load testing executed; NFRs measured, not assumed | Unknown capacity | planned | 18 |
| G-18 | Security scanning in CI (dependency + image + SAST) with triage SLA | Known CVEs shipped | planned | 20 |
| G-19 | Deployment rollback automation + smoke test gate | Bad deploy lingers | planned | 20–21 |
| G-20 | Incident response runbooks (checkout stuck, outbox dead, provider down) | Long MTTR | open | 23 |
| G-21 | Notifications (order confirmation, payment failure, email) | Poor UX, support load | open | notification phase |
| G-22 | Reporting/analytics (sales, order stats) | No business visibility | open | reporting phase |
| G-23 | Fulfilment/shipping states and warehouse integration | Orders end at PAID | open | post-23 |
| G-24 | Tax and shipping pricing in checkout | Incorrect totals for real sales | open | post-23 |
| G-25 | Multi-currency / FX policy | Single-currency limitation | open | post-23 |
| G-26 | Idempotency retention documented in the public API contract | Client confusion after 7 days | partial | 14 |
| G-27 | OIDC federation with a real identity provider (local JWT is a learning stand-in) | Custom auth surface to maintain | open | post-23 |
| G-28 | Read-replica routing / CQRS read models if measurement demands | Scaling ceiling on reads | open | 18+ |
| G-29 | Virtual threads decision validated (pool sizing, provider timeouts) | Thread-pool starvation under load | open | 18 |
| G-30 | Accessible, documented API versioning/deprecation policy | Breaking clients silently | open | 4 |
| G-31 | ArchUnit rule meta-test in CI (proves rules actually fail) | False sense of enforcement | closed (`ArchitectureTest.domainPurityRuleRejectsADeliberateViolation`) | 2 |
| G-32 | Cart/session behaviour for anonymous users (carts require a customer today) | Conversion limitation | open | post-23 |

## Referenced incompleteness from the blueprint's FastAPI reference

The blueprint notes that an attached FastAPI reference has deliberately incomplete capabilities.
Those capabilities must be treated as **verification requirements for this project**, not as
inherited features. The mapping is: real provider integration → G-01/G-02/G-03; webhook verification →
G-02; reconciliation → G-03; refresh rotation and revocation → implemented by design (ADR-013) but
must be proven by tests in Phase 9; MFA → G-06; password recovery → G-07; distributed rate limiting →
G-09; Kafka tests → G-11; DLQ recovery → G-11; dashboards → G-12; audit retention → G-13; GDPR →
G-08; backup/restore → G-14; migration rollback → G-15; disaster recovery → G-16; load testing →
G-17; security scanning → G-18; deployment rollback → G-19; alerting/incident response → G-12/G-20.

## How this register is used

1. Every phase's "senior code review" section must state which rows it moved and which it did not.
2. A row closes only with a test or a drill result referenced in the PR (e.g. "restore drill on
   staging, 2026-12-14, RTO 42 min").
3. The README links here; no document may describe the system as production-ready while any row is
   `open` or `planned`.

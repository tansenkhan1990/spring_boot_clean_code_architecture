# Security Architecture

Threat model: internet-facing e-commerce API. Assets = credentials, tokens, payment references,
personal data, stock integrity. OWASP ASVS L2 subset is the target; blueprint §17 is the baseline.

## 1. Authentication

### Decision: Spring Security OAuth2 Resource Server validating our own RS256 JWTs

- Local `identity` module issues tokens so the project can be studied end to end; the resource-server
  configuration is unchanged if an external OIDC provider later issues them (only key material and
  claim mapping change). See ADR-013.
- Signing: RSA-2048 keypair, private key supplied as PEM via environment/secret store
  (`APP_JWT_PRIVATE_KEY`, `APP_JWT_PUBLIC_KEY`) and loaded into an immutable key holder. Dev/test use
  a generated keypair loaded from a test resource that is clearly non-production. No secret in git
  (`.env.example` holds placeholders only; `.env` is git-ignored).
- Validation on every request: signature, `alg` allowlist (RS256 only — `none`/HMAC rejected),
  `iss`, `aud`, `exp`, `nbf`, 30 s clock skew, `typ`. Missing/invalid ⇒ 401 problem response.
- Claims: `sub` = accountId, `cid` = customerId, `roles`, `jti`, `iat`, `exp`, `iss`, `aud`.
  Authorization decisions use `sub`/`cid` from the token — **never** a client-supplied id.
- Access token TTL 15 min, no sensitive data in the payload (JWT is readable by the client).

### Refresh tokens

- Opaque 256-bit random value, returned once; only `SHA-256(token)` is stored (`refresh_tokens`).
- TTL 14 days, **rotating**: each refresh issues a new token in the same `family_id` and marks the
  old one `superseded_by`.
- Reuse detection: presenting a token that is already superseded or revoked ⇒ revoke the whole
  family, record an audit event, return `401 INVALID_REFRESH_TOKEN`. This is the standard
  mitigation for stolen refresh tokens (OAuth 2.0 BCP).
- Logout revokes the family. Admin disable revokes all families for the account.
- Cleanup: expired and revoked rows older than 30 days are purged by a worker.

### Password hashing

- Argon2id via Spring Security's `Argon2PasswordEncoder` (BouncyCastle), parameters: memory
  19 456 KiB, iterations 2, parallelism 1, salt 16 bytes, hash 32 bytes — OWASP minimum profile.
- Encoding parameters are stored inside the encoded hash, so raising cost later is a
  rehash-on-successful-login migration, not a breaking change.
- Never hash in the domain (it is a port, `PasswordHasher`), never log the hash or the raw value.
- Rejected: BCrypt (fine but weaker against GPU/ASIC), PBKDF2 (weaker memory hardness), custom
  hashing (never).

### Brute force and enumeration

- Per-account: 5 consecutive failures ⇒ `lockedUntil = now + 15 min`; reset on success.
- Per-IP and per-email rate limit on `/auth/login` and `/auth/register`: 10/min burst 20 (Redis
  token bucket, see §4).
- Errors are uniform: `INVALID_CREDENTIALS` for unknown email, wrong password, and locked account
  (locked accounts additionally get a generic `ACCOUNT_LOCKED` only after successful password
  verification, to avoid leaking lock state). Registration returns `409 EMAIL_ALREADY_REGISTERED`
  only over authenticated/admin flows; the anonymous endpoint returns a generic success-shaped
  response and sends a "you already have an account" email in production (notification phase —
  tracked in the gap register).

## 2. Authorization

Two layers, both required:

1. **Transport layer** — `SecurityFilterChain`: path/method rules, `ROLE_ADMIN` for catalogue and
   stock mutations, `ROLE_CUSTOMER` for cart/orders/checkout, `permitAll` for catalogue reads,
   register/login/refresh and health; everything else `denyAll` by default.
2. **Application layer** — `AccessPolicy` invoked by use cases: ownership from token subject,
   admin overrides, and business-state rules (e.g. cancel only if unpaid). Controllers never decide
   ownership.

Rules: no `@PreAuthorize` as the *only* guard on a state-changing operation; no role checks inside
domain objects (the domain does not know about actors); no "trusted" `customerId` in a request body
(DTOs deliberately omit it).

Webhook endpoints bypass bearer auth but require HMAC verification (§5) and are rate limited per
provider, not per user.

## 3. Transport, headers, CORS

- HTTPS terminated at the ALB/ingress; the app sets `Strict-Transport-Security` when
  `server.forward-headers-strategy=framework`.
- Response headers: `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`,
  `Referrer-Policy: no-referrer`, `Permissions-Policy` minimal, CSP for Swagger UI only.
- CORS: explicit origin allowlist from configuration, credentials disabled (bearer tokens), methods
  and headers enumerated; wildcard origins are rejected at startup in the `prod` profile.
- Request size limits (1 MB body, 8 KB header) and a global request timeout at the edge.
- `server.error.include-stacktrace=never`, `include-message=never`; servlet container error pages
  disabled in favour of the Problem Details handler.

## 4. Rate limiting

Distributed counter in Redis (atomic Lua script: `INCR` + `EXPIRE`, or a token-bucket script),
keyed by `route:principalOrIp`. Limits: login 10/min, register 5/min, checkout 10/min per customer,
product reads 600/min per IP (cache-friendly), webhooks 120/min per provider.

Failure mode: **fail-closed for authentication endpoints** (Redis unavailable ⇒ 503 with
`Retry-After`, not a free pass), **fail-open for catalogue reads** (degrade to uncached DB reads).
Rationale: brute-force protection is a security control; cache optimisation is not. Recorded metric
`rate_limiter_degraded_total`. ADR-015.

## 5. Payment security

- No card data ever touches this service: the gateway port only exchanges a payment reference and
  an amount with a hosted/tokenised provider. PCI scope is SAQ-A.
- Provider credentials from environment/Secrets Manager, never in code or logs; the adapter redacts
  `Authorization` and provider tokens in logs.
- Provider idempotency key = our `paymentId`, so a retried authorize cannot double-charge.
- Webhooks: HMAC-SHA256 over `timestamp + "." + rawBody` compared in constant time, timestamp
  tolerance ±300 s (replay window), `eventId` persisted in `inbox_messages` for deduplication. Raw
  body is captured by a caching filter so the signature is computed on the exact bytes.
- Unknown provider ⇒ 404 without revealing configured providers.

## 6. Input validation and injection

- Jakarta Bean Validation on all request DTOs (`@NotBlank`, `@Email`, `@Size`, `@Positive`,
  `@DecimalMin`, `@Pattern` for enums-like fields), plus domain-level validation in value objects.
- All SQL through JPA parameters or JDBC bind variables; no string concatenation; `?sort=` is
  validated against an allowlist of sortable properties (prevents JPA injection and 500s).
- JSON deserialisation: unknown properties rejected (`FAIL_ON_UNKNOWN_PROPERTIES=true`), no
  polymorphic typing enabled.
- CSV/HTML/script content in product text is escaped at render time by clients; the API never
  reflects input into HTML.

## 7. Secrets and configuration

| Secret | Source | Rotation |
|---|---|---|
| JWT private key | env / Secrets Manager | 90 days, `kid` support |
| DB credentials | env / Secrets Manager (IAM auth later) | 90 days |
| Provider API key + webhook secret | env / Secrets Manager | per provider policy |
| Redis AUTH/TLS | env | 90 days |

Startup validation fails fast if a mandatory secret is missing or a dev placeholder is used with
`SPRING_PROFILES_ACTIVE=prod` (`@ConfigurationProperties` + `@Validated`). No secret in logs, no
secret in error responses, no secret in `docker-compose` committed values (compose reads `.env`).

## 8. Audit logging

`audit_logs` records: registration, login success/failure, lockout, token-family revocation, role
change, product price change, stock adjustment, order cancellation, payment outcome, admin reads of
another customer's data. Fields are identifiers and outcome only — no credentials, no tokens, no
full request bodies. Retention 400 days, exported nightly in production.

## 9. Threat → mitigation matrix

| Threat | Mitigation | Residual |
|---|---|---|
| Credential stuffing | Argon2id, lockout, per-IP/email rate limit, uniform errors | Distributed botnets; add device fingerprint/CAPTCHA later |
| Token theft | 15 min access TTL, rotation + reuse detection, TLS only, no tokens in URLs | XSS in a future SPA — CSP is a client concern |
| JWT forgery | RS256 only, strict `alg`/`iss`/`aud` checks, private key in secret store | Key compromise ⇒ full rotation runbook |
| IDOR | Ownership from token, admin check, 404 not 403 where existence is sensitive | — |
| Oversell / stock manipulation | Pessimistic lock + DB check constraint + admin-only stock endpoints | Deliberate API abuse limited by rate limits |
| Replay of checkout | Idempotency-Key + fingerprint + durable unique constraint | — |
| Replayed webhook | HMAC + ±300 s window + inbox dedupe | Provider resends after 5 min covered |
| SQL injection | Bind variables, sort allowlist | — |
| DoS | Rate limits, body limits, edge timeouts, bounded pools, virtual-thread-aware limits | Volumetric attacks are an edge concern (WAF/Shield) |
| Insider data access | Least-privilege DB user, audit log, no PII in metrics/traces | Process controls |

## 10. What is deliberately *not* implemented yet

MFA, password recovery, email verification, account deletion/GDPR export, admin MFA, IP reputation,
WAF rules, secret rotation automation, and OIDC federation. All are in the gap register with the
phase in which they would be addressed. The blueprint's instruction is explicit: never claim
production readiness because the build is green.

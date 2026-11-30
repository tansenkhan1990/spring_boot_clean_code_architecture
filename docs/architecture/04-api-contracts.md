# REST API Contracts

Spring MVC, JSON, versioned under `/api/v1`. Controllers are thin: validation → use case → mapper.
No business rule, no repository, no `@Transactional`, no entity in a response.

## 1. Conventions

- Content type `application/json`; UTF-8; ISO-8601 timestamps in UTC (`2026-11-30T10:15:30Z`).
- Money serialised as `{ "amount": "19.99", "currency": "EUR" }` — **string** amount, never a float.
- Identifiers are UUID strings.
- Pagination: `?page=0&size=20&sort=price,asc` (`size` ≤ 100, default 20; unknown `sort` field ⇒ 400).
  Response envelope: `{ "content": [...], "page": 0, "size": 20, "totalElements": 137, "totalPages": 7 }`.
- Filtering for products: `?categoryId=`, `?status=`, `?q=` (name/description substring, `ILIKE`).
- Idempotent reads accept `ETag`/`If-None-Match` on product detail in a later phase (not now).
- Every response carries `X-Correlation-Id` (echoed or generated) and `traceparent` propagation.
- Auth: `Authorization: Bearer <jwt>`; anonymous access only to register/login/refresh and catalogue reads.

## 2. Resource summary

| Method | Path | Auth | Success | Notes |
|---|---|---|---|---|
| POST | `/api/v1/auth/register` | anonymous | 201 | `Location` header to `/api/v1/customers/me` |
| POST | `/api/v1/auth/login` | anonymous | 200 | access + refresh tokens |
| POST | `/api/v1/auth/refresh` | refresh token in body | 200 | rotates refresh token |
| POST | `/api/v1/auth/logout` | bearer + refresh token | 204 | revokes token family |
| GET | `/api/v1/customers/me` | bearer | 200 | subject from token only |
| POST | `/api/v1/products` | ADMIN | 201 | |
| GET | `/api/v1/products` | anonymous | 200 | paged, filterable, ACTIVE only for anonymous |
| GET | `/api/v1/products/{productId}` | anonymous | 200 | 404 if INACTIVE and caller is not ADMIN |
| PUT | `/api/v1/products/{productId}` | ADMIN | 200 | full replace of mutable fields |
| DELETE | `/api/v1/products/{productId}` | ADMIN | 204 | soft delete (status INACTIVE) |
| POST | `/api/v1/categories` | ADMIN | 201 | |
| GET | `/api/v1/categories` | anonymous | 200 | flat list + `parentId` |
| GET | `/api/v1/categories/{categoryId}` | anonymous | 200 | |
| GET | `/api/v1/cart` | CUSTOMER | 200 | creates an empty ACTIVE cart on first call |
| POST | `/api/v1/cart/items` | CUSTOMER | 201 / 200 | 201 on new line, 200 when quantity merged |
| PATCH | `/api/v1/cart/items/{itemId}` | CUSTOMER | 200 | `{ "quantity": n }`, absolute value |
| DELETE | `/api/v1/cart/items/{itemId}` | CUSTOMER | 204 | |
| DELETE | `/api/v1/cart/items` | CUSTOMER | 204 | clear |
| POST | `/api/v1/checkout` | CUSTOMER | 201 / 202 / 402 / 409 | requires `Idempotency-Key` |
| GET | `/api/v1/orders` | CUSTOMER | 200 | own orders only, paged, newest first |
| GET | `/api/v1/orders/{orderId}` | CUSTOMER/ADMIN | 200 | ownership enforced |
| POST | `/api/v1/orders/{orderId}/cancel` | CUSTOMER/ADMIN | 200 | idempotent by target state |
| GET | `/api/v1/payments/{paymentId}` | CUSTOMER/ADMIN | 200 | ownership enforced |
| POST | `/api/v1/payments/{paymentId}/confirm` | CUSTOMER | 200 / 202 | manual confirmation for simulator flows |
| POST | `/api/v1/payments/webhooks/{provider}` | signature | 200 / 400 / 401 | never exposes internals |
| GET | `/actuator/health`, `/health/{readiness,liveness}` | anonymous | 200 | liveness must not touch DB/Kafka |
| GET | `/actuator/prometheus` | network-restricted | 200 | Scrape endpoint, blocked at ingress |

## 3. Representative payloads (contract only)

Register request:

```json
{ "email": "ada@example.com", "password": "S3cure-passphrase!", "displayName": "Ada" }
```

Validation: email format and length ≤ 254; password 12–128 chars, at least 3 character classes
(rejected with `422` + field errors); displayName 1–100.

Login response:

```json
{
  "accessToken": "eyJ...",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "refreshToken": "7f3c...",
  "refreshExpiresIn": 1209600
}
```

Product detail response (excerpt):

```json
{
  "id": "0f0e...",
  "name": "Mechanical Keyboard",
  "description": "…",
  "category": { "id": "…", "name": "Peripherals" },
  "price": { "amount": "129.00", "currency": "EUR" },
  "status": "ACTIVE",
  "availableQuantity": 42,
  "createdAt": "2026-11-01T09:00:00Z",
  "updatedAt": "2026-11-20T12:00:00Z",
  "version": 7
}
```

Cart response (excerpt):

```json
{
  "cartId": "…",
  "status": "ACTIVE",
  "currency": "EUR",
  "items": [
    { "itemId": "…", "productId": "…", "name": "Mechanical Keyboard",
      "unitPrice": { "amount": "129.00", "currency": "EUR" },
      "quantity": 2, "lineTotal": { "amount": "258.00", "currency": "EUR" } }
  ],
  "totals": { "itemCount": 2, "subtotal": { "amount": "258.00", "currency": "EUR" } },
  "version": 4
}
```

## 4. Checkout contract

Headers: `Idempotency-Key: <uuid or 16–128 char opaque>` (required), `Authorization: Bearer …`.

Request body: `{ "expectedCartVersion": 4 }` (optional; 409 `CART_CHANGED` if the cart moved on).

| Outcome | Status | Body highlights |
|---|---|---|
| Payment approved synchronously | `201` | `orderId`, `paymentId`, `status: "PAID"`, `amount`, `replayed: false` |
| Order placed, payment unresolved | `202` | `orderId`, `paymentId`, `status: "PENDING_PAYMENT"`, `pollAfterSeconds: 2` |
| Payment declined (compensated) | `402` | `code: "PAYMENT_DECLINED"`, `orderId`, `paymentId`, `declineCode` |
| Stock unavailable | `409` | `code: "INSUFFICIENT_STOCK"`, `items: [{ productId, requested, available }]` |
| Cart empty / inactive | `409` | `code: "CART_EMPTY"` / `CART_NOT_ACTIVE` |
| Price changed since add-to-cart | `409` | `code: "PRICE_CHANGED"`, `items: [{ productId, cartPrice, currentPrice }]` |
| Concurrent request with same key | `409` | `code: "CHECKOUT_IN_PROGRESS"`, `Retry-After: 1` |
| Same key, different body/fingerprint | `409` | `code: "IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_REQUEST"` |
| Replay of completed key | original status | original body with `"replayed": true` |
| Provider unavailable | `202` | order kept PENDING_PAYMENT; `code: "PAYMENT_PENDING"` |

Rationale for `402`: the request is well-formed and authorised but cannot be completed for payment
reasons; it is semantically closer than 422 and lets clients branch without parsing a code. The
`code` field is authoritative either way. Alternative (200 with a body enum) hides failure from
generic HTTP tooling; rejected.

## 5. Error contract — RFC 9457

```json
{
  "type": "https://errors.example.com/insufficient-stock",
  "title": "Insufficient stock",
  "status": 409,
  "detail": "Only 3 units of 'Mechanical Keyboard' remain.",
  "instance": "/api/v1/checkout",
  "code": "INSUFFICIENT_STOCK",
  "correlationId": "b1e7…",
  "errors": [ { "field": "quantity", "message": "must be between 1 and 99" } ]
}
```

- `type` is a stable URI per `ErrorCode`; `code` is the machine-readable duplicate of `type`.
- `errors[]` is present only for validation failures (400/422).
- `detail` is safe for clients: no SQL, no stack trace, no internal class names, no token details.
- 401/403 responses carry the same shape with a generic detail; they never reveal whether an email
  exists.

### Status code map

| Code | HTTP |
|---|---|
| `VALIDATION_FAILED`, malformed JSON, bad pagination | 400 |
| `INVALID_CREDENTIALS`, `INVALID_TOKEN`, `INVALID_REFRESH_TOKEN`, `TOO_MANY_ATTEMPTS` | 401 (429 for rate limit; see below) |
| `ACCESS_DENIED`, insufficient role | 403 |
| `PRODUCT_NOT_FOUND`, `ORDER_NOT_FOUND`, `PAYMENT_NOT_FOUND`, `CART_ITEM_NOT_FOUND` | 404 |
| `INSUFFICIENT_STOCK`, `CART_EMPTY`, `PRICE_CHANGED`, `CHECKOUT_IN_PROGRESS`, `IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_REQUEST`, `EMAIL_ALREADY_REGISTERED`, `ORDER_ALREADY_PAID`, `ORDER_CANCELLED` | 409 |
| `INVALID_PRICE`, `INVALID_QUANTITY`, `CURRENCY_MISMATCH`, semantic validation | 422 |
| `TOO_MANY_REQUESTS` | 429 + `Retry-After` |
| unexpected exception | 500 |
| payment provider error | 502 `PAYMENT_PROVIDER_ERROR` (only where the provider definitively errored) |
| dependency unavailable (DB/Redis-required path) | 503 + `Retry-After` |

`GET /actuator/health` aggregates only DB + disk by default; readiness includes DB and (when
configured) Kafka admin; liveness includes neither, so a Kafka outage cannot restart pods.

## 6. Security per endpoint

| Endpoint group | Requirement |
|---|---|
| `POST /auth/**` | anonymous, rate limited (IP + email), no token returned on failure |
| `GET /products`, `/categories` | anonymous, cacheable `Cache-Control: public, max-age=30` |
| Admin writes | `ROLE_ADMIN`; method-level `@PreAuthorize` **and** use case policy |
| Cart / orders / payments | `ROLE_CUSTOMER` + ownership from token subject |
| Webhooks | signature verification only (no bearer), exempt from CSRF, rate limited per provider |
| Actuator | health public; metrics on an internal port or ingress allowlist |

CSRF is disabled for the stateless bearer API; CORS is an explicit allowlist from configuration;
security headers (`HSTS`, `X-Content-Type-Options`, `Referrer-Policy`, CSP for any served docs) are
set centrally.

## 7. OpenAPI

Generated by Springdoc from controller DTOs and `@Operation`/`@ApiResponse` annotations, published at
`/v3/api-docs` and Swagger UI at `/swagger-ui.html` in non-production profiles. Each operation
declares: required auth, `Idempotency-Key` where applicable, error responses with the problem
schema, and example bodies. Contract drift is caught by MockMvc tests asserting status codes and
problem `code` values, not by prose.

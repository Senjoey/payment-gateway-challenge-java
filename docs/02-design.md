# Design

Aligned with the challenge spec first, and with the [Checkout.com API](https://api-reference.checkout.com/tag/Payments/) where the spec is silent. Kept deliberately small.

## API

All JSON uses `snake_case` (matches the spec, the bank and Checkout.com).
Every response carries a server-generated `Request-Id` header (also in logs), like Checkout.com's `Cko-Request-Id`.

### `POST /payments`

Request:
```json
{ "card_number": "2222405343248877", "expiry_month": 4, "expiry_year": 2027,
  "currency": "GBP", "amount": 100, "cvv": "123" }
```

| Case | HTTP | Body | Stored? |
|---|---|---|---|
| Bank authorized | `201` | payment, `status: Authorized` | yes |
| Bank declined | `201` | payment, `status: Declined` | yes |
| Field invalid, missing, or wrong JSON type | `422` | `Rejected` + `error_codes` | no, bank not called |
| Body not parseable as a JSON object | `400` | `Rejected` + `["request_body_invalid"]` | no, bank not called |
| Bank 5xx / 4xx / timeout | `502` | `message` | no |

422 vs 400 follows Checkout.com: `POST /payments` documents `422 Invalid data` and no `400`.

Payment body:
```json
{ "id": "uuid", "status": "Authorized", "card_number_last_four": "8877",
  "expiry_month": 4, "expiry_year": 2027, "currency": "GBP", "amount": 100 }
```
Rejected body:
```json
{ "status": "Rejected", "error_codes": ["card_number_invalid", "cvv_required"] }
```

### `GET /payments/{id}`
`200` payment body; `404` unknown or malformed id.

## Validation rules

| Field | Type | Rule | Error codes |
|---|---|---|---|
| `card_number` | string | 14-19 digits | `card_number_required`, `card_number_invalid` |
| `expiry_month` | integer | 1-12 | `expiry_month_required`, `expiry_month_invalid` |
| `expiry_year` | integer | month+year >= current month | `expiry_year_required`, `expiry_year_invalid` (wrong type), `card_expired` |
| `currency` | string | `USD`, `GBP`, `EUR` (exact) | `currency_required`, `currency_not_supported` |
| `amount` | integer (long) | > 0, no decimals, no numeric strings | `amount_required`, `amount_invalid` |
| `cvv` | string | 3-4 digits | `cvv_required`, `cvv_invalid` |

`card_expired` is only checked when both month and year are present and the month is valid.
Wrong JSON type (e.g. `"amount": 10.5`, `"cvv": 123`, card number as a number) -> that field's `_invalid` code
(`currency_not_supported` for currency). Strict types: card number / CVV as numbers would lose leading zeros.
A type error stops parsing, so only that one field is reported.
Unparseable body -> `["request_body_invalid"]`.

## Components

```
PaymentGatewayController
  -> PaymentRequestValidator (plain class, uses Clock)
  -> PaymentGatewayService -> BankClient (RestTemplate) -> bank simulator
                           -> PaymentsRepository (ConcurrentHashMap<UUID, Payment>)
```
- `PostPaymentRequest` record (wrapper types, so missing fields are `null`).
- `Payment` record: stored and returned as-is; holds last four only, never full PAN / CVV.
- `BankClient.authorize(...)` returns authorized true/false; throws `BankUnavailableException` on any failure.
- `CommonExceptionHandler`: rejected -> 422/400, not found -> 404, bank -> 502.
- Config: `bank.base-url`, `bank.connect-timeout`, `bank.read-timeout`.

## Observability / packaging
- `Request-Id` header (server-generated, never read from the client) + log MDC. Logs: payment id, status. Never PAN / CVV.
- Actuator `/actuator/health`, `/actuator/metrics`; counters `payments{status=...}`, `bank.failures`.
- Strict JSON types (Jackson coercion disabled): `10.5`, `"100"`, numeric card number are rejected, not silently converted.
- `Dockerfile` (runtime-only, copies the Gradle-built jar); app service in `docker-compose.yml` under profile `app`.
- GitHub Actions: unit tests, then integration tests against the simulator.

## Assumptions
- Declined payments are stored; rejected and bank-failed ones are not (merchant can retry).
- Expiry in the current month is valid (card valid until end of month).
- `amount` > 0 (Checkout.com allows `0` for card verification - out of scope).
- Bank `400` means our request was wrong -> treated as a bank failure (`502`).
- Card expiry is evaluated in UTC.

## Out of scope (future work)
Authentication / merchant id, idempotency key (Checkout.com uses `Cko-Idempotency-Key`), real database, card encryption / tokenisation, 3DS, retries / circuit breaker for the bank call.

## Test plan (written first, not changed during implementation)

| Test class | Type | Covers |
|---|---|---|
| `PaymentRequestValidatorTest` | unit, fixed `Clock` | every rule and boundary (14/19 digits, month 1/12, current month, 3/4-digit CVV, each currency); missing fields; multiple errors at once |
| `PaymentGatewayServiceTest` | unit, mocks | authorized/declined stored with right status and last four; bank failure -> exception, nothing stored |
| `BankClientTest` | `MockRestServiceServer` | request JSON (`expiry_date` = `04/2027`, CVV `012` kept); authorized / declined mapping; 503, 400, IO error -> `BankUnavailableException` |
| `PaymentGatewayControllerTest` | `@SpringBootTest` + MockMvc, `BankClient` mocked, fixed `Clock` | 201 Authorized / Declined; POST then GET; 422 Rejected (invalid, missing, wrong type) and bank never called; 400 for unparseable body; 502; GET 404 (unknown + malformed); no full PAN / CVV in response; `Request-Id` header; health |
| `BankSimulatorIntegrationTest` | `@Tag("integration")`, real app + simulator | odd -> Authorized, even -> Declined, `0` -> 502; GET after POST. `./gradlew integrationTest` |

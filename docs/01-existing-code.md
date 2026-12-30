# Existing Code Overview

Spring Boot 3.1.5 / Java 17 / Gradle 8.2.1. App listens on `8090`; bank simulator (Mountebank) on `8080`.

## What exists

| Layer | Class | What it does |
|---|---|---|
| Controller | `PaymentGatewayController` | Only `GET /payment/{id}`. No POST endpoint. |
| Service | `PaymentGatewayService` | `getPaymentById` reads repo; `processPayment` just returns a random UUID (no validation, no bank call, no storage). |
| Repository | `PaymentsRepository` | In-memory `HashMap<UUID, PostPaymentResponse>`. |
| Models | `PostPaymentRequest`, `PostPaymentResponse`, `GetPaymentResponse`, `ErrorResponse` | Mutable POJOs. |
| Errors | `EventProcessingException`, `CommonExceptionHandler` | Not-found -> 404 `"Page not found"`. |
| Config | `ApplicationConfiguration` | `RestTemplate` bean, 10s timeouts (unused). |
| Test | `PaymentGatewayControllerTest` | GET found / GET not found. |

## Request flow today

`GET /payment/{id}` -> service -> repo -> 200 or 404. Nothing creates payments.

## Problems found

1. **Request model is wrong**: `card_number_last_four` (int) instead of the full card number - the gateway can't call the bank.
2. **`int` fields lose data / hide missing input**: CVV `012` becomes `12`; last four `0123` becomes `123`; a missing field silently becomes `0`. Checkout.com's API types card number, CVV and `last4` as strings.
3. **Expiry date format**: `getExpiryDate()` produces `4/2025`; bank expects `04/2025`.
4. **Sensitive data in logs**: `PostPaymentRequest.toString()` prints the CVV (PCI DSS violation).
5. **Duplicated DTOs**: `GetPaymentResponse` == `PostPaymentResponse` (and its `toString` says `GetPaymentResponse`).
6. *(Note, not a defect at this size)* repo stores the API response DTO; fine while both shapes are identical.
7. **Not thread-safe**: `HashMap` in a singleton accessed by concurrent requests.
8. **Inconsistent JSON naming**: request is `snake_case`, response is `camelCase`.
9. **Misleading names**: `@RestController("api")` sets a bean name, not a path; `EventProcessingException` means "not found"; 404 message is `"Page not found"`.
10. **Not-found logged at ERROR** with stack trace - noisy, a 404 is a normal client outcome.
11. **REST path** is singular `/payment/{id}`; collection resources are normally plural (`/payments`).
12. **No validation** at all; no bank client; `Serializable` on request is unnecessary.

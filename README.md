# Payment Gateway (Java)

Checkout.com take-home: a payment gateway that validates card payments, forwards them to an acquiring bank (simulator) and lets merchants retrieve them.

| Endpoint | Result |
|---|---|
| `POST /payments` | `201` Authorized / Declined, `422` Rejected (invalid data), `400` unparseable body, `502` bank unavailable |
| `GET /payments/{id}` | `200` payment, `404` not found |

Quick start:
```bash
docker compose up -d      # bank simulator
./gradlew bootRun         # gateway on :8090
./gradlew test            # unit tests
./gradlew integrationTest # against the simulator
```

Docs:
- [Running locally](docs/03-running.md) - Docker, simulator, app, tests, CI
- [Design & assumptions](docs/02-design.md) - API, validation, components, test plan
- [Review of the original template](docs/01-existing-code.md)

Stack: Java 17, Spring Boot 3.1, Gradle, Actuator, springdoc (Swagger UI at `/swagger-ui/index.html`).
`imposters/` and `.editorconfig` are unchanged from the template.

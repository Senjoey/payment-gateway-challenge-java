# Running Locally

Prerequisites: JDK 17, Docker Desktop **4.41.2** (last version supporting macOS 12 Monterey; Intel build `191736`).

## 1. Docker (one-time)
1. Open `/Applications/Docker.app`, accept the license. Sign-in is not needed.
2. Wait until the menu-bar whale says "Docker Desktop is running".
3. Check: `docker version && docker compose version`
4. If image pulls time out (Docker Hub blocked), enable the system HTTP proxy - Docker Desktop uses it.

## 2. Bank simulator
```bash
docker compose up -d          # start (8080 bank, 2525 Mountebank admin)
docker compose ps             # status
docker compose logs -f        # logs
docker compose down           # stop
```

## 3. Gateway
Option A - from source:
```bash
./gradlew bootRun             # http://localhost:8090
```
Option B - everything in Docker:
```bash
./gradlew bootJar
docker compose --profile app up -d --build
```
If the build times out resolving `eclipse-temurin:17-jre`, run `docker pull eclipse-temurin:17-jre` first (BuildKit may bypass the proxy; `docker pull` does not).

| URL | |
|---|---|
| http://localhost:8090/swagger-ui/index.html | API docs |
| http://localhost:8090/actuator/health | health |
| http://localhost:8090/actuator/metrics/payments | payments by status |
| http://localhost:8090/actuator/metrics/bank.failures | bank errors |

Try it:
```bash
curl -i -X POST localhost:8090/payments -H 'Content-Type: application/json' \
  -d '{"card_number":"2222405343248877","expiry_month":4,"expiry_year":2027,"currency":"GBP","amount":100,"cvv":"123"}'
curl -i localhost:8090/payments/<id>
```
Card ending odd -> Authorized, even -> Declined, `0` -> 502.

## 4. Tests
```bash
./gradlew test                # unit + MockMvc, no Docker needed
./gradlew integrationTest     # needs the simulator (step 2)
```
Reports: `build/reports/tests/test/index.html`, `build/reports/tests/integrationTest/index.html`

## CI
`.github/workflows/ci.yml`: unit tests -> simulator -> integration tests -> jar + Docker image.

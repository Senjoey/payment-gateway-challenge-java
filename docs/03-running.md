# Running Locally

Prerequisites: JDK 17, Docker Desktop **4.41.2** (last version supporting macOS 12 Monterey; Intel build `191736`).

## 1. Docker (one-time)
1. Open `/Applications/Docker.app`, accept the license, enter your password when asked.
2. Wait until the whale icon in the menu bar says "Docker Desktop is running".
3. Check: `docker version && docker compose version`
4. Sign-in is not needed (public image). If `docker pull` times out (Docker Hub blocked), enable a system HTTP proxy - Docker Desktop picks it up.

## 2. Bank simulator
```bash
docker compose up -d          # start (ports 8080 bank, 2525 Mountebank admin)
docker compose logs -f        # logs
docker compose down           # stop
```
Smoke test:
```bash
curl -s -X POST localhost:8080/payments -H 'Content-Type: application/json' \
  -d '{"card_number":"2222405343248877","expiry_date":"04/2027","currency":"GBP","amount":100,"cvv":"123"}'
```

## 3. Gateway
```bash
./gradlew bootRun             # http://localhost:8090
```
Swagger UI: http://localhost:8090/swagger-ui/index.html

## 4. Tests
```bash
./gradlew test                # unit + MockMvc tests, no Docker needed
./gradlew integrationTest     # needs the simulator running (step 2)
```
Reports: `build/reports/tests/test/index.html`

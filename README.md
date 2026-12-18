# Transactions API (Spring Boot)

A small RESTful API for practicing frontend frameworks (React, Vue, Angular, ...).

- Spring Boot 3.5 (Spring MVC + Jackson, Spring Data JPA / Hibernate, Bean Validation, springdoc-openapi, Actuator)
- H2 **file** database in `./data/` – data survives restarts, no Docker required (delete `data/` to reset; 40 demo transactions are re-seeded on an empty DB)
- No authentication (`x-access-token` header is accepted and ignored)

## Run

```bash
./mvnw spring-boot:run            # http://localhost:8090
PORT=9000 ./mvnw spring-boot:run  # other port
```

Swagger UI: http://localhost:8090/swagger-ui.html, OpenAPI: http://localhost:8090/v3/api-docs (the `QUERY` method is not shown there).

Production build: `./mvnw package && java -jar target/transactions-api-1.0.0-SNAPSHOT.jar`

### Docker Compose (no local JDK/Maven needed)

```bash
docker compose up -d --build          # build + start on http://localhost:8090
API_PORT=9000 docker compose up -d    # publish on another host port
docker compose logs -f                # logs (with traceId); compose project/container: transactions-api-spring
docker compose down                   # stop (data is kept in the `transactions-data` volume)
docker compose down -v                # stop and wipe data (re-seeded on next start)
```

The image is built by the multi-stage `Dockerfile` (context filtered by `.dockerignore`).
Health: http://localhost:8090/actuator/health/readiness (used by the compose healthcheck).

## Endpoints

| Method  | Path                     | Description                                   | Success |
|---------|--------------------------|-----------------------------------------------|---------|
| GET     | `/api/transactions`      | List – filtering, sorting, pagination          | 200 |
| QUERY   | `/api/transactions`      | Same as list, criteria in JSON body            | 200 |
| POST    | `/api/transactions`      | Create                                         | 201 + `Location` + `ETag` |
| OPTIONS | `/api/transactions`      | `Allow: GET, HEAD, POST, QUERY, OPTIONS`        | 204 |
| GET     | `/api/transactions/{id}` | Get one (supports `If-None-Match` → 304)        | 200 + `ETag` |
| PUT     | `/api/transactions/{id}` | Full replace (all fields required)             | 200 + `ETag` |
| PATCH   | `/api/transactions/{id}` | JSON Merge Patch (partial update)              | 200 + `ETag` |
| DELETE  | `/api/transactions/{id}` | Delete                                         | 204 |
| OPTIONS | `/api/transactions/{id}` | `Allow: GET, HEAD, PUT, PATCH, DELETE, OPTIONS` | 204 |
| GET     | `/api/user`              | Mock current user                              | 200 |

### Transaction

```json
{
  "id": "b63cfda1-b209-4943-9903-6f32bdcd9488",
  "amount": "997.92",
  "currency": "USD",
  "description": "Guided Tour",
  "category": "TRAVEL",
  "state": "COMPLETED",
  "createdDate": 1759587488427,
  "updatedDate": 1759587488427
}
```

- `amount`: decimal **string**, max 2 fraction digits (numbers like `12.5` are accepted on input)
- `currency`: ISO 4217 code (`EUR`, `GBP`, ...)
- `category`: `GROCERIES | RESTAURANTS | TRANSPORT | TRAVEL | SHOPPING | ENTERTAINMENT | BILLS | HEALTH | TRANSFER | GENERAL`
- `state`: `PENDING | COMPLETED | DECLINED | REVERTED` (optional on POST, defaults to `PENDING`)
- `id`, `createdDate`, `updatedDate` (epoch ms) are server-managed

### List / query parameters

| Param | Example | Meaning |
|---|---|---|
| `currency` | `EUR` | exact match |
| `state` | `COMPLETED` | exact match |
| `category` | `TRAVEL` | exact match |
| `from`, `to` | `1759000000000` | `from <= createdDate < to` (epoch ms) |
| `minAmount`, `maxAmount` | `10.00` | inclusive amount range |
| `q` | `coffee` | case-insensitive search in description |
| `sort` | `-createdDate` (default), `amount` | field, `-` prefix = descending |
| `limit` | `20` (default, max 100) | page size |
| `offset` | `0` | items to skip |

Response: `{ "items": [...], "total": 40, "limit": 20, "offset": 0 }` plus `X-Total-Count`
and (GET only) an RFC 8288 `Link` header with `first`, `prev`, `next`, `last`.

## Examples

```bash
H=http://localhost:8090/api/transactions

curl "$H?state=COMPLETED&sort=-amount&limit=5&offset=0"

curl -X QUERY $H -H 'Content-Type: application/json' \
  -d '{"currency":"EUR","minAmount":"100","sort":"-createdDate","limit":10}'

curl -i -X POST $H -H 'Content-Type: application/json' \
  -d '{"amount":"12.50","currency":"EUR","description":"Lunch","category":"RESTAURANTS"}'

curl -i $H/{id}
curl -i $H/{id} -H 'If-None-Match: "0"'           # 304 if unchanged

curl -i -X PUT $H/{id} -H 'Content-Type: application/json' -H 'If-Match: "0"' \
  -d '{"amount":"15.00","currency":"EUR","description":"Lunch + tip","category":"RESTAURANTS","state":"COMPLETED"}'

curl -i -X PATCH $H/{id} -H 'Content-Type: application/merge-patch+json' -H 'If-Match: "1"' \
  -d '{"state":"REVERTED"}'

curl -i -X DELETE $H/{id}
curl -i -X OPTIONS $H
curl http://localhost:8090/api/user
```

From the browser: `fetch(url, { method: 'QUERY', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({...}) })`.

## Conventions

- **Optimistic concurrency** – every item response carries an `ETag`. `If-Match` on PUT/PATCH/DELETE is
  optional; when sent and stale the API returns `412 Precondition Failed`.
- **PATCH** – [JSON Merge Patch](https://www.rfc-editor.org/rfc/rfc7396) (`application/merge-patch+json`
  or `application/json`). Read-only fields (`id`, `createdDate`, `updatedDate`) are ignored, unknown fields → 400,
  `null` on a required field → 400.
- **Errors** – [RFC 9457 Problem Details](https://www.rfc-editor.org/rfc/rfc9457) (`application/problem+json`):
  ```json
  { "type": "about:blank", "title": "Bad Request", "status": 400, "detail": "The request is invalid",
    "instance": "/api/transactions", "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
    "errors": [{ "field": "currency", "message": "must be an ISO 4217 code, e.g. \"EUR\"" }] }
  ```
  Status codes used: 200, 201, 204, 304, 400, 404, 405, 412, 415, 500.
- **Distributed tracing** – [W3C Trace Context](https://www.w3.org/TR/trace-context/): send a `traceparent`
  header to continue your trace (otherwise one is created). Every response returns `traceparent`
  (and `tracestate` if sent) plus `X-Request-Id` (echoed or generated). The trace id appears in logs and error bodies.
- **CORS** – any `http://localhost:<port>` / `http://127.0.0.1:<port>` origin; all methods incl. `QUERY`/`PATCH`;
  exposes `ETag, Location, Link, X-Total-Count, traceparent, X-Request-Id, ...` to JavaScript.

## Project structure

```
src/main/java/com/example/transactions
├── api/             # REST controllers (HTTP concerns only) incl. the custom QUERY method
│   └── dto/         # request/response records + validation
├── config/          # CORS + OpenAPI configuration
├── domain/          # JPA entity and enums
├── repository/      # Spring Data JPA repository + demo data seeder
├── service/         # business logic: search, create/replace/merge-patch/delete, ETag checks
├── error/           # ApiException + Problem Details @RestControllerAdvice
└── tracing/         # W3C traceparent / X-Request-Id filter
```

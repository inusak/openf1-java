# CLAUDE.md — openf1-java

## Build & Run

```bash
# Compile
mvn clean compile

# Run (requires MongoDB on localhost:27017)
mvn spring-boot:run

# Package JAR
mvn clean package -DskipTests
```

Default port: **9000** (set via `PORT` env var or `server.port` property).

## Java Version

The system uses **Java 25** (Homebrew openjdk). **Lombok is NOT used** — it is incompatible with Java 25 due to the removal of `TypeTag.UNKNOWN` from the JDK compiler internals.

- DTOs are Java **Records**
- MongoDB documents have explicit getters/setters
- Services use explicit constructors and `LoggerFactory.getLogger(...)`

Do not add Lombok back without verifying Java 25 compatibility first.

## Architecture

Three services in one Spring Boot app, each feature-toggled via properties:

1. **Query API** (`openf1.scraping.enabled` not needed) — always active. Thin proxy to `https://api.openf1.org/v1` with Caffeine cache (3s TTL) and Bucket4j rate limiting.
2. **F1 Scraping** (`openf1.scraping.enabled=true`) — hourly `@Scheduled` job syncing meetings/sessions from api.formula1.com into MongoDB.
3. **Live Timing** (`openf1.livetiming.enabled=true`) — WebSocket client to F1 SignalR feed, delegates to collection processors, stores in MongoDB.

## Key Design Decisions

- **Query params pass through verbatim** to `api.openf1.org` — no query translation needed. Operators like `>=`, `<=` are understood by the upstream.
- **`session_key=latest` / `meeting_key=latest`** are resolved by fetching the current year's sessions and taking the highest `session_key`. Implemented in `LatestKeyService`.
- **Controller typed endpoints** (`/v1/sessions`, `/v1/laps`, etc.) return `Mono<ResponseEntity<Object>>` at runtime — the generic type in `@Operation` / `@ApiResponse` annotations is for Swagger documentation only. Do not change the return type to `List<SomeDto>` — Jackson will try to serialize `LinkedHashMap` as the DTO and fail.
- **WebSocket** uses `ReactorNettyWebSocketClient` (from `spring-webflux`). The `spring-boot-starter-websocket` dependency must NOT be added — it pulls in spring-webmvc which overrides WebFlux and breaks the reactive stack.

## MongoDB

Only required when scraping or live timing is enabled. For local dev:

```bash
docker run -d -p 27017:27017 --name mongo mongo:7
```

Connection string: `MONGO_CONNECTION_STRING=mongodb://localhost:27017/openf1` (default).

## Rate Limiting

`RateLimitConfig` implements `WebFilter` with Bucket4j in-process buckets keyed by client IP. 30 requests per 10-second window. Returns HTTP 429 with `X-Rate-Limit-Retry-After-Seconds` header.

## Testing Endpoints

```bash
curl "http://localhost:9000/v1/sessions?year=2024"
curl "http://localhost:9000/v1/laps?session_key=9161&driver_number=63&lap_number>=5"
curl "http://localhost:9000/v1/weather?session_key=latest"
curl "http://localhost:9000/v1/weather?session_key=latest&csv=true"
open http://localhost:9000/swagger-ui.html
```

## Common Pitfalls

- Don't add `spring-boot-starter-websocket` — breaks WebFlux
- Don't add Lombok — breaks on Java 25
- The OpenF1 upstream API does not support `order_by` or `limit` query params
- All 16 collection endpoints are defined explicitly in `QueryController` (not via `/{collection}`) so Spring routes to the right method and Swagger picks up per-collection schemas

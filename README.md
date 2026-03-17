# openf1-java

A Java Spring Boot port of the [OpenF1](https://github.com/br-g/openf1) project. Provides a REST API for real-time and historical Formula 1 data by proxying to the public [api.openf1.org](https://api.openf1.org) endpoint, with optional F1 scraping and live timing ingestion services.

## Features

- **Query API** — proxy to `api.openf1.org` with Caffeine caching (3s TTL), rate limiting (30 req/10s per IP), and CSV export
- **`session_key=latest` / `meeting_key=latest`** — automatically resolves to the most recent session
- **F1 Scraping** — hourly sync of meetings and sessions from api.formula1.com into MongoDB (optional)
- **Live Timing Ingestor** — WebSocket client for the F1 SignalR live timing feed → MongoDB (optional)
- **Swagger UI** at `/swagger-ui.html` with typed schemas for all 16 collections
- **CORS** open for all origins (read-only API)

## Requirements

- Java 21+ (tested on Java 25)
- Maven 3.9+
- MongoDB (only required for scraping/live timing features)

## Quick Start

**1. Start MongoDB via Docker:**
```bash
docker run -d -p 27017:27017 --name mongo mongo:7
```

**2. Run the app:**
```bash
mvn spring-boot:run
```

App starts on port **9000** by default. Override with `PORT` env var or `server.port` property.

## Configuration

Key settings in `src/main/resources/application.properties`:

| Property | Default | Description |
|---|---|---|
| `server.port` | `9000` | HTTP port (also via `PORT` env var) |
| `openf1.upstream.base-url` | `https://api.openf1.org/v1` | Upstream API |
| `openf1.rate-limit.requests` | `30` | Rate limit: requests per window |
| `openf1.rate-limit.seconds` | `10` | Rate limit: window size in seconds |
| `spring.data.mongodb.uri` | `mongodb://localhost:27017/openf1` | MongoDB URI (also via `MONGO_CONNECTION_STRING`) |
| `openf1.scraping.enabled` | `false` | Enable F1 schedule scraping |
| `openf1.livetiming.enabled` | `false` | Enable live timing WebSocket ingestor |

## API Usage

All collections support the same query parameter syntax:

```bash
# Equality filter
curl "http://localhost:9000/v1/laps?session_key=9161&driver_number=63"

# Comparison operators
curl "http://localhost:9000/v1/laps?session_key=9161&lap_number>=5"
curl "http://localhost:9000/v1/car_data?session_key=9161&speed>=300"

# Resolve latest session automatically
curl "http://localhost:9000/v1/weather?session_key=latest"

# CSV export
curl "http://localhost:9000/v1/weather?session_key=latest&csv=true" -o weather.csv

# Year filter
curl "http://localhost:9000/v1/sessions?year=2024"
```

## Collections

| Endpoint | Description |
|---|---|
| `/v1/car_data` | Car telemetry (RPM, speed, gear, throttle, brake, DRS) at ~3.7 Hz |
| `/v1/drivers` | Driver info per session |
| `/v1/intervals` | Gap to leader and interval between cars |
| `/v1/laps` | Lap timing data with sector times and speeds |
| `/v1/location` | Car GPS coordinates (x, y, z) |
| `/v1/meetings` | Grand Prix meeting info |
| `/v1/overtakes` | On-track overtake events |
| `/v1/pit` | Pit stop data |
| `/v1/position` | Race position per driver |
| `/v1/race_control` | Race control messages (flags, safety car, DRS) |
| `/v1/sessions` | Session info (Practice, Qualifying, Race) |
| `/v1/stints` | Tyre stint information |
| `/v1/team_radio` | Team radio recording URLs |
| `/v1/weather` | Weather data at the circuit |
| `/v1/championship_drivers` | Drivers championship standings snapshots |
| `/v1/championship_teams` | Constructors championship standings snapshots |

## Swagger UI

```bash
open http://localhost:9000/swagger-ui.html
```

## Rate Limiting

Requests to `/v1/*` are rate-limited per client IP: **30 requests per 10 seconds**. Exceeding this returns HTTP `429 Too Many Requests` with a `X-Rate-Limit-Retry-After-Seconds` header.

## Optional Services

### F1 Scraping (meetings + sessions from api.formula1.com)

```bash
F1_OFFICIAL_API_KEY=your_key SCRAPING_ENABLED=true mvn spring-boot:run
```

Runs hourly (`@Scheduled`) and upserts into MongoDB `meetings` and `sessions` collections.

### Live Timing Ingestor

```bash
LIVETIMING_ENABLED=true mvn spring-boot:run
```

Connects to `wss://livetiming.formula1.com/signalr`, subscribes to all topics, and streams data into MongoDB. Only useful during active sessions.

## Project Structure

```
src/main/java/com/openf1/
├── OpenF1Application.java
├── config/             # CORS, WebClient, Caffeine cache, MongoDB, rate limiting
├── controller/         # QueryController — all /v1/{collection} endpoints
├── service/            # ProxyService, LatestKeyService, CsvService
├── model/
│   ├── dto/            # Java Records for Swagger schema documentation
│   ├── ComparisonOperator.java
│   └── QueryParam.java
├── util/               # QueryParamParser
├── scraping/           # F1OfficialApiClient, F1ScrapingScheduler, MongoDB documents
└── livetiming/         # LiveTimingClient, MessageProcessor, collection processors
```

## Tech Stack

- **Spring Boot 3.3** / **Spring WebFlux** (reactive, Netty)
- **Spring Data MongoDB Reactive**
- **Caffeine** cache (3s TTL)
- **Bucket4j** rate limiting
- **SpringDoc OpenAPI 2.x** (Swagger UI)
- **Jackson** / Java Records for DTOs

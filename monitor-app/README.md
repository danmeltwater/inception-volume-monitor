# monitor-app

Spring Boot entry point. Wires the five feature modules together and ships the
externalised configuration.

## Responsibilities

- `MonitorApplication` — `@SpringBootApplication`, enables scheduling and
  imports the per-module auto-configurations (`Core/Collector/Api/Alerts/Mcp`).
- `application.yml` — the single source of truth for runtime config.
- `logback-spring.xml` — structured JSON logs via logstash-logback-encoder.
- Produces the executable `inception-volume-monitor-*.jar` fat-jar consumed by
  the Dockerfile.

## Ports

| Port  | Purpose                                                          |
|-------|------------------------------------------------------------------|
| 8080  | REST API (`/api/v1/**`), MCP SSE (`/sse`), Swagger UI            |
| 8081  | Reserved / documented for MCP isolation (not bound in the default WebMVC starter) |
| 8082  | Actuator: `/actuator/health`, `/actuator/prometheus`, `/actuator/info` |

## Required env

| Variable                  | Purpose                                                 |
|---------------------------|---------------------------------------------------------|
| `MELTWATER_API_KEY`       | Apikey query param for the Meltwater Search API         |
| `SPRING_DATASOURCE_URL`   | e.g. `jdbc:postgresql://postgres:5432/inception`        |
| `SPRING_DATASOURCE_USERNAME` |                                                      |
| `SPRING_DATASOURCE_PASSWORD` |                                                      |
| `INCEPTION_ALERTS_SLACK_WEBHOOK_URL` | optional, enables Slack dispatcher            |
| `INCEPTION_ALERTS_WEBHOOK_URL`       | optional, enables generic webhook dispatcher  |

## Run locally

```bash
# from repo root
docker compose up --build
```

or directly:

```bash
export JAVA_HOME=/path/to/jdk-25
export MELTWATER_API_KEY=...
mvn -pl monitor-app -am spring-boot:run
```

## Integration test

`MonitorApplicationIT` spins up:

- Postgres 16 via Testcontainers
- WireMock stubbing `mi.content.fairhair.ai`
  - First call returns `400` / `errorCode: 2001` (forces a split)
  - Subsequent calls return `200` with `views.docCount.totalCount=5`

…then invokes the collector and asserts that `volume_hourly` is populated and
the REST endpoints return the expected rollups. Requires a running Docker
daemon.

```bash
mvn -pl monitor-app -am verify
```

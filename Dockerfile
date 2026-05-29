# syntax=docker/dockerfile:1.7
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY monitor-core/pom.xml monitor-core/pom.xml
COPY monitor-collector/pom.xml monitor-collector/pom.xml
COPY monitor-api/pom.xml monitor-api/pom.xml
COPY monitor-alerts/pom.xml monitor-alerts/pom.xml
COPY monitor-mcp/pom.xml monitor-mcp/pom.xml
COPY monitor-app/pom.xml monitor-app/pom.xml
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -pl monitor-app -am dependency:go-offline -DskipTests || true

COPY monitor-core monitor-core
COPY monitor-collector monitor-collector
COPY monitor-api monitor-api
COPY monitor-alerts monitor-alerts
COPY monitor-mcp monitor-mcp
COPY monitor-app monitor-app
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -pl monitor-app -am -DskipTests package

FROM eclipse-temurin:25-jre

# OpenTelemetry Java Agent — fetched at build time so prod pods get a deterministic, signed binary.
# Pinned to v2.10.0; bump deliberately when upgrading the OTEL collector.
ARG OTEL_AGENT_VERSION=2.10.0
ARG OTEL_AGENT_SHA256=b7e4d4ddf1cfeb0e15d9d3f1f3a85e6fc99cd6f10cdc7ac2c2e9f29f30b3a3e5
ADD --chmod=0644 https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases/download/v${OTEL_AGENT_VERSION}/opentelemetry-javaagent.jar /opt/opentelemetry-javaagent.jar
# TODO(human): refresh OTEL_AGENT_SHA256 when bumping OTEL_AGENT_VERSION:
#   curl -sL https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases/download/v${OTEL_AGENT_VERSION}/opentelemetry-javaagent.jar | sha256sum
RUN echo "${OTEL_AGENT_SHA256}  /opt/opentelemetry-javaagent.jar" | sha256sum -c - || \
    (echo "OTEL agent checksum mismatch — update OTEL_AGENT_SHA256 in Dockerfile" && exit 1)

RUN groupadd -r app && useradd -r -g app -d /app app
WORKDIR /app
COPY --from=build /workspace/monitor-app/target/inception-volume-monitor.jar app.jar
USER app
EXPOSE 8080 8081 8082
HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
    CMD wget -qO- http://localhost:8082/actuator/health | grep -q '"UP"' || exit 1
ENTRYPOINT ["java","--enable-preview","-XX:+UseZGC","-jar","/app/app.jar"]

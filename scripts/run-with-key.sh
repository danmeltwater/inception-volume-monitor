#!/usr/bin/env bash
# Restart the dev instance with a real Meltwater API key and run a youtube backfill.
# Usage: ./scripts/run-with-key.sh <MELTWATER_API_KEY> [HOURS_BACK]
set -euo pipefail

KEY="${1:?Usage: $0 <MELTWATER_API_KEY> [HOURS_BACK=24]}"
HOURS_BACK="${2:-24}"

JAR=/Users/dan.hughes/repositories/inception-volume-monitor/monitor-app/target/inception-volume-monitor.jar
export JAVA_HOME=/opt/homebrew/Cellar/openjdk/25.0.1/libexec/openjdk.jdk/Contents/Home
export PATH="$JAVA_HOME/bin:$PATH"

echo "==> Stopping anything on :18080 / :18082"
for p in 18080 18082; do
  pid=$(lsof -nP -iTCP:$p -sTCP:LISTEN -t 2>/dev/null || true)
  [ -n "$pid" ] && kill "$pid" || true
done
sleep 2

echo "==> Ensuring Postgres is up on :55432"
( cd /Users/dan.hughes/repositories/inception-volume-monitor && docker compose up -d postgres >/dev/null )

echo "==> Starting app with provided key"
export POSTGRES_URL=jdbc:postgresql://localhost:55432/inception
export POSTGRES_USER=inception
export POSTGRES_PASSWORD=inception
export MELTWATER_API_KEY="$KEY"
nohup java --enable-preview -jar "$JAR" \
  --server.port=18080 --management.server.port=18082 \
  > /tmp/ivm.log 2>&1 &
echo "==> PID $! ; logs: /tmp/ivm.log"

echo "==> Waiting for /actuator/health"
for i in $(seq 1 30); do
  if curl -sf http://localhost:18082/actuator/health >/dev/null; then echo "UP"; break; fi
  sleep 2
done

FROM=$(date -u -v-${HOURS_BACK}H '+%Y-%m-%dT%H:00:00Z')
TO=$(date -u '+%Y-%m-%dT%H:00:00Z')
echo "==> Backfill ${FROM} → ${TO}"
curl -s -X POST "http://localhost:18080/api/v1/backfill?from=${FROM}&to=${TO}"; echo

echo "==> Sleeping 60s for async collector to drain"
sleep 60

echo
echo "==> Rows landed for youtube"
PGPASSWORD=inception psql -h localhost -p 55432 -U inception -d inception -c \
  "select provider, media_type, hour_bucket, doc_count from volume_hourly where provider='youtube' order by hour_bucket desc limit 24;"

echo
echo "==> /api/v1/volumes (youtube, hour granularity, last ${HOURS_BACK}h)"
curl -s "http://localhost:18080/api/v1/volumes?provider=youtube&from=${FROM}&to=${TO}&granularity=hour" | python3 -m json.tool

echo
echo "==> /api/v1/volumes/delta (youtube, 24h, vs previous)"
curl -s "http://localhost:18080/api/v1/volumes/delta?provider=youtube&window=24h&compareTo=previous" | python3 -m json.tool

echo
echo "==> Top drops"
curl -s "http://localhost:18080/api/v1/volumes/top-drops?window=24h&limit=10" | python3 -m json.tool

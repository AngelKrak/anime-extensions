#!/usr/bin/env bash
# Builds the given Gradle tasks. A broken extension doesn't stop the others, and the build runs again
# only when a download failed: Maven Central answers 429 to the many requests of a large build.
set -uo pipefail

MIRROR_SCRIPT="$(dirname "$0")/maven-mirror.init.gradle.kts"
ATTEMPTS=4
DELAY=60
NETWORK_ERROR='Received status code (429|5[0-9]{2})|Could not (GET|HEAD) |Read timed out|[Cc]onnect(ion)? (timed out|reset|refused)|UnknownHostException|was not found in any of the following sources|Remote host terminated the handshake'

log=$(mktemp)
for ((attempt = 1; ; attempt++)); do
  ./gradlew --init-script "$MIRROR_SCRIPT" --continue "$@" 2>&1 | tee "$log"
  status=${PIPESTATUS[0]}
  if ((status == 0 || attempt == ATTEMPTS)) || ! grep -qE "$NETWORK_ERROR" "$log"; then
    break
  fi
  # The chunks build at the same time: spread them out instead of retrying all at once.
  wait_time=$((DELAY * attempt + RANDOM % 30))
  echo "A download failed, retrying in ${wait_time}s (attempt $attempt/$ATTEMPTS)"
  sleep "$wait_time"
done

grep -oE '^> Task :src:[a-z0-9:]+:[A-Za-z]+ FAILED' "$log" | sort -u | while read -r _ _ task _; do
  echo "::error::$task failed"
done
exit "$status"

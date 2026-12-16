#!/usr/bin/env bash
# Runs a command again when it fails, waiting longer each time. For pushes to other hosts, which
# answer 5xx now and then.
set -u

ATTEMPTS=5
DELAY=20

for ((attempt = 1; ; attempt++)); do
  "$@" && exit 0
  status=$?
  if ((attempt == ATTEMPTS)); then
    echo "::error::Failed after $ATTEMPTS attempts"
    exit "$status"
  fi
  echo "Attempt $attempt/$ATTEMPTS failed, retrying in $((DELAY * attempt))s"
  sleep $((DELAY * attempt))
done

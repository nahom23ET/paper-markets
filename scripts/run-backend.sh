#!/usr/bin/env bash
# Runs the packaged backend against the Compose database, with the password from .env.
set -euo pipefail
cd "$(dirname "$0")/.."
set -a
. ./.env
set +a
export DATABASE_PASSWORD="$POSTGRES_PASSWORD"
# Windows locks a running jar, so run a copy and keep builds working.
mkdir -p backend/target/run
cp backend/target/backend.jar backend/target/run/backend.jar
exec java -jar backend/target/run/backend.jar "$@"

#!/usr/bin/env bash
# Runs the packaged backend against the Compose database, with the password from .env.
set -euo pipefail
cd "$(dirname "$0")/.."
set -a
. ./.env
set +a
export DATABASE_PASSWORD="$POSTGRES_PASSWORD"
exec java -jar backend/target/backend.jar "$@"

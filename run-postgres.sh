#!/bin/sh
# Starts TorqueBook on PostgreSQL (the "postgres" profile). Settings come from .env.
# The PostgreSQL server must be running first:  docker compose up -d db
set -e
cd "$(dirname "$0")"
if [ ! -f .env ]; then
    echo "No .env file. Copy .env.example to .env and fill it in, then run this again." >&2
    exit 1
fi
set -a
. ./.env
set +a
if [ -z "$TORQUEBOOK_DB_PASSWORD" ]; then
    echo "TORQUEBOOK_DB_PASSWORD is empty in .env. Choose a database password first." >&2
    exit 1
fi
# An empty value in .env would override the built-in default with nothing, so drop empties.
[ -z "$TORQUEBOOK_DB_URL" ] && unset TORQUEBOOK_DB_URL
[ -z "$TORQUEBOOK_DB_USERNAME" ] && unset TORQUEBOOK_DB_USERNAME
exec ./mvnw spring-boot:run -Dspring-boot.run.profiles=postgres

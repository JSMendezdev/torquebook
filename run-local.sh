#!/bin/sh
# Starts TorqueBook with data that survives a restart (the "local" profile).
# Settings come from the .env file; see .env.example.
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
PROFILES=local
# Empty values in .env would override built-in defaults with nothing, so drop them.
[ -z "$TORQUEBOOK_BACKUP_FOLDER" ] && unset TORQUEBOOK_BACKUP_FOLDER
if [ "$TORQUEBOOK_HTTPS" = "true" ]; then
    PROFILES=local,https
fi
exec ./mvnw spring-boot:run -Dspring-boot.run.profiles=$PROFILES

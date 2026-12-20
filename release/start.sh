#!/bin/sh
# Starts TorqueBook from the packaged program (torquebook.jar). Needs Java 25 and nothing else:
# no source code and no Maven.
#
#   ./start.sh             your own data in a file next to this script (survives a restart)
#   ./start.sh postgres    your own data on a PostgreSQL server
#   ./start.sh demo        the fictional demo, nothing is saved (LOCAL DEMO ONLY)
#   ./start.sh demo collision | ./start.sh demo telecom     the other two demo businesses
#
# Settings come from the .env file next to this script; see .env.example and INSTALL.md.
set -e
cd "$(dirname "$0")"
MODE="${1:-local}"

if ! command -v java >/dev/null 2>&1; then
    echo "Java was not found. Install Java 25 (for example Eclipse Temurin 25) first." >&2
    exit 1
fi

if [ "$MODE" = "demo" ]; then
    SCENARIO="${2:-auto-shop}"
    case "$SCENARIO" in
        auto-shop|collision|telecom) ;;
        *) echo "Unknown demo '$SCENARIO'. Choose one of: auto-shop, collision, telecom." >&2; exit 1 ;;
    esac
    exec java -jar torquebook.jar --spring.profiles.active=dev --torquebook.demo.scenario="$SCENARIO"
fi

case "$MODE" in
    local|postgres) ;;
    *) echo "Unknown mode '$MODE'. Use: ./start.sh, ./start.sh postgres or ./start.sh demo." >&2; exit 1 ;;
esac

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
[ -z "$TORQUEBOOK_BACKUP_FOLDER" ] && unset TORQUEBOOK_BACKUP_FOLDER
PROFILES="$MODE"
if [ "$TORQUEBOOK_HTTPS" = "true" ]; then
    PROFILES="$MODE,https"
fi
exec java -jar torquebook.jar --spring.profiles.active="$PROFILES"

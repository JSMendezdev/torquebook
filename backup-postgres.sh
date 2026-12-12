#!/bin/sh
# Writes one backup of the PostgreSQL database that docker-compose.yml runs, into
# backups/torquebook-pg-<date>-<time>.sql.gz (git-ignored). Run it whenever you want a copy,
# or from a scheduler (cron / launchd). Old files are not deleted: remove them yourself.
#
# To restore into an EMPTY database:
#   gunzip -c backups/<file>.sql.gz | docker compose exec -T db psql -U torquebook -d torquebook
set -e
cd "$(dirname "$0")"
# A dump holds every row, password hashes included: only you may read the folder and its files.
umask 077
mkdir -p backups
chmod 700 backups
FILE="backups/torquebook-pg-$(date +%Y%m%d-%H%M%S).sql.gz"
# pg_dump runs inside the container, where the local connection needs no password.
docker compose exec -T db pg_dump -U torquebook -d torquebook | gzip > "$FILE.part"
if [ ! -s "$FILE.part" ] || [ "$(gunzip -c "$FILE.part" | head -c 20 | wc -c)" -eq 0 ]; then
    rm -f "$FILE.part"
    echo "BACKUP FAILED: nothing was written. Is the database running (docker compose up -d db)?" >&2
    exit 1
fi
mv "$FILE.part" "$FILE"
echo "Backup written: $FILE"

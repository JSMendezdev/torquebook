#!/bin/sh
# Starts the LOCAL DEMO with one of the fictional example businesses. Nothing is saved: the
# demo database lives in memory and is rebuilt at every start. Demo users and their published
# passwords are in the README; never use this on a real server.
#
#   ./run-demo.sh              the auto shop (the default)
#   ./run-demo.sh collision    a collision repair and refinish shop
#   ./run-demo.sh telecom      a telecommunications network operator
#
# Then open http://localhost:8080
set -e
cd "$(dirname "$0")"
SCENARIO="${1:-auto-shop}"
case "$SCENARIO" in
    auto-shop|collision|telecom) ;;
    *) echo "Unknown scenario '$SCENARIO'. Choose one of: auto-shop, collision, telecom." >&2; exit 1 ;;
esac
exec ./mvnw spring-boot:run -Dspring-boot.run.arguments=--torquebook.demo.scenario="$SCENARIO"

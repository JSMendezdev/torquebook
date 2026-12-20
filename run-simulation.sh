#!/bin/sh
# Shows a SIMULATED body shop in the browser: 35 machines, 20 task cards, a dozen people and
# half a year of work, ending today. LOCAL DEMO ONLY; everything in it is invented.
#
# Step 1 plays the half year (the test BodyShopSimulationTests) and saves the result in the
#        file target/simulation/shop.mv.db. It takes well under a minute.
# Step 2 starts TorqueBook on that file. Open http://localhost:8080 and log in as
#        sim.owner  with the password  sim-only-owner-pw
#        The other people (docs/SIMULATION.md lists them) have the first-login password
#        sim-only-first-login-pw  and must choose a new one, as on a real installation.
#
# The simulation is played again at every run, so nothing you change in the browser is kept.
set -e
cd "$(dirname "$0")"
./mvnw -q test -Dtest=BodyShopSimulationTests -Dsim.dir=target/simulation
echo "Simulation written. Starting TorqueBook on it: http://localhost:${SERVER_PORT:-8080}"
exec ./mvnw spring-boot:run -Dspring-boot.run.arguments="--spring.datasource.url=jdbc:h2:file:./target/simulation/shop --spring.datasource.username=sa --spring.datasource.password="

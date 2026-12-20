#!/bin/sh
# Builds the folder and the zip you hand to a shop: dist/torquebook-<version>.zip
#
# What it does, in order:
#   1. runs every test and packages the program (./mvnw clean package); a failing test stops it
#   2. lists the licences of the libraries that are inside the program (not the test-only ones)
#   3. copies the program, the start script, the settings example and the instructions together
#   4. zips the folder
#
# The dist/ folder is git-ignored: a release is built from the source, never committed.
set -e
cd "$(dirname "$0")"
VERSION="$(./mvnw -q help:evaluate -Dexpression=project.version -DforceStdout)"
OUT="dist/torquebook-$VERSION"
rm -rf "$OUT" "$OUT.zip"
mkdir -p "$OUT"

./mvnw clean package
# "excludedScopes=test" leaves out JUnit, Mockito and the other libraries used only by tests:
# they are not inside the program, so they do not belong in its notices.
./mvnw -q org.codehaus.mojo:license-maven-plugin:2.4.0:add-third-party \
    -Dlicense.excludedScopes=test \
    -Dlicense.outputDirectory="$OUT" \
    -Dlicense.thirdPartyFilename=THIRD-PARTY-NOTICES.txt
cat release/NOTICES-FOOTER.txt >> "$OUT/THIRD-PARTY-NOTICES.txt"

cp "target/torquebook-$VERSION.jar" "$OUT/torquebook.jar"
cp release/start.sh release/INSTALL.md "$OUT/"
cp .env.example make-certificate.sh docker-compose.yml backup-postgres.sh "$OUT/"
chmod +x "$OUT"/*.sh

(cd dist && zip -q -r "torquebook-$VERSION.zip" "torquebook-$VERSION")
echo "Release written: $OUT.zip"

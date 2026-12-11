#!/bin/sh
# Creates a self-signed HTTPS certificate for TorqueBook in tls/torquebook.p12 (git-ignored).
# Run it once, after setting TORQUEBOOK_KEYSTORE_PASSWORD in .env.
#
# "Self-signed" means no outside authority vouches for it, so the browser shows a warning the
# first time and you choose to continue. The connection is still encrypted. For a server other
# people reach over a network or the internet, use a certificate from a real authority instead.
set -e
cd "$(dirname "$0")"
if [ ! -f .env ]; then
    echo "No .env file. Copy .env.example to .env and fill it in, then run this again." >&2
    exit 1
fi
set -a
. ./.env
set +a
if [ -z "$TORQUEBOOK_KEYSTORE_PASSWORD" ]; then
    echo "TORQUEBOOK_KEYSTORE_PASSWORD is empty in .env. Choose a password (6 characters or more) first." >&2
    exit 1
fi
STORE="${TORQUEBOOK_KEYSTORE:-./tls/torquebook.p12}"
if [ -e "$STORE" ]; then
    echo "$STORE already exists. Delete it yourself first if you really want a new certificate." >&2
    exit 1
fi
mkdir -p "$(dirname "$STORE")"
# -storepass:env reads the password from the environment, so it never appears on the command line.
keytool -genkeypair -alias torquebook -keyalg RSA -keysize 3072 -validity 365 \
    -storetype PKCS12 -keystore "$STORE" -storepass:env TORQUEBOOK_KEYSTORE_PASSWORD \
    -dname "CN=localhost, O=TorqueBook local" -ext "SAN=dns:localhost,ip:127.0.0.1"
chmod 600 "$STORE"
echo "Created $STORE (valid 365 days). Set TORQUEBOOK_HTTPS=true in .env and start TorqueBook;"
echo "it will be at https://localhost:${TORQUEBOOK_HTTPS_PORT:-8443}"

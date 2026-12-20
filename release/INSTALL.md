# TorqueBook: install and run

TorqueBook is a maintenance management program for a small business. It runs on one computer
and you use it in a web browser.

## What you need
- **Java 25** (for example Eclipse Temurin 25). Check with `java -version`.
- macOS or Linux. (Windows has not been tested.)
- Only for the PostgreSQL option: Docker.

## Try the demo first (nothing is saved)
```
./start.sh demo
```
Open http://localhost:8080 and log in as `demo.admin` with the password `demo-only-admin-pw`.
The demo holds a fictional car repair shop and is rebuilt at every start. Two other fictional
businesses: `./start.sh demo collision` and `./start.sh demo telecom`. The demo users and their
published passwords exist only here. **Never run the demo on a computer other people can reach.**

## Your own data
1. Copy `.env.example` to `.env`.
2. In `.env` fill in:
   - `TORQUEBOOK_DB_PASSWORD`: choose it once. It is needed at every start afterwards.
   - `TORQUEBOOK_SETUP_ADMIN_USERNAME` and `TORQUEBOOK_SETUP_ADMIN_PASSWORD`: the first
     Administrator. The password is temporary (at least 10 characters, must not contain the
     username); you must change it at the first login.
   - `TORQUEBOOK_SETUP_BUSINESS_NAME`: optional, shown on the dashboard. Put a name with a
     space or an apostrophe in double quotes: `"Joe's Auto Shop"`.
3. Start it:
   ```
   ./start.sh
   ```
4. Open http://localhost:8080 and log in as that Administrator.

If it stops with "Port 8080 was already in use", another program has that port: start with
`SERVER_PORT=8081 ./start.sh` and open http://localhost:8081 instead.

Stop it with Ctrl+C. Your data is in the `data` folder next to `start.sh`. Wherever
`.env.example` says `./run-local.sh` or `./run-postgres.sh`, use `./start.sh` or
`./start.sh postgres` instead; those two names belong to the source code version.

## Backups
At every start and once a day at 12:30 a zip of the whole database is written to the
`backups` folder; the newest 14 are kept. **Copy that folder to another disk regularly**: a
backup on the same disk does not survive a broken disk.

To restore: stop TorqueBook, unzip the chosen file into `data` (replacing
`torquebook.mv.db`), start again.

## PostgreSQL instead of the data file (for more than a few people)
1. Fill in `.env` as above.
2. `docker compose up -d db`
3. `./start.sh postgres`
4. Back up with `./backup-postgres.sh` whenever you want a copy (it is not automatic).

## HTTPS (needed as soon as another computer connects)
1. Put a `TORQUEBOOK_KEYSTORE_PASSWORD` in `.env`.
2. `./make-certificate.sh` (once).
3. Set `TORQUEBOOK_HTTPS=true` in `.env` and start again.

The address becomes https://localhost:8443. The browser warns once, because the certificate
is made on this computer and no outside authority vouches for it. The connection is still
encrypted. For a server reached over the internet, use a certificate from a real authority.

## What this release does not do
- It is not set up for a server on the open internet (no real certificate, no monitoring).
- No e-mail: an Administrator resets passwords by hand, and there are no reminders.
- No export of the history to a spreadsheet or PDF.
- One business per installation.

## Licences of the libraries inside
See `THIRD-PARTY-NOTICES.txt`.

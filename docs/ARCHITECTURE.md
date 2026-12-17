# Site Diary Architecture

## Repository layout

- `android/` — Android application source, local database, UI, and synchronization client.
- `server/` — FastAPI backend, authentication, synchronization APIs, and static web UI.
- `docs/` — project architecture, API, and database notes.

## Runtime model

The Android application is offline-first and stores working data locally. The server provides authenticated synchronization and serves the read-only browser interface. The web interface is delivered by the backend from `server/app/static/`.

## Data safety

Do not delete the Android application data when resetting a server. Do not remove the persistent Docker data volume unless intentionally performing a destructive server reset. Keep secrets and live database files out of Git.

## Verification

Run Android builds with the Gradle wrapper from `android/`. Validate the backend in the server environment and test synchronization against a non-production database before deploying changes.

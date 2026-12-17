# Site Diary Sync Server (integrated client API)

Single-node FastAPI + SQLite synchronization service for the Site Diary Android client.

## Start
1. Copy `.env.example` to `.env`.
2. Set a strong admin password (12+ characters) and session secret (32+ random characters).
3. `docker compose up -d --build`
4. Put it behind HTTPS and open `https://your-host/` for the Sync Hub.

Startup fails if credentials are missing or weak. There is no default password.

## Features
- Argon2 password hashing, HTTP Basic API auth, signed HttpOnly web session cookies.
- Per-user versioned records, base-revision conflict detection, conflict log and cursor-based change feed.
- Idempotent batch push (`Idempotency-Key`).
- Content-addressed attachment upload (SHA-256 deduplication) and authenticated download.
- Device status, activity, record counts and conflict monitoring in the web dashboard.
- `/health` readiness probe does not reveal sensitive settings.

## Environment variables

| Variable | Default | Purpose |
|---|---:|---|
| `PORT` | 8080 (Compose publish) | Host port |
| `ADMIN_USERNAME` | required | Initial administrator |
| `ADMIN_PASSWORD` | required, 12+ chars | Initial administrator password |
| `SESSION_SECRET` | required, 32+ chars | Cookie signing secret |
| `SESSION_HOURS` | 168 | Web session / API token lifetime |
| `DATA_DIR` | `/data` | SQLite and attachment storage |
| `DATABASE_PATH` | `/data/sync.sqlite3` | SQLite database path |
| `MAX_ATTACHMENT_MB` | 100 | Upload size limit |

## Android connection
In Site Diary > More & Settings > Sync Hub, enter the HTTPS server URL, username and password, then choose Sync now. The client stores credentials using Android EncryptedSharedPreferences and schedules periodic WorkManager sync when a network is available.

The client sends local records by stable ID, collection, base server revision and JSON payload. The server increments revisions and appends a global per-user change cursor. Clients save the cursor only after each page is applied. Stale base revisions are logged and returned as conflicts; the local app preserves its unsynced copy rather than overwriting it.

Supported collections: projects, suppliers, resource_categories, resource_catalog, journal_entries, resource_records, journal_attachments.

Attachment file bytes are uploaded to `/api/attachments` and downloaded through `/api/attachments/{blob_id}`. The record payload carries the blob reference while local Android rows retain a device-local FileProvider URI.

## API
- `POST /api/sync/push` — `Idempotency-Key` required.
- `GET /api/sync/pull?cursor=0&limit=500&device_id=...`
- `POST /api/attachments` — multipart field `file`.
- `GET /api/attachments/{blob_id}`
- `GET /api/sync/status`
- `GET /health`

API clients use HTTP Basic over HTTPS. The web UI uses a signed HttpOnly session cookie. The `/health` route is intentionally unauthenticated and returns only service readiness.


## Security / operations
- Use HTTPS through Traefik, Caddy or nginx. Do not expose Basic authentication over public plain HTTP.
- Protect `.env` and Docker volumes. Change credentials deliberately; the initial admin is seeded once and environment password changes do not overwrite an existing password hash.
- SQLite is for a single server instance; do not run multiple replicas against the same database.
- There is no multi-role user management, self-service password rotation or remote device revocation in this release.

## Fresh server setup (preserve Android data)

The Android database is the source for the initial import. A fresh server must use a new/empty `site_diary_data` volume, while the Android app must remain installed with its existing app data intact.

To reset **only the server database and attachment store**:

1. From this `server` directory, stop the stack:

   ```bash
   docker compose down
   ```

2. Find the exact data volume name (Compose normally prefixes it with the project/directory name):

   ```bash
   docker volume ls --filter name=site_diary_data
   ```

3. Remove only the volume whose name ends in `_site_diary_data` (or is exactly `site_diary_data`):

   ```bash
   docker volume rm <exact_site_diary_data_volume_name>
   ```

4. Rebuild and start the updated server:

   ```bash
   docker compose up -d --build
   ```

This permanently removes the server's synced records and attachment blobs. There is no server-side backup volume or automatic server backup. The Android app's local database is unaffected.

After the server is healthy, open Android **Settings → Synchronization → Sync now**. The app detects the new server identity and performs a one-time import of all local projects, suppliers, categories, resource catalog entries, journals, resource records and attachments. The server inserts missing record IDs and skips identical IDs already imported. Existing server records with the same ID but different content are preserved and reported as conflicts rather than overwritten. Once the initial import completes, normal incremental sync resumes automatically.

Keep the Android app installed and do not clear its storage or reinstall it before the initial import has completed and the web viewer shows the expected records.
\n## Server-side backups\n\nServer-side automatic and manual backup features are intentionally not included. The server stores only its live SQLite database and attachment blobs in the `site_diary_data` volume. Keep the Android device's local data intact until the initial import has been verified.\n
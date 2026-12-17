# Site Diary — Offline-first Android + self-hosted Sync Hub

This source package includes the Android application and a Docker-deployable synchronization server with a browser Sync Hub.

## Android
- Local SQLite remains the UI's source of truth and the app remains usable offline.
- Sync and local backup controls are grouped under More & Settings → Sync & Local Backup.
- Credentials are stored using Android EncryptedSharedPreferences.
- WorkManager schedules periodic synchronization when a network is available.
- Local backups can be scheduled every 1, 6, 12 or 24 hours, with a configurable retention count (3–30 archives). Automatic archives are stored in the app-private `files/local_backups` directory; export a ZIP elsewhere for protection against app-data loss or uninstall.
- Stable IDs are synchronized for projects, suppliers, resource categories/catalog, journals, resources and attachment metadata.
- Journal/resource deletions are represented as tombstones so deletes can propagate.
- Attachment bytes are uploaded and downloaded separately; SHA-256 deduplication avoids repeated server-side blob storage.
- A stale base revision is recorded as a conflict. The app preserves the local copy and lets the user explicitly choose “Keep this device's version”, then retry.

## Server
See `server/README.md`. The server uses FastAPI, SQLite, Argon2, signed web sessions, Basic API authentication, cursor-based change feeds, attachment blob storage, and a responsive Sync Status dashboard. Server-side backups are intentionally disabled; Android local backup remains available.

## Deploy
```sh
cd server
cp .env.example .env
# edit .env and set long random credentials/secrets
docker compose up -d --build
```
Place it behind HTTPS before connecting Android devices. Open the server URL in a browser and sign in with the initial admin credentials.

## Android build
Open `android/` in Android Studio and let Gradle sync. Build the debug APK from Android Studio or:
```powershell
cd android
.\gradlew.bat assembleDebug
```

## Important notes
- This is a single-server SQLite deployment. Do not run multiple replicas against one database.
- The server's admin account is seeded on first startup. Changing `.env` later does not rotate an existing password hash.
- Conflict resolution is explicit and currently offers a local-wins action; a full field-level merge editor is not included.
- The Android app should be tested with two fresh device installs and a backup/restore drill before production use. Build and device-level verification are not claimed by this source package.


### Scheduled local backup location

In **More & Settings → Sync & Local Backup**, use **Choose backup folder** to select a persistent Android document-provider folder (for example Documents or an SD card). Android grants the app persistent read/write access to that folder. Scheduled ZIP backups are written there and retention removes the oldest Site Diary ZIP backups in that selected folder until the configured keep count is met. If the folder is moved, deleted, or its permission is revoked, select a folder again. Until a folder is selected, scheduled backups use the app-private `files/local_backups` directory.

## Phase 1 UI refresh

The Phase 1 polish keeps the existing data and sync architecture intact and updates the Android presentation layer:
- Five primary destinations: Home, Diary, Resources, Reports and More.
- Search remains available from the app bar rather than occupying a permanent bottom-navigation slot.
- Bottom navigation and the expanded-layout navigation rail use the same destination structure.
- The home date selector provides a direct return-to-today action when viewing another date.
- Dashboard metrics use consistent labels and quieter surface treatments; the expense summary remains the primary visual metric.
- Existing fixed sage/stone light and dark palettes, typography and component shapes are retained as the app-wide design system.

Build verification: attempted `./gradlew assembleDebug`; the environment could not resolve `services.gradle.org` to download the configured Gradle distribution, so a successful APK build is not claimed. Re-run the build in Android Studio or a network-enabled environment.

## Phase 3 – Resource intelligence

Phase 3 adds project-scoped resource analytics while keeping resource identity independent of category. A resource is identified by project + resource name; units remain separate in consumption totals. Category is retained as an attribute of each journal resource entry for optional financial classification.

Implemented in this phase:
- Inclusive custom date-range filtering for resource, category and supplier analytics, with All time and Last 30 days shortcuts.
- Resource consumption and spend aggregation by resource + unit.
- Monthly quantity/spend trend inside each resource detail view.
- Supplier expenditure ranking with resource count, record count and last-used date.
- Supplier-level breakdown and journal history in resource detail.
- PDF summary aggregation by resource + unit across categories, so category changes do not split a resource's identity in summary reporting.
- Existing journal-level PDF/XLSX exports remain available with category retained on each individual entry.

Date range inputs use `YYYY-MM-DD`. Start and end dates are inclusive. The Android build should be run with the Gradle wrapper in Android Studio or an environment with the configured Gradle distribution available.

## Supplier summary update

The Resources report now presents a supplier summary rather than ranking suppliers by expenditure. Each supplier card lists the materials/resources supplied, aggregated quantity and unit, and record count. A material's purchase amount is displayed only when at least one linked resource entry has an amount recorded; missing amounts are not shown as zero. The PDF report uses the same supplier → material breakdown. Supplier summaries respect the active project and selected date range.

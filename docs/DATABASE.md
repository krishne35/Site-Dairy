# Database Notes

The server database configuration and persistence behavior are implemented in `server/app/config.py`, `server/app/main.py`, and `server/docker-compose.yml`.

The Android local database schema is defined in:

`android/app/src/main/java/com/sitediary/app/data/SiteDatabase.kt`

Treat the Android database and server schema as coordinated contracts. Any schema change must account for existing installations, migrations, synchronization identifiers, relationships, and deleted-record handling. Never reset production data as part of an ordinary code update.

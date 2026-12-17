# API Notes

The FastAPI application is implemented in `server/app/main.py`. This document intentionally points to the implementation as the authoritative API contract; inspect its route definitions and request/response models before changing clients.

The Android synchronization client is in:

`android/app/src/main/java/com/sitediary/app/sync/SyncClient.kt`

When changing an endpoint, update and test both the Android client and server implementation. Preserve authentication requirements and existing record identifiers.

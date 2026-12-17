# Site Diary (Android)

Offline-first construction and field site diary application built with Kotlin, Jetpack Compose, and Material Design 3.

## Features

- **Home (Daily Overview)**: Date selector with quick return-to-today, daily expense summary, journal & resource metrics, daily journal list, and resource totals with source-journal drilldown.
- **Daily Journal**: Create, edit, duplicate, and delete (with undo) daily site journals; automatic draft recovery; camera/gallery/PDF site attachments with full-screen pinch-zoom and PDF preview; collapsible resource lines with category, resource, unit, and supplier autocomplete; built-in math expression evaluation for purchase amounts; and one-tap copy of previous resources.
- **Resources Analytics**: Project-scoped resource consumption and spend aggregation with custom inclusive date-range filtering, category breakdown, supplier summary, and per-resource monthly trends and supplier history.
- **Reports & Exports**: Weekly Monday–Sunday purchase and resource totals with native PDF and OOXML `.xlsx` workbook exports over custom date ranges.
- **Intelligent Search**: Multi-project search across materials, suppliers, categories, journal notes, and natural date ranges (`dd-MM-yy to dd-MM-yy`).
- **Settings, Backup & Sync**: Adaptive/light/dark themes and outdoor high-visibility mode, multi-project management (create/edit/archive/restore/delete), supplier contact directory, local ZIP backup/restore with scheduled DocumentFile folder backups, and encrypted HTTPS sync client with conflict resolution.

## Build

```sh
./gradlew assembleDebug
```

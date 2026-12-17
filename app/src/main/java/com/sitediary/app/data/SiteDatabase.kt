package com.sitediary.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

data class SiteJournal(val id: String, val projectId: String, val date: String, val description: String, val resourceCount: Int)
data class SiteResource(val id: String, val category: String, val name: String, val quantity: Double, val unit: String, val supplier: String, val amount: Double?, val receiptUri: String?)
data class SiteResourceDraft(val category: String, val name: String, val quantity: Double, val unit: String, val supplier: String, val amount: Double?, val receiptUri: String? = null)
data class SiteSearchResult(val resourceId: String, val journalId: String, val date: String, val description: String, val category: String, val resourceName: String, val quantity: Double, val unit: String, val supplier: String, val amount: Double?, val receiptUri: String?, val projectId: String, val projectName: String)

data class SupplierDirectoryEntry(val name: String, val phone: String, val notes: String, val materialCount: Int, val lastUsed: String, val materials: String)
data class ResourceAggregate(val name: String, val unit: String, val quantity: Double, val amount: Double, val recordCount: Int, val lastUsed: String)
data class CategoryAggregate(val category: String, val quantity: Double, val amount: Double, val recordCount: Int)
data class ResourceSupplierAggregate(val supplier: String, val quantity: Double, val amount: Double, val recordCount: Int, val lastUsed: String)
data class SupplierAggregate(val supplier: String, val amount: Double, val quantity: Double, val recordCount: Int, val resourceCount: Int, val lastUsed: String)
data class SupplierMaterialAggregate(val supplier: String, val resourceName: String, val unit: String, val quantity: Double, val amount: Double?, val amountRecordCount: Int, val recordCount: Int)
data class ResourceTrend(val period: String, val quantity: Double, val amount: Double, val recordCount: Int)

data class SiteProject(
    val id: String,
    val name: String,
    val description: String,
    val location: String,
    val createdAt: Long,
    val archived: Boolean
)

/** Local-first database. Every journal/resource query is scoped to a project. */
class SiteDatabase(context: Context) : SQLiteOpenHelper(context, "site_diary.db", null, 6) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE projects(id TEXT PRIMARY KEY, name TEXT NOT NULL, created_at INTEGER NOT NULL, description TEXT NOT NULL DEFAULT '', location TEXT NOT NULL DEFAULT '', archived INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE journal_entries(id TEXT PRIMARY KEY, project_id TEXT NOT NULL, entry_date TEXT NOT NULL, description TEXT NOT NULL, created_at INTEGER NOT NULL, revision INTEGER NOT NULL DEFAULT 1, sync_state TEXT NOT NULL DEFAULT 'PENDING')")
        db.execSQL("CREATE TABLE resource_records(id TEXT PRIMARY KEY, entry_id TEXT NOT NULL, category TEXT NOT NULL, resource_name TEXT NOT NULL, quantity REAL NOT NULL, unit TEXT NOT NULL, supplier TEXT, amount REAL, receipt_uri TEXT, created_at INTEGER NOT NULL, revision INTEGER NOT NULL DEFAULT 1, sync_state TEXT NOT NULL DEFAULT 'PENDING')")
        db.execSQL("CREATE TABLE suppliers(id TEXT PRIMARY KEY, name TEXT NOT NULL UNIQUE, phone TEXT, notes TEXT)")
        db.execSQL("CREATE TABLE resource_categories(id TEXT PRIMARY KEY, project_id TEXT NOT NULL, name TEXT NOT NULL COLLATE NOCASE, created_at INTEGER NOT NULL, UNIQUE(project_id,name))")
        db.execSQL("CREATE TABLE resource_catalog(id TEXT PRIMARY KEY, project_id TEXT NOT NULL, category TEXT NOT NULL COLLATE NOCASE, name TEXT NOT NULL COLLATE NOCASE, default_unit TEXT NOT NULL DEFAULT '', created_at INTEGER NOT NULL, UNIQUE(project_id,category,name))")
        db.execSQL("CREATE TABLE resources_master(id TEXT PRIMARY KEY, project_id TEXT NOT NULL, name TEXT NOT NULL COLLATE NOCASE, default_unit TEXT NOT NULL DEFAULT '', created_at INTEGER NOT NULL, UNIQUE(project_id,name))")
        db.execSQL("CREATE INDEX idx_resources_master_project_name ON resources_master(project_id,name)")
        db.execSQL("CREATE TABLE journal_attachments(id TEXT PRIMARY KEY, entry_id TEXT NOT NULL, display_name TEXT NOT NULL, mime_type TEXT NOT NULL, uri TEXT NOT NULL, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_entries_project_date ON journal_entries(project_id, entry_date)")
        db.execSQL("CREATE INDEX idx_resources_entry ON resource_records(entry_id)")
        db.execSQL("CREATE INDEX idx_resources_name ON resource_records(resource_name)")
        db.execSQL("CREATE INDEX idx_attachments_entry ON journal_attachments(entry_id)")
        db.execSQL("CREATE TABLE deleted_journals(id TEXT PRIMARY KEY, project_id TEXT NOT NULL, entry_date TEXT NOT NULL, description TEXT NOT NULL, created_at INTEGER NOT NULL, revision INTEGER NOT NULL, sync_state TEXT NOT NULL, deleted_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE deleted_resources(id TEXT PRIMARY KEY, entry_id TEXT NOT NULL, category TEXT NOT NULL, resource_name TEXT NOT NULL, quantity REAL NOT NULL, unit TEXT NOT NULL, supplier TEXT, amount REAL, receipt_uri TEXT, created_at INTEGER NOT NULL, revision INTEGER NOT NULL, sync_state TEXT NOT NULL)")
        db.execSQL("CREATE TABLE deleted_attachments(id TEXT PRIMARY KEY, entry_id TEXT NOT NULL, display_name TEXT NOT NULL, mime_type TEXT NOT NULL, uri TEXT NOT NULL, created_at INTEGER NOT NULL)")
        insertDefaultProject(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE projects ADD COLUMN description TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE projects ADD COLUMN location TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE projects ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 3) {
            db.execSQL("CREATE TABLE resource_categories(id TEXT PRIMARY KEY, project_id TEXT NOT NULL, name TEXT NOT NULL COLLATE NOCASE, created_at INTEGER NOT NULL, UNIQUE(project_id,name))")
            db.execSQL("CREATE TABLE resource_catalog(id TEXT PRIMARY KEY, project_id TEXT NOT NULL, category TEXT NOT NULL COLLATE NOCASE, name TEXT NOT NULL COLLATE NOCASE, default_unit TEXT NOT NULL DEFAULT '', created_at INTEGER NOT NULL, UNIQUE(project_id,category,name))")
            db.execSQL("INSERT OR IGNORE INTO resource_categories(id,project_id,name,created_at) SELECT lower(hex(randomblob(16))), e.project_id, r.category, MIN(r.created_at) FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id GROUP BY e.project_id,r.category")
            db.execSQL("INSERT OR IGNORE INTO resource_catalog(id,project_id,category,name,default_unit,created_at) SELECT lower(hex(randomblob(16))), e.project_id, r.category, r.resource_name, r.unit, MAX(r.created_at) FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id GROUP BY e.project_id,r.category,r.resource_name")
        }
        if (oldVersion < 4) {
            db.execSQL("CREATE TABLE journal_attachments(id TEXT PRIMARY KEY, entry_id TEXT NOT NULL, display_name TEXT NOT NULL, mime_type TEXT NOT NULL, uri TEXT NOT NULL, created_at INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX idx_attachments_entry ON journal_attachments(entry_id)")
        }
        if (oldVersion < 5) {
            db.execSQL("CREATE TABLE deleted_journals(id TEXT PRIMARY KEY, project_id TEXT NOT NULL, entry_date TEXT NOT NULL, description TEXT NOT NULL, created_at INTEGER NOT NULL, revision INTEGER NOT NULL, sync_state TEXT NOT NULL, deleted_at INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE deleted_resources(id TEXT PRIMARY KEY, entry_id TEXT NOT NULL, category TEXT NOT NULL, resource_name TEXT NOT NULL, quantity REAL NOT NULL, unit TEXT NOT NULL, supplier TEXT, amount REAL, receipt_uri TEXT, created_at INTEGER NOT NULL, revision INTEGER NOT NULL, sync_state TEXT NOT NULL)")
            db.execSQL("CREATE TABLE deleted_attachments(id TEXT PRIMARY KEY, entry_id TEXT NOT NULL, display_name TEXT NOT NULL, mime_type TEXT NOT NULL, uri TEXT NOT NULL, created_at INTEGER NOT NULL)")
        }
        if (oldVersion < 6) {
            db.execSQL("CREATE TABLE resources_master(id TEXT PRIMARY KEY, project_id TEXT NOT NULL, name TEXT NOT NULL COLLATE NOCASE, default_unit TEXT NOT NULL DEFAULT '', created_at INTEGER NOT NULL, UNIQUE(project_id,name))")
            db.execSQL("CREATE INDEX idx_resources_master_project_name ON resources_master(project_id,name)")
            // Consolidate legacy category-specific catalog entries into one project-scoped resource identity.
            db.execSQL("INSERT OR IGNORE INTO resources_master(id,project_id,name,default_unit,created_at) SELECT lower(hex(randomblob(16))),project_id,name,MAX(default_unit),MIN(created_at) FROM resource_catalog GROUP BY project_id,name COLLATE NOCASE")
            // Include historical entries even when their catalog row was missing.
            db.execSQL("INSERT OR IGNORE INTO resources_master(id,project_id,name,default_unit,created_at) SELECT lower(hex(randomblob(16))),e.project_id,r.resource_name,r.unit,MIN(r.created_at) FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id GROUP BY e.project_id,r.resource_name COLLATE NOCASE")
        }
    }

    private fun insertDefaultProject(db: SQLiteDatabase) {
        val values = ContentValues().apply {
            put("id", "default-project"); put("name", "My first project"); put("created_at", System.currentTimeMillis())
        }
        db.insertOrThrow("projects", null, values)
    }

    fun projects(includeArchived: Boolean = false): List<SiteProject> {
        val result = mutableListOf<SiteProject>()
        val sql = if (includeArchived) "SELECT id,name,description,location,created_at,archived FROM projects ORDER BY archived,name" else "SELECT id,name,description,location,created_at,archived FROM projects WHERE archived=0 ORDER BY name"
        readableDatabase.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) result += SiteProject(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4), c.getInt(5) == 1)
        }
        return result
    }

    fun createProject(name: String, description: String = "", location: String = ""): String {
        require(name.isNotBlank()) { "Project name is required" }
        val id = UUID.randomUUID().toString()
        val values = ContentValues().apply {
            put("id", id); put("name", name.trim()); put("description", description.trim())
            put("location", location.trim()); put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertOrThrow("projects", null, values)
        return id
    }

    fun updateProject(id: String, name: String, description: String, location: String) {
        require(name.isNotBlank()) { "Project name is required" }
        val values = ContentValues().apply { put("name", name.trim()); put("description", description.trim()); put("location", location.trim()) }
        writableDatabase.update("projects", values, "id=?", arrayOf(id))
    }

    fun archiveProject(id: String) {
        val count = projects().size
        require(count > 1) { "At least one active project must remain" }
        val values = ContentValues().apply { put("archived", 1) }
        writableDatabase.update("projects", values, "id=?", arrayOf(id))
    }

    fun restoreProject(id: String) {
        val values = ContentValues().apply { put("archived", 0) }
        writableDatabase.update("projects", values, "id=?", arrayOf(id))
    }

    /** Permanently removes a project and all of its journals/resources. */
    fun deleteProject(id: String) {
        require(projects().count { it.id != id && !it.archived } > 0) { "At least one active project must remain" }
        val db = writableDatabase
        db.beginTransaction()
        try {
            val entryIds = mutableListOf<String>()
            db.rawQuery("SELECT id FROM journal_entries WHERE project_id=?", arrayOf(id)).use { c -> while (c.moveToNext()) entryIds += c.getString(0) }
            entryIds.forEach { db.delete("resource_records", "entry_id=?", arrayOf(it)) }
            db.delete("journal_entries", "project_id=?", arrayOf(id))
            db.delete("resource_catalog", "project_id=?", arrayOf(id))
            db.delete("resources_master", "project_id=?", arrayOf(id))
            db.delete("resource_categories", "project_id=?", arrayOf(id))
            db.delete("projects", "id=?", arrayOf(id))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun categories(projectId: String, query: String = ""): List<String> {
        val result = mutableListOf<String>()
        readableDatabase.rawQuery("SELECT name FROM resource_categories WHERE project_id=? AND name LIKE ? ORDER BY name LIMIT 30", arrayOf(projectId, "%$query%")).use { c -> while (c.moveToNext()) result += c.getString(0) }
        return result
    }

    fun ensureCategory(projectId: String, name: String) {
        val clean = name.trim(); if (clean.isBlank()) return
        val values = ContentValues().apply { put("id", UUID.randomUUID().toString()); put("project_id", projectId); put("name", clean); put("created_at", System.currentTimeMillis()) }
        writableDatabase.insertWithOnConflict("resource_categories", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    /** Project-scoped resource identities. A resource is independent of its journal category. */
    fun resourceCatalog(projectId: String, query: String = ""): List<Pair<String, String>> {
        // Sync may have introduced historical records since the last local catalog update.
        writableDatabase.execSQL("INSERT OR IGNORE INTO resources_master(id,project_id,name,default_unit,created_at) SELECT lower(hex(randomblob(16))),e.project_id,r.resource_name,r.unit,MIN(r.created_at) FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id WHERE e.project_id=? GROUP BY e.project_id,r.resource_name COLLATE NOCASE", arrayOf(projectId))
        val result = mutableListOf<Pair<String, String>>()
        readableDatabase.rawQuery("SELECT name,default_unit FROM resources_master WHERE project_id=? AND name LIKE ? ORDER BY name COLLATE NOCASE LIMIT 50", arrayOf(projectId, "%$query%" )).use { c ->
            while (c.moveToNext()) result += c.getString(0) to c.getString(1)
        }
        return result
    }

    /** Ensures one resource identity per project/name; category is deliberately not part of the key. */
    fun ensureResource(projectId: String, name: String, unit: String) {
        val cleanName = name.trim(); if (cleanName.isBlank()) return
        val values = ContentValues().apply {
            put("id", UUID.randomUUID().toString()); put("project_id", projectId)
            put("name", cleanName); put("default_unit", unit.trim()); put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("resources_master", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        if (unit.isNotBlank()) {
            val update = ContentValues().apply { put("default_unit", unit.trim()) }
            writableDatabase.update("resources_master", update, "project_id=? AND name=?", arrayOf(projectId, cleanName))
        }
    }

    fun resourceSuppliers(projectId: String, resourceName: String, unit: String? = null): List<ResourceSupplierAggregate> {
        val result = mutableListOf<ResourceSupplierAggregate>()
        val unitClause = if (unit.isNullOrBlank()) "" else " AND r.unit=?"
        val args = if (unit.isNullOrBlank()) arrayOf(projectId, resourceName) else arrayOf(projectId, resourceName, unit)
        val sql = "SELECT COALESCE(NULLIF(TRIM(r.supplier),''),'Unspecified supplier'),SUM(r.quantity),COALESCE(SUM(r.amount),0),COUNT(*),MAX(e.entry_date) FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id WHERE e.project_id=? AND r.resource_name=? COLLATE NOCASE$unitClause GROUP BY COALESCE(NULLIF(TRIM(r.supplier),''),'Unspecified supplier') ORDER BY SUM(r.amount) DESC"
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) result += ResourceSupplierAggregate(c.getString(0), c.getDouble(1), c.getDouble(2), c.getInt(3), c.getString(4))
        }
        return result
    }

    /** Compatibility overload: category is intentionally ignored for resource lookup. */
    fun catalogResources(projectId: String, category: String, query: String = ""): List<Pair<String, String>> = resourceCatalog(projectId, query)

    fun ensureResource(projectId: String, category: String, name: String, unit: String) {
        ensureResource(projectId, name, unit)
        // Keep the legacy catalog populated for older clients/exports, without making it the identity source.
        val cleanName = name.trim(); if (cleanName.isBlank()) return
        val values = ContentValues().apply { put("id", UUID.randomUUID().toString()); put("project_id", projectId); put("category", category.trim()); put("name", cleanName); put("default_unit", unit.trim()); put("created_at", System.currentTimeMillis()) }
        writableDatabase.insertWithOnConflict("resource_catalog", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun journalsForDate(projectId: String, date: String): List<SiteJournal> {
        val result = mutableListOf<SiteJournal>()
        readableDatabase.rawQuery("SELECT e.id,e.project_id,e.entry_date,e.description,COUNT(r.id) FROM journal_entries e LEFT JOIN resource_records r ON r.entry_id=e.id WHERE e.project_id=? AND e.entry_date=? GROUP BY e.id ORDER BY e.created_at DESC", arrayOf(projectId,date)).use { c ->
            while (c.moveToNext()) result += SiteJournal(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getInt(4))
        }
        return result
    }

    fun journal(id: String): SiteJournal? = readableDatabase.rawQuery("SELECT id,project_id,entry_date,description,(SELECT COUNT(*) FROM resource_records WHERE entry_id=journal_entries.id) FROM journal_entries WHERE id=?", arrayOf(id)).use { c ->
        if (c.moveToFirst()) SiteJournal(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getInt(4)) else null
    }

    /** Suggestions are scoped to one or more project IDs encoded with |, or all active projects when projectId == "*". */
    fun searchSuggestions(projectId: String, query: String, filter: String = "All", limit: Int = 8): List<Pair<String, String>> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val like = "%$clean%"
        val selectedIds = projectId.split('|').filter { it.isNotBlank() && it != "*" }
        val allProjects = projectId == "*" || selectedIds.isEmpty()
        val scope = when {
            allProjects -> ""
            selectedIds.size == 1 -> "e.project_id=? AND "
            else -> "e.project_id IN (${selectedIds.joinToString(",") { "?" }}) AND "
        }
        val scopeArgs = if (allProjects) emptyList() else selectedIds
        val sql = when (filter) {
            "Supplier" -> "SELECT r.supplier, 'Supplier' AS kind, MAX(e.entry_date) AS used FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id WHERE $scope COALESCE(r.supplier,'') LIKE ? COLLATE NOCASE GROUP BY r.supplier ORDER BY used DESC LIMIT ?"
            "Material" -> "SELECT r.resource_name, 'Material' AS kind, MAX(e.entry_date) AS used FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id WHERE $scope r.resource_name LIKE ? COLLATE NOCASE GROUP BY r.resource_name ORDER BY used DESC LIMIT ?"
            "Notes" -> "SELECT e.description, 'Journal note' AS kind, MAX(e.entry_date) AS used FROM journal_entries e WHERE $scope e.description LIKE ? COLLATE NOCASE AND TRIM(e.description)<>'' GROUP BY e.description ORDER BY used DESC LIMIT ?"
            else -> "SELECT value, kind, MAX(used) AS used FROM (" +
                "SELECT r.resource_name AS value, 'Material' AS kind, e.entry_date AS used FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id WHERE ${scope}r.resource_name LIKE ? COLLATE NOCASE UNION ALL " +
                "SELECT r.supplier AS value, 'Supplier' AS kind, e.entry_date AS used FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id WHERE ${scope}COALESCE(r.supplier,'') LIKE ? COLLATE NOCASE UNION ALL " +
                "SELECT r.category AS value, 'Category' AS kind, e.entry_date AS used FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id WHERE ${scope}r.category LIKE ? COLLATE NOCASE UNION ALL " +
                "SELECT e.description AS value, 'Journal note' AS kind, e.entry_date AS used FROM journal_entries e WHERE ${scope}e.description LIKE ? COLLATE NOCASE AND TRIM(e.description)<>''" +
                ") WHERE TRIM(value)<>'' GROUP BY value,kind ORDER BY used DESC LIMIT ?"
        }
        val args = if (filter == "All") {
            buildList { repeat(4) { addAll(scopeArgs); add(like) }; add(limit.toString()) }.toTypedArray()
        } else buildList { addAll(scopeArgs); add(like); add(limit.toString()) }.toTypedArray()
        val suggestions = mutableListOf<Pair<String, String>>()
        readableDatabase.rawQuery(sql, args).use { c -> while (c.moveToNext()) suggestions += c.getString(0) to c.getString(1) }
        return suggestions
    }

    /** Searches the original keyword/filter workflow, with optional inclusive date boundaries. */
    fun intelligentSearch(projectId: String, query: String, filter: String = "All", dateFrom: String = "", dateTo: String = ""): List<SiteSearchResult> {
        val clean = query.trim()
        if (clean.isBlank() && dateFrom.isBlank() && dateTo.isBlank()) return emptyList()
        val dateRangeMatch = Regex("(?i)(\\d{2}-\\d{2}-\\d{2})\\s+to\\s+(\\d{2}-\\d{2}-\\d{2})").find(clean)
        val singleDateMatch = if (dateRangeMatch == null) Regex("(?i)(?:after\\s*)?(\\d{2}-\\d{2}-\\d{2})").find(clean) else null
        fun parseSearchDate(raw: String): String? = runCatching {
            java.text.SimpleDateFormat("dd-MM-yy", java.util.Locale.US).apply { isLenient = false }.parse(raw)
        }.getOrNull()?.let { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(it) }
        val today = java.util.Calendar.getInstance()
        fun iso(cal: java.util.Calendar) = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(cal.time)
        val phrase = Regex("(?i)\\b(today|yesterday|this week|last week|this month|last month)\\b").find(clean)
        var phraseStart: String? = null
        var phraseEnd: String? = null
        phrase?.let { match ->
            val base = (today.clone() as java.util.Calendar).apply { set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }
            when (match.value.lowercase(java.util.Locale.ROOT)) {
                "today" -> { phraseStart = iso(base); phraseEnd = phraseStart }
                "yesterday" -> { base.add(java.util.Calendar.DAY_OF_MONTH, -1); phraseStart = iso(base); phraseEnd = phraseStart }
                "this week", "last week" -> {
                    base.set(java.util.Calendar.DAY_OF_WEEK, java.util.Calendar.MONDAY)
                    if (match.value.equals("last week", true)) base.add(java.util.Calendar.WEEK_OF_YEAR, -1)
                    phraseStart = iso(base)
                    base.add(java.util.Calendar.DAY_OF_YEAR, 6); phraseEnd = iso(base)
                }
                "this month", "last month" -> {
                    base.set(java.util.Calendar.DAY_OF_MONTH, 1)
                    if (match.value.equals("last month", true)) base.add(java.util.Calendar.MONTH, -1)
                    phraseStart = iso(base)
                    base.add(java.util.Calendar.MONTH, 1); base.add(java.util.Calendar.DAY_OF_MONTH, -1); phraseEnd = iso(base)
                }
            }
        }
        val rangeStart = dateRangeMatch?.groupValues?.get(1)?.let(::parseSearchDate) ?: phraseStart
        val rangeEnd = dateRangeMatch?.groupValues?.get(2)?.let(::parseSearchDate) ?: phraseEnd
        val afterDate = singleDateMatch?.groupValues?.get(1)?.let(::parseSearchDate)
        val searchText = when {
            dateRangeMatch != null -> clean.replace(dateRangeMatch.value, "").trim()
            singleDateMatch != null -> clean.replace(singleDateMatch.value, "").replace(Regex("(?i)\\bafter\\b"), "").trim()
            phrase != null -> clean.replace(phrase.value, "").trim()
            else -> clean
        }
        val like = "%${searchText}%"
        val predicate = when (filter) {
            "Supplier" -> "COALESCE(r.supplier,'') LIKE ? COLLATE NOCASE"
            "Material" -> "r.resource_name LIKE ? COLLATE NOCASE"
            "Notes" -> "e.description LIKE ? COLLATE NOCASE"
            else -> "(COALESCE(r.supplier,'') LIKE ? COLLATE NOCASE OR r.resource_name LIKE ? COLLATE NOCASE OR r.category LIKE ? COLLATE NOCASE OR e.description LIKE ? COLLATE NOCASE OR e.entry_date LIKE ? COLLATE NOCASE)"
        }
        val clauses = mutableListOf<String>()
        val queryArgs = mutableListOf<String>()
        val selectedIds = projectId.split('|').filter { it.isNotBlank() && it != "*" }
        if (projectId != "*" && selectedIds.isNotEmpty()) {
            clauses += if (selectedIds.size == 1) "e.project_id=?" else "e.project_id IN (${selectedIds.joinToString(",") { "?" }})"
            queryArgs.addAll(selectedIds)
        }
        if (searchText.isNotBlank()) {
            clauses += predicate
            if (filter == "All") repeat(5) { queryArgs += like } else queryArgs += like
        }
        if (rangeStart != null && rangeEnd != null && rangeStart <= rangeEnd) {
            clauses += "e.entry_date >= ? AND e.entry_date <= ?"
            queryArgs += rangeStart
            queryArgs += rangeEnd
        } else if (afterDate != null) { clauses += "e.entry_date >= ?"; queryArgs += afterDate }
        if (dateFrom.isNotBlank()) { clauses += "e.entry_date >= ?"; queryArgs += dateFrom }
        if (dateTo.isNotBlank()) { clauses += "e.entry_date <= ?"; queryArgs += dateTo }
        val where = clauses.joinToString(" AND ")
        val rows = mutableListOf<SiteSearchResult>()
        readableDatabase.rawQuery(
            "SELECT r.id,e.id,e.entry_date,e.description,r.category,r.resource_name,r.quantity,r.unit,COALESCE(r.supplier,''),r.amount,r.receipt_uri,e.project_id,COALESCE(p.name,'Unknown project') " +
                "FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id LEFT JOIN projects p ON p.id=e.project_id WHERE $where " +
                "ORDER BY e.entry_date DESC,e.created_at DESC,r.created_at DESC LIMIT 1000", queryArgs.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) rows += SiteSearchResult(
                c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4),
                c.getString(5), c.getDouble(6), c.getString(7), c.getString(8),
                if (c.isNull(9)) null else c.getDouble(9), if (c.isNull(10)) null else c.getString(10),
                c.getString(11), c.getString(12)
            )
        }
        return rows
    }

    /** Every journal in this project that contains the named resource, optionally restricted to a unit. */
    fun journalsForCategory(projectId: String, category: String): List<SiteJournal> =
        journalsForResourceFilter(projectId, "r.category", category)

    fun journalsForSupplier(projectId: String, supplier: String): List<SiteJournal> =
        journalsForResourceFilter(projectId, "r.supplier", supplier)

    private fun journalsForResourceFilter(projectId: String, column: String, value: String): List<SiteJournal> {
        val result = mutableListOf<SiteJournal>()
        readableDatabase.rawQuery(
            "SELECT e.id,e.project_id,e.entry_date,e.description,(SELECT COUNT(*) FROM resource_records rr WHERE rr.entry_id=e.id) " +
                "FROM journal_entries e WHERE e.project_id=? AND EXISTS (SELECT 1 FROM resource_records r WHERE r.entry_id=e.id AND $column=? COLLATE NOCASE) " +
                "ORDER BY e.entry_date DESC,e.created_at DESC",
            arrayOf(projectId, value)
        ).use { c ->
            while (c.moveToNext()) result += SiteJournal(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getInt(4))
        }
        return result
    }

    fun journalsForResource(projectId: String, resourceName: String, unit: String? = null): List<SiteJournal> {
        val result = mutableListOf<SiteJournal>()
        val unitClause = if (unit == null) "" else " AND r.unit=?"
        val args = if (unit == null) arrayOf(projectId, resourceName) else arrayOf(projectId, resourceName, unit)
        readableDatabase.rawQuery(
            "SELECT e.id,e.project_id,e.entry_date,e.description,(SELECT COUNT(*) FROM resource_records rr WHERE rr.entry_id=e.id) " +
                "FROM journal_entries e WHERE e.project_id=? AND EXISTS (SELECT 1 FROM resource_records r WHERE r.entry_id=e.id AND r.resource_name=? COLLATE NOCASE$unitClause) " +
                "ORDER BY e.entry_date DESC,e.created_at DESC",
            args
        ).use { c ->
            while (c.moveToNext()) result += SiteJournal(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getInt(4))
        }
        return result
    }

    data class JournalAttachment(val id: String, val displayName: String, val mimeType: String, val uri: String)

    fun addAttachment(entryId: String, displayName: String, mimeType: String, uri: String) {
        val values = ContentValues().apply { put("id", UUID.randomUUID().toString()); put("entry_id", entryId); put("display_name", displayName); put("mime_type", mimeType); put("uri", uri); put("created_at", System.currentTimeMillis()) }
        writableDatabase.insertOrThrow("journal_attachments", null, values)
    }

    fun attachmentsForEntry(entryId: String): List<JournalAttachment> {
        val result = mutableListOf<JournalAttachment>()
        readableDatabase.rawQuery("SELECT id,display_name,mime_type,uri FROM journal_attachments WHERE entry_id=? ORDER BY created_at", arrayOf(entryId)).use { c ->
            while (c.moveToNext()) result += JournalAttachment(c.getString(0), c.getString(1), c.getString(2), c.getString(3))
        }
        return result
    }

    fun deleteAttachment(id: String) { writableDatabase.delete("journal_attachments", "id=?", arrayOf(id)) }
    fun allAttachments(): List<JournalAttachment> {
        val result = mutableListOf<JournalAttachment>()
        readableDatabase.rawQuery("SELECT id,display_name,mime_type,uri FROM journal_attachments ORDER BY created_at", null).use { c ->
            while (c.moveToNext()) result += JournalAttachment(c.getString(0), c.getString(1), c.getString(2), c.getString(3))
        }
        return result
    }

    fun updateAttachmentUri(id: String, uri: String) {
        val values = ContentValues().apply { put("uri", uri) }
        writableDatabase.update("journal_attachments", values, "id=?", arrayOf(id))
    }


    fun journalsForDateRange(projectId: String, startDate: String, endDate: String): List<SiteJournal> {
        val result = mutableListOf<SiteJournal>()
        readableDatabase.rawQuery("SELECT e.id,e.project_id,e.entry_date,e.description,COUNT(r.id) FROM journal_entries e LEFT JOIN resource_records r ON r.entry_id=e.id WHERE e.project_id=? AND e.entry_date>=? AND e.entry_date<=? GROUP BY e.id ORDER BY e.entry_date,e.created_at", arrayOf(projectId,startDate,endDate)).use { c ->
            while (c.moveToNext()) result += SiteJournal(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getInt(4))
        }
        return result
    }

    fun resourcesForEntry(entryId: String): List<SiteResource> {
        val result = mutableListOf<SiteResource>()
        readableDatabase.rawQuery("SELECT id,category,resource_name,quantity,unit,COALESCE(supplier,''),amount,receipt_uri FROM resource_records WHERE entry_id=? ORDER BY created_at", arrayOf(entryId)).use { c ->
            while (c.moveToNext()) result += SiteResource(c.getString(0),c.getString(1),c.getString(2),c.getDouble(3),c.getString(4),c.getString(5),if(c.isNull(6)) null else c.getDouble(6),if(c.isNull(7)) null else c.getString(7))
        }
        return result
    }

    fun updateEntry(id: String, projectId: String, date: String, description: String) {
        val values = ContentValues().apply { put("project_id",projectId); put("entry_date",date); put("description",description); put("sync_state", "PENDING") }
        writableDatabase.update("journal_entries", values, "id=?", arrayOf(id))
    }

    /** Creates a separate copy of a journal, including its resource lines and attachment references. */
    fun duplicateEntry(id: String): String {
        val source = journal(id) ?: error("Journal not found")
        val newId = UUID.randomUUID().toString()
        val db = writableDatabase
        db.beginTransaction()
        try {
            val entryValues = ContentValues().apply {
                put("id", newId); put("project_id", source.projectId); put("entry_date", source.date)
                put("description", source.description); put("created_at", System.currentTimeMillis())
                put("revision", 1); put("sync_state", "PENDING")
            }
            db.insertOrThrow("journal_entries", null, entryValues)
            resourcesForEntry(id).forEach { item ->
                val values = ContentValues().apply {
                    put("id", UUID.randomUUID().toString()); put("entry_id", newId)
                    put("category", item.category); put("resource_name", item.name)
                    put("quantity", item.quantity); put("unit", item.unit); put("supplier", item.supplier)
                    if (item.amount != null) put("amount", item.amount)
                    put("receipt_uri", item.receiptUri); put("created_at", System.currentTimeMillis())
                    put("revision", 1); put("sync_state", "PENDING")
                }
                db.insertOrThrow("resource_records", null, values)
            }
            attachmentsForEntry(id).forEach { item ->
                val values = ContentValues().apply {
                    put("id", UUID.randomUUID().toString()); put("entry_id", newId)
                    put("display_name", item.displayName); put("mime_type", item.mimeType)
                    put("uri", item.uri); put("created_at", System.currentTimeMillis())
                }
                db.insertOrThrow("journal_attachments", null, values)
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return newId
    }

    /** Moves a journal and its child records to a local undo bin. Original attachment files are never deleted. */
    fun deleteEntry(id: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("INSERT OR REPLACE INTO deleted_journals SELECT id,project_id,entry_date,description,created_at,revision,sync_state,? FROM journal_entries WHERE id=?", arrayOf<Any>(System.currentTimeMillis(), id))
            db.execSQL("INSERT OR REPLACE INTO deleted_resources SELECT * FROM resource_records WHERE entry_id=?", arrayOf(id))
            db.execSQL("INSERT OR REPLACE INTO deleted_attachments SELECT * FROM journal_attachments WHERE entry_id=?", arrayOf(id))
            db.delete("resource_records", "entry_id=?", arrayOf(id))
            db.delete("journal_attachments", "entry_id=?", arrayOf(id))
            db.delete("journal_entries", "id=?", arrayOf(id))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    /** Restores a journal deleted through deleteEntry; returns false if its undo record expired. */
    fun restoreDeletedEntry(id: String): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val exists = db.rawQuery("SELECT 1 FROM deleted_journals WHERE id=?", arrayOf(id)).use { it.moveToFirst() }
            if (!exists) return false
            db.execSQL("INSERT OR REPLACE INTO journal_entries SELECT id,project_id,entry_date,description,created_at,revision,sync_state FROM deleted_journals WHERE id=?", arrayOf(id))
            db.execSQL("INSERT OR REPLACE INTO resource_records SELECT * FROM deleted_resources WHERE entry_id=?", arrayOf(id))
            db.execSQL("INSERT OR REPLACE INTO journal_attachments SELECT * FROM deleted_attachments WHERE entry_id=?", arrayOf(id))
            db.delete("deleted_resources", "entry_id=?", arrayOf(id)); db.delete("deleted_attachments", "entry_id=?", arrayOf(id)); db.delete("deleted_journals", "id=?", arrayOf(id))
            db.setTransactionSuccessful(); return true
        } finally { db.endTransaction() }
    }

    fun replaceResources(entryId: String, items: List<SiteResourceDraft>) {
        writableDatabase.delete("resource_records", "entry_id=?", arrayOf(entryId))
        items.forEach { addResource(entryId,it.category,it.name,it.quantity,it.unit,it.supplier.ifBlank { null },it.amount,it.receiptUri) }
    }

    fun saveEntry(projectId: String, date: String, description: String): String {
        val id = UUID.randomUUID().toString()
        val values = ContentValues().apply {
            put("id", id); put("project_id", projectId); put("entry_date", date)
            put("description", description); put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertOrThrow("journal_entries", null, values)
        return id
    }

    fun addResource(entryId: String, category: String, name: String, quantity: Double, unit: String,
                    supplier: String?, amount: Double?, receiptUri: String?) {
        val values = ContentValues().apply {
            put("id", UUID.randomUUID().toString()); put("entry_id", entryId)
            put("category", category); put("resource_name", name); put("quantity", quantity)
            put("unit", unit); put("supplier", supplier); if (amount != null) put("amount", amount)
            put("receipt_uri", receiptUri); put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertOrThrow("resource_records", null, values)
        readableDatabase.rawQuery("SELECT project_id FROM journal_entries WHERE id=?", arrayOf(entryId)).use { c -> if (c.moveToFirst()) ensureResource(c.getString(0), category, name, unit) }
        if (!supplier.isNullOrBlank()) {
            val supplierValues = ContentValues().apply { put("id", UUID.randomUUID().toString()); put("name", supplier) }
            writableDatabase.insertWithOnConflict("suppliers", null, supplierValues, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    /** Recent resource suggestions are project/resource scoped; category is retained only for API compatibility. */
    fun recentResources(projectId: String, category: String, query: String = ""): List<Triple<String, String, String>> {
        val result = mutableListOf<Triple<String, String, String>>()
        readableDatabase.rawQuery(
            "SELECT r.resource_name,r.unit,COALESCE(MIN(r.category),'') FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id WHERE e.project_id=? AND r.resource_name LIKE ? COLLATE NOCASE GROUP BY r.resource_name COLLATE NOCASE,r.unit ORDER BY MAX(r.created_at) DESC LIMIT 12",
            arrayOf(projectId, "%$query%")
        ).use { c -> while (c.moveToNext()) result += Triple(c.getString(0), c.getString(1), c.getString(2)) }
        return result
    }

    fun supplierDirectory(projectId: String): List<SupplierDirectoryEntry> {
        val result = mutableListOf<SupplierDirectoryEntry>()
        val sql = """
            SELECT s.name, COALESCE(s.phone,''), COALESCE(s.notes,''),
                   COUNT(r.id), COALESCE(MAX(r.entry_date),''),
                   COALESCE(GROUP_CONCAT(DISTINCT r.resource_name), '')
            FROM suppliers s
            LEFT JOIN (
                SELECT rr.id, rr.supplier, rr.resource_name, je.entry_date
                FROM resource_records rr JOIN journal_entries je ON je.id=rr.entry_id
                WHERE je.project_id=?
            ) r ON r.supplier=s.name
            GROUP BY s.name, s.phone, s.notes
            ORDER BY s.name COLLATE NOCASE
        """.trimIndent()
        readableDatabase.rawQuery(sql, arrayOf(projectId)).use { c ->
            while (c.moveToNext()) result += SupplierDirectoryEntry(c.getString(0), c.getString(1), c.getString(2), c.getInt(3), c.getString(4), c.getString(5))
        }
        return result
    }

    fun saveSupplierContact(name: String, phone: String, notes: String) {
        require(name.isNotBlank()) { "Supplier name is required" }
        val values = ContentValues().apply { put("id", UUID.randomUUID().toString()); put("name", name.trim()); put("phone", phone.trim()); put("notes", notes.trim()) }
        writableDatabase.insertWithOnConflict("suppliers", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun supplierContact(name: String): Pair<String, String> {
        readableDatabase.rawQuery("SELECT COALESCE(phone,''),COALESCE(notes,'') FROM suppliers WHERE name=?", arrayOf(name)).use { c ->
            if (c.moveToFirst()) return c.getString(0) to c.getString(1)
        }
        return "" to ""
    }

    fun deleteSupplierContact(name: String) {
        writableDatabase.delete("suppliers", "name=?", arrayOf(name))
    }

    fun supplierSuggestions(query: String = ""): List<String> {
        val result = mutableListOf<String>()
        readableDatabase.rawQuery("SELECT name FROM suppliers WHERE name LIKE ? ORDER BY name LIMIT 12", arrayOf("%$query%")).use { c ->
            while (c.moveToNext()) result += c.getString(0)
        }
        return result
    }

    fun purchaseTotalForDate(projectId: String, date: String): Double {
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(r.amount),0) FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id WHERE e.project_id=? AND e.entry_date=?",
            arrayOf(projectId, date)
        ).use { c -> return if (c.moveToFirst()) c.getDouble(0) else 0.0 }
    }

    fun totalsForDate(projectId: String, date: String): List<Pair<String, Double>> {
        val result = mutableListOf<Pair<String, Double>>()
        readableDatabase.rawQuery(
            "SELECT r.resource_name || ' · ' || r.unit, SUM(r.quantity) FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id WHERE e.project_id=? AND e.entry_date=? GROUP BY r.resource_name,r.unit ORDER BY r.resource_name,r.unit",
            arrayOf(projectId, date)
        ).use { c -> while (c.moveToNext()) result += c.getString(0) to c.getDouble(1) }
        return result
    }

    fun totalsForDateRange(projectId: String, startDate: String, endDate: String): List<Pair<String, Double>> {
        val result = mutableListOf<Pair<String, Double>>()
        readableDatabase.rawQuery(
            "SELECT r.resource_name || ' · ' || r.unit, SUM(r.quantity) FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id WHERE e.project_id=? AND e.entry_date>=? AND e.entry_date<=? GROUP BY r.resource_name,r.unit ORDER BY r.resource_name,r.unit",
            arrayOf(projectId, startDate, endDate)
        ).use { c -> while (c.moveToNext()) result += c.getString(0) to c.getDouble(1) }
        return result
    }


    /** Project-scoped resource aggregates, keeping different units separate. */
    fun resourceAggregates(projectId: String, startDate: String = "", endDate: String = ""): List<ResourceAggregate> {
        val result = mutableListOf<ResourceAggregate>()
        val hasRange = startDate.isNotBlank() && endDate.isNotBlank()
        val range = if (hasRange) " AND e.entry_date>=? AND e.entry_date<=?" else ""
        val args = if (hasRange) arrayOf(projectId, startDate, endDate) else arrayOf(projectId)
        val sql = """
            SELECT r.resource_name, r.unit, COALESCE(SUM(r.quantity),0),
                   COALESCE(SUM(r.amount),0), COUNT(r.id), COALESCE(MAX(e.entry_date),'')
            FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id
            WHERE e.project_id=?$range
            GROUP BY r.resource_name COLLATE NOCASE, r.unit
            ORDER BY r.resource_name COLLATE NOCASE, r.unit
        """.trimIndent()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) result += ResourceAggregate(c.getString(0), c.getString(1), c.getDouble(2), c.getDouble(3), c.getInt(4), c.getString(5))
        }
        return result
    }

    /** Supplier ranking for the selected project and optional inclusive date range. */
    fun supplierAggregates(projectId: String, startDate: String = "", endDate: String = ""): List<SupplierAggregate> {
        val result = mutableListOf<SupplierAggregate>()
        val hasRange = startDate.isNotBlank() && endDate.isNotBlank()
        val range = if (hasRange) " AND e.entry_date>=? AND e.entry_date<=?" else ""
        val args = if (hasRange) arrayOf(projectId, startDate, endDate) else arrayOf(projectId)
        val sql = """SELECT COALESCE(NULLIF(TRIM(r.supplier),''),'Unspecified supplier'),
            COALESCE(SUM(r.amount),0), COALESCE(SUM(r.quantity),0), COUNT(r.id),
            COUNT(DISTINCT r.resource_name COLLATE NOCASE), MAX(e.entry_date)
            FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id
            WHERE e.project_id=?$range
            GROUP BY COALESCE(NULLIF(TRIM(r.supplier),''),'Unspecified supplier')
            ORDER BY COALESCE(NULLIF(TRIM(r.supplier),''),'Unspecified supplier') COLLATE NOCASE""".trimIndent()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) result += SupplierAggregate(c.getString(0), c.getDouble(1), c.getDouble(2), c.getInt(3), c.getInt(4), c.getString(5) ?: "")
        }
        return result
    }

    /** Material-by-material supply summary for each supplier, scoped to project and optional inclusive date range. */
    fun supplierMaterialAggregates(projectId: String, startDate: String = "", endDate: String = ""): List<SupplierMaterialAggregate> {
        val result = mutableListOf<SupplierMaterialAggregate>()
        val hasRange = startDate.isNotBlank() && endDate.isNotBlank()
        val range = if (hasRange) " AND e.entry_date>=? AND e.entry_date<=?" else ""
        val args = if (hasRange) arrayOf(projectId, startDate, endDate) else arrayOf(projectId)
        val sql = """SELECT COALESCE(NULLIF(TRIM(r.supplier),''),'Unspecified supplier'),
            r.resource_name, r.unit, COALESCE(SUM(r.quantity),0), SUM(r.amount),
            COUNT(r.amount), COUNT(r.id)
            FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id
            WHERE e.project_id=?$range
            GROUP BY COALESCE(NULLIF(TRIM(r.supplier),''),'Unspecified supplier'),
                     r.resource_name COLLATE NOCASE, r.unit COLLATE NOCASE
            ORDER BY 1 COLLATE NOCASE, 2 COLLATE NOCASE, 3 COLLATE NOCASE""".trimIndent()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) result += SupplierMaterialAggregate(
                c.getString(0), c.getString(1), c.getString(2), c.getDouble(3),
                if (c.isNull(4)) null else c.getDouble(4), c.getInt(5), c.getInt(6)
            )
        }
        return result
    }

    /** Monthly trend for one resource/unit, using yyyy-MM buckets. */
    fun resourceTrend(projectId: String, resourceName: String, unit: String, startDate: String = "", endDate: String = ""): List<ResourceTrend> {
        val result = mutableListOf<ResourceTrend>()
        val hasRange = startDate.isNotBlank() && endDate.isNotBlank()
        val range = if (hasRange) " AND e.entry_date>=? AND e.entry_date<=?" else ""
        val args = if (hasRange) arrayOf(projectId, resourceName, unit, startDate, endDate) else arrayOf(projectId, resourceName, unit)
        val sql = """SELECT substr(e.entry_date,1,7), SUM(r.quantity), COALESCE(SUM(r.amount),0), COUNT(r.id)
            FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id
            WHERE e.project_id=? AND r.resource_name=? COLLATE NOCASE AND r.unit=? COLLATE NOCASE$range
            GROUP BY substr(e.entry_date,1,7) ORDER BY substr(e.entry_date,1,7)""".trimIndent()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) result += ResourceTrend(c.getString(0), c.getDouble(1), c.getDouble(2), c.getInt(3))
        }
        return result
    }

    /** Category-wise project totals; quantities remain separated by unit in the resource view. */
    fun categoryAggregates(projectId: String, startDate: String = "", endDate: String = ""): List<CategoryAggregate> {
        val result = mutableListOf<CategoryAggregate>()
        val hasRange = startDate.isNotBlank() && endDate.isNotBlank()
        val range = if (hasRange) " AND e.entry_date>=? AND e.entry_date<=?" else ""
        val args = if (hasRange) arrayOf(projectId, startDate, endDate) else arrayOf(projectId)
        readableDatabase.rawQuery(
            "SELECT r.category, COALESCE(SUM(r.quantity),0), COALESCE(SUM(r.amount),0), COUNT(r.id) " +
                "FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id WHERE e.project_id=?$range " +
                "GROUP BY r.category COLLATE NOCASE ORDER BY r.category COLLATE NOCASE", args
        ).use { c -> while (c.moveToNext()) result += CategoryAggregate(c.getString(0), c.getDouble(1), c.getDouble(2), c.getInt(3)) }
        return result
    }

    /** Bulk delete resource records by stable row IDs, scoped by the owning project. */
    fun deleteResources(projectId: String, resourceIds: List<String>): Int {
        if (resourceIds.isEmpty()) return 0
        val db = writableDatabase
        var deleted = 0
        db.beginTransaction()
        try {
            resourceIds.distinct().forEach { id ->
                deleted += db.delete("resource_records", "id=? AND entry_id IN (SELECT id FROM journal_entries WHERE project_id=?)", arrayOf(id, projectId))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return deleted
    }

    fun purchaseTotalForDateRange(projectId: String, startDate: String, endDate: String): Double =
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(r.amount),0) FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id WHERE e.project_id=? AND e.entry_date>=? AND e.entry_date<=?",
            arrayOf(projectId, startDate, endDate)
        ).use { c -> if (c.moveToFirst()) c.getDouble(0) else 0.0 }

    fun totals(projectId: String): List<Pair<String, Double>> {
        val result = mutableListOf<Pair<String, Double>>()
        readableDatabase.rawQuery("SELECT r.resource_name || ' · ' || r.unit,SUM(r.quantity) FROM resource_records r JOIN journal_entries e ON e.id=r.entry_id WHERE e.project_id=? GROUP BY r.resource_name,r.unit ORDER BY r.resource_name,r.unit", arrayOf(projectId)).use { c ->
            while (c.moveToNext()) result += c.getString(0) to c.getDouble(1)
        }
        return result
    }

    fun entryCountForDate(projectId: String, date: String): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM journal_entries WHERE project_id=? AND entry_date=?", arrayOf(projectId, date)).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }

    fun entryCount(projectId: String): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM journal_entries WHERE project_id=?", arrayOf(projectId)).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
}

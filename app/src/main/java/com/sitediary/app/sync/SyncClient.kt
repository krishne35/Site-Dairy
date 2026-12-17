package com.sitediary.app.sync

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.sitediary.app.data.SiteDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID

data class SyncSummary(val pushed: Int, val pulled: Int, val conflicts: Int, val cursor: Long)

class SyncClient(private val context: Context, private val db: SiteDatabase) {
    fun initialize() = ensureSyncTables()
    private val tables = listOf(
        "projects" to "id", "suppliers" to "id", "resource_categories" to "id",
        "resource_catalog" to "id", "resources_master" to "id", "journal_entries" to "id", "resource_records" to "id",
        "journal_attachments" to "id"
    )
    private val prefs = context.getSharedPreferences("site_diary_sync", Context.MODE_PRIVATE)

    @Synchronized
    fun sync(baseUrl: String, username: String, password: String): SyncSummary {
        require(baseUrl.startsWith("https://")) { "Use an HTTPS server URL." }
        val root = baseUrl.trimEnd('/')
        val auth = "Basic " + Base64.encodeToString("$username:$password".toByteArray(), Base64.NO_WRAP)
        ensureSyncTables()
        val deviceId = prefs.getString("device_id", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("device_id", it).apply() }
        var imported = 0
        var importConflicts = 0
        val serverStatus = requestJson("$root/api/sync/status", "GET", auth)
        val serverId = serverStatus.optString("server_id")
        require(serverId.isNotBlank()) { "Server did not provide its identity; update the sync server before importing." }
        if (prefs.getString("server_id", "") != serverId) {
            val importResult = importAllLocal(root, auth, deviceId)
            imported = importResult.first
            importConflicts = importResult.second
            if (importConflicts == 0) prefs.edit().putString("server_id", serverId).apply()
        }
        var pushed = imported
        var conflicts = importConflicts
        val pending = collectPending(root, auth)
        pending.chunked(100).forEachIndexed { index, chunk ->
            val request = JSONObject().put("device_id", deviceId).put("device_name", android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL)
                .put("changes", JSONArray(chunk.map { it.first }))
            val idem = deviceId + "-" + sha(chunk.joinToString("|") { it.first.toString() })
            val response = requestJson("$root/api/sync/push", "POST", auth, request, mapOf("Idempotency-Key" to idem))
            val accepted = response.optJSONArray("accepted") ?: JSONArray()
            for (i in 0 until accepted.length()) {
                val item = accepted.getJSONObject(i)
                val key = "${item.getString("collection")}:${item.getString("id")}"
                val sent = chunk.firstOrNull { it.first.optString("collection") + ":" + it.first.optString("id") == key }
                if (sent != null) {
                    saveMeta(item.getString("collection"), item.getString("id"), item.getLong("revision"), sent.second, sent.second == "__deleted__")
                    deleteTombstone(item.getString("collection"), item.getString("id"))
                    pushed++
                }
            }
            val conflictsJson = response.optJSONArray("conflict_items") ?: JSONArray()
            conflicts += conflictsJson.length()
            for (i in 0 until conflictsJson.length()) {
                val item = conflictsJson.getJSONObject(i)
                saveConflict(item)
            }
        }
        var cursor = prefs.getLong("cursor", 0L)
        var pulled = 0
        var more = true
        while (more) {
            val page = requestJson("$root/api/sync/pull?cursor=$cursor&limit=500&device_id=$deviceId", "GET", auth)
            val changes = page.optJSONArray("changes") ?: JSONArray()
            for (i in 0 until changes.length()) {
                val item = changes.getJSONObject(i)
                if (item.optString("origin_device") != deviceId) {
                    if (applyRemoteIfSafe(root, auth, item)) pulled++ else conflicts++
                }
            }
            cursor = page.optLong("next_cursor", cursor)
            prefs.edit().putLong("cursor", cursor).apply()
            more = page.optBoolean("has_more", false)
        }
        prefs.edit().putLong("last_sync_at", System.currentTimeMillis()).putInt("last_pushed", pushed)
            .putInt("last_pulled", pulled).putInt("last_conflicts", conflicts).putString("last_error", "").apply()
        return SyncSummary(pushed, pulled, conflicts, cursor)
    }

    fun pendingConflictCount(): Int {
        ensureSyncTables()
        return db.readableDatabase.rawQuery("SELECT COUNT(*) FROM sync_conflicts WHERE resolution='pending'", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    /** Keep this device's version, advance its base revision, and retry it on the next sync. */
    fun resolveAllConflictsKeepLocal(): Int {
        ensureSyncTables()
        val d=db.writableDatabase
        data class Pending(val rowId:Long,val collection:String,val recordId:String,val revision:Long)
        val rows=mutableListOf<Pending>()
        d.rawQuery("SELECT id,collection,record_id,server_revision FROM sync_conflicts WHERE resolution='pending'",null).use { c ->
            while(c.moveToNext()) rows += Pending(c.getLong(0),c.getString(1),c.getString(2),c.getLong(3))
        }
        d.beginTransaction()
        try {
            rows.forEach { r ->
                d.execSQL("INSERT OR IGNORE INTO sync_meta(collection,record_id,server_revision,local_hash,deleted) VALUES(?,?,?,'',0)",arrayOf<Any>(r.collection,r.recordId,r.revision))
                d.execSQL("UPDATE sync_meta SET server_revision=? WHERE collection=? AND record_id=?",arrayOf<Any>(r.revision,r.collection,r.recordId))
                d.execSQL("UPDATE sync_conflicts SET resolution='keep_local' WHERE id=?",arrayOf(r.rowId))
            }
            d.setTransactionSuccessful()
        } finally { d.endTransaction() }
        return rows.size
    }

    private fun ensureSyncTables() {
        val d = db.writableDatabase
        d.execSQL("CREATE TABLE IF NOT EXISTS sync_meta(collection TEXT NOT NULL,record_id TEXT NOT NULL,server_revision INTEGER NOT NULL,local_hash TEXT NOT NULL,deleted INTEGER NOT NULL DEFAULT 0,PRIMARY KEY(collection,record_id))")
        d.execSQL("CREATE TABLE IF NOT EXISTS sync_tombstones(collection TEXT NOT NULL,record_id TEXT NOT NULL,created_at INTEGER NOT NULL,PRIMARY KEY(collection,record_id))")
        d.execSQL("CREATE TABLE IF NOT EXISTS sync_conflicts(id INTEGER PRIMARY KEY AUTOINCREMENT,collection TEXT,record_id TEXT,server_revision INTEGER,server_payload TEXT,client_payload TEXT,created_at INTEGER,resolution TEXT DEFAULT 'pending')")
        tables.forEach { (table, key) ->
            d.execSQL("CREATE TRIGGER IF NOT EXISTS sync_delete_${table} AFTER DELETE ON $table BEGIN INSERT OR REPLACE INTO sync_tombstones(collection,record_id,created_at) VALUES('$table',OLD.$key,strftime('%s','now')*1000); END")
        }
    }

    /** Import every locally available record once per server identity. Existing identical IDs are skipped server-side. */
    private fun importAllLocal(root: String, auth: String, deviceId: String): Pair<Int, Int> {
        val all = mutableListOf<Pair<JSONObject, String>>()
        val d = db.readableDatabase
        for ((table, key) in tables) {
            d.rawQuery("SELECT * FROM $table", null).use { c ->
                while (c.moveToNext()) {
                    val payload = cursorObject(c)
                    val id = payload.optString(key)
                    if (id.isBlank()) continue
                    val localHash = sha(payload.toString())
                    if (table == "journal_attachments") uploadBlobIfLocal(root, auth, payload, "uri", "uri_blob_id")
                    if (table == "resource_records") uploadBlobIfLocal(root, auth, payload, "receipt_uri", "receipt_blob_id")
                    all += JSONObject().put("collection", table).put("id", id).put("base_revision", 0)
                        .put("payload", payload).put("deleted", false) to localHash
                }
            }
        }
        for ((table, _) in tables) {
            d.rawQuery("SELECT t.record_id FROM sync_tombstones t WHERE t.collection=? AND NOT EXISTS (SELECT 1 FROM $table x WHERE x.id=t.record_id)", arrayOf(table)).use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0)
                    all += JSONObject().put("collection", table).put("id", id).put("base_revision", 0)
                        .put("payload", JSONObject()).put("deleted", true) to "__deleted__"
                }
            }
        }
        var imported = 0
        var conflicts = 0
        all.chunked(100).forEach { chunk ->
            val request = JSONObject().put("device_id", deviceId)
                .put("device_name", android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL)
                .put("changes", JSONArray(chunk.map { it.first }))
            val response = requestJson("$root/api/sync/import", "POST", auth, request)
            val accepted = response.optJSONArray("accepted") ?: JSONArray()
            val skipped = response.optJSONArray("skipped") ?: JSONArray()
            fun acknowledge(items: JSONArray) {
                for (i in 0 until items.length()) {
                    val item = items.getJSONObject(i)
                    val key = "${item.getString("collection")}:${item.getString("id")}"
                    val sent = chunk.firstOrNull { it.first.optString("collection") + ":" + it.first.optString("id") == key } ?: continue
                    saveMeta(item.getString("collection"), item.getString("id"), item.getLong("revision"), sent.second, sent.second == "__deleted__")
                    deleteTombstone(item.getString("collection"), item.getString("id"))
                }
            }
            acknowledge(accepted)
            acknowledge(skipped)
            imported += accepted.length()
            val conflictItems = response.optJSONArray("conflict_items") ?: JSONArray()
            conflicts += conflictItems.length()
            for (i in 0 until conflictItems.length()) saveConflict(conflictItems.getJSONObject(i))
        }
        return imported to conflicts
    }

    private fun collectPending(root: String, auth: String): List<Pair<JSONObject, String>> {
        val out = mutableListOf<Pair<JSONObject, String>>()
        val d = db.readableDatabase
        for ((table, key) in tables) {
            d.rawQuery("SELECT * FROM $table", null).use { c ->
                while (c.moveToNext()) {
                    val payload = cursorObject(c)
                    val id = payload.optString(key)
                    val hash = sha(payload.toString())
                    val meta = d.rawQuery("SELECT server_revision,local_hash FROM sync_meta WHERE collection=? AND record_id=?", arrayOf(table, id)).use { if (it.moveToFirst()) it.getLong(0) to it.getString(1) else 0L to "" }
                    if (meta.second != hash) {
                        if (table == "journal_attachments") uploadBlobIfLocal(root, auth, payload, "uri", "uri_blob_id")
                        if (table == "resource_records") uploadBlobIfLocal(root, auth, payload, "receipt_uri", "receipt_blob_id")
                        out += JSONObject().put("collection", table).put("id", id).put("base_revision", meta.first)
                            .put("payload", payload).put("deleted", false) to hash
                    }
                }
            }
        }
        for ((table, _) in tables) {
            d.rawQuery("SELECT t.record_id FROM sync_tombstones t WHERE t.collection=? AND NOT EXISTS (SELECT 1 FROM $table x WHERE x.id=t.record_id)", arrayOf(table)).use { c ->
                while (c.moveToNext()) {
                    val id=c.getString(0)
                    val meta=d.rawQuery("SELECT server_revision FROM sync_meta WHERE collection=? AND record_id=?", arrayOf(table,id)).use { if(it.moveToFirst()) it.getLong(0) else 0L }
                    out += JSONObject().put("collection",table).put("id",id).put("base_revision",meta)
                        .put("payload",JSONObject()).put("deleted",true) to "__deleted__"
                }
            }
        }
        return out
    }

    private fun openLocalAttachment(raw: String): InputStream {
        val value = raw.trim()
        require(value.isNotEmpty() && value != "null") { "Attachment reference is empty." }
        val uri = Uri.parse(value)
        return when {
            uri.scheme.equals("content", ignoreCase = true) ->
                context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Cannot open attachment content URI. Re-select the file and retry sync.")
            uri.scheme.equals("file", ignoreCase = true) -> {
                val file = File(requireNotNull(uri.path) { "Attachment file path is missing." }).canonicalFile
                require(file.isFile && file.canRead()) { "Attachment file is missing or unreadable: ${file.name}" }
                file.inputStream()
            }
            uri.scheme.isNullOrBlank() -> {
                // Older Site Diary versions stored private files as absolute paths rather than content:// URIs.
                val file = File(value).canonicalFile
                val appFiles = context.filesDir.canonicalFile
                require(file.path.startsWith(appFiles.path + File.separator) && file.isFile && file.canRead()) {
                    "Attachment file is missing or outside the app's files directory: ${file.name}"
                }
                file.inputStream()
            }
            else -> throw IllegalStateException("Unsupported attachment reference type: ${uri.scheme}")
        }
    }

    private fun uploadBlobIfLocal(root: String, auth: String, payload: JSONObject, uriField: String, blobField: String) {
        val raw = payload.optString(uriField).trim()
        if (raw.isBlank() || raw == "null") return
        if (payload.optString(blobField).isNotBlank() && payload.optString(blobField) != "null") return

        val boundary = "----SiteDiary${UUID.randomUUID()}"
        val fallbackName = runCatching { File(Uri.parse(raw).path ?: raw).name }.getOrDefault("attachment.bin")
        val filename = (payload.optString("display_name").takeIf { it.isNotBlank() } ?: fallbackName.ifBlank { "attachment.bin" })
            .replace(Regex("[\\r\\n\"\\\\]"), "_").take(180)
        val connection = URL("$root/api/attachments").openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 20000
        connection.readTimeout = 60000
        connection.doOutput = true
        connection.setChunkedStreamingMode(64 * 1024)
        connection.setRequestProperty("Authorization", auth)
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")

        try {
            openLocalAttachment(raw).use { input ->
                connection.outputStream.use { output ->
                    output.write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
                    output.write("Content-Disposition: form-data; name=\"file\"; filename=\"$filename\"\r\n".toByteArray(Charsets.UTF_8))
                    output.write("Content-Type: application/octet-stream\r\n\r\n".toByteArray(Charsets.UTF_8))
                    input.copyTo(output)
                    output.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
                }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("Attachment upload failed: HTTP $code $response")
            val blobId = JSONObject(response).optString("blob_id")
            require(blobId.isNotBlank()) { "Attachment server response did not include a blob ID." }
            payload.put(blobField, blobId)
        } finally {
            connection.disconnect()
        }
    }

    private fun applyRemoteIfSafe(root: String, auth: String, item: JSONObject): Boolean {
        val collection=item.getString("collection"); val id=item.getString("id")
        if (tables.none { it.first == collection }) return false
        val payload=item.optJSONObject("payload") ?: JSONObject()
        val localHash = localHash(collection,id)
        val metaHash = db.readableDatabase.rawQuery("SELECT local_hash FROM sync_meta WHERE collection=? AND record_id=?",arrayOf(collection,id)).use { if(it.moveToFirst()) it.getString(0) else "" }
        val hasLocalTombstone = db.readableDatabase.rawQuery("SELECT 1 FROM sync_tombstones WHERE collection=? AND record_id=?", arrayOf(collection,id)).use { it.moveToFirst() }
        if ((localHash.isNotEmpty() && localHash != metaHash) || (hasLocalTombstone && !item.optBoolean("deleted"))) {
            db.writableDatabase.execSQL("INSERT INTO sync_conflicts(collection,record_id,server_revision,server_payload,client_payload,created_at) VALUES(?,?,?,?,?,?)",
                arrayOf<Any>(collection,id,item.optLong("revision"),payload.toString(),localPayload(collection,id),System.currentTimeMillis()))
            return false
        }
        val d=db.writableDatabase
        d.beginTransaction()
        try {
            if(item.optBoolean("deleted")) d.delete(collection,"id=?",arrayOf(id))
            else {
                val actualPayload=JSONObject(payload.toString())
                if(collection=="journal_attachments") downloadBlobIfPresent(root,auth,actualPayload,"uri_blob_id","uri")
                if(collection=="resource_records") downloadBlobIfPresent(root,auth,actualPayload,"receipt_blob_id","receipt_uri")
                val cv=ContentValuesCompat.toContentValues(actualPayload)
                cv.put("id",id)
                d.insertWithOnConflict(collection,null,cv,android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
            }
            d.execSQL("INSERT OR REPLACE INTO sync_meta(collection,record_id,server_revision,local_hash,deleted) VALUES(?,?,?,?,?)",
                arrayOf<Any>(collection,id,item.optLong("revision"),if(item.optBoolean("deleted")) "" else localHash(collection,id),if(item.optBoolean("deleted")) 1 else 0))
            d.setTransactionSuccessful()
        } finally { d.endTransaction() }
        deleteTombstone(collection,id)
        return true
    }

    private fun downloadBlobIfPresent(root: String, auth: String, payload: JSONObject, blobField: String, uriField: String) {
        val blob=payload.optString(blobField)
        if(blob.isBlank() || blob=="null") return
        val folder=File(context.filesDir,"synced_attachments").apply { mkdirs() }
        val file=File(folder,blob)
        if(!file.exists()) {
            val temp=File(folder,"$blob.part")
            val c=URL("$root/api/attachments/$blob").openConnection() as HttpURLConnection
            c.requestMethod="GET"; c.connectTimeout=20000; c.readTimeout=60000
            c.setRequestProperty("Authorization",auth)
            val code=c.responseCode
            if(code !in 200..299) throw IllegalStateException("Attachment download failed: HTTP $code")
            val expected=c.getHeaderField("X-Content-SHA256")
            c.inputStream.use { input -> temp.outputStream().use { output -> input.copyTo(output) } }
            c.disconnect()
            val actual=MessageDigest.getInstance("SHA-256").digest(temp.readBytes()).joinToString(""){"%02x".format(it)}
            if(expected.isNullOrBlank() || expected!=actual) { temp.delete(); throw IllegalStateException("Attachment checksum verification failed") }
            if(!temp.renameTo(file)) { temp.delete(); throw IllegalStateException("Could not finalize downloaded attachment") }
        }
        val contentUri=FileProvider.getUriForFile(context,"${context.packageName}.fileprovider",file)
        payload.put(uriField,contentUri.toString())
        payload.remove(blobField)
    }

    private fun localHash(table:String,id:String):String {
        return db.readableDatabase.rawQuery("SELECT * FROM $table WHERE id=?",arrayOf(id)).use { if(it.moveToFirst()) sha(cursorObject(it).toString()) else "" }
    }
    private fun localPayload(table:String,id:String):String =
        db.readableDatabase.rawQuery("SELECT * FROM $table WHERE id=?",arrayOf(id)).use { if(it.moveToFirst()) cursorObject(it).toString() else "{}" }

    private fun cursorObject(c: Cursor): JSONObject {
        val o=JSONObject()
        for(i in 0 until c.columnCount) {
            val name=c.getColumnName(i)
            when(c.getType(i)) {
                Cursor.FIELD_TYPE_NULL -> o.put(name,JSONObject.NULL)
                Cursor.FIELD_TYPE_INTEGER -> o.put(name,c.getLong(i))
                Cursor.FIELD_TYPE_FLOAT -> o.put(name,c.getDouble(i))
                Cursor.FIELD_TYPE_BLOB -> o.put(name,Base64.encodeToString(c.getBlob(i),Base64.NO_WRAP))
                else -> o.put(name,c.getString(i))
            }
        }
        return o
    }
    private fun saveMeta(collection:String,id:String,revision:Long,hash:String,deleted:Boolean) {
        db.writableDatabase.execSQL("INSERT OR REPLACE INTO sync_meta(collection,record_id,server_revision,local_hash,deleted) VALUES(?,?,?,?,?)",arrayOf<Any>(collection,id,revision,hash,if(deleted)1 else 0))
    }
    private fun deleteTombstone(collection:String,id:String) { db.writableDatabase.delete("sync_tombstones","collection=? AND record_id=?",arrayOf(collection,id)) }
    private fun saveConflict(o:JSONObject) {
        db.writableDatabase.execSQL("INSERT INTO sync_conflicts(collection,record_id,server_revision,server_payload,client_payload,created_at) VALUES(?,?,?,?,?,?)",
            arrayOf<Any>(o.optString("collection"),o.optString("id"),o.optLong("server_revision"),o.optJSONObject("server_payload")?.toString() ?: "{}",o.optJSONObject("client_payload")?.toString() ?: "{}",System.currentTimeMillis()))
    }
    private fun requestJson(url:String,method:String,auth:String,body:JSONObject?=null,headers:Map<String,String> = emptyMap()):JSONObject {
        val c=URL(url).openConnection() as HttpURLConnection
        c.requestMethod=method;c.connectTimeout=20000;c.readTimeout=60000;c.setRequestProperty("Authorization",auth);c.setRequestProperty("Accept","application/json")
        headers.forEach { (k,v)->c.setRequestProperty(k,v) }
        if(body!=null){c.doOutput=true;c.setRequestProperty("Content-Type","application/json");c.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}}
        val code=c.responseCode;val text=(if(code in 200..299)c.inputStream else c.errorStream)?.bufferedReader()?.use{it.readText()} ?: "{}";c.disconnect()
        if(code !in 200..299) throw IllegalStateException("Sync API HTTP $code: $text")
        return JSONObject(text)
    }
    private fun sha(value:String)=MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString(""){"%02x".format(it)}
}

private object ContentValuesCompat {
    fun toContentValues(o:JSONObject):android.content.ContentValues {
        val cv=android.content.ContentValues()
        val keys=o.keys()
        while(keys.hasNext()) {
            val k=keys.next(); val v=o.opt(k)
            when(v) {
                null, JSONObject.NULL -> cv.putNull(k)
                is String -> cv.put(k,v)
                is Int -> cv.put(k,v)
                is Long -> cv.put(k,v)
                is Double -> cv.put(k,v)
                is Boolean -> cv.put(k,if(v)1 else 0)
                else -> cv.put(k,v.toString())
            }
        }
        return cv
    }
}

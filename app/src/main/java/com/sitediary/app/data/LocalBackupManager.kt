package com.sitediary.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Portable offline backup containing the SQLite database and copies of journal attachments. */
class LocalBackupManager(private val context: Context, private val database: SiteDatabase) {
    fun createBackup(destination: Uri): Int {
        val output = context.contentResolver.openOutputStream(destination, "w") ?: error("Cannot open backup destination")
        return output.use { createBackupTo(it) }
    }

    /** Creates a scheduled backup in app-private storage without requiring a picker. */
    fun createBackup(destination: File): Int {
        destination.parentFile?.mkdirs()
        return destination.outputStream().buffered().use { createBackupTo(it) }
    }

    private fun createBackupTo(output: OutputStream): Int {
        // Close the helper first so SQLite flushes its WAL into the main database file.
        database.close()
        val dbFile = context.getDatabasePath("site_diary.db")
        require(dbFile.exists()) { "Site Diary database was not found" }
        val attachments = database.allAttachments()
        database.readableDatabase
        database.close()
        var copied = 0
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("site_diary.db")); dbFile.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
            val manifest = StringBuilder("id\tdisplayName\tmimeType\tfileName\n")
            attachments.forEachIndexed { index, item ->
                val fileName = "attachments/${index}_${item.id}.bin"
                val source = try {
                    if (item.uri.startsWith("file:")) File(Uri.parse(item.uri).path ?: "").inputStream()
                    else if (item.uri.startsWith("/")) File(item.uri).inputStream()
                    else context.contentResolver.openInputStream(Uri.parse(item.uri))
                } catch (_: Exception) { null }
                if (source != null) {
                    zip.putNextEntry(ZipEntry(fileName)); source.use { it.copyTo(zip) }; zip.closeEntry()
                    manifest.append(listOf(item.id, clean(item.displayName), clean(item.mimeType), fileName).joinToString("\t")).append('\n')
                    copied++
                }
            }
            zip.putNextEntry(ZipEntry("attachments.tsv")); zip.write(manifest.toString().toByteArray(Charsets.UTF_8)); zip.closeEntry()
        }
        database.readableDatabase
        return copied
    }

    fun restoreBackup(source: Uri): Int {
        val temp = File(context.cacheDir, "site-diary-restore-${System.currentTimeMillis()}").apply { mkdirs() }
        val extracted = mutableMapOf<String, File>()
        var dbSnapshot: File? = null
        context.contentResolver.openInputStream(source)?.use { input -> ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                require(!entry.isDirectory && !entry.name.startsWith("/") && !entry.name.contains("..")) { "Invalid backup archive" }
                when {
                    entry.name == "site_diary.db" -> {
                        val out = File(temp, "site_diary.db"); out.outputStream().use { zip.copyTo(it) }; dbSnapshot = out
                    }
                    entry.name == "attachments.tsv" -> {
                        val out = File(temp, "attachments.tsv"); out.outputStream().use { zip.copyTo(it) }; extracted[entry.name] = out
                    }
                    entry.name.startsWith("attachments/") -> {
                        val out = File(temp, entry.name); out.parentFile?.mkdirs(); out.outputStream().use { zip.copyTo(it) }; extracted[entry.name] = out
                    }
                }
                zip.closeEntry(); entry = zip.nextEntry
            }
        } } ?: error("Cannot read selected backup")

        val snapshot = dbSnapshot ?: error("This ZIP does not contain a Site Diary database")
        val header = snapshot.inputStream().use { ByteArray(16).also { b -> it.read(b) } }
        require(String(header, Charsets.US_ASCII).startsWith("SQLite format 3")) { "Backup database is invalid" }
        database.close()
        val target = context.getDatabasePath("site_diary.db")
        target.parentFile?.mkdirs()
        File(target.path + "-wal").delete(); File(target.path + "-shm").delete()
        snapshot.copyTo(target, overwrite = true)

        val attachmentDir = File(context.filesDir, "restored_attachments").apply { mkdirs() }
        var restored = 0
        val manifest = extracted["attachments.tsv"]
        if (manifest != null) {
            val lines = manifest.readLines(Charsets.UTF_8).drop(1)
            val writable = SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READWRITE)
            try {
                writable.beginTransaction()
                try {
                    lines.forEach { line ->
                        val parts = line.split('\t')
                        if (parts.size >= 4) {
                            val id = parts[0]; val archived = extracted[parts[3]]
                            if (archived != null) {
                                val dest = File(attachmentDir, "$id.bin")
                                archived.copyTo(dest, overwrite = true)
                                writable.execSQL("UPDATE journal_attachments SET uri=? WHERE id=?", arrayOf(dest.absolutePath, id))
                                restored++
                            }
                        }
                    }
                    writable.setTransactionSuccessful()
                } finally { writable.endTransaction() }
            } finally { writable.close() }
        }
        temp.deleteRecursively()
        database.readableDatabase
        return restored
    }

    private fun clean(value: String): String = value.replace("\t", " ").replace("\n", " ").replace("\r", " ")
}

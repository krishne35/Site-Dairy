package com.sitediary.app.sync

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sitediary.app.data.LocalBackupManager
import com.sitediary.app.data.SiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LocalBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        withContext(Dispatchers.IO) {
            val prefs = applicationContext.getSharedPreferences("local_backup_preferences", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("enabled", false)) return@withContext
            val treeUri = prefs.getString("directory_uri", null)?.let(Uri::parse)
            if (treeUri == null) {
                // Safe fallback until the user chooses a folder; this remains app-private.
                val directory = File(applicationContext.filesDir, "local_backups").apply { mkdirs() }
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                LocalBackupManager(applicationContext, SiteDatabase(applicationContext))
                    .createBackup(File(directory, "site-diary-auto-$stamp.zip"))
                val keep = prefs.getInt("keep_count", 10).coerceIn(1, 100)
                directory.listFiles { file -> file.isFile && file.name.endsWith(".zip") }
                    ?.sortedByDescending { it.lastModified() }?.drop(keep)?.forEach { it.delete() }
            } else {
                val directory = DocumentFile.fromTreeUri(applicationContext, treeUri)
                    ?: error("Selected backup directory is no longer available")
                require(directory.canWrite()) { "Selected backup directory is not writable" }
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                val target = directory.createFile("application/zip", "site-diary-auto-$stamp.zip")
                    ?: error("Could not create backup in selected directory")
                try {
                    LocalBackupManager(applicationContext, SiteDatabase(applicationContext)).createBackup(target.uri)
                } catch (e: Exception) {
                    target.delete()
                    throw e
                }
                val keep = prefs.getInt("keep_count", 10).coerceIn(1, 100)
                directory.listFiles().filter { it.isFile && it.name?.startsWith("site-diary-auto-", true) == true && it.name?.endsWith(".zip", true) == true }
                    .sortedByDescending { it.lastModified() }.drop(keep).forEach { it.delete() }
            }
        }
        Result.success()
    } catch (_: Exception) {
        Result.retry()
    }
}

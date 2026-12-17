package com.sitediary.app.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object SyncScheduler {
    fun schedule(context: Context) {
        val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val syncRequest = PeriodicWorkRequestBuilder<SiteDiarySyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "site-diary-auto-sync", ExistingPeriodicWorkPolicy.KEEP, syncRequest
        )
        scheduleLocalBackup(context)
    }

    fun scheduleLocalBackup(context: Context) {
        val prefs = context.getSharedPreferences("local_backup_preferences", Context.MODE_PRIVATE)
        val manager = WorkManager.getInstance(context)
        if (!prefs.getBoolean("enabled", false)) {
            manager.cancelUniqueWork("site-diary-local-backup")
            return
        }
        val hours = prefs.getInt("interval_hours", 24).coerceIn(1, 24)
        // WorkManager periodic jobs have a 15-minute minimum interval.
        val request = PeriodicWorkRequestBuilder<LocalBackupWorker>(hours.coerceAtLeast(1).toLong(), TimeUnit.HOURS).build()
        manager.enqueueUniquePeriodicWork("site-diary-local-backup", ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun stopSync(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork("site-diary-auto-sync")
    }

    fun runNow(context: Context) {
        val request = androidx.work.OneTimeWorkRequestBuilder<SiteDiarySyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(context).enqueue(request)
    }

    fun backupNow(context: Context) {
        val request = androidx.work.OneTimeWorkRequestBuilder<LocalBackupWorker>().build()
        WorkManager.getInstance(context).enqueue(request)
    }
}

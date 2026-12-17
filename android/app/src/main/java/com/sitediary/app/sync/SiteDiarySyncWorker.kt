package com.sitediary.app.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sitediary.app.data.SiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SiteDiarySyncWorker(context:Context, params:WorkerParameters):CoroutineWorker(context,params) {
    override suspend fun doWork():Result = try {
        val credentials=SyncCredentialStore.read(applicationContext)
        if(credentials.serverUrl.isBlank() || credentials.username.isBlank() || credentials.password.isBlank()) {
            Result.success()
        } else {
            withContext(Dispatchers.IO) {
                SyncClient(applicationContext,SiteDatabase(applicationContext)).sync(
                    credentials.serverUrl,credentials.username,credentials.password
                )
            }
            Result.success()
        }
    } catch(e:Exception) {
        Result.retry()
    }
}

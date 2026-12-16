package com.cuentafacil

import android.content.Context
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

internal object DriveSettings {
    fun prefs(context: Context) = context.getSharedPreferences("drive_backup",Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).getBoolean("enabled",false)
    fun enqueue(context: Context) {
        if(!enabled(context)) return
        val request = OneTimeWorkRequestBuilder<DriveWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("cuenta-facil-drive",ExistingWorkPolicy.APPEND_OR_REPLACE,request)
    }
    fun disconnect(context: Context) {
        prefs(context).edit().putBoolean("enabled",false).putString("status","Desconectado").commit()
        WorkManager.getInstance(context).cancelUniqueWork("cuenta-facil-drive")
    }
}
class DriveWorker(context: Context, params: WorkerParameters): CoroutineWorker(context,params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val prefs = DriveSettings.prefs(applicationContext)
        if(!DriveSettings.enabled(applicationContext)) return@withContext Result.success()
        val db = openExpenseDatabase(applicationContext)
        try {
            val token = DriveBackup.token(applicationContext)
            val rows = db.expenses().snapshot()
            if(!DriveSettings.enabled(applicationContext)) return@withContext Result.success()
            DriveBackup.save(token,rows)
            prefs.edit().putLong("lastSuccess",System.currentTimeMillis()).putString("status","Copia verificada").apply()
            Result.success()
        } catch(e: kotlinx.coroutines.CancellationException) { throw e }
        catch(e: DriveAuthorizationRequired) {
            prefs.edit().putString("status","Volvé a conectar Google Drive").apply()
            Result.failure()
        } catch(e: Exception) {
            prefs.edit().putString("status","Copia pendiente · se reintentará").apply()
            Result.retry()
        } finally { db.close() }
    }
}

package com.alladmin.hub.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.alladmin.hub.MainActivity
import com.alladmin.hub.R
import com.alladmin.hub.data.local.AppPreferences
import com.alladmin.hub.data.remote.GitHubUpdateService
import com.alladmin.hub.data.remote.UpdateCheckResult
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefsStore = AppPreferences(applicationContext)
        val prefs = prefsStore.preferences.first()
        if (!prefs.autoCheckUpdates || prefs.githubRepo.isBlank()) {
            return Result.success()
        }

        val service = GitHubUpdateService()
        return when (val result = service.checkLatestRelease(prefs.githubRepo)) {
            is UpdateCheckResult.Success -> {
                val info = result.info
                if (info.isUpdateAvailable && info.versionName != prefs.lastNotifiedVersion) {
                    showUpdateNotification(applicationContext, info.versionName, info.releaseNotes)
                    prefsStore.setLastNotifiedVersion(info.versionName)
                }
                Result.success()
            }
            is UpdateCheckResult.RepoNotConfigured -> Result.success()
            is UpdateCheckResult.Error -> Result.retry()
        }
    }

    companion object {
        const val CHANNEL_ID = "adminhub_updates"
        const val NOTIFICATION_ID = 1001
        const val EXTRA_OPEN_UPDATES = "extra_open_updates"
        private const val UNIQUE_WORK_NAME = "adminhub_periodic_update_check"

        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.update_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.update_channel_desc)
                }
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.createNotificationChannel(channel)
            }
        }

        fun schedule(context: Context, intervalHours: Int, enabled: Boolean) {
            val workManager = WorkManager.getInstance(context)
            if (!enabled) {
                workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
                return
            }

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(
                intervalHours.toLong().coerceAtLeast(1L),
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            workManager.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun showUpdateNotification(context: Context, versionName: String, notes: String) {
            createNotificationChannel(context)
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_UPDATES, true)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val shortNotes = notes.lineSequence().firstOrNull { it.isNotBlank() }?.take(120)
                ?: "اضغط لفتح التطبيق وتثبيت التحديث الجديد مباشرة."

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("تحديث جديد متاح: $versionName")
                .setContentText(shortNotes)
                .setStyle(NotificationCompat.BigTextStyle().bigText(shortNotes))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            runCatching {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            }
        }
    }
}

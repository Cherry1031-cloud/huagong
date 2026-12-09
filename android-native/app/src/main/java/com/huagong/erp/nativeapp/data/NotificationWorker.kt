package com.huagong.erp.nativeapp.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.huagong.erp.nativeapp.MainActivity
import com.huagong.erp.nativeapp.R
import java.util.concurrent.TimeUnit

/**
 * Background polling for the notification center. This is intentionally a
 * local notification fallback: no APNs/FCM credentials are required, but the
 * system may defer work when the app is in Doze mode.
 */
class NotificationWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val session = SessionStore(applicationContext)
        if (!session.isLoggedIn) return Result.success()
        val api = ApiClient(session)
        val count = try {
            api.unreadNotificationCount()
        } catch (e: Exception) {
            return Result.retry()
        }
        if (count > 0) {
            val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val last = prefs.getLong(KEY_LAST, 0)
            if (count != last) {
                notify(count.toInt())
            }
            prefs.edit().putLong(KEY_LAST, count).apply()
        } else {
            applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putLong(KEY_LAST, 0).apply()
        }
        return Result.success()
    }

    private fun notify(count: Int) {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "业务通知", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        if (!NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) {
            return
        }
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            applicationContext, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("有 $count 条未读通知")
            .setContentText("审批、跟进或回款提醒，请打开 App 查看")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    companion object {
        private const val CHANNEL = "huagong_business"
        private const val NOTIFICATION_ID = 1001
        private const val PREFS = "huagong_notification_worker"
        private const val KEY_LAST = "last_unread"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<NotificationWorker>(15, TimeUnit.MINUTES)
                .setInitialDelay(1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "huagong-notification-poll",
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}

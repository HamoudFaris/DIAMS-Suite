package com.dianet.core.mikrotik

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Keeps the process alive (foreground notification + CPU wake lock) while a long router operation runs
 * (adding / deleting / restoring hundreds of cards). The router session itself lives in the app singleton.
 * Start with [start], change the text with [update], and ALWAYS call [stop] when the operation ends.
 */
class MikroTikV6SessionService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            releaseWakeLock()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val text = intent?.getStringExtra(EXTRA_TEXT) ?: "عملية على الراوتر قيد التنفيذ"
        ensureChannel()
        val notification = buildNotification(text)
        try {
            val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
            ServiceCompat.startForeground(this, NOTIF_ID, notification, type)
        } catch (e: Exception) {
            // Foreground start can be refused by the OS (e.g. app in background). The operation still runs.
            stopSelf()
            return START_NOT_STICKY
        }
        acquireWakeLock()
        return START_NOT_STICKY
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("DiaUMS MOBILE")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "عمليات الراوتر", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DiaUMS::RouterOperation")
        }
        if (wakeLock?.isHeld == false) wakeLock?.acquire(60 * 60 * 1000L)
    }

    private fun releaseWakeLock() {
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
    }

    override fun onDestroy() {
        releaseWakeLock()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "diaums_router_operation"
        private const val NOTIF_ID = 1001
        private const val ACTION_STOP = "com.dianet.core.mikrotik.STOP"
        private const val EXTRA_TEXT = "text"

        fun start(context: Context, text: String) {
            try {
                ContextCompat.startForegroundService(
                    context, Intent(context, MikroTikV6SessionService::class.java).putExtra(EXTRA_TEXT, text)
                )
            } catch (_: Exception) { /* operation continues without protection */ }
        }

        fun update(context: Context, text: String) = start(context, text)

        fun stop(context: Context) {
            try {
                context.startService(Intent(context, MikroTikV6SessionService::class.java).setAction(ACTION_STOP))
            } catch (_: Exception) {}
        }
    }
}

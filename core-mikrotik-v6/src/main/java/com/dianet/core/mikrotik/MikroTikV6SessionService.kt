package com.dianet.core.mikrotik

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat

class MikroTikV6SessionService : Service() {
    inner class LocalBinder : Binder() {
        fun getService(): MikroTikV6SessionService = this@MikroTikV6SessionService
    }

    private val binder = LocalBinder()
    val client = RouterOsV6Client()
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    fun startForegroundOperation(statusText: String) {
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("DiaUMS MOBILE â€” ط¬ظ„ط³ط© ط±ط§ظˆطھط± ظ…ط­ظ…ظٹط©")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setOngoing(true)
            .build()
        startForeground(NOTIF_ID, notif)
        acquireWakeLock()
    }

    fun updateNotification(statusText: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("DiaUMS MOBILE â€” ط¬ظ„ط³ط© ط±ط§ظˆطھط± ظ…ط­ظ…ظٹط©")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setOngoing(true)
            .build()
        nm.notify(NOTIF_ID, notif)
    }

    fun releaseOperationLock() {
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
    }

    private fun acquireWakeLock() {
        if (wakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DiaUMS::RouterSessionLock")
        }
        if (wakeLock?.isHeld == false) wakeLock?.acquire(30 * 60 * 1000L)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "ط¬ظ„ط³ط© ط§ظ„ط±ط§ظˆطھط±", NotificationManager.IMPORTANCE_LOW)
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(ch)
        }
    }

    override fun onDestroy() {
        releaseOperationLock()
        client.close()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "diaums_router_session"
        private const val NOTIF_ID = 1001
    }
}
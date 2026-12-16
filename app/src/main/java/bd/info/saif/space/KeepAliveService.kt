package bd.info.saif.space

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder

/**
 * Optional keep-alive: a low-priority foreground notification that helps
 * Android keep SaifSpace (and therefore clone accounts) resident.
 * It cannot guarantee survival — OEM battery managers may still kill
 * the process; the settings row says so honestly.
 */
class KeepAliveService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    "SaifSpace keep-alive",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL)
        } else {
            @Suppress("DEPRECATION") Notification.Builder(this)
        }
        val notification = builder
            .setContentTitle("SaifSpace")
            .setContentText(
"Keeping clone accounts online"
            )
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .setContentIntent(open)
            .build()
        startForeground(NOTIF_ID, notification)
        return START_STICKY
    }

    companion object {
        private const val CHANNEL = "keep_alive"
        private const val NOTIF_ID = 41

        fun setEnabled(c: Context, on: Boolean) {
            val intent = Intent(c, KeepAliveService::class.java)
            try {
                if (on) {
                    if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(intent)
                    else c.startService(intent)
                } else {
                    c.stopService(intent)
                }
            } catch (_: Exception) {
            }
        }
    }
}

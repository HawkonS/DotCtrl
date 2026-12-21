package tech.hawkon.dotctrl.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import tech.hawkon.dotctrl.MainActivity
import tech.hawkon.dotctrl.R
import tech.hawkon.dotctrl.data.DisplayPreferences

/**
 * Keeps the process that hosts [AutoClickAccessibilityService] alive after the task is removed
 * from recents. The accessibility service is still bound by the system; this only gives that
 * process foreground priority and an ongoing status notification.
 */
class AccessibilityKeepAliveService : Service() {
    override fun onCreate() {
        super.onCreate()
        val displayContext = DisplayPreferences(this).language.localizedContext(this)
        val manager = getSystemService(NotificationManager::class.java)
        // The accessibility keep-alive notification is opt-in: the channel starts off. The
        // foreground service still runs when the channel is hidden (it remains visible in the
        // system's FGS Task Manager), and users can enable notifications from system settings.
        manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        val channel = NotificationChannel(
            CHANNEL_ID,
            displayContext.getString(R.string.ui_keepalive_channel_name),
            NotificationManager.IMPORTANCE_NONE,
        ).apply {
            description = displayContext.getString(R.string.ui_keepalive_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!isAccessibilityServiceEnabled(this)) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification {
        val displayContext = DisplayPreferences(this).language.localizedContext(this)
        val launch = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            this,
            0,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(displayContext.getString(R.string.ui_keepalive_notification_title))
            .setContentText(displayContext.getString(R.string.ui_keepalive_notification_text))
            .setContentIntent(pending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "dotctrl_accessibility_silent"
        private const val LEGACY_CHANNEL_ID = "dotctrl_accessibility"
        private const val NOTIFICATION_ID = 1001

        fun ensureRunning(context: Context) {
            if (!isAccessibilityServiceEnabled(context)) return
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, AccessibilityKeepAliveService::class.java))
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AccessibilityKeepAliveService::class.java))
        }
    }
}

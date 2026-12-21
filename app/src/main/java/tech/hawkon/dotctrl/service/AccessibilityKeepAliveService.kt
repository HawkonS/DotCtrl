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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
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
        // POST_NOTIFICATIONS is intentionally not declared: Android 13+ keeps the foreground
        // notification hidden without prompting. On Android 12 and lower the notification
        // service may temporarily promote an FGS channel from NONE to LOW when it is posted;
        // onStartCommand restores the requested hidden importance afterwards.
        manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        createSilentChannel(displayContext)
    }

    private fun createSilentChannel(displayContext: Context) {
        val manager = getSystemService(NotificationManager::class.java)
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
        } catch (failure: Exception) {
            Log.w(TAG, "Could not start the accessibility keep-alive foreground service", failure)
            stopSelf()
            return START_NOT_STICKY
        }
        running = true
        // NotificationManagerService can auto-raise a foreground-service channel from NONE to
        // LOW even when the app lacks notification permission. Re-apply our requested hidden
        // importance; if the user explicitly changed the channel, Android ignores this update.
        createSilentChannel(DisplayPreferences(this).language.localizedContext(this))
        // The FGS notification is enqueued asynchronously by ActivityManagerService. Re-apply
        // once after that hand-off so the channel cannot remain auto-promoted to LOW.
        Handler(Looper.getMainLooper()).postDelayed({
            createSilentChannel(DisplayPreferences(this).language.localizedContext(this))
        }, 300L)
        if (!isAccessibilityServiceEnabled(this)) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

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
        private const val TAG = "DotCtrl"
        private const val CHANNEL_ID = "dotctrl_accessibility_silent"
        private const val LEGACY_CHANNEL_ID = "dotctrl_accessibility"
        private const val NOTIFICATION_ID = 1001

        @Volatile
        private var running = false

        fun ensureRunning(context: Context): Boolean {
            if (!isAccessibilityServiceEnabled(context)) return false
            if (running) return true
            return runCatching {
                ContextCompat.startForegroundService(context, Intent(context, AccessibilityKeepAliveService::class.java))
                true
            }.onFailure {
                // Android 15 may reject a background FGS start from onServiceConnected. The app
                // retries when it returns to the foreground or shows the overlay; keep a log
                // instead of silently hiding the platform refusal.
                Log.w(TAG, "Could not request accessibility keep-alive service", it)
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            running = false
            context.stopService(Intent(context, AccessibilityKeepAliveService::class.java))
        }
    }
}

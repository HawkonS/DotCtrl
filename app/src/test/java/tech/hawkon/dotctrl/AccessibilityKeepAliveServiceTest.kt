package tech.hawkon.dotctrl

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowApplication
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowService
import tech.hawkon.dotctrl.service.AccessibilityKeepAliveService
import tech.hawkon.dotctrl.service.AutoClickAccessibilityService
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AccessibilityKeepAliveServiceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private var previousEnabledServices: String? = null

    @Before fun preserveEnabledServices() {
        previousEnabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        )
    }

    @After fun restoreEnabledServices() {
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            previousEnabledServices,
        )
    }

    @Test fun startsForegroundOnlyWhileAccessibilityServiceIsEnabled() {
        val application = Shadow.extract<ShadowApplication>(context)
        val manager = context.getSystemService(NotificationManager::class.java)

        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ComponentName(context, AutoClickAccessibilityService::class.java).flattenToString(),
        )
        application.clearStartedServices()
        AccessibilityKeepAliveService.ensureRunning(context)
        assertEquals(
            AccessibilityKeepAliveService::class.java.name,
            application.nextStartedService?.component?.className,
        )

        val channelId = "dotctrl_accessibility_silent"
        val controller = Robolectric.buildService(AccessibilityKeepAliveService::class.java).create()
        val service = controller.get()
        try {
            // Simulate NotificationManagerService auto-promoting an FGS channel before our
            // post-start restore runs.
            manager.createNotificationChannel(NotificationChannel(channelId, "keepalive", NotificationManager.IMPORTANCE_LOW))
            service.onStartCommand(Intent(context, AccessibilityKeepAliveService::class.java), 0, 1)
            val shadowService = Shadow.extract<ShadowService>(service)
            val notification = shadowService.lastForegroundNotification
            assertNotNull(notification)
            assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
            assertTrue(manager.notificationChannels.any { channel -> channel.id == channelId && channel.importance == NotificationManager.IMPORTANCE_NONE })

            // The system can promote again after the service returns; the delayed restore
            // must hide it once more.
            manager.createNotificationChannel(NotificationChannel(channelId, "keepalive", NotificationManager.IMPORTANCE_LOW))
            ShadowLooper.getShadowMainLooper().idleFor(Duration.ofMillis(300))
            assertTrue(manager.notificationChannels.any { channel -> channel.id == channelId && channel.importance == NotificationManager.IMPORTANCE_NONE })
        } finally {
            controller.destroy()
        }

        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "other.package/.OtherService",
        )
        application.clearStartedServices()
        AccessibilityKeepAliveService.ensureRunning(context)
        assertNull(application.nextStartedService)
    }
}

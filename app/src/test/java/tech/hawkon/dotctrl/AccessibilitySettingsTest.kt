package tech.hawkon.dotctrl

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowActivity
import org.robolectric.shadows.ShadowSettings
import tech.hawkon.dotctrl.data.AppLanguage
import tech.hawkon.dotctrl.data.DisplayPreferences
import tech.hawkon.dotctrl.service.AutoClickAccessibilityService
import tech.hawkon.dotctrl.service.RuntimeState
import tech.hawkon.dotctrl.service.RuntimeStatus

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h900dp")
class AccessibilitySettingsTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private lateinit var controller: ActivityController<MainActivity>
    private var previousEnabledServices: String? = null
    private var previousStatus: RuntimeStatus? = null

    private fun launchWithoutAccessibility() {
        DisplayPreferences(context).preferences.edit().clear().commit()
        DisplayPreferences(context).language = AppLanguage.CHINESE
        ShadowSettings.setCanDrawOverlays(true)
        previousEnabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        )
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "other.package/.OtherService",
        )
        previousStatus = RuntimeState.status.value
        RuntimeState.update { it.copy(connected = false) }
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        compose.waitForIdle()
    }

    private fun cleanup() {
        if (::controller.isInitialized) controller.pause().stop().destroy()
        previousStatus?.let { RuntimeState.update { _ -> it } }
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            previousEnabledServices,
        )
        ShadowSettings.setCanDrawOverlays(false)
    }

    @Test fun accessibilityPermissionOpensTheDotCtrlServiceDetailsPage() {
        launchWithoutAccessibility()
        try {
            compose.onNodeWithText("无障碍服务").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("开启无障碍服务").assertIsDisplayed()
            compose.onNodeWithText("前往系统设置").performClick()
            compose.waitForIdle()

            val started = Shadow.extract<ShadowActivity>(controller.get()).nextStartedActivityForResult
            assertEquals("android.settings.ACCESSIBILITY_DETAILS_SETTINGS", started.intent.action)
            assertEquals(
                ComponentName(context, AutoClickAccessibilityService::class.java).flattenToString(),
                started.intent.getStringExtra(Intent.EXTRA_COMPONENT_NAME),
            )
        } finally {
            cleanup()
        }
    }
}

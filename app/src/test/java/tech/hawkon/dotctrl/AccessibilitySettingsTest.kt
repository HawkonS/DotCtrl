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
import tech.hawkon.dotctrl.data.AgreementStore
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
        context.getSharedPreferences("app_agreement", Context.MODE_PRIVATE).edit().clear().commit()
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

    @Test fun permissionPageShowsStartTitleAndAgreementLink() {
        launchWithoutAccessibility()
        try {
            compose.onNodeWithText("开始使用点控").assertIsDisplayed()
            compose.onNodeWithText("权限管理").assertDoesNotExist()
            compose.onNodeWithText("《用户协议》").assertIsDisplayed()
            compose.onNodeWithText("同意并继续").assertIsNotEnabled()

            compose.onNodeWithText("《用户协议》").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("适用范围").assertIsDisplayed()
            compose.onNodeWithText("开始使用点控").assertDoesNotExist()
            compose.onNodeWithContentDescription("返回").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("开始使用点控").assertIsDisplayed()

            compose.onNodeWithContentDescription("未同意用户协议").performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("已同意用户协议").assertIsDisplayed()
            compose.onNodeWithText("快速设置").assertIsEnabled()
            compose.runOnIdle {
                assertEquals(true, AgreementStore(context).read())
                controller.get().recreate()
            }
            compose.waitForIdle()
            compose.onNodeWithContentDescription("已同意用户协议").assertIsDisplayed()
            compose.onNodeWithText("快速设置").assertIsEnabled()
        } finally {
            cleanup()
        }
    }

    @Test fun agreementAllowsEnteringWorkbenchAfterPermissionsBecomeReady() {
        launchWithoutAccessibility()
        try {
            Settings.Secure.putString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                ComponentName(context, AutoClickAccessibilityService::class.java).flattenToString(),
            )
            RuntimeState.update { it.copy(connected = true) }
            compose.runOnIdle {
                controller.pause()
                controller.resume()
            }
            compose.waitForIdle()
            compose.onNodeWithText("开始使用点控").assertIsDisplayed()
            compose.onNodeWithText("同意并继续").assertIsNotEnabled()

            compose.onNodeWithContentDescription("未同意用户协议").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("进入工作台").assertIsEnabled()
            compose.onNodeWithText("进入工作台").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("单点连点").assertIsDisplayed()
            compose.onNodeWithText("开始使用点控").assertDoesNotExist()
        } finally {
            cleanup()
        }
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

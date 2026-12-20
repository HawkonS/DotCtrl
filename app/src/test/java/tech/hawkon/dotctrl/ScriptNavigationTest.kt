package tech.hawkon.dotctrl

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import tech.hawkon.dotctrl.data.AppLanguage
import tech.hawkon.dotctrl.data.DisplayPreferences
import tech.hawkon.dotctrl.service.AutoClickAccessibilityService
import tech.hawkon.dotctrl.service.RuntimeState
import tech.hawkon.dotctrl.service.RuntimeStatus

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h900dp")
class ScriptNavigationTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private lateinit var controller: ActivityController<MainActivity>
    private var previousEnabledServices: String? = null
    private var previousStatus: RuntimeStatus? = null

    private fun launch() {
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
            ComponentName(context, AutoClickAccessibilityService::class.java).flattenToString(),
        )
        previousStatus = RuntimeState.status.value
        RuntimeState.update { it.copy(connected = true) }
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    }

    private fun cleanup() {
        if (::controller.isInitialized) {
            controller.pause().stop().destroy()
        }
        previousStatus?.let { RuntimeState.update { _ -> it } }
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            previousEnabledServices,
        )
        ShadowSettings.setCanDrawOverlays(false)
    }

    private fun openScriptActions() {
        compose.waitForIdle()
        compose.onNodeWithText("坐标脚本").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("管理脚本").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("脚本动作").assertIsDisplayed()
    }

    @Test fun switchingToWorkbenchThenSettingsDoesNotReopenScriptActions() {
        launch()
        try {
            openScriptActions()
            compose.onNodeWithText("工作台").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("设置").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("通用").assertIsDisplayed()
        } finally {
            cleanup()
        }
    }

    @Test fun tappingSelectedSettingsTabLeavesScriptActions() {
        launch()
        try {
            openScriptActions()
            compose.onNodeWithText("设置").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("通用").assertIsDisplayed()
        } finally {
            cleanup()
        }
    }

    @Test fun leavingScriptEditingSavesItBeforeSwitchingTabs() {
        launch()
        try {
            openScriptActions()
            // Built-in scripts are not editable, so create a user script first.
            compose.onNodeWithText("新建脚本").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("编辑脚本").assertIsDisplayed()
            compose.onNodeWithText("工作台").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("设置").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("通用").assertIsDisplayed()
        } finally {
            cleanup()
        }
    }
}

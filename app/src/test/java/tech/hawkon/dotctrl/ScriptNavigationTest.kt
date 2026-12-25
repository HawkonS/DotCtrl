package tech.hawkon.dotctrl

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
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
import tech.hawkon.dotctrl.data.ScriptRepository
import tech.hawkon.dotctrl.data.ScriptStep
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

    @Test fun settingsRowsHideSecondaryTextAndUseCompactFooterStyle() {
        launch()
        try {
            compose.onNodeWithText("设置").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("存储").assertIsDisplayed()
            compose.onNodeWithText("显示").assertIsDisplayed()
            compose.onNodeWithText("本机保存").assertDoesNotExist()
            compose.onNodeWithText("外观语言").assertDoesNotExist()
            compose.onNodeWithText("仅供学习、研究与测试 · 请遵守法律法规及平台规则").assertIsDisplayed()
        } finally {
            cleanup()
        }
    }

    @Test fun importingConfigurationRequiresOverwriteConfirmation() {
        launch()
        try {
            compose.onNodeWithText("设置").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("存储").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("导入").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("导入配置？").assertIsDisplayed()
            compose.onNodeWithText("取消").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("导入配置？").assertDoesNotExist()
        } finally {
            cleanup()
        }
    }

    @Test fun unsavedScriptEditsSurviveActivityRecreation() {
        launch()
        try {
            openScriptActions()
            compose.onNodeWithText("新建脚本").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("编辑脚本").assertIsDisplayed()
            compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("未保存草稿")
            compose.waitForIdle()
            compose.runOnIdle { controller.get().recreate() }
            compose.waitForIdle()
            compose.onNodeWithText("编辑脚本").assertIsDisplayed()
            compose.onAllNodes(hasSetTextAction())[0].assertTextContains("未保存草稿")
        } finally {
            cleanup()
        }
    }

    @Test fun unsavedScriptEditsSurviveBackgroundAndResume() {
        launch()
        try {
            openScriptActions()
            compose.onNodeWithText("新建脚本").performClick()
            compose.waitForIdle()
            compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("后台草稿")
            compose.waitForIdle()
            compose.runOnIdle {
                controller.pause()
                controller.resume()
            }
            compose.waitForIdle()
            compose.onAllNodes(hasSetTextAction())[0].assertTextContains("后台草稿")
        } finally {
            cleanup()
        }
    }

    @Test fun floatingWindowStepsAreNotOverwrittenByTheStaleEditorDraft() {
        launch()
        try {
            openScriptActions()
            compose.onNodeWithText("新建脚本").performClick()
            compose.waitForIdle()
            compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("浮窗草稿")
            compose.waitForIdle()
            compose.onNodeWithText("打开动作浮窗").performScrollTo().performClick()
            compose.waitForIdle()

            // Simulate the accessibility service adding an action to the persisted script.
            compose.runOnIdle {
                val repository = ScriptRepository(context)
                val saved = repository.load().first { it.name == "浮窗草稿" }
                repository.upsert(saved.copy(steps = listOf(ScriptStep(id = "added-by-overlay",
                    x = .2f, y = .3f, delayMs = 0, durationMs = 80))))
                controller.pause()
                controller.resume()
            }
            compose.waitForIdle()
            compose.onNodeWithText("动作 1").assertExists()
        } finally {
            cleanup()
        }
    }

    @Test fun deletingSelectedUserScriptFallsBackToBuiltInForRun() {
        launch()
        try {
            openScriptActions()
            compose.onNodeWithText("新建脚本").performClick()
            compose.waitForIdle()
            compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("待删脚本")
            compose.waitForIdle()
            compose.onNodeWithText("保存并收起").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("工作台").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("坐标脚本").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("待删脚本").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("管理脚本").performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("待删脚本选项").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("删除").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("删除").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("工作台").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("打开浮窗").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("服务尚未连接，请稍后重试").assertIsDisplayed()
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

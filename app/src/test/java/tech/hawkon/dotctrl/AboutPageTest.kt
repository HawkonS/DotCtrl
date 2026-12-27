package tech.hawkon.dotctrl

import android.content.ComponentName
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowActivity
import org.robolectric.shadows.ShadowApplication
import org.robolectric.shadows.ShadowSettings
import tech.hawkon.dotctrl.data.AppLanguage
import tech.hawkon.dotctrl.data.DisplayPreferences
import tech.hawkon.dotctrl.service.AutoClickAccessibilityService
import tech.hawkon.dotctrl.service.RuntimeState

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h900dp")
class AboutPageTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private lateinit var controller: ActivityController<MainActivity>
    private var previousEnabledServices: String? = null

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
        RuntimeState.update { it.copy(connected = true) }
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        compose.waitForIdle()
    }

    private fun cleanup() {
        if (::controller.isInitialized) controller.pause().stop().destroy()
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            previousEnabledServices,
        )
        ShadowSettings.setCanDrawOverlays(false)
    }

    private fun openSettings() {
        compose.onNodeWithText("设置").performClick()
        compose.waitForIdle()
    }

    private fun openAbout() {
        compose.onNodeWithText("关于我们").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("关于点控").assertIsDisplayed()
    }

    @Test fun settingsPlacesVersionRowAboveAboutUsAndOpensAboutPage() {
        launch()
        try {
            openSettings()
            val version = compose.onNodeWithText("版本信息")
            val about = compose.onNodeWithText("关于我们")
            version.performScrollTo().assertIsDisplayed()
            about.performScrollTo().assertIsDisplayed()
            assertTrue(version.fetchSemanticsNode().boundsInRoot.top < about.fetchSemanticsNode().boundsInRoot.top)

            about.performClick()
            compose.waitForIdle()
            compose.onNodeWithText("关于点控").assertIsDisplayed()
            compose.onNodeWithText("点控 DotCtrl").assertIsDisplayed()
            compose.onNodeWithText("Android 无 Root 坐标点击与手势脚本工具").assertIsDisplayed()
            compose.onNodeWithText("代码仓库").assertIsDisplayed()
            compose.onNodeWithText("用户协议").assertIsDisplayed()
            compose.onNodeWithText("使用说明").assertIsDisplayed()
            compose.onNodeWithText("邮件联系").assertIsDisplayed()
            compose.onNodeWithText("遇到问题或有建议？欢迎发邮件联系").assertIsDisplayed()
            compose.onNodeWithText("dotctrl@mail.hawkon.tech").assertIsDisplayed()
            compose.onNodeWithText("准备就绪").assertIsDisplayed()
            compose.onNodeWithText("工作台").assertIsDisplayed()
            compose.onNodeWithText("设置").assertIsDisplayed()

            compose.onNodeWithText("开源协议").assertDoesNotExist()
            compose.onNodeWithText("第三方组件").assertDoesNotExist()
            compose.onNodeWithText("项目与文档").assertDoesNotExist()
            compose.onNodeWithText("使用提示").assertDoesNotExist()
            compose.onNodeWithText("仅供学习、研究与测试 · 请遵守法律法规及平台规则").assertDoesNotExist()
            compose.onNodeWithText("Copyright © 2026 HawkonS and contributors").assertIsDisplayed()
            compose.onNodeWithText("Copyright © 2026 HawkonS and contributors.").assertDoesNotExist()
            compose.onNodeWithText("基于 GNU AGPL-3.0-only 发布").assertDoesNotExist()
            compose.onNodeWithText("基于 GNU AGPL-3.0-only 发布。").assertDoesNotExist()
        } finally {
            cleanup()
        }
    }

    @Test fun repositoryButtonOpensTheProjectPage() {
        launch()
        try {
            openSettings()
            openAbout()
            val shadow = Shadow.extract<ShadowActivity>(controller.get())
            compose.onNodeWithText("代码仓库").performClick()
            compose.waitForIdle()
            val intent = shadow.nextStartedActivity
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals("https://github.com/HawkonS/DotCtrl", intent.dataString)
        } finally {
            cleanup()
        }
    }

    @Test fun emailButtonOpensTheMailClient() {
        launch()
        try {
            openSettings()
            openAbout()
            val shadow = Shadow.extract<ShadowActivity>(controller.get())
            compose.onNodeWithText("邮件联系").performClick()
            compose.waitForIdle()
            val intent = shadow.nextStartedActivity
            assertEquals(Intent.ACTION_SENDTO, intent.action)
            assertEquals("mailto:dotctrl@mail.hawkon.tech", intent.dataString)
        } finally {
            cleanup()
        }
    }

    @Test fun emailAddressOpensTheMailClientAgain() {
        launch()
        try {
            openSettings()
            openAbout()
            val shadow = Shadow.extract<ShadowActivity>(controller.get())
            compose.onNodeWithText("dotctrl@mail.hawkon.tech").assertHasClickAction().performClick()
            compose.waitForIdle()
            val intent = shadow.nextStartedActivity
            assertEquals(Intent.ACTION_SENDTO, intent.action)
            assertEquals("mailto:dotctrl@mail.hawkon.tech", intent.dataString)
        } finally {
            cleanup()
        }
    }

    @Test fun emailButtonCopiesTheAddressWhenNoMailAppIsAvailable() {
        launch()
        try {
            openSettings()
            openAbout()
            val shadowApplication = Shadow.extract<ShadowApplication>(context)
            shadowApplication.checkActivities(true)
            try {
                compose.onNodeWithText("邮件联系").performClick()
                compose.waitForIdle()
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                assertEquals("dotctrl@mail.hawkon.tech", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
                compose.onNodeWithText("未找到可用的邮件应用，已复制邮箱：dotctrl@mail.hawkon.tech").assertIsDisplayed()
            } finally {
                shadowApplication.checkActivities(false)
            }
        } finally {
            cleanup()
        }
    }

    @Test fun agreementAndUsageGuideAreFullPagesWithBackNavigation() {
        launch()
        try {
            openSettings()
            openAbout()

            compose.onNodeWithText("用户协议").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("用户协议").assertIsDisplayed()
            compose.onNodeWithText("适用范围").assertIsDisplayed()
            compose.onNodeWithText("使用规范").assertExists()
            compose.onNodeWithText("准备就绪").assertDoesNotExist()
            compose.onNodeWithText("工作台").assertDoesNotExist()
            compose.onNodeWithText("设置").assertDoesNotExist()
            compose.onNodeWithText("更新日期：2026-12-20").performScrollTo().assertIsDisplayed()

            compose.onNodeWithContentDescription("返回").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("关于点控").assertIsDisplayed()

            compose.onNodeWithText("使用说明").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("使用说明").assertIsDisplayed()
            compose.onNodeWithText("权限与连接").assertIsDisplayed()
            compose.onNodeWithText("单点连点").assertExists()
            compose.onNodeWithText("准备就绪").assertDoesNotExist()
            compose.onNodeWithText("工作台").assertDoesNotExist()
            compose.onNodeWithText("设置").assertDoesNotExist()
            compose.onNodeWithText("版本 ${BuildConfig.VERSION_NAME} · AGPL-3.0-only").performScrollTo().assertIsDisplayed()

            compose.runOnIdle { controller.get().onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()
            compose.onNodeWithText("关于点控").assertIsDisplayed()
        } finally {
            cleanup()
        }
    }

    @Test fun bottomTabsAndBackLeaveAboutPage() {
        launch()
        try {
            openSettings()
            openAbout()
            compose.onNodeWithText("工作台").performClick()
            compose.waitForIdle()
            openSettings()
            openAbout()
            compose.onNodeWithText("设置").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("通用").assertIsDisplayed()
            compose.onNodeWithText("关于我们").performScrollTo().performClick()
            compose.waitForIdle()
            compose.runOnIdle { controller.get().onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()
            compose.onNodeWithText("通用").assertIsDisplayed()
        } finally {
            cleanup()
        }
    }
}

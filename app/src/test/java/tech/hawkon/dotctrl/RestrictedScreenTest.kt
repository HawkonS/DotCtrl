package tech.hawkon.dotctrl

import android.app.KeyguardManager
import android.content.Context
import android.graphics.Rect
import android.os.PowerManager
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.LinearLayout
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowAccessibilityService
import org.robolectric.shadows.ShadowAccessibilityWindowInfo
import org.robolectric.shadows.ShadowKeyguardManager
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowPowerManager
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowWindowManagerImpl
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import tech.hawkon.dotctrl.data.AppLanguage
import tech.hawkon.dotctrl.data.ClickSettings
import tech.hawkon.dotctrl.data.ClickSettingsStore
import tech.hawkon.dotctrl.data.DisplayPreferences
import tech.hawkon.dotctrl.service.AutoClickAccessibilityService
import tech.hawkon.dotctrl.service.RunPhase
import tech.hawkon.dotctrl.service.RuntimeState
import tech.hawkon.dotctrl.service.screenArea
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class RestrictedScreenTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val previousStatus = RuntimeState.status.value
    private lateinit var controller: ServiceController<AutoClickAccessibilityService>
    private lateinit var service: AutoClickAccessibilityService
    private lateinit var accessibility: ShadowAccessibilityService
    private lateinit var run: View

    @Before fun prepareRun() {
        val windowConfiguration = ReflectionHelpers.getField<Any>(context.resources.configuration, "windowConfiguration")
        ReflectionHelpers.callInstanceMethod<Unit>(windowConfiguration, "setMaxBounds",
            ClassParameter.from(Rect::class.java, Rect(0, 0, 1080, 2400)))
        ShadowSettings.setCanDrawOverlays(true)
        Shadow.extract<ShadowPowerManager>(context.getSystemService(PowerManager::class.java)).setIsInteractive(true)
        Shadow.extract<ShadowKeyguardManager>(context.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(false)
        DisplayPreferences(context).language = AppLanguage.CHINESE
        controller = Robolectric.buildService(AutoClickAccessibilityService::class.java).create()
        service = controller.get()
        accessibility = Shadow.extract(service)
        accessibility.setCanDispatchGestures(true)
        ReflectionHelpers.callInstanceMethod<Unit>(service, "onServiceConnected")
        ClickSettingsStore(service).write(ClickSettings(x = .8f, y = .8f, positionSet = true,
            continuous = true, orientation = service.screenArea().orientation))
        service.prepare()
        ShadowLooper.idleMainLooper()
        val manager = Shadow.extract<ShadowWindowManagerImpl>(service.getSystemService(WindowManager::class.java))
        val panel = manager.views.filterIsInstance<LinearLayout>().single()
        run = (panel.getChildAt(0) as LinearLayout).getChildAt(0)
    }

    @After fun destroyService() {
        controller.destroy()
        ShadowLooper.idleMainLooper()
        RuntimeState.update { previousStatus }
        ShadowSettings.setCanDrawOverlays(false)
    }

    @Test fun lateSystemUiEventAfterTargetRegainsFocusDoesNotBlockStart() {
        setFocusedWindow(TARGET)
        windowStateChanged(SYSTEM_UI, "android.widget.FrameLayout", fullScreen = false)

        run.performClick()
        ShadowLooper.idleMainLooper()

        assertEquals(RunPhase.COUNTDOWN, RuntimeState.status.value.phase)
        assertEquals(3, RuntimeState.status.value.countdownSeconds)
        advance(3_000)
        assertEquals(RunPhase.RUNNING, RuntimeState.status.value.phase)
        assertEquals(1, accessibility.gesturesDispatched.size)
    }

    @Test fun focusedSystemUiWindowBlocksStart() {
        setFocusedWindow(SYSTEM_UI)
        windowStateChanged(SYSTEM_UI, "android.widget.FrameLayout", fullScreen = false)

        run.performClick()
        ShadowLooper.idleMainLooper()

        assertEquals(RunPhase.ERROR, RuntimeState.status.value.phase)
        assertEquals("当前为系统或安全界面，请返回目标应用", RuntimeState.status.value.message)
        assertTrue(accessibility.gesturesDispatched.isEmpty())
    }

    @Test fun focusedSystemUiWindowDuringCountdownStopsWithoutDispatchingAndAllowsRetry() {
        setFocusedWindow(TARGET)
        run.performClick()
        ShadowLooper.idleMainLooper()
        assertEquals(RunPhase.COUNTDOWN, RuntimeState.status.value.phase)

        setFocusedWindow(SYSTEM_UI)
        windowStateChanged(SYSTEM_UI, "android.widget.FrameLayout", fullScreen = false)
        ShadowLooper.idleMainLooper()
        assertEquals(RunPhase.STOPPED, RuntimeState.status.value.phase)
        assertEquals("进入系统或安全界面，已停止", RuntimeState.status.value.message)

        advance(3_000)
        assertTrue(accessibility.gesturesDispatched.isEmpty())

        setFocusedWindow(TARGET)
        windowStateChanged(TARGET, "$TARGET.MainActivity", fullScreen = true)
        run.performClick()
        ShadowLooper.idleMainLooper()
        assertEquals(RunPhase.COUNTDOWN, RuntimeState.status.value.phase)
        advance(3_000)
        assertEquals(RunPhase.RUNNING, RuntimeState.status.value.phase)
        assertEquals(1, accessibility.gesturesDispatched.size)
    }

    @Test fun focusedSystemUiWindowWhileRunningStopsImmediately() {
        setFocusedWindow(TARGET)
        run.performClick()
        advance(3_000)
        assertEquals(RunPhase.RUNNING, RuntimeState.status.value.phase)
        assertEquals(1, accessibility.gesturesDispatched.size)

        setFocusedWindow(SYSTEM_UI)
        windowStateChanged(SYSTEM_UI, "android.widget.FrameLayout", fullScreen = false)
        ShadowLooper.idleMainLooper()

        assertEquals(RunPhase.STOPPED, RuntimeState.status.value.phase)
        assertEquals("进入系统或安全界面，已停止", RuntimeState.status.value.message)
        advance(5_000)
        // The original gesture plus the 1ms no-op gesture dispatched to cancel it.
        assertEquals(2, accessibility.gesturesDispatched.size)
    }

    @Test fun focusedSystemUiWindowWhileRunningStopsFromWindowsChangedEvent() {
        setFocusedWindow(TARGET)
        run.performClick()
        advance(3_000)
        assertEquals(RunPhase.RUNNING, RuntimeState.status.value.phase)

        setFocusedWindow(SYSTEM_UI)
        val event = AccessibilityEvent().apply { eventType = AccessibilityEvent.TYPE_WINDOWS_CHANGED }
        service.onAccessibilityEvent(event)
        ShadowLooper.idleMainLooper()

        assertEquals(RunPhase.STOPPED, RuntimeState.status.value.phase)
        assertEquals("进入系统或安全界面，已停止", RuntimeState.status.value.message)
    }

    @Test fun lateSystemUiEventWhileTargetIsStillFocusedDoesNotStopRun() {
        setFocusedWindow(TARGET)
        run.performClick()
        advance(3_000)
        assertEquals(RunPhase.RUNNING, RuntimeState.status.value.phase)

        windowStateChanged(SYSTEM_UI, "android.widget.FrameLayout", fullScreen = false)
        ShadowLooper.idleMainLooper()

        assertEquals(RunPhase.RUNNING, RuntimeState.status.value.phase)
        assertEquals(1, accessibility.gesturesDispatched.size)
    }

    @Test fun focusedRestrictedApplicationBlocksStartAndReturningClearsIt() {
        setFocusedWindow(SETTINGS)
        run.performClick()
        ShadowLooper.idleMainLooper()

        assertEquals(RunPhase.ERROR, RuntimeState.status.value.phase)
        assertEquals("当前为系统或安全界面，请返回目标应用", RuntimeState.status.value.message)
        assertTrue(accessibility.gesturesDispatched.isEmpty())

        setFocusedWindow(TARGET)
        windowStateChanged(TARGET, "$TARGET.MainActivity", fullScreen = true)
        run.performClick()
        ShadowLooper.idleMainLooper()
        assertEquals(RunPhase.COUNTDOWN, RuntimeState.status.value.phase)
        advance(3_000)
        assertEquals(RunPhase.RUNNING, RuntimeState.status.value.phase)
        assertEquals(1, accessibility.gesturesDispatched.size)
    }

    @Test fun pollDetectsRestrictedWindowWhenAccessibilityEventIsDropped() {
        setFocusedWindow(TARGET)
        run.performClick()
        advance(3_000)
        assertEquals(RunPhase.RUNNING, RuntimeState.status.value.phase)

        setFocusedWindow(SETTINGS)
        ShadowLooper.idleMainLooper()
        advance(250)

        assertEquals(RunPhase.STOPPED, RuntimeState.status.value.phase)
        assertEquals("当前为系统或安全界面，请返回目标应用", RuntimeState.status.value.message)
    }

    @Test fun focusedPermissionControllerBlocksStart() {
        setFocusedWindow("com.google.android.permissioncontroller")
        run.performClick()
        ShadowLooper.idleMainLooper()

        assertEquals(RunPhase.ERROR, RuntimeState.status.value.phase)
        assertEquals("当前为系统或安全界面，请返回目标应用", RuntimeState.status.value.message)
        assertTrue(accessibility.gesturesDispatched.isEmpty())
    }

    @Test fun windowStateEventsRemainFallbackWhenWindowsAreUnavailable() {
        accessibility.setWindows(emptyList())
        windowStateChanged(SETTINGS, "com.android.settings.homepage.SettingsHomepageActivity", fullScreen = true)
        run.performClick()
        ShadowLooper.idleMainLooper()

        assertEquals(RunPhase.ERROR, RuntimeState.status.value.phase)
        assertEquals("当前为系统或安全界面，请返回目标应用", RuntimeState.status.value.message)
        assertTrue(accessibility.gesturesDispatched.isEmpty())
    }

    private fun setFocusedWindow(packageName: String) {
        val root = AccessibilityNodeInfo.obtain().apply { this.packageName = packageName }
        val window = AccessibilityWindowInfo()
        Shadow.extract<ShadowAccessibilityWindowInfo>(window).apply {
            setRoot(root)
            setFocused(true)
            setActive(true)
        }
        accessibility.setWindows(listOf(window))
    }

    private fun windowStateChanged(packageName: String, className: String, fullScreen: Boolean) {
        val event = AccessibilityEvent().apply {
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            this.packageName = packageName
            this.className = className
            isFullScreen = fullScreen
        }
        service.onAccessibilityEvent(event)
    }

    private fun advance(millis: Long) { ShadowLooper.getShadowMainLooper().idleFor(Duration.ofMillis(millis)) }

    private companion object {
        const val TARGET = "com.example.target"
        const val SYSTEM_UI = "com.android.systemui"
        const val SETTINGS = "com.android.settings"
    }
}

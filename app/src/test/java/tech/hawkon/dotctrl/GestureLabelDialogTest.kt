package tech.hawkon.dotctrl

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tech.hawkon.dotctrl.data.AppLanguage
import tech.hawkon.dotctrl.data.GestureType
import tech.hawkon.dotctrl.ui.DotCtrlTheme
import tech.hawkon.dotctrl.ui.GestureChoices

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h900dp")
class GestureLabelDialogTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun gestureChipsInsideADialogUseTheOuterLocalizedContext() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val english = AppLanguage.ENGLISH.localizedContext(activity)
        activity.setContent {
            CompositionLocalProvider(
                LocalContext provides english,
                LocalConfiguration provides english.resources.configuration,
            ) {
                DotCtrlTheme {
                    val context = LocalContext.current
                    AlertDialog(
                        onDismissRequest = {},
                        confirmButton = { Text("OK") },
                        text = { GestureChoices(context, GestureType.TAP,
                            listOf(GestureType.TAP, GestureType.LONG_PRESS), true) {} },
                    )
                }
            }
        }
        try {
            compose.waitForIdle()
            compose.onNodeWithText("Tap").assertExists()
            compose.onNodeWithText("Long press").assertExists()
            compose.onNodeWithText("点击").assertDoesNotExist()
            compose.onNodeWithText("长按").assertDoesNotExist()
        } finally {
            controller.pause().stop().destroy()
        }
    }
}

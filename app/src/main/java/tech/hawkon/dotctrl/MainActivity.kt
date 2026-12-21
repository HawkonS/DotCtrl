package tech.hawkon.dotctrl

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider
import tech.hawkon.dotctrl.updates.UpdateViewModel
import tech.hawkon.dotctrl.data.DisplayPreferences
import tech.hawkon.dotctrl.ui.DotCtrlApp
import tech.hawkon.dotctrl.service.AutoClickAccessibilityService
import tech.hawkon.dotctrl.ui.DotCtrlTheme
import tech.hawkon.dotctrl.ui.ThemeMode

class MainActivity : ComponentActivity() {
    private fun applySystemBarStyle(darkMode: Boolean) {
        val scrim = Color.TRANSPARENT
        enableEdgeToEdge(
            statusBarStyle = if (darkMode) SystemBarStyle.dark(scrim) else SystemBarStyle.light(scrim, scrim),
            navigationBarStyle = if (darkMode) SystemBarStyle.dark(scrim) else SystemBarStyle.light(scrim, scrim),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val savedTheme = ThemeMode.fromStorage(getSharedPreferences("app_preferences", MODE_PRIVATE).getString("theme_mode", null))
        val systemDark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val initialDark = savedTheme == ThemeMode.DARK || (savedTheme == ThemeMode.SYSTEM && systemDark)
        setTheme(if (initialDark) R.style.Theme_DotCtrl_Dark else R.style.Theme_DotCtrl)
        super.onCreate(savedInstanceState)
        applySystemBarStyle(initialDark)
        val updates = ViewModelProvider(this, UpdateViewModel.factory(this))[UpdateViewModel::class.java]
        setContent {
            val displayPreferences = remember { DisplayPreferences(this) }
            val preferences = displayPreferences.preferences
            var language by remember { mutableStateOf(displayPreferences.language) }
            var transparency by remember { mutableFloatStateOf(displayPreferences.transparency) }
            val configuration = LocalConfiguration.current
            val localizedContext = remember(language, configuration) { language.localizedContext(this) }
            var themeMode by rememberSaveable {
                mutableStateOf(ThemeMode.fromStorage(preferences.getString("theme_mode", null)))
            }
            val darkMode = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            LaunchedEffect(darkMode) { applySystemBarStyle(darkMode) }
            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedContext.resources.configuration,
            ) {
                DotCtrlTheme(darkTheme = darkMode) {
                    DotCtrlApp(
                        updates = updates,
                        onBackground = { moveTaskToBack(true) },
                        onExit = {
                            AutoClickAccessibilityService.instance?.closePanel()
                            finishAndRemoveTask()
                        },
                        themeMode = themeMode,
                        onThemeModeChange = {
                            themeMode = it
                            preferences.edit().putString("theme_mode", it.storageValue).remove("dark_mode").apply()
                            AutoClickAccessibilityService.instance?.configurationChanged()
                        },
                        language = language,
                        onLanguageChange = { language = it; displayPreferences.language = it },
                        overlayTransparency = transparency,
                        onOverlayTransparencyChange = { transparency = it; displayPreferences.transparency = it },
                    )
                }
            }
        }
    }
}

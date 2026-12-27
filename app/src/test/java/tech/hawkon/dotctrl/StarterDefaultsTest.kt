package tech.hawkon.dotctrl

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import tech.hawkon.dotctrl.data.ClickSettingsStore
import tech.hawkon.dotctrl.data.PresetStore

@RunWith(RobolectricTestRunner::class)
class StarterDefaultsTest {
    @Test fun freshProfileStartsWithLikePreset() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val settings = ClickSettingsStore(context).read()
        val library = PresetStore(context).read()

        assertEquals("DOU点赞", library.positionName(settings))
        assertEquals("DOU点赞", library.modeName(settings))
        assertEquals(16L, settings.intervalMs)
        assertEquals(3_200, settings.repeatCount)
        assertTrue(settings.positionSet)
    }
}

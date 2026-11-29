package moe.cloudy.android

import moe.cloudy.android.ui.theme.Accent
import moe.cloudy.android.ui.theme.Appearance
import org.junit.Assert.assertEquals
import org.junit.Test

/** Stored setting strings parse back to their values, unknown ones to the defaults. */
class SettingsMappingTest {

    @Test
    fun appearanceRoundTrips() {
        Appearance.entries.forEach {
            assertEquals(it, Appearance.fromString(it.id))
        }
    }

    @Test
    fun appearanceFallsBackToSystem() {
        assertEquals(Appearance.SYSTEM, Appearance.fromString(null))
        assertEquals(Appearance.SYSTEM, Appearance.fromString("sepia"))
    }

    @Test
    fun accentRoundTrips() {
        Accent.entries.forEach {
            assertEquals(it, Accent.fromString(it.id))
        }
    }

    @Test
    fun accentFallsBackToCloudy() {
        assertEquals(Accent.CLOUDY, Accent.fromString(null))
        assertEquals(Accent.CLOUDY, Accent.fromString("mauve"))
    }
}

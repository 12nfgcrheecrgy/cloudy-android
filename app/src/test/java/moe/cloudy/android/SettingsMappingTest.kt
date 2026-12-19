package moe.cloudy.android

import moe.cloudy.android.data.store.DefaultHomeOrder
import moe.cloudy.android.data.store.homeHiddenFrom
import moe.cloudy.android.data.store.homeOrderFrom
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
    fun homeOrderKeepsSavedOrderAndAppendsNewModules() {
        assertEquals(DefaultHomeOrder, homeOrderFrom(null))
        assertEquals(
            listOf("recent", "featured", "daily") + DefaultHomeOrder.filter {
                it !in setOf("recent", "featured", "daily")
            },
            homeOrderFrom("recent,featured,daily"),
        )
        // A module added since the order was saved shows after the known ones,
        // and a name it does not know is dropped.
        assertEquals(
            listOf("recent", "daily") + DefaultHomeOrder.filter { it !in setOf("recent", "daily") },
            homeOrderFrom("recent,unknown,daily"),
        )
        assertEquals(
            listOf("recent", "daily", "featured") + DefaultHomeOrder.filter {
                it !in setOf("recent", "daily", "featured")
            },
            homeOrderFrom("recent,daily,featured"),
        )
    }

    @Test
    fun homeHiddenReadsTheIdsSaved() {
        assertEquals(emptySet<String>(), homeHiddenFrom(null))
        assertEquals(setOf("recent", "daily"), homeHiddenFrom("recent,daily"))
        assertEquals(emptySet<String>(), homeHiddenFrom(""))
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

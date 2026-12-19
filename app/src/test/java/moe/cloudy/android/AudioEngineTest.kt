package moe.cloudy.android

import moe.cloudy.android.audio.AudioEngine
import moe.cloudy.android.data.store.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The settings map to the effect chain the desktop's presets describe. */
class AudioEngineTest {

    @Test
    fun effectsAreBypassedWhenOffOrHighFidelity() {
        assertFalse(AudioEngine.configOf(Settings(effectsOn = false)).enabled)
        val hi = AudioEngine.configOf(Settings(effectsOn = true, highFidelity = true))
        assertFalse(hi.enabled)
        assertEquals(1f, hi.volume, 0.0001f)
    }

    @Test
    fun rockPresetAddsTheUsersEqOnTop() {
        val cfg = AudioEngine.configOf(
            Settings(effectsOn = true, effectsPreset = "rock", eqBands = List(10) { 1 }),
        )
        assertTrue(cfg.enabled)
        // rock's first band is 4 dB, the user's +1 makes 5; later bands stay within range.
        assertEquals(5f, cfg.bands[0], 0.001f)
        assertEquals(4f, cfg.bands[1], 0.001f)
        assertEquals(4f, cfg.bands[9], 0.001f)
    }

    @Test
    fun spatialPresetsAndKnobsReachTheChain() {
        val eight = AudioEngine.configOf(
            Settings(effectsOn = true, effectsPreset = "8d", orbit = 0.75f, room = 0.4f, vocal = 0.2f, soundstage = 0.3f, bassDb = 6),
        )
        assertEquals("8d", eight.spatial)
        assertEquals(0.75f, eight.orbit, 0.001f)
        assertEquals(0.4f, eight.room, 0.001f)
        assertEquals(0.2f, eight.vocal, 0.001f)
        assertEquals(0.3f, eight.width, 0.001f)
        assertEquals(6f, eight.bassDb, 0.001f)
        val preset360 = AudioEngine.configOf(Settings(effectsOn = true, effectsPreset = "360"))
        assertEquals("360", preset360.spatial)
    }

    @Test
    fun smartAndMoodPresetsPickBySongTags() {
        assertEquals("rock", AudioEngine.autoPreset(listOf("摇滚"), emptyList(), false))
        assertEquals("electronic", AudioEngine.autoPreset(listOf("电子音乐"), emptyList(), false))
        assertEquals("pop", AudioEngine.autoPreset(listOf("流行"), emptyList(), false))
        assertEquals("original", AudioEngine.autoPreset(emptyList(), emptyList(), true))
        assertEquals("pop", AudioEngine.autoPreset(emptyList(), listOf("欢快"), true))
        assertEquals("classical", AudioEngine.autoPreset(emptyList(), listOf("治愈"), true))
    }
}

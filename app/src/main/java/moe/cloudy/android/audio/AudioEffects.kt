package moe.cloudy.android.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import kotlin.math.abs

/**
 * 音效: a five-band equalizer on the player's audio session, through the
 * system's effects, with the presets the desktop's ten-band equalizer
 * offers in name.
 */
object AudioEffects {
    val PRESET_NAMES = listOf("原声", "流行", "摇滚", "爵士", "古典", "电子")

    // Gain in dB at the desktop's band middles [60, 230, 910, 3600, 14000] Hz.
    private val PRESET_GAINS = listOf(
        listOf(0f, 0f, 0f, 0f, 0f),
        listOf(1f, 3f, 4f, 2f, 0f),
        listOf(5f, 3f, -1f, -2f, 3f),
        listOf(4f, 2f, -2f, -1f, 4f),
        listOf(3f, 2f, 1f, 2f, 3f),
        listOf(5f, 3f, -2f, -2f, 4f),
    )
    private val TARGET_FREQS = listOf(60f, 230f, 910f, 3600f, 14000f)

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var sessionId = 0

    @Volatile var enabled = false
    @Volatile var preset = 0
    @Volatile var bassDb = 0

    fun attach(session: Int) {
        if (session == sessionId && equalizer != null) return
        release()
        sessionId = session
        equalizer = runCatching { Equalizer(0, session) }.getOrNull()
        bassBoost = runCatching { BassBoost(0, session) }.getOrNull()
        apply()
    }

    fun toggle(on: Boolean) {
        enabled = on
        apply()
    }

    fun choosePreset(index: Int) {
        preset = index.coerceIn(0, PRESET_NAMES.lastIndex)
        apply()
    }

    /** The bass boost in dB, 0 to 12: a boost cannot cut. */
    fun chooseBassDb(db: Int) {
        bassDb = db.coerceIn(0, 12)
        apply()
    }

    private fun apply() {
        val eq = equalizer
        if (eq != null) {
            runCatching {
                if (enabled) {
                    val gains = PRESET_GAINS[preset.coerceIn(0, PRESET_GAINS.lastIndex)]
                    val range = eq.bandLevelRange
                    for (band in 0 until eq.numberOfBands.toInt()) {
                        val freqHz = eq.getCenterFreq(band.toShort()) / 1000f
                        val target = TARGET_FREQS.indices.minByOrNull { abs(TARGET_FREQS[it] - freqHz) } ?: 2
                        val level = (gains[target] * 100).toInt().coerceIn(range[0].toInt(), range[1].toInt())
                        eq.setBandLevel(band.toShort(), level.toShort())
                    }
                    eq.enabled = true
                } else {
                    eq.enabled = false
                }
            }
        }
        val bass = bassBoost
        if (bass != null) {
            runCatching {
                if (enabled) {
                    bass.setStrength((bassDb / 12f * 1000).toInt().coerceIn(0, 1000).toShort())
                    bass.enabled = true
                } else {
                    bass.enabled = false
                }
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        sessionId = 0
    }
}

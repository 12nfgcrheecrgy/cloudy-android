package moe.cloudy.android.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import moe.cloudy.android.data.store.Settings
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * The sound settings the processor applies. The desktop's Effects struct:
 * a ten-band equalizer, bass and treble, width, voice, a room, loudness
 * and sound round the head.
 */
data class EffectsConfig(
    val enabled: Boolean = false,
    val bands: List<Float> = List(10) { 0f },
    val bassDb: Float = 0f,
    val width: Float = 0f,
    val vocal: Float = 0f,
    val room: Float = 0f,
    val spatial: String = "off",
    val orbit: Float = 0.5f,
    val preampDb: Float = 0f,
    val volume: Float = 1f,
)

/** The presets the desktop offers, by name, in dB per band. */
private val PRESET_BANDS: Map<String, List<Float>> = mapOf(
    "original" to List(10) { 0f },
    "pop" to listOf(-1f, 1f, 3f, 4f, 2f, 0f, -1f, 1f, 2f, 3f),
    "rock" to listOf(4f, 3f, 2f, 0f, -1f, 1f, 3f, 4f, 4f, 3f),
    "jazz" to listOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 1f, 2f, 3f),
    "classical" to listOf(4f, 3f, 2f, 1f, -1f, -1f, 0f, 2f, 3f, 4f),
    "electronic" to listOf(5f, 4f, 1f, 0f, -2f, 2f, 4f, 5f, 4f, 3f),
)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object AudioEngine {
    /** The one processor in the player's audio sink chain. */
    val processor = PcmEffectsProcessor()

    /** The tap after it, which feeds live analysis without changing the sound. */
    val tap = PcmTapProcessor()

    fun configure(settings: Settings) {
        processor.config = configOf(settings)
    }

    /**
     * 智能音效 / 情绪调音: picks a preset from NetEase's song tags, the way
     * the desktop's auto_effects.go does, with a small fallback table.
     */
    fun autoPreset(genres: List<String>, moods: List<String>, moodMode: Boolean): String {
        fun pick(words: List<String>, pairs: List<Pair<String, String>>, fallback: String): String {
            val all = words.joinToString(" ").lowercase()
            for ((needle, preset) in pairs) if (all.contains(needle, ignoreCase = true)) return preset
            return fallback
        }
        if (moodMode) {
            return pick(
                moods,
                listOf(
                    "伤感" to "original", "孤独" to "original", "思念" to "jazz",
                    "放松" to "jazz", "治愈" to "classical", "温暖" to "classical",
                    "欢快" to "pop", "快乐" to "pop", "兴奋" to "pop", "热血" to "rock",
                    "伤感" to "jazz",
                ),
                "original",
            )
        }
        return pick(
            genres,
            listOf(
                "摇滚" to "rock", "rock" to "rock", "电音" to "electronic", "电子" to "electronic",
                "electronic" to "electronic", "爵士" to "jazz", "jazz" to "jazz",
                "古典" to "classical", "classical" to "classical", "流行" to "pop",
                "pop" to "pop", "民谣" to "jazz",
            ),
            "original",
        )
    }

    fun configOf(settings: Settings): EffectsConfig {
        if (settings.highFidelity || !settings.effectsOn) return EffectsConfig(enabled = false, volume = 1f)
        val preset = settings.effectsPreset
        var spatial = settings.spatial
        if (preset == "8d") spatial = "8d"
        if (preset == "360" || preset == "360°") spatial = "360"
        val base = PRESET_BANDS[preset] ?: PRESET_BANDS.getValue("original")
        val bands = (0 until 10).map { i ->
            (base.getOrElse(i) { 0f } + settings.eqBands.getOrElse(i) { 0 }).coerceIn(-12f, 12f)
        }
        return EffectsConfig(
            enabled = true,
            bands = bands,
            bassDb = settings.bassDb.toFloat().coerceIn(0f, 12f),
            width = settings.soundstage.coerceIn(0f, 1f),
            vocal = settings.vocal.coerceIn(0f, 1f),
            room = settings.room.coerceIn(0f, 1f),
            spatial = spatial,
            orbit = settings.orbit.coerceIn(0f, 1f),
            preampDb = settings.preamp.coerceIn(-12f, 12f),
            volume = 1f,
        )
    }
}

private class Biquad(val b0: Float, val b1: Float, val b2: Float, val a1: Float, val a2: Float) {
    fun run(s: BiquadState, x: Float): Float {
        val y = b0 * x + b1 * s.x1 + b2 * s.x2 - a1 * s.y1 - a2 * s.y2
        s.x2 = s.x1
        s.x1 = x
        s.y2 = s.y1
        s.y1 = y
        return y
    }

    companion object {
        val Flat = Biquad(1f, 0f, 0f, 0f, 0f)
    }
}

private class BiquadState(var x1: Float = 0f, var x2: Float = 0f, var y1: Float = 0f, var y2: Float = 0f)

private fun bell(rate: Int, f0: Float, gainDb: Float, q: Float = 1.41f): Biquad {
    if (gainDb == 0f || f0 >= rate / 2f * 0.9f) return Biquad.Flat
    val a = 10f.pow(gainDb / 40f)
    val w = 2f * PI.toFloat() * f0 / rate
    val alpha = sin(w) / (2f * q)
    val c = cos(w)
    val a0 = 1f + alpha / a
    return Biquad(
        b0 = (1f + alpha * a) / a0,
        b1 = -2f * c / a0,
        b2 = (1f - alpha * a) / a0,
        a1 = -2f * c / a0,
        a2 = (1f - alpha / a) / a0,
    )
}

private fun lowShelf(rate: Int, f0: Float, gainDb: Float): Biquad {
    if (gainDb == 0f) return Biquad.Flat
    val a = 10f.pow(gainDb / 40f)
    val w = 2f * PI.toFloat() * f0 / rate
    val c = cos(w)
    val s = sin(w)
    val alpha = s / 2f * 1.4142135f
    val sq = 2f * kotlin.math.sqrt(a) * alpha
    val a0 = (a + 1f) + (a - 1f) * c + sq
    return Biquad(
        b0 = a * ((a + 1f) - (a - 1f) * c + sq) / a0,
        b1 = 2f * a * ((a - 1f) - (a + 1f) * c) / a0,
        b2 = a * ((a + 1f) - (a - 1f) * c - sq) / a0,
        a1 = -2f * ((a - 1f) + (a + 1f) * c) / a0,
        a2 = ((a + 1f) + (a - 1f) * c - sq) / a0,
    )
}

private fun highShelf(rate: Int, f0: Float, gainDb: Float): Biquad {
    if (gainDb == 0f) return Biquad.Flat
    val a = 10f.pow(gainDb / 40f)
    val w = 2f * PI.toFloat() * f0 / rate
    val c = cos(w)
    val s = sin(w)
    val alpha = s / 2f * 1.4142135f
    val sq = 2f * kotlin.math.sqrt(a) * alpha
    val a0 = (a + 1f) - (a - 1f) * c + sq
    return Biquad(
        b0 = a * ((a + 1f) + (a - 1f) * c + sq) / a0,
        b1 = -2f * a * ((a - 1f) + (a + 1f) * c) / a0,
        b2 = a * ((a + 1f) + (a - 1f) * c - sq) / a0,
        a1 = 2f * ((a - 1f) - (a + 1f) * c) / a0,
        a2 = ((a + 1f) - (a - 1f) * c - sq) / a0,
    )
}

private class ReverbSide(rate: Int) {
    private val delays = intArrayOf(29, 37, 41, 43).map { ((rate * it) / 1000).coerceAtLeast(1) }
    private val buffers = Array(delays.size) { FloatArray(delays[it]) }
    private val positions = IntArray(delays.size)
    private val damp = FloatArray(delays.size)

    fun process(x: Float): Float {
        var sum = 0f
        for (i in delays.indices) {
            val buf = buffers[i]
            val p = positions[i]
            val y = buf[p]
            damp[i] = y * 0.7f + damp[i] * 0.3f
            buf[p] = x + damp[i] * 0.78f
            positions[i] = if (p + 1 == buf.size) 0 else p + 1
            sum += y
        }
        return sum * 0.25f
    }

    fun clear() {
        buffers.forEach { it.fill(0f) }
        positions.fill(0)
        damp.fill(0f)
    }
}

/**
 * One Media3 AudioProcessor for all of the app's effects, so that the
 * desktop algorithms travel with the player: peaking biquads per band,
 * shelves, mid/side width, voice, a small reverb, and 8D / 360° placement.
 * The chain runs on the playback thread; settings only swap an immutable
 * config and are picked up on the next buffer.
 */
@UnstableApi
class PcmEffectsProcessor : BaseAudioProcessor() {
    @Volatile
    var config: EffectsConfig = EffectsConfig()

    private var designed: EffectsConfig? = null
    private var rate = 44100
    private var channels = 2
    private val eq = Array(10) { Biquad.Flat }
    private val eqL = Array(10) { BiquadState() }
    private val eqR = Array(10) { BiquadState() }
    private var bass = Biquad.Flat
    private var high = Biquad.Flat
    private var bassL = BiquadState()
    private var bassR = BiquadState()
    private var highL = BiquadState()
    private var highR = BiquadState()
    private var reverbL: ReverbSide? = null
    private var reverbR: ReverbSide? = null
    private var phase = 0.0
    private var lastL = 0f
    private var lastR = 0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        if (inputAudioFormat.channelCount !in 1..2) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        rate = inputAudioFormat.sampleRate
        channels = inputAudioFormat.channelCount
        designed = null
        resetFilters()
        return inputAudioFormat
    }

    override fun isActive(): Boolean {
        super.isActive()
        return true
    }

    private fun resetFilters() {
        eqL.forEach { it.x1 = 0f; it.x2 = 0f; it.y1 = 0f; it.y2 = 0f }
        eqR.forEach { it.x1 = 0f; it.x2 = 0f; it.y1 = 0f; it.y2 = 0f }
        listOf(bassL, bassR, highL, highR).forEach { it.x1 = 0f; it.x2 = 0f; it.y1 = 0f; it.y2 = 0f }
        reverbL = null
        reverbR = null
        phase = 0.0
        lastL = 0f
        lastR = 0f
    }

    override fun onFlush() {
        designed = null
        resetFilters()
    }

    override fun onReset() {
        designed = null
        resetFilters()
    }

    private fun design(cfg: EffectsConfig) {
        val freqs = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
        for (i in 0 until 10) eq[i] = bell(rate, freqs[i], cfg.bands.getOrElse(i) { 0f })
        bass = lowShelf(rate, 100f, cfg.bassDb)
        high = highShelf(rate, 6000f, 0f)
        if (cfg.room > 0.001f) {
            reverbL = ReverbSide(rate)
            reverbR = ReverbSide(rate)
        } else {
            reverbL = null
            reverbR = null
        }
        designed = cfg
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val size = inputBuffer.remaining()
        val out = replaceOutputBuffer(size)
        val cfg = config
        if (!cfg.enabled) {
            out.put(inputBuffer)
            out.flip()
            return
        }
        if (designed != cfg) design(cfg)
        val frameBytes = 2 * channels
        val frames = size / frameBytes
        val gain = 10f.pow(cfg.preampDb / 20f) * cfg.volume
        val period = 16f - 12f * cfg.orbit.coerceIn(0f, 1f)
        val inc = (2.0 * PI / (period.toDouble().coerceAtLeast(1.0) * rate)).toFloat()
        for (f in 0 until frames) {
            var l = inputBuffer.getShort().toFloat() / 32768f
            var r = if (channels == 2) inputBuffer.getShort().toFloat() / 32768f else l
            l *= gain
            r *= gain
            for (i in 0 until 10) {
                l = eq[i].run(eqL[i], l)
                if (channels == 2) r = eq[i].run(eqR[i], r)
            }
            if (cfg.bassDb != 0f) {
                l = bass.run(bassL, l)
                if (channels == 2) r = bass.run(bassR, r)
            }
            if (channels == 2) {
                var mid = (l + r) * 0.5f
                var side = (l - r) * 0.5f
                side *= 1f + cfg.width * 0.8f
                mid *= 1f + cfg.vocal * 0.6f
                side *= 1f - cfg.vocal * 0.3f
                l = mid + side
                r = mid - side
                when (cfg.spatial) {
                    "8d" -> {
                        phase += inc
                        if (phase > 2.0 * PI) phase -= 2.0 * PI
                        val panR = 0.5f + 0.5f * sin(phase).toFloat()
                        val panL = 1f - panR
                        l *= panL
                        r *= panR
                    }
                    "360" -> {
                        val nl = l * 0.82f + lastR * 0.18f
                        val nr = r * 0.82f + lastL * 0.18f
                        l = nl
                        r = nr
                    }
                }
                lastL = l
                lastR = r
                if (cfg.room > 0.001f && reverbL != null && reverbR != null) {
                    val wetL = reverbL!!.process(l)
                    val wetR = reverbR!!.process(r)
                    val mix = cfg.room * 0.4f
                    l = l * (1f - mix) + wetL * mix
                    r = r * (1f - mix) + wetR * mix
                }
                l = softLimit(l)
                r = softLimit(r)
                out.putShort((l * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                out.putShort((r * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            } else {
                l = softLimit(l)
                out.putShort((l * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            }
        }
        out.flip()
    }

    private fun softLimit(x: Float): Float {
        if (abs(x) <= 0.95f) return x
        val sign = if (x < 0f) -1f else 1f
        val over = abs(x) - 0.95f
        return sign * (0.95f + 0.05f * (1f - exp(-over / 0.05f)))
    }
}

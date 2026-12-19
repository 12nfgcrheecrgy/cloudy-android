package moe.cloudy.android.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** What the analysis page shows while a song plays. */
data class AnalysisState(
    val spectrum: List<Float> = List(32) { 0f },
    val waterfall: List<List<Float>> = emptyList(),
    val rmsDb: Float = -120f,
    val peakDb: Float = -120f,
    val lufs: Float = -70f,
    val bpm: Float = 0f,
    val key: String = "",
    val heardSeconds: Float = 0f,
)

/**
 * The live analysis of what plays, from the PCM the player is about to
 * output: a small FFT spectrum and waterfall, approximate LUFS and peak,
 * and tempo/key estimates. The desktop analyses a whole file in Go; this
 * listens along and reports what it has heard so far, and the offline pass
 * reuses the same estimators when it gets the file.
 */
object AudioAnalysis {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val channel = Channel<Pcm>(capacity = 24, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)
    private val _state = MutableStateFlow(AnalysisState())
    val state: StateFlow<AnalysisState> = _state.asStateFlow()

    private var started = false
    private var rate = 44100
    private var channels = 2
    private val window = ShortArray(2048)
    private var windowPos = 0
    private var heard = 0L
    private var lastSpectrumAt = 0L
    private val lowEnvelope = ArrayDeque<Float>()
    private var lastLow = 0f
    private var lastBpmAt = 0L
    private val fft = FloatArray(2048)
    private val spectrumScratch = FloatArray(512)
    private val hann = FloatArray(1024) { (0.5 - 0.5 * cos(2.0 * PI * it / 1023.0)).toFloat() }

    private data class Pcm(val bytes: ByteArray, val channels: Int, val rate: Int)

    fun feed(bytes: ByteArray, channels: Int, rate: Int) {
        this.channels = channels
        this.rate = rate
        if (!started) {
            started = true
            scope.launch { run() }
        }
        channel.trySend(Pcm(bytes, channels, rate))
    }

    fun reset() {
        windowPos = 0
        heard = 0
        lastSpectrumAt = 0
        lowEnvelope.clear()
        lastLow = 0f
        lastBpmAt = 0
        _state.value = AnalysisState()
        while (channel.tryReceive().isSuccess) { /* drop the old sound */ }
    }

    private suspend fun run() {
        for (pcm in channel) {
            if (pcm.channels <= 0) continue
            rate = pcm.rate
            channels = pcm.channels
            val samples = pcm.bytes.size / 2
            val frames = samples / pcm.channels
            var i = 0
            for (f in 0 until frames) {
                var v = 0f
                for (c in 0 until pcm.channels) {
                    val lo = pcm.bytes[i].toInt() and 0xff
                    val hi = pcm.bytes[i + 1].toInt()
                    v += ((hi shl 8) or lo).toShort().toFloat() / 32768f
                    i += 2
                }
                v /= pcm.channels
                window[windowPos] = (v * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                windowPos = (windowPos + 1) % window.size
                heard++
            }
            val now = System.currentTimeMillis()
            if (now - lastSpectrumAt > 90) {
                lastSpectrumAt = now
                analyse(now)
            }
        }
    }

    private fun analyse(now: Long) {
        if (heard < 1024) return
        // The latest 1024 frames, in order, with a Hann window.
        var pos = (windowPos - 1024 + window.size) % window.size
        var energy = 0.0
        var peak = 0f
        for (i in 0 until 1024) {
            val s = window[pos].toFloat() / 32768f
            pos = (pos + 1) % window.size
            energy += s * s
            if (abs(s) > peak) peak = abs(s)
            fft[i] = s * hann[i]
        }
        fft1024(fft)
        val bands = 32
        val sr = rate.toFloat()
        for (b in 0 until bands) {
            val f0 = 20f * (sr / 2f / 20f).pow(b / bands.toFloat())
            val f1 = 20f * (sr / 2f / 20f).pow((b + 1) / bands.toFloat())
            val lo = (f0 / sr * 1024).toInt().coerceIn(1, 511)
            val hi = (f1 / sr * 1024).toInt().coerceIn(lo + 1, 512)
            var sum = 0f
            for (k in lo until hi) {
                val re = fft[2 * k]
                val im = fft[2 * k + 1]
                sum += sqrt(re * re + im * im)
            }
            val avg = sum / (hi - lo).coerceAtLeast(1)
            spectrumScratch[b] = (log10(1f + avg * 20f) / 4f).coerceIn(0f, 1f)
        }
        val rms = sqrt(energy / 1024.0).toFloat().coerceAtLeast(1e-6f)
        val rmsDb = 20f * log10(rms)
        val peakDb = 20f * log10(peak.coerceAtLeast(1e-6f))
        val lufs = (rmsDb - 3.01f).coerceIn(-70f, 0f)
        val spec = (0 until bands).map { spectrumScratch[it] }

        // Low band energy for the tempo: the lowest five bands.
        val low = spec.take(5).sum()
        lastLow = lastLow * 0.8f + low * 0.2f
        lowEnvelope.addLast(lastLow)
        while (lowEnvelope.size > 512) lowEnvelope.removeFirst()

        var bpm = _state.value.bpm
        if (now - lastBpmAt > 1600 && lowEnvelope.size > 160) {
            lastBpmAt = now
            bpm = estimateBpm(lowEnvelope) ?: bpm
        }
        val key = if (heard > 4096) estimateKey() else _state.value.key
        val old = _state.value
        val waterfall = (listOf(spec) + old.waterfall).take(40)
        _state.value = AnalysisState(
            spectrum = spec,
            waterfall = waterfall,
            rmsDb = rmsDb,
            peakDb = peakDb,
            lufs = lufs,
            bpm = bpm,
            key = key,
            heardSeconds = heard.toFloat() / rate,
        )
    }

    private fun estimateBpm(env: ArrayDeque<Float>): Float? {
        if (env.size < 200) return null
        val data = env.toList()
        val hop = when {
            rate <= 0 -> return null
            else -> 1024f / rate
        }
        var best = 0f
        var bestLag = 0
        val minLag = (0.3f / hop).toInt().coerceAtLeast(4)
        val maxLag = (1.0f / hop).toInt().coerceAtMost(data.size / 2)
        var mean = 0f
        for (v in data) mean += v
        mean /= data.size
        for (lag in minLag..maxLag) {
            var sum = 0f
            var count = 0
            for (i in lag until data.size) {
                val a = data[i] - mean
                val b = data[i - lag] - mean
                sum += a * b
                count++
            }
            val score = sum / count.coerceAtLeast(1)
            if (score > best) {
                best = score
                bestLag = lag
            }
        }
        if (bestLag == 0 || best <= 0f) return null
        var bpm = 60f / (bestLag * hop)
        while (bpm < 70f) bpm *= 2f
        while (bpm > 190f) bpm /= 2f
        return bpm
    }

    private fun estimateKey(): String {
        // Chroma from the latest window, by a 4096-point FFT.
        val n = 4096
        // The rolling window is 2048; use it as the start of a zero-padded 4096.
        val re = FloatArray(n)
        val start = windowPos
        for (i in 0 until window.size) {
            val s = window[(start + i) % window.size].toFloat() / 32768f
            re[i] = s * (0.5f - 0.5f * cos(2.0 * PI * i / (n - 1)).toFloat())
        }
        val f = FloatArray(n * 2)
        for (i in 0 until n) {
            f[2 * i] = re[i]
        }
        fftN(f, n)
        val chroma = FloatArray(12)
        val sr = rate.toFloat()
        for (k in 1 until n / 2) {
            val hz = k * sr / n
            if (hz < 65f || hz > 2000f) continue
            val mag = sqrt(f[2 * k] * f[2 * k] + f[2 * k + 1] * f[2 * k + 1])
            val midi = 69 + 12 * (log10(hz / 440f) / log10(2f))
            val pc = ((midi.roundToInt() % 12) + 12) % 12
            chroma[pc] += mag
        }
        val major = floatArrayOf(6.35f, 2.23f, 3.48f, 2.33f, 4.38f, 4.09f, 2.52f, 5.19f, 2.39f, 3.66f, 2.29f, 2.88f)
        val minor = floatArrayOf(6.33f, 2.68f, 3.52f, 5.38f, 2.60f, 3.53f, 2.54f, 4.75f, 3.98f, 2.69f, 3.34f, 3.17f)
        val cmean = chroma.average().toFloat()
        val normalized = FloatArray(12) { chroma[it] - cmean }
        val names = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        var best = -Float.MAX_VALUE
        var bestName = ""
        val mm = major.average().toFloat()
        val mn = minor.average().toFloat()
        for (root in 0 until 12) {
            var sm = 0f
            var sn = 0f
            for (i in 0 until 12) {
                val p = (root + i) % 12
                sm += normalized[p] * (major[i] - mm)
                sn += normalized[p] * (minor[i] - mn)
            }
            if (sm > best) { best = sm; bestName = names[root] + " 大调" }
            if (sn > best) { best = sn; bestName = names[root] + " 小调" }
        }
        return bestName
    }

    private fun Float.roundToInt(): Int = kotlin.math.round(this).toInt()

    // ---- radix-2 FFT, real input in an interleaved complex array ----

    private fun fft1024(a: FloatArray) {
        val n = 1024
        val c = FloatArray(n * 2)
        for (i in 0 until n) c[2 * i] = a[i]
        fftN(c, n)
        for (i in 0 until n * 2) a[i] = c[i]
    }

    private fun fftN(a: FloatArray, n: Int) {
        // Bit reversal.
        var j = 0
        for (i in 0 until n) {
            if (i < j) {
                val re = a[2 * i]; a[2 * i] = a[2 * j]; a[2 * j] = re
                val im = a[2 * i + 1]; a[2 * i + 1] = a[2 * j + 1]; a[2 * j + 1] = im
            }
            var m = n shr 1
            while (m >= 1 && j >= m) {
                j -= m
                m = m shr 1
            }
            j += m
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            var i = 0
            while (i < n) {
                var k = 0
                while (k < len / 2) {
                    val wr = cos(ang * k).toFloat()
                    val wi = sin(ang * k).toFloat()
                    val ur = a[2 * (i + k)]
                    val ui = a[2 * (i + k) + 1]
                    val vr = a[2 * (i + k + len / 2)] * wr - a[2 * (i + k + len / 2) + 1] * wi
                    val vi = a[2 * (i + k + len / 2)] * wi + a[2 * (i + k + len / 2) + 1] * wr
                    a[2 * (i + k)] = ur + vr
                    a[2 * (i + k) + 1] = ui + vi
                    a[2 * (i + k + len / 2)] = ur - vr
                    a[2 * (i + k + len / 2) + 1] = ui - vi
                    k++
                }
                i += len
            }
            len = len shl 1
        }
    }
}

/** Forwards the sound to [AudioAnalysis] without changing it. */
@UnstableApi
class PcmTapProcessor : BaseAudioProcessor() {
    private var channels = 2
    private var rate = 44100
    private var wasPlaying = false

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount !in 1..2) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        channels = inputAudioFormat.channelCount
        rate = inputAudioFormat.sampleRate
        return inputAudioFormat
    }

    override fun isActive(): Boolean {
        super.isActive()
        return true
    }

    override fun onFlush() {
        AudioAnalysis.reset()
    }

    override fun onReset() {
        AudioAnalysis.reset()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val size = inputBuffer.remaining()
        val out = replaceOutputBuffer(size)
        val bytes = ByteArray(size)
        inputBuffer.get(bytes)
        out.put(bytes)
        out.flip()
        AudioAnalysis.feed(bytes, channels, rate)
    }
}

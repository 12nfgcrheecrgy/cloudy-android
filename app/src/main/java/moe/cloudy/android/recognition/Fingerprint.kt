package moe.cloudy.android.recognition

import java.util.zip.Deflater
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * NetEase's audio fingerprint, ported from the desktop's
 * `internal/recognition` library (a pure-Go reimplementation of the web
 * client's afp.wasm). It takes 8 kHz mono PCM and answers the encrypted
 * "rawdata" the match API wants, base64-encoded.
 */
object Fingerprint {
    const val RATE = 8000
    private const val FFT_LEN = 2048
    private const val HOP = 160
    private const val SPEC_BINS = 1025 // FFT_LEN/2 + 1
    private const val VER = "hyai_1.2.0_client_1.0.0"
    private const val AES_KEY = "4B97221F27F02907"

    // Peak extraction parameters, recovered from afp.wasm's AFPClient setup.
    private const val FREQ_LO_BIN = 25
    private const val FREQ_HI_BIN = 1024
    private const val BAND_BINS = FREQ_HI_BIN - FREQ_LO_BIN
    private const val NMS_FREQ_RAD = 30
    private const val NMS_TIME_RAD = 8
    private const val FILTER_FREQ = 10
    private const val FILTER_TIME = 5

    // Adaptive lengths the match endpoint accepts.
    val ADAPTIVE_BUCKETS = intArrayOf(2, 3, 4, 6, 9, 12, 15)
    private const val ADAPTIVE_TOLERANCE = 1.0
    private const val ADAPTIVE_MIN_SECONDS = 1.0
    private const val ADAPTIVE_MAX_SECONDS = 16.0

    private val hamming = FloatArray(FFT_LEN) {
        (0.54 - 0.46 * cos(2.0 * PI * it / (FFT_LEN - 1))).toFloat()
    }

    /** The adaptive length chosen for a clip: what to fingerprint and the form duration. */
    data class AdaptiveLength(val usedSeconds: Double, val formDuration: Int, val action: String)

    fun chooseAdaptiveLength(seconds: Double): AdaptiveLength {
        require(seconds >= ADAPTIVE_MIN_SECONDS) { "audio too short" }
        var best = 0
        var bestDiff = Double.POSITIVE_INFINITY
        for (b in ADAPTIVE_BUCKETS) {
            val d = abs(b.toDouble() - seconds)
            if (d <= ADAPTIVE_TOLERANCE && d <= bestDiff) {
                best = b
                bestDiff = d
            }
        }
        if (best != 0) return AdaptiveLength(seconds, best, "keep")
        if (seconds > ADAPTIVE_MAX_SECONDS) {
            return AdaptiveLength(ADAPTIVE_MAX_SECONDS, ADAPTIVE_BUCKETS.last(), "truncate")
        }
        var lowerF = 0
        var upperF = 0
        var lowerTarget = 0.0
        var upperTarget = 0.0
        for (b in ADAPTIVE_BUCKETS) {
            if (b + ADAPTIVE_TOLERANCE < seconds) {
                lowerF = b
                lowerTarget = b + ADAPTIVE_TOLERANCE
            }
            if (b - ADAPTIVE_TOLERANCE > seconds && upperF == 0) {
                upperF = b
                upperTarget = b - ADAPTIVE_TOLERANCE
            }
        }
        if (lowerF == 0 || upperF == 0) {
            return AdaptiveLength(ADAPTIVE_MAX_SECONDS, ADAPTIVE_BUCKETS.last(), "truncate")
        }
        return if (upperTarget - seconds <= seconds - lowerTarget) {
            AdaptiveLength(upperTarget, upperF, "pad")
        } else {
            AdaptiveLength(lowerTarget, lowerF, "truncate")
        }
    }

    /**
     * Resamples [n] samples starting at [offsetSec] to 8 kHz. Samples past the
     * end stay zero, which is how adaptive padding works.
     */
    fun resampleAt(pcm: FloatArray, sampleRate: Int, offsetSec: Double, n: Int): FloatArray {
        val out = FloatArray(n)
        if (n <= 0 || sampleRate <= 0) return out
        val start = offsetSec * sampleRate
        val step = sampleRate.toDouble() / RATE
        for (i in 0 until n) {
            val pos = start + i.toDouble() * step
            val k = pos.toInt()
            if (k < 0 || k >= pcm.size) break
            val frac = (pos - k).toFloat()
            out[i] = if (frac == 0f || k + 1 >= pcm.size) {
                pcm[k]
            } else {
                pcm[k] * (1f - frac) + pcm[k + 1] * frac
            }
        }
        return out
    }

    /** Fingerprints 8 kHz mono PCM (at least one 2048-sample frame): the encrypted rawdata. */
    fun fingerprintRaw(pcm8k: FloatArray): ByteArray {
        val (spec, frames) = spectrogram(pcm8k)
        val peaks = extractPeaks(spec, frames)
        return encryptFingerprint(buildPlaintext(peaks, pcm8k.size.toFloat() / RATE))
    }

    /** Fingerprints and returns the base64 rawdata plus the form duration to send. */
    fun fingerprintAdaptive(pcm: FloatArray, sampleRate: Int, offsetSec: Double, seconds: Double): Pair<String, AdaptiveLength> {
        require(sampleRate > 0) { "invalid sample rate" }
        require(offsetSec >= 0) { "invalid offset" }
        val start = offsetSec * sampleRate
        require(start < pcm.size) { "offset is past the end of the audio" }
        val available = (pcm.size - start) / sampleRate.toDouble()
        val req = if (seconds <= 0 || seconds > available) available else seconds
        val chosen = chooseAdaptiveLength(req)
        val n = (chosen.usedSeconds * RATE).toInt()
        require(n >= FFT_LEN) { "audio too short" }
        val in8k = resampleAt(pcm, sampleRate, offsetSec, n)
        val raw = fingerprintRaw(in8k)
        val base64 = java.util.Base64.getEncoder().encodeToString(raw)
        return base64 to chosen.copy(usedSeconds = n / RATE.toDouble())
    }

    // ---- spectrogram ----

    private fun spectrogram(pcm: FloatArray): Pair<FloatArray, Int> {
        require(pcm.size >= FFT_LEN) { "audio too short" }
        val frames = 1 + (pcm.size - FFT_LEN) / HOP
        val spec = FloatArray(frames * SPEC_BINS)
        val frame = FloatArray(FFT_LEN)
        for (f in 0 until frames) {
            val off = f * HOP
            for (i in 0 until FFT_LEN) frame[i] = pcm[off + i] * hamming[i]
            powerSpectrumInto(frame, spec, f * SPEC_BINS)
        }
        return spec to frames
    }

    private fun powerSpectrumInto(frame: FloatArray, spec: FloatArray, specOff: Int) {
        val inRe = FloatArray(FFT_LEN)
        System.arraycopy(frame, 0, inRe, 0, FFT_LEN)
        val inIm = FloatArray(FFT_LEN)
        val outRe = FloatArray(FFT_LEN)
        val outIm = FloatArray(FFT_LEN)
        execFft(inRe, inIm, outRe, outIm)
        for (b in 0 until SPEC_BINS) {
            spec[specOff + b] = outRe[b] * outRe[b] + outIm[b] * outIm[b]
        }
    }

    // ---- FFT (KISS FFT radix 2/4, as the wasm uses) ----

    private val twRe = FloatArray(FFT_LEN) { cos(-2.0 * PI * it / FFT_LEN).toFloat() }
    private val twIm = FloatArray(FFT_LEN) { kotlin.math.sin(-2.0 * PI * it / FFT_LEN).toFloat() }
    private val factors = factor(FFT_LEN)

    private fun factor(n0: Int): IntArray {
        val out = mutableListOf<Int>()
        var n = n0
        var p = 4
        val floorSqrt = kotlin.math.floor(sqrt(n.toDouble())).toInt()
        while (true) {
            while (n % p != 0) {
                p = when (p) {
                    4 -> 2
                    2 -> 3
                    else -> p + 2
                }
                if (p > floorSqrt) p = n
            }
            n /= p
            out += p
            out += n
            if (n <= 1) return out.toIntArray()
        }
    }

    private fun execFft(inRe: FloatArray, inIm: FloatArray, outRe: FloatArray, outIm: FloatArray) {
        work(outRe, outIm, 0, inRe, inIm, 0, 1, 1, 0, factors)
    }

    private fun work(
        foutRe: FloatArray,
        foutIm: FloatArray,
        foutOff: Int,
        inRe: FloatArray,
        inIm: FloatArray,
        inOff: Int,
        fstride: Int,
        inStride: Int,
        factorIdx: Int,
        factors: IntArray,
    ) {
        val p = factors[factorIdx]
        val m = factors[factorIdx + 1]
        var fi = inOff
        if (m == 1) {
            for (j in 0 until p) {
                foutRe[foutOff + j] = inRe[fi]
                foutIm[foutOff + j] = inIm[fi]
                fi += fstride * inStride
            }
        } else {
            for (j in 0 until p) {
                work(foutRe, foutIm, foutOff + j * m, inRe, inIm, fi, fstride * p, inStride, factorIdx + 2, factors)
                fi += fstride * inStride
            }
        }
        when (p) {
            2 -> bfly2(foutRe, foutIm, foutOff, fstride, m)
            4 -> bfly4(foutRe, foutIm, foutOff, fstride, m)
            else -> throw IllegalStateException("kissFFT: unsupported radix $p")
        }
    }

    private fun bfly2(foutRe: FloatArray, foutIm: FloatArray, off: Int, fstride: Int, m: Int) {
        var tw = 0
        for (i in 0 until m) {
            val tr = foutRe[off + i + m] * twRe[tw] - foutIm[off + i + m] * twIm[tw]
            val ti = foutRe[off + i + m] * twIm[tw] + foutIm[off + i + m] * twRe[tw]
            tw += fstride
            foutRe[off + i + m] = foutRe[off + i] - tr
            foutIm[off + i + m] = foutIm[off + i] - ti
            foutRe[off + i] += tr
            foutIm[off + i] += ti
        }
    }

    private fun bfly4(foutRe: FloatArray, foutIm: FloatArray, off: Int, fstride: Int, m: Int) {
        var tw1 = 0
        var tw2 = 0
        var tw3 = 0
        val m2 = 2 * m
        val m3 = 3 * m
        for (i in 0 until m) {
            val s0r = foutRe[off + i + m] * twRe[tw1] - foutIm[off + i + m] * twIm[tw1]
            val s0i = foutRe[off + i + m] * twIm[tw1] + foutIm[off + i + m] * twRe[tw1]
            val s1r = foutRe[off + i + m2] * twRe[tw2] - foutIm[off + i + m2] * twIm[tw2]
            val s1i = foutRe[off + i + m2] * twIm[tw2] + foutIm[off + i + m2] * twRe[tw2]
            val s2r = foutRe[off + i + m3] * twRe[tw3] - foutIm[off + i + m3] * twIm[tw3]
            val s2i = foutRe[off + i + m3] * twIm[tw3] + foutIm[off + i + m3] * twRe[tw3]
            val s5r = foutRe[off + i] - s1r
            val s5i = foutIm[off + i] - s1i
            foutRe[off + i] += s1r
            foutIm[off + i] += s1i
            val s3r = s0r + s2r
            val s3i = s0i + s2i
            val s4r = s0r - s2r
            val s4i = s0i - s2i
            foutRe[off + i + m2] = foutRe[off + i] - s3r
            foutIm[off + i + m2] = foutIm[off + i] - s3i
            tw1 += fstride
            tw2 += fstride * 2
            tw3 += fstride * 3
            foutRe[off + i] += s3r
            foutIm[off + i] += s3i
            foutRe[off + i + m] = s5r + s4i
            foutIm[off + i + m] = s5i - s4r
            foutRe[off + i + m3] = s5r - s4i
            foutIm[off + i + m3] = s5i + s4r
        }
    }

    // ---- peaks ----

    private data class Peak(val bin: Int, val frame: Int, val value: Float)

    private fun extractPeaks(spec: FloatArray, frames: Int): List<Peak> {
        // The 25..1023 band, bin-major: sqrt -> log -> subtract the global mean.
        val mat = FloatArray(BAND_BINS * frames)
        var idx = 0
        for (b in 0 until BAND_BINS) {
            val off = b + FREQ_LO_BIN
            for (f in 0 until frames) {
                mat[idx] = sqrt(spec[f * SPEC_BINS + off].toDouble()).toFloat()
                idx++
            }
        }
        val eps = 1.119209287026024e-06f
        var sum = 0.0
        for (i in mat.indices) {
            val v = if (mat[i] < eps) eps else mat[i]
            val l = logf32(v)
            mat[i] = l
            sum += l.toDouble()
        }
        val mean = (sum / mat.size).toFloat()
        for (i in mat.indices) mat[i] -= mean

        // 3x3 local maxima; afp.wasm skips the next frame after a peak.
        val candidates = mutableListOf<Peak>()
        for (b in 0 until BAND_BINS) {
            val b0 = maxOf(0, b - 1)
            val b1 = minOf(BAND_BINS, b + 2)
            val row = b * frames
            var f = 0
            while (f < frames) {
                val c = mat[row + f]
                val f0 = maxOf(0, f - 1)
                val f1 = minOf(frames, f + 2)
                var isMax = false
                var bb = b0
                while (bb < b1 && !isMax) {
                    val r = bb * frames
                    var ff = f0
                    while (ff < f1) {
                        if (mat[r + ff] > c) {
                            isMax = true
                            break
                        }
                        ff++
                    }
                    bb++
                }
                if (!isMax) {
                    candidates += Peak(b, f, c)
                    f += 2
                } else {
                    f++
                }
            }
        }

        // Interference filter: the (log) level must sit clearly above the
        // mean of a ±10-bin / ±5-frame neighborhood.
        val filtered = mutableListOf<Peak>()
        for (p in candidates) {
            val c = p.value
            if (c <= 0) continue
            val b0 = maxOf(0, p.bin - FILTER_FREQ)
            val b1 = minOf(BAND_BINS, p.bin + FILTER_FREQ + 1)
            val f0 = maxOf(0, p.frame - FILTER_TIME)
            val f1 = minOf(frames, p.frame + FILTER_TIME + 1)
            var s = 0f
            var count = 0
            for (bb in b0 until b1) {
                val r = bb * frames
                for (ff in f0 until f1) {
                    s += mat[r + ff]
                    count++
                }
            }
            val m = s / count
            if (m > 2 || c - m > 1) filtered += p
        }

        // Rival-maximum suppression over a wider ±30-bin / ±8-frame window.
        val survived = mutableListOf<Peak>()
        for (p in filtered) {
            val c = p.value
            val b0 = maxOf(0, p.bin - NMS_FREQ_RAD)
            val b1 = minOf(BAND_BINS, p.bin + NMS_FREQ_RAD + 1)
            val f0 = maxOf(0, p.frame - NMS_TIME_RAD)
            val f1 = minOf(frames, p.frame + NMS_TIME_RAD + 1)
            var shadowed = false
            var bb = b0
            while (bb < b1 && !shadowed) {
                val r = bb * frames
                var ff = f0
                while (ff < f1) {
                    if (mat[r + ff] > c) {
                        shadowed = true
                        break
                    }
                    ff++
                }
                bb++
            }
            if (!shadowed) survived += Peak(p.bin + FREQ_LO_BIN, p.frame, c)
        }
        return survived.sortedWith(compareBy({ it.frame }, { it.bin }))
    }

    // ---- serialization ----

    private fun buildPlaintext(peaks: List<Peak>, duration: Float): ByteArray {
        val out = java.io.ByteArrayOutputStream(128 + peaks.size * 12)
        fun u32(v: Int) {
            out.write(v and 0xff)
            out.write((v shr 8) and 0xff)
            out.write((v shr 16) and 0xff)
            out.write((v shr 24) and 0xff)
        }
        fun f32(v: Float) = u32(v.toRawBits())
        val ver = VER.toByteArray(Charsets.US_ASCII)
        u32(ver.size)
        out.write(ver)
        u32(0) // client+12 flag
        f32(0f) // client+20
        f32(duration)
        out.write("FPVER".toByteArray(Charsets.US_ASCII))
        u32(ver.size)
        out.write(ver)
        out.write("Peak".toByteArray(Charsets.US_ASCII))
        u32(peaks.size)
        for (p in peaks) {
            u32(p.bin)
            u32(p.frame)
            f32(p.value)
        }
        return out.toByteArray()
    }

    // ---- encryption ----

    private fun encryptFingerprint(plain: ByteArray): ByteArray {
        // zlib (level 6), as afp.wasm's util/Encryption.cpp does.
        val deflater = Deflater(6)
        deflater.setInput(plain)
        deflater.finish()
        val buf = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (!deflater.finished()) {
            val n = deflater.deflate(chunk)
            buf.write(chunk, 0, n)
        }
        deflater.end()
        var data = buf.toByteArray()
        val pad = 16 - data.size % 16
        data += ByteArray(pad) { pad.toByte() }
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(AES_KEY.toByteArray(Charsets.US_ASCII), "AES"))
        return cipher.doFinal(data)
    }

    // ---- float32 log, as musl's logf (JVM float ops are strict, so no
    // explicit fusion barriers are needed) ----

    private fun logf32(x0: Float): Float {
        var x = x0
        val ln2Hi = 0.6931381225585938f
        val ln2Lo = 9.05800061445916e-06f
        val lg1 = 0.6666666269302368f
        val lg2 = 0.40000972151756287f
        val lg3 = 0.2849878668785095f
        val lg4 = 0.24279078841209412f
        var ixl = x.toRawBits().toLong() and 0xFFFFFFFFL
        var k = -127
        if (ixl < 0x00800000L || ixl >= 0x80000000L) {
            if (((ixl shl 1) and 0xFFFFFFFFL) == 0L) return Float.NEGATIVE_INFINITY
            if (ixl >= 0x80000000L) return Float.NaN
            k = -152
            x *= 33554432f
            ixl = x.toRawBits().toLong() and 0xFFFFFFFFL
        } else if (ixl > 0x7f7fffffL) {
            return x
        } else if (ixl == 0x3f800000L) {
            return 0f
        }
        ixl = (ixl + 4913933) and 0xFFFFFFFFL
        val dk = (k + (ixl shr 23).toInt()).toFloat()
        ixl = (((ixl and 0x007fffffL) + 0x3f3504f3L) and 0xFFFFFFFFL)
        val f = Float.fromBits(ixl.toInt()) - 1f
        val s = f / (f + 2f)
        val z = s * s
        val w = z * z
        val t1 = w * (w * lg4 + lg2)
        val t2 = z * (w * lg3 + lg1)
        val r = t2 + t1
        val hfsq = f * (f * 0.5f)
        var inner = s * (hfsq + r)
        inner = dk * ln2Lo + inner
        inner -= hfsq
        inner += f
        return dk * ln2Hi + inner
    }
}

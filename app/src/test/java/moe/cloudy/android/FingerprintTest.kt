package moe.cloudy.android

import moe.cloudy.android.recognition.Fingerprint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * The audio fingerprint, checked as the desktop library's tests check it:
 * the plaintext recovered from the encrypted rawdata must carry the version,
 * the duration and a sorted list of peaks.
 */
class FingerprintTest {

    private val key = "4B97221F27F02907"

    private fun decrypt(raw: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key.toByteArray(Charsets.US_ASCII), "AES"))
        val padded = cipher.doFinal(raw)
        val inflater = Inflater()
        inflater.setInput(padded)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!inflater.finished()) {
            val n = inflater.inflate(buf)
            if (n == 0) break
            out.write(buf, 0, n)
        }
        inflater.end()
        return out.toByteArray()
    }

    private class Reader(val data: ByteArray) {
        var at = 0
        fun u32(): Int {
            val v = (data[at].toInt() and 0xff) or
                ((data[at + 1].toInt() and 0xff) shl 8) or
                ((data[at + 2].toInt() and 0xff) shl 16) or
                ((data[at + 3].toInt() and 0xff) shl 24)
            at += 4
            return v
        }

        fun f32(): Float = Float.fromBits(u32())
        fun str(n: Int): String {
            val s = String(data, at, n, Charsets.US_ASCII)
            at += n
            return s
        }
    }

    @Test
    fun fingerprintsASineWithSortedPeaks() {
        // Six seconds of 48 kHz sine, as the desktop's golden test uses.
        val rate = 48000
        val pcm = FloatArray(rate * 6) { (Math.sin(it * 0.01) * 0.5).toFloat() }
        val (base64, info) = Fingerprint.fingerprintAdaptive(pcm, rate, 0.0, 6.0)
        assertEquals(6, info.formDuration)

        val raw = Base64.getDecoder().decode(base64)
        val plain = decrypt(raw)
        val r = Reader(plain)

        val verLen = r.u32()
        assertEquals("hyai_1.2.0_client_1.0.0", r.str(verLen))
        assertEquals(0, r.u32())
        assertEquals(0f, r.f32())
        assertEquals(6f, r.f32())
        assertEquals("FPVER", r.str(5))
        val verLen2 = r.u32()
        assertEquals("hyai_1.2.0_client_1.0.0", r.str(verLen2))
        assertEquals("Peak", r.str(4))
        val count = r.u32()
        assertTrue("no peaks found", count > 0)

        var lastFrame = -1
        var lastBin = -1
        for (i in 0 until count) {
            val bin = r.u32()
            val frame = r.u32()
            r.f32()
            assertTrue("peaks out of order", frame > lastFrame || (frame == lastFrame && bin >= lastBin))
            lastFrame = frame
            lastBin = bin
        }
    }

    @Test
    fun fingerprintIsDeterministic() {
        val pcm = FloatArray(8000 * 6) { ((it * 7919) % 2000 / 1000f - 1f) }
        val a = Fingerprint.fingerprintAdaptive(pcm, 8000, 0.0, 6.0).first
        val b = Fingerprint.fingerprintAdaptive(pcm, 8000, 0.0, 6.0).first
        assertEquals(a, b)
    }

    @Test
    fun adaptiveLengthFollowsTheBuckets() {
        assertEquals(6, Fingerprint.chooseAdaptiveLength(6.0).formDuration)
        assertEquals(12, Fingerprint.chooseAdaptiveLength(11.5).formDuration)
        // 7.5 s sits in the gap: pad the shortest way, to bucket 9's edge.
        val gap = Fingerprint.chooseAdaptiveLength(7.5)
        assertEquals(9, gap.formDuration)
        assertEquals(8.0, gap.usedSeconds, 1e-9)
        // Past the largest bucket: truncate to 15 + the tolerance.
        val long = Fingerprint.chooseAdaptiveLength(20.0)
        assertEquals(15, long.formDuration)
        assertEquals(16.0, long.usedSeconds, 1e-9)
    }

    @Test
    fun resamplingHalvesTheSamples() {
        val pcm = FloatArray(16000) { it.toFloat() }
        val out = Fingerprint.resampleAt(pcm, 16000, 0.0, 8000)
        assertEquals(8000, out.size)
        assertEquals(0f, out[0])
        assertEquals(pcm[2], out[1])
        assertEquals(pcm[4], out[2])
    }
}

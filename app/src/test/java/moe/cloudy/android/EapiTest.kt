package moe.cloudy.android

import moe.cloudy.android.data.netease.Eapi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * The eapi sealing: the plaintext carries the path, the JSON and their
 * digest in AES-128-ECB, hex, as the desktop `eapiEncrypt` does. Decrypting
 * must give the same shape back, or NetEase refuses every request.
 */
class EapiTest {

    private val key = "e82ckenh8dichen8"

    private fun unseal(params: String): String {
        val raw = params.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key.toByteArray(), "AES"))
        return String(cipher.doFinal(raw), Charsets.UTF_8)
    }

    private fun md5Hex(text: String): String =
        MessageDigest.getInstance("MD5").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    @Test
    fun encryptSealsPathJsonAndDigest() {
        val path = "/api/login/qrcode/unikey"
        val json = """{"type":3}"""
        val sealed = Eapi.encrypt(path, json)

        // Uppercase hex, a multiple of the 16-byte block.
        assertTrue(sealed.isNotEmpty())
        assertTrue(sealed.all { it in "0123456789ABCDEF" })
        assertEquals(0, sealed.length % 32)

        val plain = unseal(sealed)
        val parts = plain.split("-36cd479b6b5-")
        assertEquals(3, parts.size)
        assertEquals(path, parts[0])
        assertEquals(json, parts[1])
        assertEquals(md5Hex("nobody${path}use${json}md5forencrypt"), parts[2])
    }

    @Test
    fun encryptIsDeterministic() {
        val a = Eapi.encrypt("/api/x", """{"a":1}""")
        val b = Eapi.encrypt("/api/x", """{"a":1}""")
        assertEquals(a, b)
    }

    // #219: the user agent has to name the client the header does. The iPhone
    // app's UA with a Windows header made NetEase refuse songs with -460.
    @Test
    fun userAgentMatchesTheClientTheHeaderNames() {
        val appver = Eapi.CLIENT.getValue("appver")
        assertTrue(Eapi.UA.contains("Windows NT"))
        assertTrue(Eapi.UA.endsWith("NeteaseMusicDesktop/$appver"))
    }
}

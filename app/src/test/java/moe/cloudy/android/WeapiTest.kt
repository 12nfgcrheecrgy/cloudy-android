package moe.cloudy.android

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import moe.cloudy.android.data.netease.Weapi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** The weapi's sealing, which the website's own calls need. */
class WeapiTest {

    private val iv = "0102030405060708".toByteArray()

    private fun unseal(sealed: String, key: String): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key.toByteArray(), "AES"),
            IvParameterSpec(iv),
        )
        return String(cipher.doFinal(Base64.getDecoder().decode(sealed)), Charsets.UTF_8)
    }

    // The site takes "params" as base64 of AES-CBC output of the JSON sealed
    // twice (the site's fixed key, then a random one), and "encSecKey" as the
    // random key reversed, RSA'd and written as 256 hex digits.
    @Test
    fun encryptSealsTheDataTheWayTheWebsiteExpects() {
        val key = "0123456789abcdef"
        val data = buildJsonObject {
            put("trackId", "1")
            put("like", "true")
        }
        val form = Weapi.encrypt(data, key)

        val inner = unseal(form.params, key)
        assertEquals(data.toString(), unseal(inner, "0CoJUm6Qyw8W8jud"))

        assertEquals(256, form.encSecKey.length)
        assertTrue(form.encSecKey.all { it in "0123456789abcdef" })
        val public = KeyFactory.getInstance("RSA").generatePublic(
            X509EncodedKeySpec(
                Base64.getDecoder().decode(
                    "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDgtQn2JZ34ZC28NWYpAUd98iZ37BUrX/aKzmFbt7clFSs6sXqHauqKWqdtLkF2KexO40H1YTX8z2lSgBBOAxLsvaklV8k4cBFK9snQXE9/DDaFt6Rr7iVZMldczhC0JNgTz+SHXT6CBHuX3e9SdB1Ua44oncaTWz7OBGLbCiK45wIDAQAB",
                ),
            ),
        ) as java.security.interfaces.RSAPublicKey
        val sealed = BigInteger(1, form.encSecKey.chunked(2).map { it.toInt(16).toByte() }.toByteArray())
        val expected = ByteArray(128)
        key.toByteArray().reversedArray().copyInto(expected)
        val fromFormula = BigInteger(1, expected).modPow(public.publicExponent, public.modulus)
        assertEquals(fromFormula, sealed)
    }
}

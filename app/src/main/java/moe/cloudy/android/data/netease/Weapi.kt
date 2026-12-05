package moe.cloudy.android.data.netease

import kotlinx.serialization.json.JsonObject
import java.security.KeyFactory
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The weapi is what the website itself calls. Songs put in playlists through
 * the desktop client's eapi were answered with 200, and gone a day later; the
 * same songs put there through the weapi stayed, as the desktop's
 * `internal/netease/weapi.go` found.
 */
object Weapi {
    private const val NONCE = "0CoJUm6Qyw8W8jud"
    private const val IV = "0102030405060708"
    private const val ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"

    private const val PUBLIC_KEY =
        "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDgtQn2JZ34ZC28NWYpAUd98iZ37BUrX/aKzmFbt7clFSs6sXqHauqKWqdtLkF2KexO40H1YTX8z2lSgBBOAxLsvaklV8k4cBFK9snQXE9/DDaFt6Rr7iVZMldczhC0JNgTz+SHXT6CBHuX3e9SdB1Ua44oncaTWz7OBGLbCiK45wIDAQAB"

    /** The two fields a weapi request is posted with. */
    data class Form(val params: String, val encSecKey: String)

    /** Seals data as the website does: AES-CBC twice, the key RSA'd. */
    fun encrypt(data: JsonObject, key: String = randomKey()): Form {
        val first = aes(data.toString().toByteArray(Charsets.UTF_8), NONCE)
        val params = Base64.getEncoder()
            .encodeToString(aes(Base64.getEncoder().encodeToString(first).toByteArray(Charsets.UTF_8), key))
        return Form(params, encSecKey(key))
    }

    private fun randomKey(): String {
        val random = SecureRandom()
        return String(CharArray(16) { ALPHABET[random.nextInt(ALPHABET.length)] })
    }

    private fun aes(text: ByteArray, key: String): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(IV.toByteArray(Charsets.UTF_8)),
        )
        return cipher.doFinal(text)
    }

    /** RSA of the reversed key, unpadded as the site does, as 256 hex digits. */
    private fun encSecKey(key: String): String {
        val reversed = key.toByteArray(Charsets.UTF_8).reversedArray()
        val padded = ByteArray(128)
        System.arraycopy(reversed, 0, padded, 0, reversed.size)
        val public = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(PUBLIC_KEY)))
        val cipher = Cipher.getInstance("RSA/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, public)
        return cipher.doFinal(padded).joinToString("") { "%02x".format(it) }
    }
}

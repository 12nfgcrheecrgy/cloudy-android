package moe.cloudy.android.data.netease

import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * NetEase's desktop client calls the "eapi": its requests are encrypted and
 * say which client and device sent them. The login refuses requests that do
 * not look like the client's, so the login goes through it, as the desktop
 * app's `internal/netease/eapi.go` does.
 */
object Eapi {
    const val DOMAIN = "https://interfacepc.music.163.com"
    private const val KEY = "e82ckenh8dichen8"

    /** The desktop client this app speaks as. */
    val CLIENT = mapOf(
        "os" to "pc",
        "appver" to "3.1.17.204416",
        "osver" to "Microsoft-Windows-10-Professional-build-19045-64bit",
        "channel" to "netease",
    )

    const val UA = "NeteaseMusic 9.0.90/5038 (iPhone; iOS 16.2; zh_CN)"

    /** Seals a request as the client does: path, JSON and their digest, AES-128-ECB, hex. */
    fun encrypt(path: String, json: String): String {
        val digest = md5Hex("nobody${path}use${json}md5forencrypt")
        val plain = "$path-36cd479b6b5-$json-36cd479b6b5-$digest"
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(KEY.toByteArray(Charsets.UTF_8), "AES"))
        return cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02X".format(it) }
    }

    private fun md5Hex(text: String): String =
        MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}

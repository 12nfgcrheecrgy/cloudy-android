package moe.cloudy.android.data.netease

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys

/**
 * The listener's session cookie MUSIC_U, kept in the Android Keystore-backed
 * preferences, the desktop keychain's counterpart. A session is not a
 * password, but it is the account, so it is encrypted at rest.
 */
class SessionStore(context: Context) {
    private val prefs: SharedPreferences by lazy {
        // Keystore-backed when the device allows it; a plain file otherwise,
        // so a broken keystore costs the encryption, not the app's start.
        runCatching {
            val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
            EncryptedSharedPreferences.create(
                "cloudy-session",
                masterKeyAlias,
                context,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.getOrElse {
            context.getSharedPreferences("cloudy-session-plain", Context.MODE_PRIVATE)
        }
    }

    fun load(): String? = prefs.getString(KEY, null)

    fun save(session: String) {
        prefs.edit().putString(KEY, session).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY).apply()
    }

    private companion object {
        const val KEY = "session"
    }
}

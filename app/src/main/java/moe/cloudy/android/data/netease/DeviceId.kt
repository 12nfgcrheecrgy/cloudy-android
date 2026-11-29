package moe.cloudy.android.data.netease

import android.content.Context
import kotlin.random.Random

/**
 * This install's device ID, made once and kept: NetEase trusts a device it
 * has seen before. It is no secret, so it stays in plain preferences, as the
 * desktop app keeps it in the user data directory.
 */
object DeviceId {
    private const val PREFS = "cloudy-device"
    private const val KEY = "device-id"
    private const val HEX = "0123456789ABCDEF"

    fun get(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(KEY, null)?.takeIf { it.length == 52 }?.let { return it }
        val id = buildString(52) { repeat(52) { append(HEX[Random.nextInt(HEX.length)]) } }
        prefs.edit().putString(KEY, id).apply()
        return id
    }
}

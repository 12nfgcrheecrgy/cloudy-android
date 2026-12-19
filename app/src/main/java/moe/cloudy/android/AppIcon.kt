package moe.cloudy.android

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * 应用图标: Android launchers take an icon only from a component declared
 * in the manifest, so the built-in choices are activity aliases sharing
 * MainActivity; switching enables one and disables the others. A picture of
 * the listener's own cannot be a launcher icon (the platform has no API for
 * it), so "custom" keeps the cloud C in the launcher and would be used
 * inside the app were a custom image chosen.
 */
object AppIcon {
    private val aliases = listOf("LauncherCloudC", "LauncherSolid", "LauncherCat")

    fun apply(context: Context, name: String) {
        val wanted = when (name) {
            "solid" -> "LauncherSolid"
            "cat" -> "LauncherCat"
            else -> "LauncherCloudC"
        }
        val pm = context.packageManager
        for (alias in aliases) {
            val component = ComponentName(context.packageName, "${context.packageName}.$alias")
            val state = if (alias == wanted) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            runCatching { pm.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP) }
        }
    }
}

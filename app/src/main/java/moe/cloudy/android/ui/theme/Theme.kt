package moe.cloudy.android.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import moe.cloudy.android.data.store.Settings

private fun schemeFor(accent: Accent, dark: Boolean) =
    if (dark) darkColorScheme(primary = Color(accent.color))
    else lightColorScheme(primary = Color(accent.color))

@Composable
fun CloudyTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = when (settings.appearance) {
        Appearance.LIGHT -> false
        Appearance.DARK -> true
        Appearance.SYSTEM -> isSystemInDarkTheme()
    }
    val dynamic = settings.accent == Accent.SYSTEM &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    // System colors are Android 12's; before it, the system choice keeps Cloudy's red.
    val fixedAccent = if (settings.accent == Accent.SYSTEM) Accent.CLOUDY else settings.accent
    val scheme = when {
        dynamic && dark -> dynamicDarkColorScheme(LocalContext.current)
        dynamic -> dynamicLightColorScheme(LocalContext.current)
        else -> schemeFor(fixedAccent, dark)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

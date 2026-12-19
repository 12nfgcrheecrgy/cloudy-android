package moe.cloudy.android.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.cloudy.android.data.store.Settings

/** The desktop's warm paper and deep night, its corners and its type. */
private fun lightScheme(accent: Color, surfaceAlpha: Float = 1f) = lightColorScheme(
    primary = accent,
    onPrimary = Color.White,
    primaryContainer = accent.copy(alpha = 0.14f),
    onPrimaryContainer = accent,
    secondary = Color(0xFF8B6F4E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE4D6),
    onSecondaryContainer = Color(0xFF4A3A26),
    background = Color(0xFFF3F1EC),
    onBackground = Color(0xFF2A2620),
    surface = Color(0xFFFAF9F5).copy(alpha = surfaceAlpha),
    onSurface = Color(0xFF2A2620),
    surfaceVariant = Color(0xFFE8E3D9).copy(alpha = surfaceAlpha),
    onSurfaceVariant = Color(0xFF6E675B),
    outline = Color(0xFFC8C2B6),
    outlineVariant = Color(0xFFDDD8CD),
)

private fun darkScheme(accent: Color, surfaceAlpha: Float = 1f) = darkColorScheme(
    primary = accent,
    onPrimary = Color.White,
    primaryContainer = accent.copy(alpha = 0.22f),
    onPrimaryContainer = accent,
    secondary = Color(0xFFC9B08C),
    onSecondary = Color(0xFF3A2D1C),
    secondaryContainer = Color(0xFF3A3226),
    onSecondaryContainer = Color(0xFFE8DCC8),
    background = Color(0xFF121114),
    onBackground = Color(0xFFEDEAE3),
    surface = Color(0xFF19181C).copy(alpha = surfaceAlpha),
    onSurface = Color(0xFFEDEAE3),
    surfaceVariant = Color(0xFF2A2830).copy(alpha = surfaceAlpha),
    onSurfaceVariant = Color(0xFFA8A499),
    outline = Color(0xFF4A4750),
    outlineVariant = Color(0xFF35333B),
)

/** Corners are 8, 14, 20 and 26, as the desktop's. */
private val CloudyShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
)

/** Bigger headings than Material's, as the desktop draws them. */
private val CloudyTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold, lineHeight = 30.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 26.sp),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 23.sp),
    titleSmall = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 21.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

private fun typographyWith(family: FontFamily): Typography = Typography(
    displayLarge = CloudyTypography.displayLarge.copy(fontFamily = family),
    displayMedium = CloudyTypography.displayMedium.copy(fontFamily = family),
    displaySmall = CloudyTypography.displaySmall.copy(fontFamily = family),
    headlineLarge = CloudyTypography.headlineLarge.copy(fontFamily = family),
    headlineMedium = CloudyTypography.headlineMedium.copy(fontFamily = family),
    headlineSmall = CloudyTypography.headlineSmall.copy(fontFamily = family),
    titleLarge = CloudyTypography.titleLarge.copy(fontFamily = family),
    titleMedium = CloudyTypography.titleMedium.copy(fontFamily = family),
    titleSmall = CloudyTypography.titleSmall.copy(fontFamily = family),
    bodyLarge = CloudyTypography.bodyLarge.copy(fontFamily = family),
    bodyMedium = CloudyTypography.bodyMedium.copy(fontFamily = family),
    bodySmall = CloudyTypography.bodySmall.copy(fontFamily = family),
    labelLarge = CloudyTypography.labelLarge.copy(fontFamily = family),
    labelMedium = CloudyTypography.labelMedium.copy(fontFamily = family),
    labelSmall = CloudyTypography.labelSmall.copy(fontFamily = family),
)

@Composable
fun CloudyTheme(settings: Settings, coverAccent: Color? = null, content: @Composable () -> Unit) {
    val dark = when (settings.appearance) {
        Appearance.LIGHT -> false
        Appearance.DARK -> true
        Appearance.SYSTEM -> isSystemInDarkTheme()
    }
    val dynamic = settings.accent == Accent.SYSTEM &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    // System colors are Android 12's; before it, the system choice keeps Cloudy's red.
    val fixedAccent = if (settings.accent == Accent.SYSTEM) Accent.CLOUDY else settings.accent
    val accentForScheme = if (settings.colorFollowCover && coverAccent != null) coverAccent else Color(fixedAccent.color)
    val scheme = when {
        dynamic && dark -> dynamicDarkColorScheme(LocalContext.current)
        dynamic -> dynamicLightColorScheme(LocalContext.current)
        else -> schemeFor(accentForScheme, dark, settings.material)
    }
    val family = when (settings.fontZh) {
        "serif" -> FontFamily.Serif
        "monospace" -> FontFamily.Monospace
        else -> FontFamily.Default
    }
    MaterialTheme(colorScheme = scheme, shapes = CloudyShapes, typography = typographyWith(family), content = content)
}

private fun schemeFor(accent: Color, dark: Boolean, material: String): androidx.compose.material3.ColorScheme {
    val alpha = if (material == "solid") 1f else 0.86f
    return if (dark) darkScheme(accent, alpha) else lightScheme(accent, alpha)
}

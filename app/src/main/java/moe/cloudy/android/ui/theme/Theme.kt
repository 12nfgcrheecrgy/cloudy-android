package moe.cloudy.android.ui.theme

import android.animation.ValueAnimator
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import moe.cloudy.android.data.store.Settings

/** The desktop's shapes (8/14/20/26) mapped onto Material's names. */
private val CloudyShapes = Shapes(
    extraSmall = CloudyCorners.small,
    small = CloudyCorners.small,
    medium = CloudyCorners.card,
    large = CloudyCorners.pane,
    extraLarge = CloudyCorners.dialog,
)

/** The desktop's type, as Material styles so old pages pick it up before their rewrite. */
private val CloudyTypography = Typography(
    displayLarge = CloudyType.pageTitle,
    displayMedium = CloudyType.pageTitle,
    displaySmall = CloudyType.pageTitle,
    headlineLarge = CloudyType.pageTitle,
    headlineMedium = CloudyType.pageTitle,
    headlineSmall = CloudyType.sectionLarge,
    titleLarge = CloudyType.section,
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    titleSmall = CloudyType.rowStrong,
    bodyLarge = CloudyType.rowTitle,
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 19.sp),
    bodySmall = CloudyType.secondary,
    labelLarge = CloudyType.button,
    labelMedium = CloudyType.group,
    labelSmall = CloudyType.small,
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
    val dynamic = settings.accent == Accent.SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val fixedAccent = if (settings.accent == Accent.SYSTEM) Accent.CLOUDY else settings.accent
    val accent = when {
        settings.colorFollowCover && coverAccent != null -> coverAccent
        dynamic && dark -> dynamicDarkColorScheme(LocalContext.current).primary
        dynamic -> dynamicLightColorScheme(LocalContext.current).primary
        else -> Color(fixedAccent.color)
    }
    val palette = cloudyPalette(dark, accent)
    val surface = if (settings.material == "solid") palette.pane else palette.pane.copy(alpha = 0.86f)
    val scheme = materialScheme(palette, surface)
    val family = when (settings.fontZh) {
        "serif" -> FontFamily.Serif
        "monospace" -> FontFamily.Monospace
        else -> FontFamily.Default
    }
    val motion = when {
        settings.motion == "off" || !ValueAnimator.areAnimatorsEnabled() -> 2
        settings.motion == "lite" -> 1
        else -> 0
    }
    CompositionLocalProvider(
        LocalCloudyPalette provides palette,
        LocalCloudyMotion provides motion,
        LocalContentColor provides palette.text,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = CloudyShapes,
            typography = typographyWith(family),
            content = content,
        )
    }
}

private fun materialScheme(palette: CloudyPalette, surface: Color): ColorScheme {
    val secondaryContainer = if (palette.dark) Color(0xFF2C2C31) else Color(0xFFECECF0)
    val scheme = if (palette.dark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accent.copy(alpha = 0.22f),
            onPrimaryContainer = palette.accent,
            secondary = palette.text,
            onSecondary = palette.bg,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = palette.text,
            tertiary = palette.accent,
            onTertiary = palette.onAccent,
            tertiaryContainer = palette.accent.copy(alpha = 0.22f),
            onTertiaryContainer = palette.accent,
            background = palette.bg,
            onBackground = palette.text,
            surface = surface,
            onSurface = palette.text,
            surfaceVariant = secondaryContainer,
            onSurfaceVariant = palette.muted,
            outline = palette.text.copy(alpha = 0.22f),
            outlineVariant = palette.hairline,
            error = Color(0xFFE5484D),
            onError = Color.White,
            errorContainer = Color(0xFFE5484D).copy(alpha = 0.18f),
            onErrorContainer = Color(0xFFE5484D),
            scrim = Color.Black,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accent.copy(alpha = 0.14f),
            onPrimaryContainer = palette.accent,
            secondary = palette.text,
            onSecondary = Color.White,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = palette.text,
            tertiary = palette.accent,
            onTertiary = palette.onAccent,
            tertiaryContainer = palette.accent.copy(alpha = 0.14f),
            onTertiaryContainer = palette.accent,
            background = palette.bg,
            onBackground = palette.text,
            surface = surface,
            onSurface = palette.text,
            surfaceVariant = secondaryContainer,
            onSurfaceVariant = palette.muted,
            outline = palette.text.copy(alpha = 0.22f),
            outlineVariant = palette.hairline,
            error = Color(0xFFE5484D),
            onError = Color.White,
            errorContainer = Color(0xFFE5484D).copy(alpha = 0.12f),
            onErrorContainer = Color(0xFFE5484D),
            scrim = Color.Black,
        )
    }
    return scheme.copy(
        surfaceTint = Color.Transparent,
        surfaceContainer = surface,
        surfaceContainerHigh = surface,
        surfaceContainerHighest = surface,
        surfaceContainerLow = surface,
        surfaceContainerLowest = palette.bg,
        surfaceBright = surface,
        surfaceDim = palette.bg,
    )
}

/** Now Playing, the mini window and desktop lyrics are dark whatever the theme; their pans use white ink. */
@Composable
fun CloudyOnDark(content: @Composable () -> Unit) {
    val current = LocalCloudyPalette.current
    val dark = cloudyPalette(true, current.accent)
    CompositionLocalProvider(
        LocalCloudyPalette provides dark,
        LocalContentColor provides dark.text,
    ) {
        MaterialTheme(
            colorScheme = materialScheme(dark, dark.pane),
            shapes = MaterialTheme.shapes,
            typography = MaterialTheme.typography,
            content = content,
        )
    }
}

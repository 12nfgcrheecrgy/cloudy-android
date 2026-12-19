package moe.cloudy.android.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The desktop's palette (`paletteFor` in internal/app/ui_kit.go). The accent
 * is the listener's; everything else is the desktop's constant.
 */
data class CloudyPalette(
    val dark: Boolean,
    val bg: Color,
    val sidebar: Color,
    val text: Color,
    val muted: Color,
    val faint: Color,
    val hairline: Color,
    val hover: Color,
    val press: Color,
    val accent: Color,
    val onAccent: Color,
    val cardShade: Color,
    val pane: Color,
)

fun cloudyPalette(dark: Boolean, accent: Color): CloudyPalette = if (dark) {
    CloudyPalette(
        dark = true,
        bg = Color(0xFF141416),
        sidebar = Color(0xFF1C1C1F),
        text = Color(0xFFF5F5F7),
        muted = Color(235, 235, 245, 143),
        faint = Color(235, 235, 245, 77),
        hairline = Color(1f, 1f, 1f, 0.07f),
        hover = Color(1f, 1f, 1f, 0.06f),
        press = Color(1f, 1f, 1f, 0.10f),
        accent = accent,
        onAccent = Color.White,
        cardShade = Color(0f, 0f, 0f, 0.45f),
        pane = Color(0xFF232327),
    )
} else {
    CloudyPalette(
        dark = false,
        bg = Color.White,
        sidebar = Color(0xFFF4F4F6),
        text = Color(0xFF1D1D1F),
        muted = Color(60, 60, 67, 158),
        faint = Color(60, 60, 67, 82),
        hairline = Color(0f, 0f, 0f, 0.07f),
        hover = Color(0f, 0f, 0f, 0.04f),
        press = Color(0f, 0f, 0f, 0.08f),
        accent = accent,
        onAccent = Color.White,
        cardShade = Color(0f, 0f, 0f, 0.16f),
        pane = Color(0xFFF6F6F8),
    )
}

/** The desktop's corners: 8, 14, 20, 26, and the capsule. */
object CloudyCorners {
    val small = RoundedCornerShape(8.dp)
    val card = RoundedCornerShape(14.dp)
    val pane = RoundedCornerShape(20.dp)
    val dialog = RoundedCornerShape(26.dp)
    val pill = RoundedCornerShape(50)
}

/** The desktop's DIP measures. */
object CloudyDims {
    val pagePad = 20.dp
    val pagePadWide = 40.dp
    val sidebarWidth = 232.dp
    val sidebarRow = 40.dp
    val songRow = 54.dp
    val settingsRow = 48.dp
    val playerBar = 84.dp
    val playerBarCompact = 76.dp
    val icon = 16.dp
    val playerIcon = 20.dp
    val pill = 36.dp
    val dialogPill = 32.dp
    val touch = 48.dp
    val gap: androidx.compose.ui.unit.Dp = 14.dp
    val gapSection = 28.dp
}

/** The desktop's type, from docs/ui.md. */
object CloudyType {
    val pageTitle = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp, lineHeight = 36.sp)
    val pageTitleHeavy = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp, lineHeight = 36.sp)
    val sectionLarge = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, lineHeight = 30.sp)
    val section = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp, lineHeight = 26.sp)
    val dialogTitle = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp)
    val group = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp)
    val rowTitle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp)
    val rowStrong = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
    val secondary = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Normal, lineHeight = 17.sp)
    val small = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Normal, lineHeight = 15.sp)
    val badge = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 13.sp)
    val button = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp)
    val nav = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp)
}

val LocalCloudyPalette = staticCompositionLocalOf { cloudyPalette(false, Color(0xFFE0606A)) }

/** 0 full, 1 lite, 2 off — the listener's or the system's motion setting. */
val LocalCloudyMotion = staticCompositionLocalOf { 0 }

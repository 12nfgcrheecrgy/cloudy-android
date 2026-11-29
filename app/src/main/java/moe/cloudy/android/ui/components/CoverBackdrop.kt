package moe.cloudy.android.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult

/** The colours a cover gives: its dominant colour and a quieter one. */
data class CoverColors(val main: Color, val second: Color)

/** Reads the colours of the cover at [url], or null while it loads. */
@Composable
fun rememberCoverColors(url: String): CoverColors? {
    val context = LocalContext.current
    var colors by remember(url) { mutableStateOf<CoverColors?>(null) }
    LaunchedEffect(url) {
        if (url.isEmpty()) return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            .data(sizedCover(url, 300))
            .allowHardware(false)
            .build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return@LaunchedEffect
        val bitmap = (result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
            ?: result.drawable.toBitmapCompat() ?: return@LaunchedEffect
        val palette = Palette.from(bitmap).generate()
        val main = palette.dominantSwatch?.rgb ?: palette.mutedSwatch?.rgb ?: return@LaunchedEffect
        val second = palette.mutedSwatch?.rgb ?: palette.darkMutedSwatch?.rgb ?: main
        colors = CoverColors(Color(main), Color(second))
    }
    return colors
}

private fun android.graphics.drawable.Drawable.toBitmapCompat(): Bitmap? {
    if (this is android.graphics.drawable.BitmapDrawable) return bitmap
    val w = intrinsicWidth.coerceAtLeast(1)
    val h = intrinsicHeight.coerceAtLeast(1)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    setBounds(0, 0, w, h)
    draw(canvas)
    return bmp
}

/**
 * The player page's backdrop: the cover's colours wash down the page, the
 * way the desktop's Now Playing takes its mood from the cover.
 */
@Composable
fun CoverBackdrop(colors: CoverColors?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val main by animateColor(colors?.main ?: MaterialTheme.colorScheme.surfaceVariant)
    val second by animateColor(colors?.second ?: MaterialTheme.colorScheme.surface)
    val surface = MaterialTheme.colorScheme.surface
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        main.copy(alpha = 0.55f),
                        second.copy(alpha = 0.30f),
                        surface.copy(alpha = 0.0f),
                    ),
                ),
            )
        }
        // The silk takes the backdrop over the colours on Android 13+.
        if (colors != null) {
            SilkBackdrop(color = main)
            androidx.compose.foundation.layout.Box(
                Modifier
                    .fillMaxSize()
                    .background(surface.copy(alpha = 0.22f)),
            )
        }
        content()
    }
}

@Composable
private fun animateColor(target: Color): androidx.compose.runtime.State<Color> {
    return androidx.compose.animation.animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 700),
    )
}

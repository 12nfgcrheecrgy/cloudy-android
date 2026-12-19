package moe.cloudy.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The Now Playing backdrops: the desktop's cover wash, smoke, silk, latent
 * bands, bokeh, aurora, stars, deep sea, pool ripples and moon. The animated
 * ones stop when the system asks for less motion or the listener turned on
 * 省电模式; a failed or low-end device keeps the colour wash.
 */
@Composable
fun NowPlayingBackdrop(
    colors: CoverColors?,
    style: String,
    powerSave: Boolean,
    latentPixel: Int = 4,
    latentSpeed: Float = 0.5f,
    latentWarp: Float = 0.4f,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val main by animateColorAsState(colors?.main ?: MaterialTheme.colorScheme.surfaceVariant, label = "bdMain")
    val second by animateColorAsState(colors?.second ?: MaterialTheme.colorScheme.surface, label = "bdSecond")
    val surface = MaterialTheme.colorScheme.surface
    val animate = !powerSave && style !in setOf("", "cover", "moon", "deep", "stars")
    val progress = if (animate) {
        val infinite = rememberInfiniteTransition(label = "backdrop")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween((16000 / (0.4f + latentSpeed)).toInt().coerceIn(4000, 40000), easing = LinearEasing)),
            label = "backdropTime",
        )
        p
    } else 0.37f

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(main.copy(alpha = 0.6f), second.copy(alpha = 0.35f), surface),
                ),
            )
            when (style) {
                "", "cover" -> Unit
                "smoke" -> {
                    repeat(4) { i ->
                        val t = progress * 2f * PI.toFloat()
                        val cx = size.width * (0.2f + 0.2f * i + 0.08f * sin(t + i))
                        val cy = size.height * (0.3f + 0.15f * i + 0.06f * cos(t * 0.7f + i))
                        drawCircle(
                            color = if (i % 2 == 0) main else second,
                            radius = size.minDimension * (0.22f + 0.04f * i),
                            center = Offset(cx, cy),
                            alpha = 0.12f,
                        )
                    }
                }
                "silk" -> Unit
                "latent" -> {
                    val step = (latentPixel.coerceIn(2, 16)) * 4f
                    var y = 0f
                    var row = 0
                    while (y < size.height) {
                        val phase = progress * 2f * PI.toFloat() * (0.5f + latentWarp) + row * 0.35f
                        val alpha = (0.06f + 0.16f * (0.5f + 0.5f * sin(phase))).toFloat()
                        drawRect(
                            color = if (row % 3 == 0) second else main,
                            topLeft = Offset(0f, y),
                            size = Size(size.width, step),
                            alpha = alpha,
                        )
                        y += step
                        row++
                    }
                }
                "bokeh" -> {
                    repeat(12) { i ->
                        val seed = i * 37.1f
                        val t = progress * 2f * PI.toFloat()
                        drawCircle(
                            color = (if (i % 3 == 0) Color(0xFFF0A040) else main),
                            radius = size.minDimension * (0.015f + (i % 4) * 0.01f),
                            center = Offset(
                                size.width * ((seed % 97) / 97f + 0.02f * sin(t + i)),
                                size.height * (((seed * 1.7f) % 89) / 89f + 0.02f * cos(t + i)),
                            ),
                            alpha = 0.22f,
                        )
                    }
                }
                "aurora" -> {
                    for (i in 0 until 5) {
                        val y = size.height * (0.15f + i * 0.12f) + sin(progress * 2f * PI.toFloat() + i) * 30f
                        drawRect(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, Color(0xFF32D28C).copy(alpha = 0.22f), Color.Transparent),
                            ),
                            topLeft = Offset(0f, y),
                            size = Size(size.width, size.height * 0.07f),
                        )
                    }
                }
                "stars" -> {
                    repeat(80) { i ->
                        val seed = i * 17.3f
                        val twinkle = if (animate) 0.4f + 0.6f * (0.5f + 0.5f * sin(progress * 2f * PI.toFloat() * 3 + i)) else 0.8f
                        drawCircle(
                            color = Color(0xFFC7C4FF),
                            radius = (1.0f + (i % 3) * 0.7f),
                            center = Offset(
                                size.width * ((seed % 101) / 101f),
                                size.height * (((seed * 2.3f) % 103) / 103f),
                            ),
                            alpha = 0.35f * twinkle,
                        )
                    }
                }
                "deep" -> {
                    repeat(10) { i ->
                        val t = progress * 2f * PI.toFloat()
                        drawCircle(
                            color = Color(0xFF1878D2),
                            radius = 4f + (i % 4) * 6f,
                            center = Offset(
                                size.width * ((i * 0.13f + 0.1f) % 1f),
                                size.height * (1f - ((i * 0.11f + 0.1f + 0.03f * sin(t + i)) % 1f)),
                            ),
                            alpha = 0.10f,
                        )
                    }
                    drawRect(color = Color(0xFF061A2B).copy(alpha = 0.25f))
                }
                "ripple" -> {
                    repeat(5) { i ->
                        val p = (progress + i / 5f) % 1f
                        drawCircle(
                            color = Color(0xFF28ACC7),
                            radius = size.minDimension * (0.1f + p * 0.55f),
                            center = Offset(size.width * 0.5f, size.height * 0.72f),
                            alpha = (0.22f * (1f - p)).coerceAtLeast(0f),
                            style = Stroke(width = 2f),
                        )
                    }
                }
                "moon" -> {
                    drawCircle(
                        color = Color(0xFFB8C8FF),
                        radius = size.minDimension * 0.14f,
                        center = Offset(size.width * 0.78f, size.height * 0.18f),
                        alpha = 0.55f,
                    )
                    drawRect(color = Color(0xFF0B1230).copy(alpha = 0.25f))
                }
            }
            if (style == "silk" || style == "latent") {
                // A quiet surface over the moving colour keeps the lyric legible.
                drawRect(color = surface.copy(alpha = 0.18f))
            }
        }
        if (style == "silk") {
            SilkBackdrop(color = main)
            Box(Modifier.fillMaxSize().background(surface.copy(alpha = 0.2f)))
        }
        content()
    }
}

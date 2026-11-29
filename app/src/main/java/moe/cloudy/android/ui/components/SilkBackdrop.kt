package moe.cloudy.android.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.annotation.RequiresApi

/**
 * The silk backdrop of the desktop's Now Playing: noise flowing as silk, in
 * the cover's colour. Android 13's runtime shader draws it; before that the
 * colours still wash down the page, without the silk.
 */
object SilkShader {
    const val AGSL = """
        uniform float2 uSize;
        uniform float uTime;
        uniform float3 uColor;

        float hash(float2 p) {
            return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453);
        }

        float noise(float2 p) {
            float2 i = floor(p);
            float2 f = fract(p);
            float2 u = f * f * (3.0 - 2.0 * f);
            return mix(
                mix(hash(i), hash(i + float2(1.0, 0.0)), u.x),
                mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), u.x),
                u.y);
        }

        float fbm(float2 p) {
            float v = 0.0;
            float a = 0.5;
            for (int i = 0; i < 5; i++) {
                v += a * noise(p);
                p = p * 2.0 + float2(17.0, 9.0);
                a *= 0.5;
            }
            return v;
        }

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / uSize;
            float t = uTime * 0.04;
            float n = fbm(uv * float2(3.0, 4.5) + float2(t, t * 0.7));
            n += 0.5 * fbm(uv * float2(6.0, 9.0) - float2(t * 0.8, t * 0.5));
            float3 col = mix(uColor * 0.22, uColor * 1.10, smoothstep(0.15, 0.85, n));
            col += 0.03 * sin(uv.y * 36.0 + n * 6.0 + t * 4.0);
            return half4(col, 1.0);
        }
    """
}

/** The silk backdrop in [color], or the palette's wash before Android 13. */
@Composable
fun SilkBackdrop(color: Color, modifier: Modifier = Modifier) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Canvas(modifier = modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(
                        color.copy(alpha = 0.45f),
                        color.copy(alpha = 0.18f),
                        Color.Transparent,
                    ),
                ),
            )
        }
        return
    }
    SilkShaderCanvas(color = color, modifier = modifier)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun SilkShaderCanvas(color: Color, modifier: Modifier) {
    val shader = remember { RuntimeShader(SilkShader.AGSL) }
    val transition = rememberInfiniteTransition(label = "silk")
    val time by transition.animateFloat(
        initialValue = 0f,
        targetValue = 600f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 24_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "silkTime",
    )
    Canvas(modifier = modifier.fillMaxSize()) {
        shader.setFloatUniform("uSize", size.width, size.height)
        shader.setFloatUniform("uTime", time)
        shader.setFloatUniform("uColor", color.red, color.green, color.blue)
        drawRect(brush = ShaderBrush(shader))
    }
}

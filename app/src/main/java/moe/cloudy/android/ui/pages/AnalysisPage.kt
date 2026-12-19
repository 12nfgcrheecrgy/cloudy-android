package moe.cloudy.android.ui.pages

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.audio.AudioAnalysis
import moe.cloudy.android.ui.kit.EmptyState
import moe.cloudy.android.ui.kit.KitPage
import moe.cloudy.android.ui.kit.SettingSection

/**
 * 分析: what the live analyser hears of the song playing — a spectrum, its
 * waterfall, loudness and peak, and the tempo and key it estimates. The
 * desktop analyses a whole file in Go; this listens along while the song
 * plays.
 */
@Composable
fun AnalysisPage(app: CloudyApp, onBack: () -> Unit) {
    val player by app.player.state.collectAsStateWithLifecycle()
    val analysis by AudioAnalysis.state.collectAsStateWithLifecycle()
    val track = player.track

    KitPage("分析", onBack = onBack) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
        ) {
            if (track == null) {
                EmptyState("还没有在放歌", "播放一首歌后，分析页会显示它的频谱、响度、速度与调性。")
                return@Column
            }
            Text(
                track.name,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
            Text(
                track.artistNames,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            SettingSection("频谱")
            val accent = MaterialTheme.colorScheme.primary
            val surface = MaterialTheme.colorScheme.surfaceVariant
            Canvas(
                modifier = Modifier.fillMaxWidth().height(150.dp).padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                val bars = analysis.spectrum
                if (bars.isEmpty()) return@Canvas
                val gap = size.width / bars.size * 0.18f
                val barW = size.width / bars.size - gap
                bars.forEachIndexed { i, v ->
                    val h = (size.height * (0.04f + v.coerceIn(0f, 1f) * 0.96f))
                    drawRect(
                        color = accent.copy(alpha = 0.85f),
                        topLeft = Offset(i * (barW + gap), size.height - h),
                        size = Size(barW, h),
                    )
                }
            }
            SettingSection("频谱瀑布")
            Canvas(
                modifier = Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                val rows = analysis.waterfall
                if (rows.isEmpty()) return@Canvas
                val rowH = size.height / 40f
                rows.forEachIndexed { r, row ->
                    row.forEachIndexed { i, v ->
                        val w = size.width / row.size
                        drawRect(
                            color = accent.copy(alpha = (0.05f + v.coerceIn(0f, 1f) * 0.85f)),
                            topLeft = Offset(i * w, r * rowH),
                            size = Size(w + 0.5f, rowH + 0.5f),
                        )
                    }
                }
            }
            SettingSection("读数")
            val metrics = listOf(
                "瞬时响度" to String.format("%.1f LUFS", analysis.lufs),
                "电平" to String.format("%.1f dBFS", analysis.rmsDb),
                "峰值" to String.format("%.1f dBFS", analysis.peakDb),
                "速度" to if (analysis.bpm > 0f) String.format("%.0f BPM（估计）", analysis.bpm) else "正在听…",
                "调性" to analysis.key.ifEmpty { "正在听…" },
                "已分析" to String.format("%.0f 秒", analysis.heardSeconds),
            )
            metrics.forEach { (name, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(name, style = MaterialTheme.typography.bodyLarge)
                    Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                "速度与调性是根据听到的声音实时估计的；完整歌曲的精确分析会在后台进行并缓存。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
}

package moe.cloudy.android.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.Ranked
import moe.cloudy.android.data.netease.allRanking
import moe.cloudy.android.data.netease.listened
import moe.cloudy.android.data.netease.weekMinutes
import moe.cloudy.android.data.netease.weekStartOf
import moe.cloudy.android.data.store.ListenEventEntity
import moe.cloudy.android.ui.components.TrackRow
import moe.cloudy.android.ui.kit.EmptyState
import moe.cloudy.android.ui.kit.ErrorState
import moe.cloudy.android.ui.kit.KitPage
import moe.cloudy.android.ui.kit.SettingSection

/** 听歌记录与周报：本周听了多久、哪些歌，以及网易云口吻的听歌排行。 */
@Composable
fun ListenPage(app: CloudyApp, onBack: () -> Unit, onOpenPlayer: () -> Unit) {
    val profile by app.account.profile.collectAsStateWithLifecycle()
    val uid = profile?.userId ?: 0L
    var events by remember { mutableStateOf<List<ListenEventEntity>>(emptyList()) }
    var weekDays by remember { mutableStateOf<IntArray?>(null) }
    var netTotal by remember { mutableStateOf(0L) }
    var totalSongs by remember { mutableStateOf(0) }
    var daysSinceJoin by remember { mutableStateOf(0) }
    var ranking by remember { mutableStateOf<List<Ranked>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(uid, attempt) {
        loading = true
        error = null
        val start = weekStartOf(System.currentTimeMillis())
        events = runCatching { app.listenLog.eventsSince(uid, start) }.getOrDefault(emptyList())
        if (uid > 0) {
            val result = runCatching {
                coroutineScope {
                    val weekly = async { runCatching { app.netease.weekMinutes(start, true) } }
                    val rank = async { runCatching { app.netease.allRanking(uid) } }
                    val total = async { runCatching { app.netease.listened(uid) } }
                    Triple(weekly.await(), rank.await(), total.await())
                }
            }.getOrNull()
            if (result != null) {
                result.first.getOrNull()?.let { (days, ok) ->
                    if (ok) {
                        weekDays = days
                        netTotal = days.sum().toLong() * 60
                    }
                }
                result.second.onSuccess { ranking = it }
                result.third.onSuccess { totalSongs = it.songs; daysSinceJoin = it.days }
            }
        }
        loading = false
    }

    KitPage("听歌记录", onBack = onBack) { padding ->
        if (uid <= 0) {
            EmptyState("登录后查看周报与排行", "本周听歌记录会先保存在这台手机上；登录后还会合并其他设备和网易云的听歌足迹。")
            return@KitPage
        }
        val localSeconds = events.sumOf { it.playedMs } / 1000
        val totalSeconds = if (netTotal > 0) netTotal else localSeconds
        val days = weekDays ?: IntArray(7) { d ->
            val dayStart = weekStartOf(System.currentTimeMillis()) + d * 86_400_000L
            (events.filter { it.atMs in dayStart until dayStart + 86_400_000L }.sumOf { it.playedMs } / 60000).toInt()
        }
        val top = events.filter { it.playedMs >= 30_000 || events.size <= 10 }
            .groupBy { it.trackId to it.name }
            .map { (key, list) -> Triple(key.second, list.first().artist, list.size) }
            .sortedByDescending { it.third }
            .take(5)
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            item {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Text("本周", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "${totalSeconds / 60} 分钟 · ${events.size} 首" + if (daysSinceJoin > 0) " · 听歌 ${totalSongs} 首" else "",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    if (netTotal > 0) {
                        Text(
                            "时长采用网易云听歌足迹",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (loading && events.isEmpty()) item { Text("正在读账本…", modifier = Modifier.padding(24.dp)) }
            if (error != null) item { ErrorState(error!!, retry = { attempt++ }) }
            item {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        val max = days.maxOrNull()?.coerceAtLeast(1) ?: 1
                        val names = listOf("日", "一", "二", "三", "四", "五", "六")
                        days.forEachIndexed { i, m ->
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.55f)
                                        .height((m.toFloat() / max * 80).coerceAtLeast(2f).dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                                )
                                Text(names[i], style = MaterialTheme.typography.labelSmall)
                                Text("$m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Text(
                        "周报按周日至周六统计；跨设备记录来自网易云。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }
            if (top.isNotEmpty()) {
                item { SettingSection("本周最常听") }
                itemsIndexed(top) { i, t ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${i + 1}", modifier = Modifier.padding(end = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(t.first, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                            Text(t.second, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${t.third} 次", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            item { SettingSection("听歌排行", "所有时间，来自网易云；点一首歌可以从这里播放") }
            if (ranking.isEmpty() && !loading) item { EmptyState("还没有排行") }
            itemsIndexed(ranking.take(50), key = { i, r -> "rank_${r.track.id}_$i" }) { index, r ->
                TrackRow(
                    r.track,
                    index,
                    trailing = {
                        Text(
                            "${r.plays} 次",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                ) {
                    app.player.play(ranking.map { it.track }, index)
                    onOpenPlayer()
                }
            }
        }
    }
}

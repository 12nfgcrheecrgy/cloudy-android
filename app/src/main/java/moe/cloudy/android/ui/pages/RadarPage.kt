package moe.cloudy.android.ui.pages

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.Playlist
import moe.cloudy.android.ui.kit.ErrorState
import moe.cloudy.android.ui.kit.KitPage
import moe.cloudy.android.ui.kit.SettingSection

private data class Radar(val id: Long, val name: String, val desc: String)

private val Radars = listOf(
    Radar(3136952023, "私人雷达", "按你的口味挑选"),
    Radar(5320167908, "时光雷达", "重温听过的老歌"),
    Radar(5362359247, "宝藏雷达", "小众好歌"),
    Radar(5300458264, "新歌雷达", "常听歌手的新歌"),
    Radar(5327906368, "乐迷雷达", "常听歌手的更多作品"),
    Radar(5341776086, "神秘雷达", "意想不到的好歌"),
    Radar(8819359201, "热点雷达", "正在流行的歌"),
    Radar(8402996200, "会员雷达", "黑胶会员专属推荐"),
    Radar(2829883282, "华语私人雷达", "最懂你的华语推荐"),
    Radar(2829816518, "欧美私人雷达", "最懂你的欧美推荐"),
    Radar(2829896389, "日系私人雷达", "最懂你的日系推荐"),
    Radar(2829920189, "韩系私人雷达", "最懂你的韩系推荐"),
)

/** 私人雷达：网易云的十二个雷达歌单，封面和标题每天跟着账号更新。 */
@Composable
fun RadarPage(app: CloudyApp, onBack: () -> Unit, onOpenPlaylist: (Long) -> Unit) {
    var lists by remember { mutableStateOf<Map<Long, Playlist>>(emptyMap()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(attempt) {
        loading = true
        error = null
        val result = runCatching {
            coroutineScope {
                Radars.map { radar ->
                    async { runCatching { app.netease.playlistDetail(radar.id) }.getOrNull() }
                }.awaitAll()
            }
        }
        result.onSuccess { got ->
            lists = Radars.mapIndexedNotNull { i, radar -> got.getOrNull(i)?.let { radar.id to it } }.toMap()
        }.onFailure { error = it.message ?: "雷达加载失败" }
        loading = false
    }

    KitPage("私人雷达", onBack = onBack) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            item { SettingSection("十二个雷达", "封面和标题每天跟着网易云更新；点开可以播放全部") }
            if (loading && lists.isEmpty()) {
                item { Text("正在展开雷达…", modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (error != null && lists.isEmpty()) {
                item { ErrorState(error!!, retry = { attempt++ }) }
            }
            items(Radars, key = { it.id }) { radar ->
                val p = lists[radar.id]
                CatalogRow(
                    title = p?.name?.ifEmpty { radar.name } ?: radar.name,
                    subtitle = radar.desc,
                    cover = p?.cover.orEmpty(),
                ) { onOpenPlaylist(radar.id) }
            }
        }
    }
}

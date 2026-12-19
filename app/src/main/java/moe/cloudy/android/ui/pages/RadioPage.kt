package moe.cloudy.android.ui.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.data.netease.fmTrash
import moe.cloudy.android.data.netease.heartMode
import moe.cloudy.android.data.netease.personalFM
import moe.cloudy.android.ui.components.TrackRow
import moe.cloudy.android.ui.kit.ActionControl
import moe.cloudy.android.ui.kit.EmptyState
import moe.cloudy.android.ui.kit.ErrorState
import moe.cloudy.android.ui.kit.KitPage
import moe.cloudy.android.ui.kit.SegmentedControl
import moe.cloudy.android.ui.kit.SettingRow
import moe.cloudy.android.ui.kit.SettingSection

/** 私人 FM 与心动模式：FM 按口味给出下一批，心动模式从喜欢的歌里往外挑。 */
@Composable
fun RadioPage(app: CloudyApp, onBack: () -> Unit, onOpenPlayer: () -> Unit) {
    val profile by app.account.profile.collectAsStateWithLifecycle()
    val playlists by app.account.playlists.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var modeIndex by remember { mutableStateOf(0) }
    val modes = listOf("DEFAULT" to "默认", "FAMILIAR" to "熟悉", "EXPLORE" to "探索")
    var liked by remember { mutableStateOf<List<Track>>(emptyList()) }
    var likedLoaded by remember { mutableStateOf(false) }
    val likedList = playlists.firstOrNull { it.specialType == 5 }

    fun loadFM() {
        loading = true
        error = null
        scope.launch {
            runCatching { app.netease.personalFM(modes[modeIndex].first) }
                .onSuccess { tracks = it }
                .onFailure { error = it.message ?: "私人 FM 加载失败" }
            loading = false
        }
    }

    LaunchedEffect(profile?.userId, tab) {
        if (profile == null) return@LaunchedEffect
        if (tab == 0) loadFM()
        if (tab == 1 && !likedLoaded) {
            val pl = likedList ?: return@LaunchedEffect
            loading = true
            runCatching { app.netease.playlistDetail(pl.id) }
                .onSuccess { liked = it.tracks; likedLoaded = true }
                .onFailure { error = it.message ?: "喜欢的音乐加载失败" }
            loading = false
        }
    }

    fun startHeart(song: Track) {
        val pl = likedList ?: return
        loading = true
        error = null
        scope.launch {
            val out = mutableListOf<Track>()
            for (i in 0..2) {
                runCatching { app.netease.heartMode(song.id, song.id, pl.id) }
                    .onSuccess { out += it.filter { t -> out.none { o -> o.id == t.id } && t.id != song.id } }
            }
            tracks = (listOf(song) + out).distinctBy { it.id }
            loading = false
            if (tracks.isNotEmpty()) {
                app.player.play(tracks, 0)
                onOpenPlayer()
            }
            if (out.isEmpty()) error = "暂时没有找到相似的新歌"
        }
    }

    KitPage("私人 FM", onBack = onBack) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            SettingRow("模式") {
                SegmentedControl(
                    options = listOf("私人 FM", "心动模式"),
                    selected = tab,
                    onChange = {
                        tab = it
                        error = null
                    },
                )
            }
            if (profile == null) {
                EmptyState("登录后收听私人 FM", "私人 FM 按你的口味选歌；心动模式从「我喜欢的音乐」里往外挑。")
                return@Column
            }
            if (tab == 0) {
                SettingRow("FM 模式") {
                    SegmentedControl(
                        options = modes.map { it.second },
                        selected = modeIndex,
                        onChange = {
                            modeIndex = it
                            loadFM()
                        },
                    )
                }
            }
            when {
                loading && tracks.isEmpty() -> Text(
                    "正在找下一批…",
                    modifier = Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                error != null && tracks.isEmpty() -> ErrorState(error!!, retry = {
                    if (tab == 0) loadFM() else likedLoaded = false
                })
            }
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                if (tab == 1 && liked.isNotEmpty()) {
                    item { SettingSection("从喜欢的一首歌开始心动模式") }
                }
                if (tab == 1 && tracks.isEmpty()) {
                    itemsIndexed(liked.take(30), key = { i, t -> "l_${t.id}_$i" }) { index, t ->
                        TrackRow(t, index) { startHeart(t) }
                    }
                }
                if (tracks.isNotEmpty()) {
                    item {
                        if (tab == 0) {
                            ActionControl("再来一批") {
                                tracks = emptyList()
                                loadFM()
                            }
                        } else {
                            ActionControl("从另一首开始") {
                                tracks = emptyList()
                                error = null
                            }
                        }
                    }
                }
                itemsIndexed(tracks, key = { i, t -> "fm_${t.id}_$i" }) { index, t ->
                    TrackRow(t, index) {
                        app.player.play(tracks, index)
                        onOpenPlayer()
                    }
                }
            }
            if (tab == 0) {
                app.player.state.collectAsStateWithLifecycle().value.track?.let { cur ->
                    if (tracks.any { it.id == cur.id }) {
                        ActionControl("不喜欢这首，以后不再放") {
                            scope.launch {
                                runCatching { app.netease.fmTrash(cur.id) }
                                tracks = tracks.filter { it.id != cur.id }
                                if (tracks.isEmpty()) loadFM()
                            }
                        }
                    }
                }
            }
        }
    }
}

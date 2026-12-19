package moe.cloudy.android.ui.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FilterChip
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
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.data.netease.historyDates
import moe.cloudy.android.data.netease.historySongs
import moe.cloudy.android.ui.components.TrackRow
import moe.cloudy.android.ui.kit.EmptyState
import moe.cloudy.android.ui.kit.ErrorState
import moe.cloudy.android.ui.kit.KitPage

/** 历史日推：网易云还留着的几天每日推荐。 */
@Composable
fun HistoryPage(app: CloudyApp, onBack: () -> Unit, onOpenPlayer: () -> Unit) {
    var dates by remember { mutableStateOf<List<String>>(emptyList()) }
    var note by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<String?>(null) }
    var songs by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    var songsLoading by remember { mutableStateOf(false) }

    LaunchedEffect(attempt) {
        loading = true
        error = null
        runCatching { app.netease.historyDates() }
            .onSuccess {
                dates = it.dates
                note = it.note
                if (picked == null) picked = it.dates.firstOrNull()
            }
            .onFailure { error = it.message ?: "历史日推加载失败" }
        loading = false
    }
    LaunchedEffect(picked) {
        val date = picked ?: return@LaunchedEffect
        songsLoading = true
        songs = runCatching { app.netease.historySongs(date) }.getOrDefault(emptyList())
        songsLoading = false
    }

    KitPage("历史日推", onBack = onBack) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (loading) Text("正在读取…", modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (error != null) ErrorState(error!!, retry = { attempt++ })
            if (note.isNotEmpty() && dates.isEmpty()) {
                EmptyState("没有历史日推", note)
                return@Column
            }
            if (dates.isNotEmpty()) {
                LazyRow(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    items(dates) { date ->
                        FilterChip(
                            selected = picked == date,
                            onClick = { picked = date },
                            label = { Text(date) },
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
                if (songsLoading) Text("正在加载 ${picked.orEmpty()} 的歌…", modifier = Modifier.padding(24.dp))
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(songs, key = { i, t -> "h_${t.id}_$i" }) { index, track ->
                        TrackRow(track, index) {
                            app.player.play(songs, index)
                            onOpenPlayer()
                        }
                    }
                    if (!songsLoading && songs.isEmpty()) {
                        item { EmptyState("这一天没有留下歌曲") }
                    }
                }
            }
        }
    }
}

package moe.cloudy.android.ui.pages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import kotlinx.coroutines.launch
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.WikiSnapshot
import moe.cloudy.android.data.netease.songTags
import moe.cloudy.android.data.netease.songWiki
import moe.cloudy.android.ui.kit.EmptyState
import moe.cloudy.android.ui.kit.ErrorState
import moe.cloudy.android.ui.kit.KitPage
import moe.cloudy.android.ui.kit.SettingSection

/** 歌曲百科：歌曲的事实、制作人员、获奖、版本与相似歌曲。 */
@Composable
fun WikiPage(
    app: CloudyApp,
    songId: Long,
    onBack: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenArtist: (Long) -> Unit,
    onOpenPlayer: () -> Unit,
) {
    var wiki by remember { mutableStateOf<WikiSnapshot?>(null) }
    var title by remember { mutableStateOf("歌曲百科") }
    var artist by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf<Pair<List<String>, List<String>>>(emptyList<String>() to emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(songId, attempt) {
        loading = true
        error = null
        runCatching {
            val track = app.netease.songDetails(listOf(songId)).firstOrNull()
            val wikiResult = app.netease.songWiki(songId)
            val tagResult = if (wikiResult.facts.isEmpty()) runCatching { app.netease.songTags(songId) }.getOrNull() else null
            Triple(track, wikiResult, tagResult)
        }.onSuccess { (track, w, t) ->
            title = track?.name?.ifEmpty { "歌曲百科" } ?: "歌曲百科"
            artist = track?.artistNames.orEmpty()
            wiki = w
            if (t != null) tags = t
        }.onFailure { error = it.message ?: "百科加载失败" }
        loading = false
    }

    KitPage(title, onBack = onBack, subtitle = artist.ifEmpty { null }) { padding ->
        val w = wiki
        when {
            loading && w == null -> Text("正在翻百科…", modifier = Modifier.padding(padding).padding(24.dp))
            error != null && w == null -> ErrorState(error!!, retry = { attempt++ })
            w == null || (w.intro.isEmpty() && w.facts.isEmpty() && w.credits.isEmpty() && w.awards.isEmpty() && w.artists.isEmpty() &&
                w.versions.isEmpty() && w.similar.isEmpty() && w.playlists.isEmpty() && tags.first.isEmpty() && tags.second.isEmpty()) ->
                EmptyState("百科还没有这首歌的内容", "网易云的歌曲百科还在收录它。")
            else -> LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                if (w.intro.isNotEmpty()) {
                    item {
                        Text(
                            w.intro,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        )
                    }
                }
                val facts = w.facts + listOfNotNull(
                    tags.first.takeIf { it.isNotEmpty() }?.let { "曲风" to it },
                    tags.second.takeIf { it.isNotEmpty() }?.let { "情绪" to it },
                )
                if (facts.isNotEmpty()) {
                    item { SettingSection("歌曲资料") }
                    items(facts) { (label, values) ->
                        FactLine(label, values.joinToString(" / "))
                    }
                }
                if (w.credits.isNotEmpty()) {
                    item { SettingSection("制作人员") }
                    items(w.credits) { (role, people) ->
                        FactLine(role, people.joinToString(" / "))
                    }
                }
                if (w.awards.isNotEmpty()) {
                    item { SettingSection("获奖") }
                    items(w.awards) { (name, detail) -> FactLine(name, detail) }
                }
                if (w.artists.isNotEmpty()) {
                    item { SettingSection("关于艺人") }
                    items(w.artists, key = { "artist_${it.first}" }) { (id, name, _) ->
                        Text(
                            name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable { onOpenArtist(id) }.padding(horizontal = 20.dp, vertical = 10.dp),
                        )
                    }
                }
                if (w.versions.isNotEmpty()) {
                    item { SettingSection("其他版本") }
                    items(w.versions, key = { "v_${it.first}" }) { (id, name) ->
                        Text(
                            name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable {
                                scope.launch {
                                    val t = runCatching { app.netease.songDetails(listOf(id)).firstOrNull() }.getOrNull()
                                    if (t != null) {
                                        app.player.play(listOf(t), 0)
                                        onOpenPlayer()
                                    }
                                }
                            }.padding(horizontal = 20.dp, vertical = 10.dp),
                        )
                    }
                }
                if (w.similar.isNotEmpty()) {
                    item { SettingSection("相似歌曲") }
                    items(w.similar, key = { "s_${it.first}" }) { (id, name) ->
                        Text(
                            name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable {
                                scope.launch {
                                    val t = runCatching { app.netease.songDetails(listOf(id)).firstOrNull() }.getOrNull()
                                    if (t != null) {
                                        app.player.play(listOf(t), 0)
                                        onOpenPlayer()
                                    }
                                }
                            }.padding(horizontal = 20.dp, vertical = 10.dp),
                        )
                    }
                }
                if (w.playlists.isNotEmpty()) {
                    item { SettingSection("相关歌单") }
                    items(w.playlists, key = { "p_${it.first}" }) { (id, name) ->
                        CatalogRow(name, "歌单", "") { onOpenPlaylist(id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FactLine(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

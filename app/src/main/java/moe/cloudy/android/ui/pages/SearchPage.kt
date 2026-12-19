package moe.cloudy.android.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import moe.cloudy.android.ui.components.sizedCover
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.cloudy.android.data.netease.AlbumProfile
import moe.cloudy.android.data.netease.ArtistProfile
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.netease.Playlist
import moe.cloudy.android.data.netease.SearchResult
import moe.cloudy.android.data.netease.SearchType
import moe.cloudy.android.data.netease.Suggestions
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.data.netease.Podcast
import moe.cloudy.android.player.PlayerRepository
import moe.cloudy.android.ui.components.TrackRow

/** 搜索：单曲、专辑、歌手、歌单，回车或点按钮搜。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchPage(
    netease: NeteaseClient,
    player: PlayerRepository,
    onOpenPlayer: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (Long) -> Unit,
    onOpenUser: (Long) -> Unit = {},
    onOpenPodcast: (Long) -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(SearchType.SONGS) }
    var result by remember { mutableStateOf<SearchResult?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var searched by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<Suggestions?>(null) }
    var lastSubmitted by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // As the query is typed, ask what it may be after, once typing pauses.
    LaunchedEffect(query) {
        if (query.isBlank()) {
            suggestions = null
            return@LaunchedEffect
        }
        delay(300)
        suggestions = runCatching { netease.searchSuggest(query.trim()) }.getOrNull()
    }

    fun submit() {
        val q = query.trim()
        if (q.isEmpty()) return
        loading = true
        error = null
        searched = true
        lastSubmitted = q
        scope.launch {
            runCatching { netease.search(q, type, limit = 30) }
                .onSuccess { result = it }
                .onFailure { error = it.message ?: "搜索失败" }
            loading = false
        }
    }

    val showSuggest by remember {
        derivedStateOf {
            val s = suggestions
            query.isNotBlank() && query.trim() != lastSubmitted && s != null &&
                (s.songs.isNotEmpty() || s.artists.isNotEmpty() || s.albums.isNotEmpty() || s.playlists.isNotEmpty())
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("搜索") }) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            androidx.compose.material3.TextField(
                value = query,
                onValueChange = {
                    query = it
                    error = null
                    if (it.isBlank()) {
                        result = null
                        suggestions = null
                        searched = false
                        lastSubmitted = null
                    }
                },
                placeholder = { Text("搜索歌曲、歌手、专辑、歌单、播客") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            query = ""
                            result = null
                            suggestions = null
                            searched = false
                            lastSubmitted = null
                            error = null
                        }) {
                            Icon(Icons.Filled.Clear, contentDescription = "清除")
                        }
                    }
                },
                singleLine = true,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                colors = androidx.compose.material3.TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
            )
            LazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(SearchType.entries) { t ->
                    FilterChip(
                        selected = t == type,
                        onClick = {
                            type = t
                            if (searched && query.isNotBlank()) submit()
                        },
                        label = { Text(typeLabel(t)) },
                    )
                }
            }

            when {
                loading -> CircularProgressIndicator(modifier = Modifier.padding(24.dp))
                error != null -> Text(
                    error!!,
                    modifier = Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.error,
                )
                showSuggest -> SuggestionsList(
                    suggestions = suggestions!!,
                    player = player,
                    onOpenPlayer = onOpenPlayer,
                    onOpenPlaylist = onOpenPlaylist,
                    onOpenAlbum = onOpenAlbum,
                    onOpenArtist = onOpenArtist,
                )
                result != null -> SearchResults(
                    result = result!!,
                    type = type,
                    player = player,
                    onOpenPlayer = onOpenPlayer,
                    onOpenPlaylist = onOpenPlaylist,
                    onOpenAlbum = onOpenAlbum,
                    onOpenArtist = onOpenArtist,
                    onOpenUser = onOpenUser,
                    onOpenPodcast = onOpenPodcast,
                )
            }
        }
    }
}

@Composable
private fun SearchResults(
    result: SearchResult,
    type: SearchType,
    player: PlayerRepository,
    onOpenPlayer: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (Long) -> Unit,
    onOpenUser: (Long) -> Unit,
    onOpenPodcast: (Long) -> Unit,
) {
    val (songs, original) = if (type == SearchType.SONGS) originalFirst(result.songs) else result.songs to 0L
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        when (type) {
            SearchType.SONGS -> itemsIndexed(songs) { index, track ->
                TrackRow(
                    track,
                    index,
                    trailing = {
                        if (track.id == original) {
                            Text(
                                "原唱",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    },
                ) {
                    player.play(songs, index)
                    onOpenPlayer()
                }
            }
            SearchType.ALBUMS -> items(result.albums) { album ->
                CatalogRow(album.name, album.artists.joinToString(", ") { it.name }, album.picUrl) {
                    onOpenAlbum(album.id)
                }
            }
            SearchType.ARTISTS -> items(result.artists) { artist ->
                CatalogRow(artist.name, "歌手", artist.picUrl.ifEmpty { artist.avatar }) {
                    onOpenArtist(artist.id)
                }
            }
            SearchType.PLAYLISTS -> items(result.playlists) { playlist ->
                CatalogRow(playlist.name, "${playlist.trackCount} 首", playlist.cover) {
                    onOpenPlaylist(playlist.id)
                }
            }
            SearchType.USERS -> {
                items(result.users) { user ->
                    CatalogRow(user.nickname, "用户", user.avatarUrl) { onOpenUser(user.userId) }
                }
            }
            SearchType.PODCASTS -> items(result.podcasts) { podcast ->
                CatalogRow(podcast.name, "${podcast.programCount} 期", podcast.picUrl) { onOpenPodcast(podcast.id) }
            }
        }
    }
}

/**
 * Puts first the song most of a search's covers are of, marked 原唱; the
 * desktop's originalFirst. The original itself may be absent from the page.
 */
private fun originalFirst(songs: List<Track>): Pair<List<Track>, Long> {
    val covers = mutableMapOf<Long, Int>()
    for (t in songs) {
        val id = t.origin?.songId ?: 0
        if (id != 0L) covers[id] = (covers[id] ?: 0) + 1
    }
    val original = covers.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: 0L
    if (original == 0L) return songs to 0L
    val i = songs.indexOfFirst { it.id == original }
    if (i < 0) return songs to original
    return (listOf(songs[i]) + songs.filterIndexed { index, _ -> index != i }) to original
}

@Composable
private fun SuggestionsList(
    suggestions: Suggestions,
    player: PlayerRepository,
    onOpenPlayer: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (Long) -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(suggestions.songs) { index, track ->
            TrackRow(track, null) {
                player.play(suggestions.songs, index)
                onOpenPlayer()
            }
        }
        items(suggestions.artists) { artist ->
            CatalogRow(title = artist.name, subtitle = "歌手", cover = "", onClick = { onOpenArtist(artist.id) }, leading = "歌手")
        }
        items(suggestions.albums) { album ->
            CatalogRow(title = album.name, subtitle = album.artists.joinToString(", ") { it.name }, cover = album.picUrl, onClick = { onOpenAlbum(album.id) })
        }
        items(suggestions.playlists) { playlist ->
            CatalogRow(title = playlist.name, subtitle = "${playlist.trackCount} 首", cover = playlist.cover, onClick = { onOpenPlaylist(playlist.id) }, leading = "歌单")
        }
    }
}

@Composable
fun CatalogRow(title: String, subtitle: String, cover: String, leading: String? = null, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Text(
                leading,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 12.dp),
            )
        } else {
            AsyncImage(
                model = cover.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 96) },
                contentDescription = null,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop,
            )
        }
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

private fun typeLabel(type: SearchType): String = when (type) {
    SearchType.SONGS -> "单曲"
    SearchType.ALBUMS -> "专辑"
    SearchType.ARTISTS -> "歌手"
    SearchType.PLAYLISTS -> "歌单"
    SearchType.USERS -> "用户"
    SearchType.PODCASTS -> "播客"
}

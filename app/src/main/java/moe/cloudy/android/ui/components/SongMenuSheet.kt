package moe.cloudy.android.ui.components

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.Playlist
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.data.netease.refusalReason

/**
 * What a song row offers on a long press: what the desktop's song menu does,
 * as far as Android has it — play next, like, add to a playlist, download,
 * and take it out of the playlist it was opened from.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongMenuSheet(
    app: CloudyApp,
    track: Track,
    playlistId: Long? = null,
    onComments: ((Track) -> Unit)? = null,
    onWiki: ((Track) -> Unit)? = null,
    onRemoved: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val profile by app.account.profile.collectAsStateWithLifecycle()
    val liked by app.likes.liked.collectAsStateWithLifecycle()
    val playlists by app.account.playlists.collectAsStateWithLifecycle()
    val state by app.player.state.collectAsStateWithLifecycle()
    var choosingPlaylist by remember { mutableStateOf(false) }

    fun say(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    val own = playlists.filter {
        profile != null && it.creator.userId == profile?.userId && it.specialType != 5
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(
                track.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Text(
                track.artistNames,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
            if (choosingPlaylist) {
                Text(
                    "添加到歌单",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
                )
                if (own.isEmpty()) {
                    Text(
                        "还没有自己的歌单",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp),
                    )
                } else {
                    LazyColumn(modifier = Modifier.height((own.size * 56).dp.coerceAtMost(320.dp))) {
                        items(own, key = { it.id }) { playlist ->
                            PlaylistRow(playlist) {
                                scope.launch {
                                    val failure = runCatching {
                                        app.netease.addToPlaylist(playlist.id, listOf(track.id))
                                    }
                                    failure.onSuccess { added ->
                                        say(if (added) "已添加到「${playlist.name}」" else "已在「${playlist.name}」里")
                                    }.onFailure {
                                        say(refusalReason(it) ?: it.message ?: "添加失败")
                                    }
                                    onDismiss()
                                }
                            }
                        }
                    }
                }
                return@Column
            }
            if (state.track?.id == track.id) {
                MenuRow(icon = Icons.Filled.Replay, label = "再听一遍") {
                    app.player.replay()
                    onDismiss()
                }
            }
            MenuRow(
                icon = Icons.Filled.PlaylistPlay,
                label = "下一首播放",
            ) {
                app.player.playNext(track)
                onDismiss()
            }
            if (onComments != null) {
                MenuRow(icon = Icons.AutoMirrored.Filled.Comment, label = "评论") {
                    onDismiss()
                    onComments(track)
                }
            }
            if (onWiki != null) {
                MenuRow(icon = Icons.Filled.MenuBook, label = "歌曲百科") {
                    onDismiss()
                    onWiki(track)
                }
            }
            if (track.localPath.isEmpty()) {
                MenuRow(
                    icon = if (track.id in liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    label = if (track.id in liked) "取消喜欢" else "喜欢",
                ) {
                    scope.launch {
                        val failure = app.likes.setLiked(track.id, track.id !in liked)
                        failure?.let { say(it) } ?: say(if (track.id !in liked) "已喜欢" else "已取消喜欢")
                        onDismiss()
                    }
                }
                MenuRow(icon = Icons.Filled.PlaylistAdd, label = "添加到歌单") {
                    choosingPlaylist = true
                }
                MenuRow(icon = Icons.Filled.Download, label = "下载") {
                    app.download.enqueue(track)
                    say("已加入下载")
                    onDismiss()
                }
            }
            if (playlistId != null && own.any { it.id == playlistId }) {
                MenuRow(icon = Icons.Filled.RemoveCircleOutline, label = "从歌单移除") {
                    scope.launch {
                        runCatching { app.netease.removeFromPlaylist(playlistId, listOf(track.id)) }
                            .onSuccess {
                                say("已从歌单移除")
                                onRemoved()
                            }
                            .onFailure { say(refusalReason(it) ?: it.message ?: "移除失败") }
                        onDismiss()
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Text(label, modifier = Modifier.padding(start = 14.dp), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun PlaylistRow(playlist: Playlist, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            playlist.name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Text(
            "${playlist.trackCount} 首",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

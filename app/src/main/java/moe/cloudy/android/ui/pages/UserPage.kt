package moe.cloudy.android.ui.pages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.Playlist
import moe.cloudy.android.data.netease.UserDetail
import moe.cloudy.android.data.netease.secureUrl
import moe.cloudy.android.data.netease.userDetail
import moe.cloudy.android.ui.components.countText
import moe.cloudy.android.ui.components.sizedCover
import moe.cloudy.android.ui.kit.EmptyState
import moe.cloudy.android.ui.kit.ErrorState
import moe.cloudy.android.ui.kit.KitPage
import moe.cloudy.android.ui.kit.SettingSection

/** A listener's page: who they are, the playlists they made and saved. */
@Composable
fun UserPage(
    app: CloudyApp,
    userId: Long,
    onBack: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenChat: (Long) -> Unit = {},
) {
    var user by remember { mutableStateOf<UserDetail?>(null) }
    var made by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var saved by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }
    val me by app.account.profile.collectAsStateWithLifecycle()
    val scoped = app

    LaunchedEffect(userId, attempt) {
        loading = true
        error = null
        runCatching { scoped.netease.userDetail(userId) }
            .onSuccess { user = it }
            .onFailure { error = it.message ?: "用户加载失败" }
        runCatching { scoped.netease.userPlaylists(userId) }
            .onSuccess { (m, s) -> made = m; saved = s }
        loading = false
    }

    KitPage("用户", onBack = onBack) { padding ->
        when {
            loading && user == null -> Text("正在加载…", modifier = Modifier.padding(padding).padding(24.dp))
            error != null && user == null -> ErrorState(error!!, retry = {
                user = null
                loading = true
                attempt++
            })
            else -> LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AsyncImage(
                            model = secureUrl(user?.avatarUrl.orEmpty()),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(84.dp).clip(CircleShape),
                        )
                        Text(user?.nickname.orEmpty(), style = MaterialTheme.typography.headlineSmall)
                        if (!user?.signature.isNullOrBlank()) {
                            Text(
                                user!!.signature,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            "关注 ${user?.follows ?: 0} · 粉丝 ${user?.followeds ?: 0} · 听歌 ${countText(user?.listenSongs ?: 0)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (me != null && me!!.userId != userId) {
                            androidx.compose.material3.TextButton(onClick = { onOpenChat(userId) }) { Text("发私信") }
                        }
                    }
                }
                if (made.isNotEmpty()) {
                    item { SettingSection("创建的歌单") }
                    items(made, key = { "made_${it.id}" }) { p ->
                        PlaylistLine(p) { onOpenPlaylist(p.id) }
                    }
                }
                if (saved.isNotEmpty()) {
                    item { SettingSection("收藏的歌单") }
                    items(saved, key = { "saved_${it.id}" }) { p ->
                        PlaylistLine(p) { onOpenPlaylist(p.id) }
                    }
                }
                if (made.isEmpty() && saved.isEmpty() && !loading) {
                    item { EmptyState("没有公开的歌单") }
                }
            }
        }
    }
}

@Composable
private fun PlaylistLine(p: Playlist, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = sizedCover(secureUrl(p.cover), 160),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
        )
        Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            Text(
                "${p.trackCount} 首",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import moe.cloudy.android.data.netease.AccountRepository
import moe.cloudy.android.data.netease.Playlist
import moe.cloudy.android.ui.LocalOpenSidebar
import moe.cloudy.android.ui.kit.CloudyIconButton

/** 我的：登录后是账号和歌单，未登录时请人扫码。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MinePage(
    account: AccountRepository,
    onOpenLogin: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenRecent: () -> Unit,
    onOpenCloud: () -> Unit,
    onOpenLocal: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenRecognition: () -> Unit,
    onOpenMessages: () -> Unit = {},
    onOpenListen: () -> Unit = {},
    onOpenTogether: () -> Unit = {},
) {
    val profile by account.profile.collectAsStateWithLifecycle()
    val playlists by account.playlists.collectAsStateWithLifecycle()
    val loading by account.loading.collectAsStateWithLifecycle()
    val error by account.error.collectAsStateWithLifecycle()
    val openSidebar = LocalOpenSidebar.current

    Scaffold(
        topBar = {
            moe.cloudy.android.ui.kit.CloudyTopBar(
                title = { Text("我的") },
                navigationIcon = {
                    if (openSidebar != null) {
                        CloudyIconButton(Icons.Filled.Menu, "打开侧栏", openSidebar, iconSize = 18.dp)
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "设置")
                    }
                },
            )
        },
    ) { padding ->
        val prof = profile
        if (prof == null) {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (account.hasSession) {
                            // A saved session that could not load: offer a retry
                            // rather than asking for a scan that is not needed.
                            Text("登录已保存，这次没能连上", style = MaterialTheme.typography.bodyMedium)
                            if (loading) {
                                CircularProgressIndicator(modifier = Modifier.padding(top = 16.dp))
                            } else {
                                Button(onClick = { account.refresh() }, modifier = Modifier.padding(top = 16.dp)) {
                                    Text("重试")
                                }
                            }
                        } else {
                            Text("登录后同步歌单、云盘与播放记录", style = MaterialTheme.typography.bodyMedium)
                            Button(onClick = onOpenLogin, modifier = Modifier.padding(top = 16.dp)) {
                                Text("扫码登录")
                            }
                        }
                    }
                }
                item { MenuRow("本地音乐", onOpenLocal) }
                item { MenuRow("下载", onOpenDownloads) }
                item { MenuRow("听歌识曲", onOpenRecognition) }
                item { MenuRow("私信", onOpenMessages) }
                item { MenuRow("听歌记录", onOpenListen) }
                item { MenuRow("一起听", onOpenTogether) }
            }
            return@Scaffold
        }
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = moe.cloudy.android.data.netease.secureUrl(prof.avatarUrl),
                        contentDescription = null,
                        modifier = Modifier.size(56.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text(prof.nickname, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "已登录",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { MenuRow("最近播放", onOpenRecent) }
            item { MenuRow("云盘", onOpenCloud) }
            item { MenuRow("本地音乐", onOpenLocal) }
            item { MenuRow("下载", onOpenDownloads) }
            item { MenuRow("听歌识曲", onOpenRecognition) }
            item { MenuRow("私信", onOpenMessages) }
            item { MenuRow("听歌记录", onOpenListen) }
            item { MenuRow("一起听", onOpenTogether) }
            item {
                Text(
                    "我的歌单",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            if (loading && playlists.isEmpty()) {
                item { CircularProgressIndicator(modifier = Modifier.padding(16.dp)) }
            }
            if (error != null && playlists.isEmpty() && !loading) {
                item {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            error!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = { account.refresh() }) { Text("重试") }
                    }
                }
            }
            items(playlists, key = { it.id }) { playlist ->
                PlaylistRow(playlist = playlist, onClick = { onOpenPlaylist(playlist.id) })
            }
            item {
                TextButton(
                    onClick = { account.signOut() },
                    modifier = Modifier.padding(16.dp),
                ) { Text("退出登录") }
            }
        }
    }
}

@Composable
private fun MenuRow(name: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun PlaylistRow(playlist: Playlist, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = moe.cloudy.android.data.netease.secureUrl(playlist.cover),
            contentDescription = null,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop,
        )
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(playlist.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            Text(
                "${playlist.trackCount} 首",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

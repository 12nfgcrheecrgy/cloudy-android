package moe.cloudy.android.ui.pages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.secureUrl
import moe.cloudy.android.ui.components.TrackRow
import moe.cloudy.android.ui.kit.ActionControl
import moe.cloudy.android.ui.kit.EmptyState
import moe.cloudy.android.ui.kit.KitPage
import moe.cloudy.android.ui.kit.SettingSection

/** 一起听：建房、用邀请链接加入，房间里的共享列表和两个人的头像。 */
@Composable
fun TogetherPage(
    app: CloudyApp,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    val profile by app.account.profile.collectAsStateWithLifecycle()
    val state by app.together.state.collectAsStateWithLifecycle()
    val player by app.player.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var link by remember { mutableStateOf("") }
    var inviteId by remember { mutableStateOf("") }
    val room = state.room

    KitPage("一起听", onBack = onBack, subtitle = if (room != null) "房间 ${room.roomId}" else null) { padding ->
        if (profile == null) {
            EmptyState("登录后和朋友一起听", "用网易云官方的一起听房间，对方用手机上的网易云音乐也能加入。")
            return@KitPage
        }
        if (room == null) {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                item {
                    Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("和朋友同时听同一首歌，进度实时同步。", style = MaterialTheme.typography.bodyMedium)
                        ActionControl("创建一起听房间", enabled = !state.busy) { app.together.create() }
                        OutlinedTextField(
                            value = link,
                            onValueChange = { link = it },
                            label = { Text("邀请链接") },
                            placeholder = { Text("粘贴网易云一起听链接") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = false,
                            maxLines = 3,
                        )
                        ActionControl("加入房间", enabled = link.isNotBlank() && !state.busy) {
                            app.together.joinLink(link)
                        }
                        if (state.busy) Text("正在连接一起听…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                state.error?.let {
                    item {
                        Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 20.dp))
                    }
                }
            }
            return@KitPage
        }
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            item {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Text(
                        if (state.synced) "已同步" else "正在同步",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    val seconds = ((System.currentTimeMillis() - state.joinedAtMs) / 1000).coerceAtLeast(0)
                    Text("一起听了 ${seconds / 60} 分钟", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    room.users.forEach { user ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            AsyncImage(
                                model = secureUrl(user.avatarUrl),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(44.dp).clip(CircleShape),
                            )
                            Text(user.nickname, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    ActionControl("复制邀请链接") {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("一起听邀请", app.together.inviteLink()))
                        Toast.makeText(context, "已复制一起听邀请链接", Toast.LENGTH_SHORT).show()
                    }
                    ActionControl("共享当前队列") { app.together.shareQueue() }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = inviteId,
                        onValueChange = { inviteId = it.filter { c -> c.isDigit() } },
                        label = { Text("网易云用户 ID") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    ActionControl("发邀请") {
                        val id = inviteId.trim().toLongOrNull() ?: return@ActionControl
                        app.together.invite(id)
                        inviteId = ""
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ActionControl(if (player.playing) "暂停" else "播放") { app.together.toggleLocal() }
                    ActionControl("下一首") {
                        val i = state.tracks.indexOfFirst { it.id == player.track?.id }
                        if (i >= 0 && i + 1 < state.tracks.size) app.together.goTo(i + 1)
                    }
                    ActionControl("离开房间", danger = true) { app.together.leave() }
                }
            }
            state.error?.let {
                item { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
            }
            item { SettingSection("共享的播放列表", "${state.tracks.size} 首；点一首就切过去") }
            itemsIndexed(state.tracks, key = { i, t -> "together_${t.id}_$i" }) { index, track ->
                TrackRow(track, index) {
                    app.together.goTo(index)
                    onOpenPlayer()
                }
            }
            if (state.tracks.isEmpty()) {
                item {
                    EmptyState("房间还没有共享的歌单", "进入房间后，点「共享当前队列」把正在播放的列表带进来。")
                }
            }
        }
    }
}

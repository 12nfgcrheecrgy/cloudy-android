package moe.cloudy.android.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.PrivateMessage
import moe.cloudy.android.data.netease.privateHistory
import moe.cloudy.android.data.netease.readPrivateMessage
import moe.cloudy.android.data.netease.sendPrivateMessage
import moe.cloudy.android.data.netease.userDetail
import moe.cloudy.android.ui.kit.ActionControl
import moe.cloudy.android.ui.kit.ErrorState
import moe.cloudy.android.ui.kit.KitPage

/** One private conversation: its history, a box to write, and the emoji. */
@Composable
fun ChatPage(
    app: CloudyApp,
    userId: Long,
    onBack: () -> Unit,
) {
    val profile by app.account.profile.collectAsStateWithLifecycle()
    val me = profile?.userId ?: 0L
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("私信") }
    var messages by remember { mutableStateOf<List<PrivateMessage>>(emptyList()) }
    var more by remember { mutableStateOf(false) }
    var before by remember { mutableStateOf(0L) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    suspend fun load(beforeTime: Long, prepend: Boolean) {
        runCatching { app.netease.privateHistory(userId, beforeTime) }
            .onSuccess { page ->
                val got = page.items.sortedBy { it.atMs }
                messages = (if (prepend) got + messages else messages + got).distinctBy { it.id }.sortedBy { it.atMs }
                more = page.more
                if (page.before > 0) before = page.before
            }
            .onFailure { if (messages.isEmpty()) error = it.message ?: "私信加载失败" }
        loading = false
    }

    LaunchedEffect(userId, me) {
        if (me <= 0) {
            loading = false
            return@LaunchedEffect
        }
        runCatching { app.netease.userDetail(userId) }.onSuccess { name = it.nickname.ifEmpty { "私信" } }
        load(0, false)
        runCatching { app.netease.readPrivateMessage(userId) }
    }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    KitPage(name, onBack = onBack) { padding ->
        if (me <= 0) {
            ErrorState("登录后才能收发私信")
            return@KitPage
        }
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (more) {
                ActionControl("加载更早的消息", onClick = {
                    scope.launch { load(before, prepend = true) }
                })
            }
            if (error != null && messages.isEmpty()) ErrorState(error!!, retry = { scope.launch { load(0, false) } })
            if (loading && messages.isEmpty()) {
                Text("正在读取聊天记录…", modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(messages, key = { it.id }) { msg ->
                    val mine = msg.from.userId == me
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                    ) {
                        Text(
                            msg.preview.ifEmpty { " " },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth(0.78f)
                                .clip(RoundedCornerShape(14.dp))
                                .then(
                                    Modifier.padding(0.dp),
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf("😀", "😂", "❤️", "[大笑]", "[鼓掌]").forEach { emoji ->
                    TextButton(onClick = { input += emoji }, contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp)) {
                        Text(emoji)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("写私信") },
                    maxLines = 4,
                )
                TextButton(
                    enabled = input.isNotBlank() && !sending,
                    onClick = {
                        val text = input.trim()
                        if (text.isEmpty()) return@TextButton
                        sending = true
                        scope.launch {
                            runCatching { app.netease.sendPrivateMessage(userId, text) }
                                .onSuccess {
                                    input = ""
                                    // Show the sent message at once; the next reload confirms it.
                                    load(0, false)
                                }
                                .onFailure { error = it.message ?: "发送失败" }
                            sending = false
                        }
                    },
                ) { Text(if (sending) "发送中…" else "发送") }
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
        }
    }
}

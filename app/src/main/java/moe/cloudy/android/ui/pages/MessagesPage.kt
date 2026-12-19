package moe.cloudy.android.ui.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.PrivateConversation
import moe.cloudy.android.data.netease.privateConversations
import moe.cloudy.android.ui.kit.EmptyState
import moe.cloudy.android.ui.kit.ErrorState
import moe.cloudy.android.ui.kit.KitPage

/** 私信会话列表：谁写过消息、最后一句与未读数；只在这里低频刷新。 */
@Composable
fun MessagesPage(
    app: CloudyApp,
    onBack: () -> Unit,
    onOpenChat: (Long, String) -> Unit,
) {
    val profile by app.account.profile.collectAsStateWithLifecycle()
    val uid = profile?.userId ?: 0L
    var conversations by remember { mutableStateOf<List<PrivateConversation>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(uid, attempt) {
        if (uid <= 0) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        runCatching { app.netease.privateConversations(uid).first }
            .onSuccess { conversations = it }
            .onFailure { error = it.message ?: "私信加载失败" }
        loading = false
    }

    KitPage("私信", onBack = onBack) { padding ->
        when {
            uid <= 0 -> EmptyState("登录后查看私信", "可以在「我的」页扫码登录。")
            loading && conversations.isEmpty() -> Text("正在读取会话…", modifier = Modifier.padding(padding).padding(24.dp))
            error != null && conversations.isEmpty() -> ErrorState(error!!, retry = { attempt++ })
            conversations.isEmpty() -> EmptyState("还没有私信", "在别人主页点「发私信」，或在歌曲菜单里一起听时邀请朋友。")
            else -> LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                items(conversations, key = { it.user.userId }) { c ->
                    CatalogRow(
                        title = c.user.nickname,
                        subtitle = c.summary,
                        cover = c.user.avatarUrl,
                    ) {
                        onOpenChat(c.user.userId, c.user.nickname)
                    }
                }
            }
        }
    }
}

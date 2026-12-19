package moe.cloudy.android.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.Comment
import moe.cloudy.android.data.netease.deleteComment
import moe.cloudy.android.data.netease.refusalReason
import moe.cloudy.android.data.netease.secureUrl
import java.util.concurrent.TimeUnit

/**
 * A thread's comments: the hot ones first, the latest under them, and a box
 * to add one. The desktop's comment drawer, as a sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsSheet(
    app: CloudyApp,
    thread: String,
    title: String,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val profile by app.account.profile.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()

    var hot by remember { mutableStateOf<List<Comment>>(emptyList()) }
    var latest by remember { mutableStateOf<List<Comment>>(emptyList()) }
    var total by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var text by remember { mutableStateOf("") }
    var posting by remember { mutableStateOf(false) }

    LaunchedEffect(thread) {
        loading = true
        error = null
        runCatching { app.netease.comments(thread, 0) }
            .onSuccess { page ->
                hot = page.hot
                latest = page.comments
                total = page.total
                more = page.more
            }
            .onFailure { error = it.message ?: "评论加载失败" }
        loading = false
    }

    fun say(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun loadMore() {
        if (loadingMore || !more) return
        loadingMore = true
        scope.launch {
            runCatching { app.netease.comments(thread, latest.size) }
                .onSuccess { page ->
                    val seen = latest.mapTo(mutableSetOf()) { it.id }
                    latest = latest + page.comments.filter { it.id !in seen }
                    more = page.more
                }
            loadingMore = false
        }
    }

    // A page fuller than the sheet loads the next while it is scrolled to the end.
    val lastVisible by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 } }
    LaunchedEffect(lastVisible, latest.size, more, tab) {
        if (tab == 1 && more && lastVisible >= latest.size - 3) loadMore()
    }

    fun toggleLike(comment: Comment) {
        val lift = !comment.liked
        fun edited(list: List<Comment>) = list.map {
            if (it.id == comment.id) {
                it.copy(liked = lift, likedCount = (it.likedCount + if (lift) 1 else -1).coerceAtLeast(0))
            } else it
        }
        hot = edited(hot)
        latest = edited(latest)
        scope.launch {
            runCatching { app.netease.likeComment(thread, comment.id, lift) }
                .onFailure {
                    say(refusalReason(it) ?: "操作失败")
                    hot = hot.map { c -> if (c.id == comment.id) comment else c }
                    latest = latest.map { c -> if (c.id == comment.id) comment else c }
                }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(
                        if (total > 0) "$total 条评论" else "评论",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TabButton("精彩", tab == 0) { tab = 0 }
                Spacer(Modifier.width(8.dp))
                TabButton("最新", tab == 1) { tab = 1 }
            }

            when {
                loading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                error != null -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(error!!, color = MaterialTheme.colorScheme.error)
                        Text("点此重试", color = MaterialTheme.colorScheme.primary, modifier = Modifier
                            .clickable {
                                error = null
                                loading = true
                                scope.launch {
                                    runCatching { app.netease.comments(thread, 0) }
                                        .onSuccess { page ->
                                            hot = page.hot
                                            latest = page.comments
                                            total = page.total
                                            more = page.more
                                        }
                                        .onFailure { error = it.message ?: "评论加载失败" }
                                    loading = false
                                }
                            }
                            .padding(12.dp))
                    }
                }
                else -> {
                    val rows = if (tab == 0) hot else latest
                    if (rows.isEmpty()) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text(
                                if (tab == 0) "还没有精彩评论" else "还没有评论",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        ) {
                            items(rows.size, key = { rows[it].id }) { i ->
                                val row = rows[i]
                                CommentRow(
                                    row,
                                    onLike = { toggleLike(row) },
                                    onDelete = if (profile?.userId == row.user.userId) {
                                        {
                                            scope.launch {
                                                runCatching { app.netease.deleteComment(thread, row.id) }
                                                    .onSuccess {
                                                        hot = hot.filterNot { it.id == row.id }
                                                        latest = latest.filterNot { it.id == row.id }
                                                        total = (total - 1).coerceAtLeast(0)
                                                        say("已删除")
                                                    }
                                                    .onFailure { say(refusalReason(it) ?: it.message ?: "删除失败") }
                                            }
                                        }
                                    } else null,
                                )
                            }
                            if (tab == 1 && loadingMore) {
                                item {
                                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(if (profile == null) "登录后可以评论" else "说点什么…") },
                    enabled = profile != null && !posting,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                )
                IconButton(
                    enabled = profile != null && !posting && text.isNotBlank(),
                    onClick = {
                        val content = text
                        posting = true
                        scope.launch {
                            runCatching { app.netease.addComment(thread, content) }
                                .onSuccess { comment ->
                                    latest = listOf(comment) + latest
                                    if (comment.id != 0L) total += 1
                                    text = ""
                                    say("已发送")
                                }
                                .onFailure { say(refusalReason(it) ?: it.message ?: "发送失败") }
                            posting = false
                        }
                    },
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送")
                }
            }
        }
    }
}

@Composable
private fun TabButton(label: String, on: Boolean, onClick: () -> Unit) {
    val color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

@Composable
private fun CommentRow(comment: Comment, onLike: () -> Unit, onDelete: (() -> Unit)? = null) {
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
        AsyncImage(
            model = comment.user.avatarUrl.takeIf { it.isNotEmpty() }?.let { secureUrl(it) },
            contentDescription = null,
            modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentScale = ContentScale.Crop,
        )
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    comment.user.nickname.ifEmpty { "网易云用户" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    timeAgo(comment.time),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val replied = comment.beReplied.firstOrNull()
            if (replied != null && replied.content.isNotEmpty()) {
                SelectionContainer {
                    Text(
                        "回复：" + replied.content,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
            }
            SelectionContainer {
                Text(comment.content, style = MaterialTheme.typography.bodyMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (comment.liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "赞",
                    modifier = Modifier
                        .size(16.dp)
                        .clickable(onClick = onLike),
                    tint = if (comment.liked) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (comment.likedCount > 0) countText(comment.likedCount) else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (onDelete != null) {
                    Text(
                        "删除",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp).clickable(onClick = onDelete),
                    )
                }
            }
        }
    }
}

/** A count as the desktop shows it: 1234 as 1234, 12345 as 1.2万. */
fun countText(n: Int): String = when {
    n < 10000 -> n.toString()
    n < 100_000_000 -> String.format("%.1f万", n / 10000.0)
    else -> String.format("%.1f亿", n / 100_000_000.0)
}

/** How long ago, in the unit a listener reads it in. */
fun timeAgo(atMs: Long): String {
    if (atMs <= 0) return ""
    val now = System.currentTimeMillis()
    val minutes = TimeUnit.MILLISECONDS.toMinutes(now - atMs).coerceAtLeast(0)
    return when {
        minutes < 1 -> "刚刚"
        minutes < 60 -> "${minutes}分钟前"
        minutes < 60 * 24 -> "${minutes / 60}小时前"
        minutes < 60 * 24 * 30 -> "${minutes / (60 * 24)}天前"
        minutes < 60 * 24 * 365 -> "${minutes / (60 * 24 * 30)}个月前"
        else -> "${minutes / (60 * 24 * 365)}年前"
    }
}

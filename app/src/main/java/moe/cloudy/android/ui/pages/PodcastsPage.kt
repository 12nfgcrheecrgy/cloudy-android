package moe.cloudy.android.ui.pages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import moe.cloudy.android.ui.components.sizedCover
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.netease.Podcast
import moe.cloudy.android.data.netease.subscribePodcast
import moe.cloudy.android.data.netease.subscribedPodcasts
import kotlinx.coroutines.launch

/** 播客：热门电台列表。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodcastsPage(
    netease: NeteaseClient,
    onBack: () -> Unit,
    onOpenPodcast: (Long) -> Unit,
) {
    var podcasts by remember { mutableStateOf<List<Podcast>>(emptyList()) }
    var subscribed by remember { mutableStateOf<List<Podcast>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        runCatching { netease.hotPodcasts(50) }
            .onSuccess { podcasts = it.first }
            .onFailure { error = it.message }
        subscribed = runCatching { netease.subscribedPodcasts() }.getOrDefault(emptyList())
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("播客") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        when {
            loading -> CircularProgressIndicator(modifier = Modifier.padding(padding).padding(24.dp))
            error != null -> Text(
                error!!,
                modifier = Modifier.padding(padding).padding(24.dp),
                color = MaterialTheme.colorScheme.error,
            )
            else -> LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                if (subscribed.isNotEmpty()) {
                    item {
                        Text(
                            "我的订阅",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    items(subscribed, key = { "sub_${it.id}" }) { pod ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenPodcast(pod.id) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = pod.picUrl.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 120) },
                                contentDescription = null,
                                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Crop,
                            )
                            Column(modifier = Modifier.padding(start = 12.dp)) {
                                Text(pod.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                                if (pod.lastProgram.isNotEmpty()) {
                                    Text(
                                        "最新：${pod.lastProgram}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Text(
                            "热门播客",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                items(podcasts, key = { it.id }) { pod ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPodcast(pod.id) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = pod.picUrl.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 120) },
                            contentDescription = null,
                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Column(modifier = Modifier.padding(start = 12.dp)) {
                            Text(pod.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                            Text(
                                "${pod.dj.nickname} · ${pod.programCount} 集",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (pod.rcmdText.isNotEmpty()) {
                                Text(
                                    pod.rcmdText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 播客详情：电台信息和节目，点一集就放。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodcastDetailPage(
    app: moe.cloudy.android.CloudyApp,
    podcastId: Long,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    var podcast by remember { mutableStateOf<Podcast?>(null) }
    var programs by remember { mutableStateOf<List<moe.cloudy.android.data.netease.Program>>(emptyList()) }
    var more by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var commentsOpen by remember { mutableStateOf(false) }
    var subscribed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val netease = app.netease
    val player = app.player

    LaunchedEffect(podcastId) {
        runCatching {
            val pod = netease.podcastDetail(podcastId)
            val eps = netease.podcastPrograms(podcastId, 50)
            pod to eps
        }.onSuccess { (pod, eps) ->
            podcast = pod
            subscribed = pod.subed
            programs = eps.first
            more = eps.second
        }.onFailure { error = it.message }
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(podcast?.name ?: "播客") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (podcast != null) {
                        TextButton(enabled = !busy, onClick = {
                            busy = true
                            scope.launch {
                                runCatching { netease.subscribePodcast(podcastId, !subscribed) }
                                    .onSuccess {
                                        subscribed = !subscribed
                                        podcast = podcast?.copy(subed = subscribed)
                                    }
                                    .onFailure { error = it.message ?: "订阅失败" }
                                busy = false
                            }
                        }) { Text(if (subscribed) "已订阅" else "订阅") }
                    }
                },
            )
        },
    ) { padding ->
        val pod = podcast
        when {
            loading -> CircularProgressIndicator(modifier = Modifier.padding(padding).padding(24.dp))
            error != null -> Text(
                error!!,
                modifier = Modifier.padding(padding).padding(24.dp),
                color = MaterialTheme.colorScheme.error,
            )
            pod != null -> LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = pod.picUrl.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 192) },
                            contentDescription = null,
                            modifier = Modifier.size(96.dp).clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Column(modifier = Modifier.padding(start = 12.dp)) {
                            Text(pod.name, style = MaterialTheme.typography.titleMedium)
                            Text(pod.dj.nickname, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${pod.programCount} 集",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "订阅 ${moe.cloudy.android.ui.components.countText(pod.subCount.toInt())} · " +
                                    "评论 ${moe.cloudy.android.ui.components.countText(pod.commentCount)} · " +
                                    "分享 ${moe.cloudy.android.ui.components.countText(pod.shareCount)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable { commentsOpen = true },
                            )
                        }
                    }
                }
                itemsIndexed(programs, key = { i, p -> "ep_${p.id}_$i" }) { index, program ->
                    moe.cloudy.android.ui.components.TrackRow(program.track(pod), null) {
                        player.play(programs.map { it.track(pod) }, index)
                        onOpenPlayer()
                    }
                }
                if (more) {
                    item {
                        Text(
                            "共 ${pod.programCount} 集，这里先列出 ${programs.size} 集",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }
        }
        if (commentsOpen) {
            moe.cloudy.android.ui.components.CommentsSheet(
                app = app,
                thread = moe.cloudy.android.data.netease.podcastThread(podcastId),
                title = podcast?.name ?: "播客评论",
                onDismiss = { commentsOpen = false },
            )
        }
    }
}

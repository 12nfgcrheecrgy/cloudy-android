package moe.cloudy.android.ui.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.cloudy.android.data.download.DownloadRepository
import moe.cloudy.android.data.download.DownloadStatus
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.player.PlayerRepository
import moe.cloudy.android.ui.components.TrackRow

/** 下载：进行中的任务和已经下载好的歌。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsPage(
    download: DownloadRepository,
    player: PlayerRepository,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    val downloaded by download.downloaded.collectAsStateWithLifecycle()
    val active by download.active.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            moe.cloudy.android.ui.kit.CloudyTopBar(
                title = { Text("下载") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            val running = active.entries.filter { it.value.phase != DownloadStatus.Phase.DONE }
            if (running.isNotEmpty()) {
                item {
                    Text(
                        "进行中",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                items(running, key = { it.key }) { entry ->
                    DownloadProgressRow(entry.value, onRetry = {
                        entry.value.track?.let { download.retry(it) }
                    })
                }
            }
            item {
                Text(
                    "已下载",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            itemsIndexed(downloaded, key = { i, s -> "dl_${s.track.id}_$i" }) { index, song ->
                TrackRow(
                    song.track,
                    trailing = {
                        IconButton(onClick = { download.remove(song) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "删除下载")
                        }
                    },
                ) {
                    player.play(downloaded.map { it.track }, index)
                    onOpenPlayer()
                }
            }
            if (downloaded.isEmpty() && running.isEmpty()) {
                item {
                    Text(
                        "还没有下载的歌",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadProgressRow(status: DownloadStatus, onRetry: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (status.phase) {
                    DownloadStatus.Phase.WAITING -> "等待中…"
                    DownloadStatus.Phase.DOWNLOADING -> "下载中 ${(status.progress * 100).toInt()}%"
                    DownloadStatus.Phase.FAILED -> status.error ?: "下载失败"
                    DownloadStatus.Phase.DONE -> "完成"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (status.phase == DownloadStatus.Phase.FAILED) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
        if (status.phase == DownloadStatus.Phase.DOWNLOADING) {
            LinearProgressIndicator(
                progress = { status.progress },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
        if (status.phase == DownloadStatus.Phase.FAILED && status.track != null) {
            TextButton(onClick = onRetry) { Text("重试") }
        }
    }
}

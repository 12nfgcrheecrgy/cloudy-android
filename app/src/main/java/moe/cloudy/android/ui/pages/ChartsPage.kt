package moe.cloudy.android.ui.pages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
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
import coil.compose.AsyncImage
import moe.cloudy.android.data.netease.Chart
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.ui.kit.ErrorState
import moe.cloudy.android.ui.components.sizedCover
import moe.cloudy.android.ui.kit.KitPage
import moe.cloudy.android.ui.theme.CloudyCorners
import moe.cloudy.android.ui.theme.CloudyType
import moe.cloudy.android.ui.theme.LocalCloudyPalette

/** 排行榜, the sidebar's counterpart of the desktop's charts page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartsPage(netease: NeteaseClient, onOpenPlaylist: (Long) -> Unit) {
    val palette = LocalCloudyPalette.current
    var charts by remember { mutableStateOf<List<Chart>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(attempt) {
        loading = true
        runCatching { netease.charts() }
            .onSuccess { charts = it; error = null }
            .onFailure { error = it.message ?: "排行榜加载失败" }
        loading = false
    }
    KitPage("排行榜") {
        when {
            error != null && charts.isEmpty() -> ErrorState(error!!, retry = { attempt++ })
            loading && charts.isEmpty() -> androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.padding(24.dp),
            )
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(charts, key = { it.playlist.id }) { chart ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onOpenPlaylist(chart.playlist.id) }
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = chart.playlist.cover.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 240) },
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(84.dp).clip(CloudyCorners.card),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(chart.playlist.name, style = CloudyType.rowStrong, color = palette.text)
                            chart.lines.take(3).forEachIndexed { index, line ->
                                Text(
                                    "${index + 1}  ${line.first}${if (line.second.isNotBlank()) " — ${line.second}" else ""}",
                                    style = CloudyType.secondary,
                                    color = palette.muted,
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.size(16.dp)) }
            }
        }
    }
}

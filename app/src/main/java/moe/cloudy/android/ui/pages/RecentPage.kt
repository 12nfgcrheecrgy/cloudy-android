package moe.cloudy.android.ui.pages

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.netease.RecentPlay
import moe.cloudy.android.player.PlayerRepository
import moe.cloudy.android.ui.components.TrackRow

/** 最近播放：所有设备上最近听过的歌。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentPage(
    netease: NeteaseClient,
    player: PlayerRepository,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    var plays by remember { mutableStateOf<List<RecentPlay>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        runCatching { netease.recentPlays(50) }
            .onSuccess { plays = it }
            .onFailure { error = it.message }
        loading = false
    }

    Scaffold(
        topBar = {
            moe.cloudy.android.ui.kit.CloudyTopBar(
                title = { Text("最近播放") },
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
                itemsIndexed(plays, key = { i, p -> "recent_${p.track.id}_$i" }) { index, play ->
                    TrackRow(play.track, null) {
                        player.play(plays.map { it.track }, index)
                        onOpenPlayer()
                    }
                }
            }
        }
    }
}

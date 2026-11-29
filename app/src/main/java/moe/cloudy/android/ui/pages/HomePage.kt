package moe.cloudy.android.ui.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.cloudy.android.data.netease.AccountRepository
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.netease.RecentPlay
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.player.PlayerRepository
import moe.cloudy.android.ui.components.TrackRow

/** 首页：每日推荐与最近播放。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomePage(
    netease: NeteaseClient,
    account: AccountRepository,
    player: PlayerRepository,
    onOpenPlayer: () -> Unit,
    onOpenRecent: () -> Unit,
) {
    val profile by account.profile.collectAsStateWithLifecycle()
    var daily by remember { mutableStateOf<List<Track>>(emptyList()) }
    var recent by remember { mutableStateOf<List<RecentPlay>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val signedIn = profile != null
    LaunchedEffect(signedIn) {
        if (!signedIn) return@LaunchedEffect
        loading = true
        error = null
        runCatching {
            val d = netease.dailySongs()
            val r = netease.recentPlays(20)
            d to r
        }.onSuccess { (d, r) ->
            daily = d
            recent = r
        }.onFailure { error = it.message ?: "加载失败" }
        loading = false
    }

    Scaffold(topBar = { TopAppBar(title = { Text("首页") }) }) { padding ->
        if (!signedIn) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("登录后看每日推荐", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "到「我的」页扫码登录",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            return@Scaffold
        }
        when {
            loading && daily.isEmpty() -> CircularProgressIndicator(modifier = Modifier.padding(padding).padding(24.dp))
            error != null -> Text(
                error!!,
                modifier = Modifier.padding(padding).padding(24.dp),
                color = MaterialTheme.colorScheme.error,
            )
            else -> LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("每日推荐", style = MaterialTheme.typography.titleMedium)
                        TextButton(
                            onClick = { if (daily.isNotEmpty()) player.play(daily, 0) },
                            modifier = Modifier.padding(start = 8.dp),
                        ) { Text("播放全部") }
                    }
                }
                itemsIndexed(daily, key = { i, t -> "daily_${t.id}_$i" }) { index, track ->
                    TrackRow(track, index) {
                        player.play(daily, index)
                        onOpenPlayer()
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("最近播放", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onOpenRecent, modifier = Modifier.padding(start = 8.dp)) {
                            Text("全部")
                        }
                    }
                }
                itemsIndexed(recent, key = { i, r -> "recent_${r.track.id}_$i" }) { index, play ->
                    TrackRow(play.track, null) {
                        player.play(recent.map { it.track }, index)
                        onOpenPlayer()
                    }
                }
            }
        }
    }
}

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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.cloudy.android.data.local.LocalLibrary
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.player.PlayerRepository
import moe.cloudy.android.ui.components.TrackRow

/** 本地音乐：手机上的歌。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalMusicPage(
    library: LocalLibrary,
    player: PlayerRepository,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    var songs by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun reload() {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { library.all() } }
                .onSuccess { songs = it }
                .onFailure { error = it.message }
            loading = false
        }
    }
    LaunchedEffect(Unit) { reload() }
    val pickImport = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            importing = true
            error = null
            val name = runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull()
            runCatching { library.importAudio(uri, name) }
                .onSuccess { track ->
                    songs = songs + track
                    android.widget.Toast.makeText(context, "已导入「${track.name}」", android.widget.Toast.LENGTH_SHORT).show()
                }
                .onFailure {
                    val message = it.message ?: "导入失败"
                    error = message
                    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                }
            importing = false
        }
    }

    Scaffold(
        topBar = {
            moe.cloudy.android.ui.kit.CloudyTopBar(
                title = { Text("本地音乐") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(enabled = !importing, onClick = { pickImport.launch("*/*") }) {
                        Text(if (importing) "导入中…" else "导入")
                    }
                },
            )
        },
    ) { padding ->
        when {
            loading -> CircularProgressIndicator(modifier = Modifier.padding(padding).padding(24.dp))
            error != null && songs.isEmpty() -> Text(
                error!!,
                modifier = Modifier.padding(padding).padding(24.dp),
                color = MaterialTheme.colorScheme.error,
            )
            songs.isEmpty() -> Text(
                "没有找到本地的歌（需要音频读取权限）；也可以用「导入」选择 MP3、FLAC、WMA、AIFF、DSD 等文件。",
                modifier = Modifier.padding(padding).padding(24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                itemsIndexed(songs, key = { i, t -> "local_${t.id}_$i" }) { index, track ->
                    TrackRow(track, null) {
                        player.play(songs, index)
                        onOpenPlayer()
                    }
                }
            }
        }
    }
}

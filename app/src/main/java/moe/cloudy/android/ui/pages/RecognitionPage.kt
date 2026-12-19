package moe.cloudy.android.ui.pages

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TextButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.data.store.RecognitionEntity
import moe.cloudy.android.player.PlayerRepository
import moe.cloudy.android.recognition.RecognitionMatch
import moe.cloudy.android.recognition.Recognizer
import moe.cloudy.android.ui.components.TrackRow
import moe.cloudy.android.ui.components.formatDuration

/** 听歌识曲：听 12 秒，认出是什么歌，可以从听到的位置接着放。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecognitionPage(
    app: CloudyApp,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    val recognizer = app.recognizer
    val player = app.player
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var matches by remember { mutableStateOf<List<RecognitionMatch>?>(null) }
    var listening by remember { mutableStateOf(false) }
    var level by remember { mutableStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<RecognitionEntity>>(emptyList()) }
    val json = remember { Json { ignoreUnknownKeys = true } }

    suspend fun reloadHistory() {
        history = runCatching { app.db.recognition().latest() }.getOrDefault(emptyList())
    }
    LaunchedEffect(Unit) { reloadHistory() }

    fun startListening() {
        matches = null
        error = null
        listening = true
        level = 0f
        scope.launch {
            runCatching {
                recognizer.recognize(seconds = 15) { level = it }
            }.onSuccess {
                matches = it
                if (it.isEmpty()) error = "没有认出这首歌"
                else scope.launch {
                    it.forEach { match ->
                        runCatching {
                            app.db.recognition().insert(
                                RecognitionEntity(
                                    trackId = match.track.id,
                                    name = match.track.name,
                                    artist = match.track.artistNames,
                                    cover = match.track.album.picUrl,
                                    atMs = System.currentTimeMillis(),
                                    trackJson = json.encodeToString(Track.serializer(), match.track),
                                ),
                            )
                        }
                    }
                    reloadHistory()
                }
            }.onFailure {
                error = it.message ?: "识曲失败"
            }
            listening = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening() else error = "需要麦克风权限才能识曲"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("听歌识曲") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { showHistory = true }) { Text("记录") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().height(120.dp).padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (listening) {
                    // The microphone's level, as a bar.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((8 + level * 64).dp)
                            .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small),
                    )
                } else {
                    Text(
                        when {
                            matches != null && matches!!.isEmpty() -> "没有认出这首歌"
                            matches != null -> "认出了 ${matches!!.size} 首"
                            error != null -> error!!
                            else -> "点下面的按钮，听 12 秒"
                        },
                        color = if (error != null) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Button(
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                    if (granted) startListening() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                enabled = !listening,
            ) {
                if (listening) {
                    CircularProgressIndicator(modifier = Modifier.padding(end = 8.dp), strokeWidth = 2.dp)
                    Text("正在听…")
                } else {
                    Text("开始识曲")
                }
            }

            val found = matches
            if (found != null && found.isNotEmpty()) {
                LazyColumn(modifier = Modifier.fillMaxSize().padding(top = 16.dp)) {
                    itemsIndexed(found) { index, match ->
                        Column {
                            if (match.startMs != null) {
                                Text(
                                    "从 ${formatDuration(match.startMs)} 接着放",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                            TrackRow(match.track, null) {
                                val queue = found.map { it.track }
                                player.play(queue, index, startPositionMs = match.startMs ?: 0)
                                onOpenPlayer()
                            }
                        }
                    }
                }
            }
        }
    }
    if (showHistory) {
        ModalBottomSheet(onDismissRequest = { showHistory = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("识曲记录", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        scope.launch {
                            app.db.recognition().clear()
                            reloadHistory()
                        }
                    }) { Text("清空") }
                }
                if (history.isEmpty()) {
                    Text(
                        "还没有识曲记录",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth()) {
                        items(history, key = { it.id }) { row ->
                            val track = remember(row.id) {
                                runCatching { json.decodeFromString(Track.serializer(), row.trackJson) }.getOrNull()
                            }
                            if (track != null) {
                                TrackRow(track, null) {
                                    player.play(listOf(track), 0)
                                    showHistory = false
                                    onOpenPlayer()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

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
import androidx.compose.runtime.Composable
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
import moe.cloudy.android.player.PlayerRepository
import moe.cloudy.android.recognition.RecognitionMatch
import moe.cloudy.android.recognition.Recognizer
import moe.cloudy.android.ui.components.TrackRow
import moe.cloudy.android.ui.components.formatDuration

/** 听歌识曲：听 12 秒，认出是什么歌，可以从听到的位置接着放。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecognitionPage(
    recognizer: Recognizer,
    player: PlayerRepository,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var matches by remember { mutableStateOf<List<RecognitionMatch>?>(null) }
    var listening by remember { mutableStateOf(false) }
    var level by remember { mutableStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }

    fun startListening() {
        matches = null
        error = null
        listening = true
        level = 0f
        scope.launch {
            runCatching {
                recognizer.recognize(seconds = 12) { level = it }
            }.onSuccess {
                matches = it
                if (it.isEmpty()) error = "没有认出这首歌"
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
}

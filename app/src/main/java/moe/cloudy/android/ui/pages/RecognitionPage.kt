package moe.cloudy.android.ui.pages

import android.Manifest
import android.content.pm.PackageManager
import android.app.Activity
import android.content.Context
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.data.store.RecognitionEntity
import moe.cloudy.android.player.PlayerRepository
import moe.cloudy.android.recognition.RecognitionMatch
import moe.cloudy.android.recognition.Recognizer
import moe.cloudy.android.recognition.SystemCapture
import moe.cloudy.android.recognition.SystemCaptureService
import moe.cloudy.android.ui.kit.SegmentedControl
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
    var systemMode by remember { mutableStateOf(false) }
    val systemState by SystemCapture.state.collectAsStateWithLifecycle()
    val projectionManager = remember {
        context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    }

    suspend fun reloadHistory() {
        history = runCatching { app.db.recognition().latest() }.getOrDefault(emptyList())
    }
    suspend fun saveMatches(found: List<RecognitionMatch>) {
        found.forEach { match ->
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
    val projectionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            matches = null
            error = null
            listening = true
            level = 0f
            SystemCaptureService.start(context, result.resultCode, result.data!!)
        } else {
            error = "需要允许采集系统声音"
        }
    }
    val systemPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            runCatching { projectionLauncher.launch(projectionManager.createScreenCaptureIntent()) }
                .onFailure { error = "没有可用的系统声音采集授权" }
        } else {
            error = "需要录音权限才能采集系统声音"
        }
    }
    fun startSystem() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            error = "系统声音采集需要 Android 10 或更高版本"
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            runCatching { projectionLauncher.launch(projectionManager.createScreenCaptureIntent()) }
                .onFailure { error = "没有可用的系统声音采集授权" }
        } else {
            systemPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    LaunchedEffect(systemState.listening, systemState.level) {
        if (systemState.listening) {
            listening = true
            level = systemState.level.coerceIn(0f, 1f)
        }
    }
    LaunchedEffect(systemState.done) {
        if (systemState.done) {
            listening = false
            val failure = systemState.error
            if (failure != null) {
                matches = null
                error = failure
            } else {
                val found = systemState.matches.orEmpty()
                matches = found
                if (found.isEmpty()) error = "没有认出这首歌" else saveMatches(found)
            }
            SystemCapture.clear()
        }
    }

    Scaffold(
        topBar = {
            moe.cloudy.android.ui.kit.CloudyTopBar(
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
            if (SystemCaptureService.supported()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("声音来源", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    SegmentedControl(
                        options = listOf("麦克风", "系统声音"),
                        selected = if (systemMode) 1 else 0,
                        onChange = {
                            systemMode = it == 1
                            matches = null
                            error = null
                        },
                    )
                }
            }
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
                            else -> if (systemMode) "点下面的按钮，听手机正在播放的声音 15 秒"
                            else "点下面的按钮，听 15 秒"
                        },
                        color = if (error != null) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Button(
                onClick = {
                    if (systemMode) {
                        startSystem()
                    } else {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        if (granted) startListening() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                enabled = !listening,
            ) {
                if (listening) {
                    CircularProgressIndicator(modifier = Modifier.padding(end = 8.dp), strokeWidth = 2.dp)
                    Text("正在听…")
                } else {
                    Text(if (systemMode) "开始听系统声音" else "开始识曲")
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

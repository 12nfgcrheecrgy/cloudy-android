package moe.cloudy.android.ui.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.launch
import moe.cloudy.android.data.netease.CloudDrive
import moe.cloudy.android.data.netease.CloudSong
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.netease.cloudUpload
import moe.cloudy.android.player.PlayerRepository
import moe.cloudy.android.ui.components.TrackRow

/** 云盘：上传的歌、占用空间，和删除。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudPage(
    netease: NeteaseClient,
    player: PlayerRepository,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    var drive by remember { mutableStateOf<CloudDrive?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var deleting by remember { mutableStateOf<CloudSong?>(null) }
    var uploading by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableStateOf(0f) }
    var uploadName by remember { mutableStateOf("") }
    var uploadError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pickUpload = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val pickedName = contentName(context, uri) ?: "upload-audio"
        uploadName = pickedName
        scope.launch {
            uploading = true
            uploadProgress = 0f
            uploadName = ""
            uploadError = null
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val name = pickedName
                    val temp = File(context.cacheDir, "cloud-upload-" + System.currentTimeMillis() + "-" + name)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        temp.outputStream().use { out -> input.copyTo(out) }
                    } ?: error("打不开文件")
                    val title = temp.nameWithoutExtension.substringAfter("-", temp.nameWithoutExtension)
                    netease.cloudUpload(temp, title = title, artist = "", album = "") { p ->
                        Handler(Looper.getMainLooper()).post { uploadProgress = p }
                    }.also { temp.delete() }
                }
            }
            result.onFailure { uploadError = it.message ?: "上传失败" }
            uploading = false
            scope.launch {
                runCatching { netease.cloudSongs() }
                    .onSuccess { drive = it }
                    .onFailure { error = it.message }
            }
        }
    }

    fun reload() {
        loading = true
        error = null
        scope.launch {
            runCatching { netease.cloudSongs() }
                .onSuccess { drive = it }
                .onFailure { error = it.message }
            loading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    Scaffold(
        topBar = {
            moe.cloudy.android.ui.kit.CloudyTopBar(
                title = { Text("云盘") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(enabled = !uploading, onClick = { pickUpload.launch("audio/*") }) {
                        Text(if (uploading) "上传中…" else "上传")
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
            drive != null -> {
                val d = drive!!
                LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                    item {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            Text("已用 ${formatBytes(d.usedBytes)} / ${formatBytes(d.maxBytes)}")
                            if (d.maxBytes > 0) {
                                LinearProgressIndicator(
                                    progress = { (d.usedBytes.toFloat() / d.maxBytes).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                )
                            }
                            if (uploading) {
                                Text(
                                    "正在上传 ${uploadName.ifEmpty { "…" }} ${(uploadProgress * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                                LinearProgressIndicator(
                                    progress = { uploadProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                )
                            }
                            uploadError?.let {
                                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    itemsIndexed(d.songs, key = { i, s -> "cloud_${s.fileId}_$i" }) { index, song ->
                        TrackRow(
                            song.track,
                            trailing = {
                                IconButton(onClick = { deleting = song }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "删除")
                                }
                            },
                        ) {
                            player.play(d.songs.map { it.track }, index)
                            onOpenPlayer()
                        }
                    }
                }
            }
        }
    }

    deleting?.let { song ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除这首歌？") },
            text = { Text("「${song.track.name}」将从云盘永久删除。") },
            confirmButton = {
                TextButton(onClick = {
                    val target = song
                    deleting = null
                    scope.launch {
                        val result = runCatching { netease.cloudDelete(listOf(target.fileId)) }
                        reload()
                        result.onFailure { error = it.message ?: "删除失败" }
                    }
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("取消") }
            },
        )
    }
}

/** Bytes as MB or GB, one unit. */
fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 MB"
    val gb = bytes / 1024.0 / 1024.0 / 1024.0
    return if (gb >= 1) "%.1f GB".format(gb) else "%.0f MB".format(bytes / 1024.0 / 1024.0)
}

private fun contentName(context: android.content.Context, uri: android.net.Uri): String? {
    return runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}

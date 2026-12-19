package moe.cloudy.android.ui.pages

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.cloudy.android.data.netease.AccountRepository
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.netease.QrCode

/** 扫码登录：二维码、扫后确认、成功回“我的”。也可以粘贴浏览器里的 Cookie。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    netease: NeteaseClient,
    account: AccountRepository,
    onLoggedIn: () -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var qrKey by remember { mutableStateOf<String?>(null) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var status by remember { mutableStateOf("正在获取二维码…") }
    var cookieText by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }

    fun refreshQr() {
        scope.launch {
            status = "正在获取二维码…"
            qrKey = null
            qrBitmap = null
            val key = runCatching { netease.qrKey() }.getOrNull()
            if (key == null) {
                status = "获取二维码失败，请重试"
                return@launch
            }
            val bitmap = runCatching {
                withContext(Dispatchers.Default) { generateQr(netease.loginUrl(key), 640) }
            }.getOrNull()
            if (bitmap == null) {
                status = "二维码生成失败，请重试"
                return@launch
            }
            qrKey = key
            qrBitmap = bitmap
            status = "请用网易云音乐手机端扫码"
        }
    }

    LaunchedEffect(Unit) { if (qrKey == null) refreshQr() }

    LaunchedEffect(qrKey) {
        val key = qrKey ?: return@LaunchedEffect
        var expired = false
        while (!expired) {
            val st = runCatching { netease.qrCheck(key) }.getOrNull()
            when (st?.code) {
                QrCode.CONFIRMED -> {
                    netease.saveSession()
                    // Let the account state load in the background; a slow
                    // account request must not leave the scan looking failed.
                    account.refresh()
                    onLoggedIn()
                    return@LaunchedEffect
                }
                QrCode.SCANNED -> status = "已扫码，请在手机上确认"
                QrCode.EXPIRED -> {
                    status = "二维码已过期"
                    expired = true
                }
            }
            delay(2000)
        }
    }

    Scaffold(
        topBar = {
            moe.cloudy.android.ui.kit.CloudyTopBar(
                title = { Text("扫码登录") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(16.dp))
            val bmp = qrBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "登录二维码",
                    modifier = Modifier.size(280.dp),
                )
            } else {
                CircularProgressIndicator(modifier = Modifier.size(64.dp))
            }
            Text(status, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { refreshQr() }) { Text("刷新二维码") }

            Spacer(Modifier.height(24.dp))
            Text(
                "也可以粘贴浏览器的 Cookie 登录",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = cookieText,
                onValueChange = { cookieText = it },
                label = { Text("Cookie（MUSIC_U=…）") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                minLines = 2,
            )
            importError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    scope.launch {
                        importError = null
                        runCatching { netease.importCookie(cookieText) }
                            .onSuccess { prof ->
                                account.signedInBy(prof)
                                onLoggedIn()
                            }
                            .onFailure { importError = it.message ?: "这份 Cookie 已失效或格式不对" }
                    }
                },
                modifier = Modifier.padding(horizontal = 24.dp),
            ) { Text("用 Cookie 登录") }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Draws text as a QR code, quiet zone included. */
private fun generateQr(text: String, sizePx: Int): Bitmap {
    val padding = sizePx / 12
    val inner = sizePx - padding * 2
    val hints = mapOf(
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.MARGIN to 0,
    )
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, inner, inner, hints)
    val pixels = IntArray(sizePx * sizePx) { Color.WHITE }
    for (x in 0 until inner) {
        for (y in 0 until inner) {
            if (matrix.get(x, y)) pixels[(y + padding) * sizePx + (x + padding)] = Color.BLACK
        }
    }
    return Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
}

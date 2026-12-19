package moe.cloudy.android.recognition

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioPlaybackCaptureConfiguration
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import moe.cloudy.android.CloudyApp

/** What the system-sound recognizer is doing, shared with the recognition page. */
data class SystemCaptureState(
    val listening: Boolean = false,
    val done: Boolean = false,
    val matches: List<RecognitionMatch>? = null,
    val error: String? = null,
    val level: Float = 0f,
)

object SystemCapture {
    private val _state = MutableStateFlow(SystemCaptureState())
    val state: StateFlow<SystemCaptureState> = _state.asStateFlow()

    internal fun begin() {
        _state.value = SystemCaptureState(listening = true)
    }

    internal fun level(value: Float) {
        _state.update { it.copy(level = value) }
    }

    internal fun finish(matches: List<RecognitionMatch>? = null, error: String? = null) {
        _state.update { it.copy(listening = false, done = true, matches = matches, error = error) }
    }

    /** Clears a finished result once the page has read it. */
    fun clear() {
        _state.value = SystemCaptureState()
    }
}

/**
 * 听系统声音: holds the MediaProjection's consent for the few seconds the
 * recognizer listens to what the phone plays. Android 14 requires a
 * foreground service of type mediaProjection before using the projection.
 */
class SystemCaptureService : Service() {
    companion object {
        private const val CHANNEL = "recognize_system"
        private const val NOTIFICATION_ID = 3
        private const val EXTRA_CODE = "resultCode"
        private const val EXTRA_DATA = "resultData"

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, SystemCaptureService::class.java)
                .putExtra(EXTRA_CODE, resultCode)
                .putExtra(EXTRA_DATA, data)
            ContextCompat.startForegroundService(context, intent)
        }

        fun supported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var projection: MediaProjection? = null
    private var started = false

    override fun onCreate() {
        super.onCreate()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (started) return START_NOT_STICKY
        started = true
        startForeground(NOTIFICATION_ID, notification())
        SystemCapture.begin()
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: 0
        @Suppress("DEPRECATION")
        val data = intent?.getParcelableExtra<Intent>(EXTRA_DATA)
        if (data == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            SystemCapture.finish(error = "系统声音采集需要 Android 10 或更高版本")
            stopSelf()
            return START_NOT_STICKY
        }
        val p = runCatching { manager.getMediaProjection(code, data) }.getOrNull()
        if (p == null) {
            SystemCapture.finish(error = "没有取得系统声音采集授权")
            stopSelf()
            return START_NOT_STICKY
        }
        projection = p
        runCatching {
            p.registerCallback(object : MediaProjection.Callback() {}, Handler(Looper.getMainLooper()))
        }
        val config = AudioPlaybackCaptureConfiguration.Builder(p)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()
        val app = application as CloudyApp
        scope.launch {
            val result = runCatching {
                app.recognizer.recognizeCapture(config, seconds = 15) { level -> SystemCapture.level(level.coerceIn(0f, 1f)) }
            }
            result.onSuccess { SystemCapture.finish(matches = it) }
                .onFailure { SystemCapture.finish(error = it.message ?: "系统声音识曲失败") }
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "系统声音识曲", NotificationManager.IMPORTANCE_MIN))
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("听歌识曲")
            .setContentText("正在听系统声音")
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        runCatching { projection?.stop() }
        projection = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

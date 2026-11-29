package moe.cloudy.android.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import moe.cloudy.android.CloudyApp

/**
 * 桌面歌词: the current line floats over other apps, as the desktop app's
 * desktop lyrics float over the screen.
 */
class FloatingLyricsService : Service() {

    companion object {
        private const val NOTIFICATION_ID = 1
        val running = MutableStateFlow(false)

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, FloatingLyricsService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingLyricsService::class.java))
        }
    }

    private var view: TextView? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, buildNotification())
        running.value = true
        showOverlay()
        scope.launch {
            (application as CloudyApp).player.state.collect { state ->
                updateText(state)
            }
        }
    }

    private fun showOverlay() {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val text = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 22f
            setShadowLayer(6f, 0f, 2f, Color.BLACK)
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 8, 24, 8)
            text = "桌面歌词"
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (96 * resources.displayMetrics.density).toInt()
        }
        view = text
        @Suppress("DEPRECATION")
        wm.addView(text, params)
    }

    private fun updateText(state: PlayerState) {
        val line = currentLine(state)
        val next = state.lyrics.getOrNull(
            state.lyrics.indexOfLast { it.atMs <= state.positionMs } + 1,
        )
        val text = when {
            line == null && state.lyrics.isEmpty() -> "♪ ${state.track?.name ?: "Cloudy"}"
            line == null -> "♪ ${state.track?.name ?: "Cloudy"}"
            else -> buildString {
                append(line.text)
                if (line.translation.isNotEmpty()) {
                    append("\n")
                    append(line.translation)
                }
                if (next != null) {
                    append("\n")
                    append(next.text)
                }
            }
        }
        view?.text = text
    }

    private fun currentLine(state: PlayerState): moe.cloudy.android.lyrics.Line? {
        if (state.lyrics.isEmpty()) return null
        val index = state.lyrics.indexOfLast { it.atMs <= state.positionMs }
        return if (index >= 0) state.lyrics[index] else null
    }

    private fun buildNotification(): Notification {
        val channelId = "desktop_lyrics"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "桌面歌词", NotificationManager.IMPORTANCE_MIN),
            )
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("桌面歌词")
            .setContentText("歌词显示在桌面")
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        running.value = false
        view?.let { runCatching { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) } }
        view = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): android.os.IBinder? = null
}

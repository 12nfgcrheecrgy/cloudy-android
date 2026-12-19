package moe.cloudy.android.player

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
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
import moe.cloudy.android.data.store.Settings

/**
 * 桌面歌词: the current line floats over other apps, as the desktop app's
 * desktop lyrics float over the screen. Its size, opacity, alignment,
 * direction, facing and lock come from the same settings as the desktop's
 * 更多 panel; touching it drags it when it is not locked.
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
    private var params: WindowManager.LayoutParams? = null
    private var wm: WindowManager? = null
    private var settings = Settings()
    private var state: PlayerState? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var dragY = 0
    private var downRawY = 0f

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, buildNotification())
        running.value = true
        if (!android.provider.Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        runCatching { showOverlay() }.onFailure { stopSelf() }
        val app = application as CloudyApp
        scope.launch {
            app.settings.settings.collect { s ->
                settings = s
                applyStyle()
                state?.let { updateText(it) }
            }
        }
        scope.launch {
            app.player.state.collect { st ->
                state = st
                updateText(st)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOverlay() {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        this.wm = wm
        val text = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 22f
            setShadowLayer(6f, 0f, 2f, Color.BLACK)
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 8, 24, 8)
            text = "桌面歌词"
            maxLines = 40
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
        this.params = params
        view = text
        text.setOnTouchListener { _, event ->
            if (settings.desktopLyricsLocked) return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawY = event.rawY
                    dragY = params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.y = dragY + (event.rawY - downRawY).toInt()
                    runCatching { wm.updateViewLayout(text, params) }
                    true
                }
                else -> false
            }
        }
        wm.addView(text, params)
        applyStyle()
    }

    private fun applyStyle() {
        val text = view ?: return
        val p = params ?: return
        val wm = wm ?: return
        val size = 22f * (settings.desktopLyricsSize.coerceIn(50, 150) / 100f)
        text.textSize = size
        text.alpha = settings.desktopLyricsOpacity.coerceIn(0.2f, 1f)
        text.setTextColor(
            when (settings.desktopLyricsColor) {
                "white" -> Color.WHITE
                "black" -> Color.BLACK
                "accent" -> Color.parseColor("#E0606A")
                else -> Color.WHITE
            },
        )
        text.setShadowLayer(
            if (settings.desktopLyricsStyle == "plain") 0f else 6f,
            0f,
            if (settings.desktopLyricsStyle == "plain") 0f else 2f,
            if (settings.desktopLyricsColor == "black") Color.WHITE else Color.BLACK,
        )
        text.typeface = when (settings.desktopLyricsFont) {
            "serif" -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
            "mono" -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            else -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        p.gravity = Gravity.TOP or when (settings.desktopLyricsAlign) {
            "left" -> Gravity.START
            "right" -> Gravity.END
            else -> Gravity.CENTER_HORIZONTAL
        }
        if (settings.desktopLyricsVertical) {
            p.width = WindowManager.LayoutParams.WRAP_CONTENT
            text.gravity = Gravity.CENTER_HORIZONTAL
        } else {
            p.width = WindowManager.LayoutParams.MATCH_PARENT
            text.gravity = Gravity.CENTER_HORIZONTAL
        }
        if (settings.desktopLyricsLocked) {
            p.flags = p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            p.flags = p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        runCatching { wm.updateViewLayout(text, p) }
    }

    private fun updateText(state: PlayerState) {
        val text = view ?: return
        val line = currentLine(state)
        val index = if (state.lyrics.isEmpty()) -1 else state.lyrics.indexOfLast { it.atMs <= state.positionMs }
        val next = state.lyrics.getOrNull(index + 1)
        val body = when {
            line == null -> "♪ ${state.track?.name ?: "Cloudy"}"
            else -> buildString {
                if (settings.desktopLyricsVertical) {
                    append(line.text.toCharArray().joinToString("\n"))
                } else {
                    append(line.text)
                }
                if (settings.showTranslation && line.translation.isNotEmpty()) {
                    append("\n")
                    append(if (settings.desktopLyricsVertical) line.translation.toCharArray().joinToString("") else line.translation)
                }
                if (next != null) {
                    append("\n")
                    append(next.text)
                }
            }
        }
        text.text = body
        text.maxLines = if (settings.desktopLyricsVertical) 80 else 3
    }

    private fun currentLine(state: PlayerState): moe.cloudy.android.lyrics.Line? {
        if (state.lyrics.isEmpty()) return null
        val index = state.lyrics.indexOfLast { it.atMs <= state.positionMs }
        return if (index >= 0) state.lyrics[index] else null
    }

    private fun buildNotification(): Notification {
        val channelId = "desktop_lyrics"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(channelId, "桌面歌词", NotificationManager.IMPORTANCE_MIN),
        )
        return Notification.Builder(this, channelId)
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

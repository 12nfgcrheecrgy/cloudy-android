package moe.cloudy.android.player

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import coil.load
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.secureUrl
import moe.cloudy.android.data.store.Settings
import moe.cloudy.android.ui.components.sizedCover

/**
 * The Android mini window: the desktop's small always-on-top player, as a
 * floating card. It drags, locks and resizes visually through its cover
 * mode; Android keeps it above other apps (it cannot be put beneath them).
 */
class MiniWindowService : Service() {
    companion object {
        private const val NOTIFICATION_ID = 2
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, MiniWindowService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MiniWindowService::class.java))
        }

        /** Starts or stops as the setting says, when the overlay permission is there. */
        fun sync(context: Context, show: Boolean) {
            if (show && android.provider.Settings.canDrawOverlays(context)) start(context)
            else if (!show) stop(context)
        }
    }

    private var container: LinearLayout? = null
    private var cover: ImageView? = null
    private var title: TextView? = null
    private var artist: TextView? = null
    private var playButton: TextView? = null
    private var progress: ProgressBar? = null
    private var params: WindowManager.LayoutParams? = null
    private var wm: WindowManager? = null
    private var settings = Settings()
    private var state: PlayerState? = null
    private var currentCover = ""
    private var dragX = 0
    private var dragY = 0
    private var downX = 0f
    private var downY = 0f
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, notification())
        if (!android.provider.Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        runCatching { showOverlay() }.onFailure { stopSelf() }
        val app = application as CloudyApp
        scope.launch {
            app.settings.settings.collect { s ->
                settings = s
                applySettings()
                state?.let { render(it) }
            }
        }
        scope.launch {
            app.player.state.collect { st ->
                state = st
                render(st)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOverlay() {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        this.wm = wm
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val ink = if (night) Color.WHITE else Color.parseColor("#2A2620")
        val muted = if (night) Color.parseColor("#B9B5AB") else Color.parseColor("#6E675B")
        val cardBg = if (night) Color.argb(232, 28, 27, 31) else Color.argb(240, 250, 249, 245)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(cardBg)
            }
        }
        val imageSize = dp(58)
        val cover = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(imageSize, imageSize)
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.argb(40, 255, 255, 255))
            clipToOutline = true
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(dp(10), 0, dp(4), 0)
        }
        val title = TextView(this).apply {
            setTextColor(ink)
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val artist = TextView(this).apply {
            setTextColor(muted)
            textSize = 11f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4))
            progressTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#E0606A"))
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.argb(50, 128, 128, 128))
        }
        texts.addView(title)
        texts.addView(artist)
        texts.addView(bar)
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        fun button(text: String, size: Float, onClick: () -> Unit): TextView = TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(ink)
            setPadding(dp(5), dp(2), dp(5), dp(2))
            setOnClickListener { onClick() }
        }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val play = button("⏸", 18f) { (application as CloudyApp).player.toggle() }
        row1.addView(button("⏮", 16f) { (application as CloudyApp).player.previous() })
        row1.addView(play)
        row1.addView(button("⏭", 16f) { (application as CloudyApp).player.next() })
        controls.addView(row1)
        controls.addView(button("展开", 11f) {
            startActivity(
                Intent(this@MiniWindowService, Class.forName("moe.cloudy.android.MainActivity")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                },
            )
        })
        container.addView(cover)
        container.addView(texts)
        container.addView(controls)
        val params = WindowManager.LayoutParams(
            dp(252),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(14)
            y = dp(200)
        }
        this.params = params
        this.container = container
        this.cover = cover
        this.title = title
        this.artist = artist
        this.playButton = play
        this.progress = bar
        container.setOnTouchListener { _, event ->
            if (settings.miniWindowLocked) return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    dragX = params.x
                    dragY = params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = dragX + (event.rawX - downX).toInt()
                    params.y = dragY + (event.rawY - downY).toInt()
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }
                else -> false
            }
        }
        wm.addView(container, params)
        applySettings()
    }

    private fun applySettings() {
        val p = params ?: return
        val wm = wm ?: return
        val view = container ?: return
        if (settings.miniWindowLocked) p.flags = p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        else p.flags = p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        view.alpha = if (settings.miniWindowCoverOnly) 0.92f else 1f
        cover?.visibility = if (settings.miniWindowCoverOnly) View.GONE else View.VISIBLE
        runCatching { wm.updateViewLayout(view, p) }
    }

    private fun render(st: PlayerState) {
        val track = st.track ?: return
        title?.text = track.name
        artist?.text = track.artistNames
        playButton?.text = if (st.playing) "⏸" else "▶"
        progress?.let { bar ->
            val max = 1000
            bar.max = max
            bar.progress = if (st.durationMs > 0) ((st.positionMs.toFloat() / st.durationMs) * max).toInt().coerceIn(0, max) else 0
        }
        val url = sizedCover(track.album.picUrl, 160)
        if (url != currentCover) {
            currentCover = url
            if (url.isNotEmpty()) cover?.load(secureUrl(url))
            else cover?.setImageDrawable(null)
        }
        // 唱片转动: a slow turn while the record is playing.
        if (settings.miniWindowRecord && st.playing) {
            cover?.animate()?.rotationBy(360f)?.setDuration(12000)?.setInterpolator(android.view.animation.LinearInterpolator())?.start()
        } else {
            cover?.animate()?.cancel()
            cover?.rotation = 0f
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun notification(): Notification {
        val channelId = "mini_window"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(channelId, "迷你窗", NotificationManager.IMPORTANCE_MIN),
        )
        return Notification.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("迷你窗")
            .setContentText("小型播放器浮在桌面上")
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        container?.let { runCatching { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) } }
        container = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): android.os.IBinder? = null
}

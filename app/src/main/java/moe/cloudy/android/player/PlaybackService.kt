package moe.cloudy.android.player

import android.content.Intent
import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import android.view.KeyEvent
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.audio.AudioEngine

/**
 * Plays in the background: a Media3 session with the system's media controls,
 * the Android counterpart of the desktop player's system controls. The queue
 * lives in [PlayerRepository]; this plays one item at a time, through the
 * stream cache.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null

    // The system's next/previous buttons act on the repository's queue, which
    // the session itself cannot see: it plays one item at a time.
    private val mediaButtonCallback = object : MediaSession.Callback {
        @Suppress("DEPRECATION")
        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent,
        ): Boolean {
            val event = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
            val handled = when (event?.keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> {
                    postToPlayer { it.next() }
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                    postToPlayer { it.previous() }
                    true
                }
                else -> false
            }
            return handled || super.onMediaButtonEvent(session, controllerInfo, intent)
        }
    }

    private fun postToPlayer(block: (PlayerRepository) -> Unit) {
        val repo = (application as CloudyApp).player
        android.os.Handler(mainLooper).post { block(repo) }
    }

    override fun onCreate() {
        super.onCreate()
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()
        // Streams go through the cache: the song heard again plays at once.
        val cacheFactory = CacheDataSource.Factory()
            .setCache(SimpleCacheHolder.get(this))
            .setUpstreamDataSourceFactory(DefaultDataSource.Factory(this))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        // A session of our own, so the equalizer shapes only what we play.
        val am = getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        val audioSessionId = am.generateAudioSessionId()
        // Our own audio sink names the effect chain; its processor shapes
        // every track, so no system equalizer is attached to the session.
        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(false)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf<AudioProcessor>(AudioEngine.processor, AudioEngine.tap))
                .build()
        }
        val player = ExoPlayer.Builder(this, renderers)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheFactory))
            .build()
        player.audioSessionId = audioSessionId
        session = MediaSession.Builder(this, player).setCallback(mediaButtonCallback).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        session?.player?.release()
        session?.release()
        session = null
        super.onDestroy()
    }
}

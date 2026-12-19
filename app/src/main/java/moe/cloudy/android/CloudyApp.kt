package moe.cloudy.android

import android.app.Application
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import moe.cloudy.android.audio.AudioEngine
import moe.cloudy.android.data.download.DownloadRepository
import moe.cloudy.android.data.local.LocalLibrary
import moe.cloudy.android.data.listen.ListenLogRepository
import moe.cloudy.android.data.store.ResumeRepository
import moe.cloudy.android.data.store.AppDatabase
import moe.cloudy.android.data.store.Settings
import moe.cloudy.android.data.netease.AccountRepository
import moe.cloudy.android.data.netease.LikeRepository
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.store.SettingsRepository
import moe.cloudy.android.player.PlayerRepository
import moe.cloudy.android.player.SleepTimer
import moe.cloudy.android.recognition.Recognizer
import moe.cloudy.android.data.together.TogetherRepository
import moe.cloudy.android.diagnostics.CrashLog
import moe.cloudy.android.updates.UpdateRepository

/**
 * The app container: everything long-lived is created here and reached
 * through this one object, the way the desktop app keeps its state on the
 * single `app` struct. State changes happen on the main thread only.
 */
class CloudyApp : Application() {

    lateinit var settings: SettingsRepository
        private set
    lateinit var netease: NeteaseClient
        private set
    lateinit var account: AccountRepository
        private set
    lateinit var likes: LikeRepository
        private set
    lateinit var player: PlayerRepository
        private set
    lateinit var localLibrary: LocalLibrary
        private set
    lateinit var sleepTimer: SleepTimer
        private set
    lateinit var download: DownloadRepository
        private set
    lateinit var resume: ResumeRepository
        private set
    lateinit var recognizer: Recognizer
        private set
    lateinit var db: AppDatabase
        private set
    lateinit var listenLog: ListenLogRepository
        private set
    lateinit var together: TogetherRepository
        private set
    lateinit var updates: UpdateRepository
        private set
    private var appliedIcon: String? = null
    @Volatile
    private var latestSettings: Settings = Settings()

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        settings = SettingsRepository(this)
        updates = UpdateRepository(this)
        netease = NeteaseClient(this)
        account = AccountRepository(netease)
        likes = LikeRepository(netease, account)
        db = Room.databaseBuilder(this, AppDatabase::class.java, "cloudy.db").build()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        listenLog = ListenLogRepository(db, netease, scope)
        // The stored level is read once for the first state; changes flow to the player.
        val initialLevel = runCatching { runBlocking { settings.settings.first().level } }
            .getOrDefault("exhigh")
        player = PlayerRepository(this, netease, initialLevel, listenLog) {
            account.profile.value?.userId?.takeIf { it > 0 } ?: 0L
        }
        player.connect()
        resume = ResumeRepository(this, player)
        localLibrary = LocalLibrary(this)
        download = DownloadRepository(
            this,
            netease,
            { player.state.value.level },
            { latestSettings.downloadLevel },
            { latestSettings.downloadFolder },
            { latestSettings.downloadName },
        )
        player.localLookup = { track ->
            download.downloaded.value.firstOrNull {
                it.track.id == track.id ||
                    (it.track.name == track.name && it.track.artistNames == track.artistNames &&
                        kotlin.math.abs(it.track.duration - track.duration) < 1500)
            }?.path
        }
        recognizer = Recognizer(this)
        sleepTimer = SleepTimer(scope) { player.pause() }
        together = TogetherRepository(netease, player, { account.profile.value?.userId ?: 0L }, scope)
        if (netease.hasSession) account.refresh()
        if (netease.hasSession) together.restore()
        scope.launch {
            settings.settings.map { it.level }.distinctUntilChanged().collect { player.setLevel(it) }
        }
        scope.launch {
            settings.settings.collect { s ->
                latestSettings = s
                if (s.appIcon != appliedIcon) {
                    appliedIcon = s.appIcon
                    runCatching { AppIcon.apply(this@CloudyApp, s.appIcon) }
                }
                AudioEngine.configure(s)
                player.applySettings(s)
            }
        }
    }
}

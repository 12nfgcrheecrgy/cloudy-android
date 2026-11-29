package moe.cloudy.android

import android.app.Application
import moe.cloudy.android.data.netease.AccountRepository
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.store.SettingsRepository
import moe.cloudy.android.player.PlayerRepository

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
    lateinit var player: PlayerRepository
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsRepository(this)
        netease = NeteaseClient(this)
        account = AccountRepository(netease)
        player = PlayerRepository(this, netease)
        player.connect()
        if (netease.hasSession) account.refresh()
    }
}

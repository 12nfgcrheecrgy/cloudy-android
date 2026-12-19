package moe.cloudy.android

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import moe.cloudy.android.data.store.Settings
import moe.cloudy.android.ui.CloudyNavHost
import moe.cloudy.android.ui.theme.CloudyTheme

class MainActivity : ComponentActivity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermission()
        val app = application as CloudyApp
        scope.launch {
            app.settings.settings.map { it.miniWindowShown }.distinctUntilChanged().collect { shown ->
                runCatching { moe.cloudy.android.player.MiniWindowService.sync(this@MainActivity, shown) }
            }
        }
        setContent {
            val settings by app.settings.settings.collectAsStateWithLifecycle(initialValue = Settings())
            val playerState by app.player.state.collectAsStateWithLifecycle()
            val coverColors = moe.cloudy.android.ui.components.rememberCoverColors(
                playerState.track?.album?.picUrl.orEmpty(),
            )
            CloudyTheme(settings = settings, coverAccent = coverColors?.main) {
                CloudyNavHost(app = app)
            }
        }
    }

    override fun onStop() {
        (application as CloudyApp).player.savePosition()
        super.onStop()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun requestNotificationPermission() {
        val wanted = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wanted += Manifest.permission.POST_NOTIFICATIONS
            wanted += Manifest.permission.READ_MEDIA_AUDIO
        } else {
            wanted += Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val missing = wanted.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}.launch(
                missing.toTypedArray(),
            )
        }
    }
}

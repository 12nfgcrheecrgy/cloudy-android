package moe.cloudy.android.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 定时关闭：after the minutes chosen, pauses whatever plays. The choice is
 *  observable so the settings row shows it across navigation. */
class SleepTimer(private val scope: CoroutineScope, private val onFire: () -> Unit) {
    private var job: Job? = null
    private val _minutes = MutableStateFlow(0)
    val minutes: StateFlow<Int> = _minutes.asStateFlow()

    fun start(minutes: Int) {
        job?.cancel()
        _minutes.value = minutes
        job = scope.launch {
            delay(minutes * 60_000L)
            _minutes.value = 0
            onFire()
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        _minutes.value = 0
    }
}

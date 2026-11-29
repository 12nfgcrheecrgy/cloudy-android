package moe.cloudy.android.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 定时关闭：after the minutes chosen, pauses whatever plays. */
class SleepTimer(private val scope: CoroutineScope, private val onFire: () -> Unit) {
    private var job: Job? = null

    fun start(minutes: Int) {
        job?.cancel()
        job = scope.launch {
            delay(minutes * 60_000L)
            onFire()
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
    }
}

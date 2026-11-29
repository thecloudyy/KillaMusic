package com.killa.music.data

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SleepTimerState(
    val isActive: Boolean = false,
    val isEndOfTrack: Boolean = false,
    val remainingMs: Long = 0L,
)

class SleepTimerService(private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    private val _elapsed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val elapsed: SharedFlow<Unit> = _elapsed

    private var tickJob: Job? = null

    val isActive: Boolean get() = _state.value.isActive

    fun start(durationMs: Long) {
        require(durationMs > 0) { "Duration must be positive." }
        tickJob?.cancel()
        val endAt = SystemClock.elapsedRealtime() + durationMs
        _state.value = SleepTimerState(isActive = true, isEndOfTrack = false, remainingMs = durationMs)
        tickJob = scope.launch {
            while (true) {
                delay(1000)
                val remaining = endAt - SystemClock.elapsedRealtime()
                if (remaining <= 0) {
                    this@SleepTimerService.cancel()
                    _elapsed.tryEmit(Unit)
                    break
                }
                _state.value = SleepTimerState(isActive = true, isEndOfTrack = false, remainingMs = remaining)
            }
        }
    }

    fun startEndOfTrack() {
        tickJob?.cancel()
        tickJob = null
        _state.value = SleepTimerState(isActive = true, isEndOfTrack = true, remainingMs = 0L)
    }

    fun cancel() {
        tickJob?.cancel()
        tickJob = null
        _state.value = SleepTimerState()
    }

    /** Returns true (and cancels the timer) if playback must stop because the track ended. */
    fun consumeEndOfTrack(): Boolean {
        val current = _state.value
        if (!(current.isActive && current.isEndOfTrack)) return false
        cancel()
        return true
    }
}

package app.otrplayer.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the sleep timer is set to. The playback service acts on it. */
class SleepTimer(private val clock: () -> Long) {
    sealed interface State {
        data object Off : State
        class Until(private val endMs: Long, private val clock: () -> Long) : State {
            val remainingMs get() = (endMs - clock()).coerceAtLeast(0)
        }
        data object EndOfEpisode : State
    }

    private val _state = MutableStateFlow<State>(State.Off)
    val state = _state.asStateFlow()

    fun startMs(durationMs: Long) {
        _state.value = State.Until(clock() + durationMs, clock)
    }

    fun stopAtEndOfEpisode() {
        _state.value = State.EndOfEpisode
    }

    fun cancel() {
        _state.value = State.Off
    }
}

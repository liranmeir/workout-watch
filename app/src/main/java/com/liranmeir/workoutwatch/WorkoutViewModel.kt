package com.liranmeir.workoutwatch

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface Screen {
    data object NeedsSetup : Screen
    data object Loading : Screen
    data class Error(val message: String) : Screen
    data class HomeScreen(val home: Home) : Screen

    /** A session in progress. [restUntil] is an elapsedRealtime deadline while resting. */
    data class Workout(
        val state: SessionState,
        val index: Int,
        val weights: Map<Int, Double?>,
        val restUntil: Long? = null,
        val pendingError: String? = null,
    ) : Screen {
        val steps get() = state.steps
        val step get() = steps.getOrNull(index)
        val doneCount get() = steps.count { it.done }
        val allDone get() = steps.isNotEmpty() && steps.all { it.done }
    }

    data class Finished(val name: String, val doneCount: Int, val total: Int) : Screen
}

class WorkoutViewModel(private val settings: Settings) : ViewModel() {
    private val _screen = MutableStateFlow<Screen>(Screen.Loading)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    /** Fired when a rest ends, so the UI can vibrate. */
    val restEnded = MutableStateFlow(0)

    private var api: WatchApi? = null

    init {
        reloadSettings()
    }

    fun reloadSettings() {
        val token = settings.token
        if (token.isNullOrBlank()) {
            _screen.value = Screen.NeedsSetup
            return
        }
        api = WatchApi(settings.baseUrl, token)
        loadHome()
    }

    fun loadHome() = launchLoading {
        _screen.value = Screen.HomeScreen(requireApi().home())
    }

    fun start(workoutId: Int) = launchLoading {
        openSession(requireApi().start(workoutId))
    }

    fun resume(sessionId: Int) = launchLoading { openSession(sessionId) }

    private suspend fun openSession(id: Int) {
        val state = requireApi().session(id)
        val index = if (state.nextIndex >= 0) state.nextIndex else 0
        val weights = state.steps.filter { !it.isCheck }.associate { it.exerciseId to it.weight }
        _screen.value = if (state.steps.isEmpty()) {
            Screen.Error("אין תרגילים באימון")
        } else {
            Screen.Workout(state, index, weights)
        }
    }

    fun changeWeight(up: Boolean) = updateWorkout { w ->
        val step = w.step ?: return@updateWorkout w
        if (step.isCheck) return@updateWorkout w
        w.copy(weights = w.weights + (step.exerciseId to bumpWeight(w.weights[step.exerciseId], up)))
    }

    /** Marks the current step done (optimistically), syncs it, then starts the rest timer if any. */
    fun completeStep() {
        val w = _screen.value as? Screen.Workout ?: return
        val step = w.step ?: return
        val sessionId = w.state.session.id
        val weight = w.weights[step.exerciseId]
        val sendWeight = !step.isCheck && (weight != step.weight || !step.weightLogged)

        val steps = w.steps.map {
            when {
                it.key == step.key -> it.copy(done = true)
                // weight is per exercise: carry the new value to its other sets
                !step.isCheck && it.exerciseId == step.exerciseId -> it.copy(weight = weight, weightLogged = true)
                else -> it
            }
        }
        val next = nextUndone(steps.map { it.done }, w.index)
        val rest = if (next >= 0 && step.restSec > 0) SystemClock.elapsedRealtime() + step.restSec * 1000L else null
        _screen.value = w.copy(
            state = w.state.copy(steps = steps),
            index = if (next >= 0) next else w.index,
            restUntil = rest,
            pendingError = null,
        )

        viewModelScope.launch {
            try {
                val api = requireApi()
                if (sendWeight) api.setWeight(sessionId, step.exerciseId, weight)
                api.setDone(sessionId, step.exerciseId, step.setIndex, true)
            } catch (e: Exception) {
                // Keep going locally; roll back the done flag so it can be retried.
                updateWorkout { cur ->
                    cur.copy(
                        state = cur.state.copy(steps = cur.steps.map { if (it.key == step.key) it.copy(done = false) else it }),
                        pendingError = "הסט לא נשמר – בדוק חיבור",
                    )
                }
            }
        }
    }

    fun skipRest() = updateWorkout { it.copy(restUntil = null) }

    fun extendRest(seconds: Int) = updateWorkout { w ->
        w.copy(restUntil = (w.restUntil ?: SystemClock.elapsedRealtime()) + seconds * 1000L)
    }

    /** Called by the UI clock when the rest deadline passes. */
    fun onRestOver() {
        val w = _screen.value as? Screen.Workout ?: return
        if (w.restUntil == null) return
        _screen.value = w.copy(restUntil = null)
        restEnded.update { it + 1 }
    }

    fun goTo(index: Int) = updateWorkout { w ->
        if (index in w.steps.indices) w.copy(index = index, restUntil = null) else w
    }

    fun finish() {
        val w = _screen.value as? Screen.Workout ?: return
        launchLoading {
            requireApi().finish(w.state.session.id)
            _screen.value = Screen.Finished(w.state.session.name, w.doneCount, w.steps.size)
        }
    }

    fun dismissError() = updateWorkout { it.copy(pendingError = null) }

    private fun updateWorkout(f: (Screen.Workout) -> Screen.Workout) {
        _screen.update { s -> if (s is Screen.Workout) f(s) else s }
    }

    private fun requireApi() = api ?: throw IllegalStateException("not configured")

    private fun launchLoading(block: suspend () -> Unit) {
        val previous = _screen.value
        _screen.value = Screen.Loading
        viewModelScope.launch {
            try {
                block()
            } catch (e: ApiException) {
                _screen.value = if (e.status == 401) Screen.NeedsSetup else Screen.Error(e.message ?: "שגיאה")
            } catch (e: Exception) {
                _screen.value = Screen.Error("אין חיבור לשרת")
                if (previous is Screen.Workout) _screen.value = previous.copy(pendingError = "אין חיבור לשרת")
            }
        }
    }
}

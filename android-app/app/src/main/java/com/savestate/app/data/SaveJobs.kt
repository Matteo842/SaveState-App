package com.savestate.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Runs the work that changes saves or backups, one job at a time. A job goes on when the
 * screen is rotated or closed, and its result is kept until somebody shows it.
 *
 * @param scope must live as long as the process.
 */
class SaveJobs(private val scope: CoroutineScope) {

    enum class Kind { BACKUP, RESTORE, DELETE_BACKUP }

    /** @property message what to tell the user */
    data class Outcome(val success: Boolean, val message: String)

    data class Result(val kind: Kind, val profileId: String, val outcome: Outcome)

    /**
     * @property running the job that is running now.
     * @property result how the last job ended, until [resultSeen].
     */
    data class State(val running: Kind? = null, val result: Result? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** @return false when another job is running: then nothing is started. */
    fun start(kind: Kind, profileId: String, work: suspend () -> Outcome): Boolean {
        val before = _state.getAndUpdate { if (it.running != null) it else State(running = kind) }
        if (before.running != null) return false
        scope.launch {
            val outcome = try {
                work()
            } catch (e: Exception) {
                Outcome(success = false, message = e.message ?: "Unexpected error: $e")
            }
            _state.value = State(result = Result(kind, profileId, outcome))
        }
        return true
    }

    fun resultSeen() = _state.update { it.copy(result = null) }
}

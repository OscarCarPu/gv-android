package com.gv.app.ui.fitness

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gv.app.container
import com.gv.app.data.repository.ApiResult
import com.gv.app.data.repository.FitnessRepository
import com.gv.app.domain.model.CreateExerciseRequest
import com.gv.app.domain.model.FitnessOverview
import com.gv.app.domain.model.UpdateExerciseRequest
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class FitnessUiState {
    data object Loading : FitnessUiState()
    data class Loaded(val overview: FitnessOverview) : FitnessUiState()
    data class Error(val message: String) : FitnessUiState()
}

/**
 * The Fitness tab, an interface over `GET /fitness`. Every write is followed by re-reading the
 * overview, so the last/best lift and the next routine are always the API's.
 */
class FitnessViewModel(app: Application) : AndroidViewModel(app) {

    private val repo: FitnessRepository = app.container.fitnessRepository

    private val _state = MutableStateFlow<FitnessUiState>(FitnessUiState.Loading)
    val state: StateFlow<FitnessUiState> = _state.asStateFlow()

    /** The routine shown; starts on the one that comes next and follows it after a logged session. */
    private val _routine = MutableStateFlow<String?>(null)
    val routine: StateFlow<String?> = _routine.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toast: SharedFlow<String> = _toast.asSharedFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch { reload() }
    }

    fun selectRoutine(id: String) {
        _routine.value = id
    }

    private suspend fun reload() {
        val first = _state.value !is FitnessUiState.Loaded
        if (first) _state.value = FitnessUiState.Loading
        when (val r = repo.overview()) {
            is ApiResult.Success -> {
                _state.value = FitnessUiState.Loaded(r.data)
                if (_routine.value == null) _routine.value = r.data.workouts.next_routine
            }
            is ApiResult.Failure ->
                if (first) _state.value = FitnessUiState.Error(r.message) else _toast.emit(r.message)
        }
    }

    /** Runs a write, says how it went, and re-reads; [onDone] only runs on success. */
    private fun write(done: String, onDone: () -> Unit = {}, action: suspend () -> ApiResult<*>) {
        if (_saving.value) return
        viewModelScope.launch {
            _saving.value = true
            when (val r = action()) {
                is ApiResult.Success -> {
                    _toast.emit(done)
                    reload()
                    onDone()
                }
                is ApiResult.Failure -> _toast.emit(r.message)
            }
            _saving.value = false
        }
    }

    fun addLift(exerciseId: Int, day: String, kg: String) =
        write("Weight logged") { repo.addLift(exerciseId, day, kg) }

    fun deleteLift(id: Int) = write("Weight removed") { repo.deleteLift(id) }

    fun addExercise(routine: String, name: String, reps: String, notes: String, onDone: () -> Unit) =
        write("Exercise added", onDone) {
            repo.createExercise(CreateExerciseRequest(routine, name, reps, notes))
        }

    fun updateExercise(id: Int, name: String, reps: String, notes: String, onDone: () -> Unit) =
        write("Exercise saved", onDone) { repo.updateExercise(id, UpdateExerciseRequest(name, reps, notes)) }

    fun deleteExercise(id: Int, onDone: () -> Unit) =
        write("Exercise removed", onDone) { repo.deleteExercise(id) }

    fun addBodyWeight(day: String, kg: String, onDone: () -> Unit) =
        write("Weight logged", onDone) { repo.addBodyWeight(day, kg) }

    fun logSession(day: String, routine: String, comment: String, onDone: () -> Unit) =
        write("Session $routine logged", {
            (state.value as? FitnessUiState.Loaded)?.let { _routine.value = it.overview.workouts.next_routine }
            onDone()
        }) { repo.addWorkout(day, routine, comment) }
}

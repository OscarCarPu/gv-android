package com.gv.app.data.repository

import com.gv.app.data.api.ApiService
import com.gv.app.domain.model.CreateBodyWeightRequest
import com.gv.app.domain.model.CreateExerciseRequest
import com.gv.app.domain.model.CreateLiftRequest
import com.gv.app.domain.model.CreateWorkoutRequest
import com.gv.app.domain.model.Exercise
import com.gv.app.domain.model.FitnessOverview
import com.gv.app.domain.model.UpdateExerciseRequest

/**
 * The fitness domain. No cache, like Money: every number on the screen (last and best lift,
 * this week's sessions, the next routine) is computed by gv-api, and the screen re-reads
 * [overview] after each write rather than patching what it shows.
 */
class FitnessRepository(
    private val api: ApiService,
    private val gate: OnlineGate,
) {

    suspend fun overview(): ApiResult<FitnessOverview> = safeApiCall { api.getFitness() }

    suspend fun addBodyWeight(day: String, kg: String): ApiResult<Unit> {
        gate.requireOnline()?.let { return it }
        return safeApiCallNoBody { api.addBodyWeight(CreateBodyWeightRequest(day, kg)) }
    }

    suspend fun addWorkout(day: String, routine: String, comment: String): ApiResult<Unit> {
        gate.requireOnline()?.let { return it }
        return safeApiCallNoBody { api.addWorkout(CreateWorkoutRequest(day, routine, comment)) }
    }

    suspend fun createExercise(request: CreateExerciseRequest): ApiResult<Exercise> {
        gate.requireOnline()?.let { return it }
        return safeApiCall { api.createExercise(request) }
    }

    suspend fun updateExercise(id: Int, request: UpdateExerciseRequest): ApiResult<Unit> {
        gate.requireOnline()?.let { return it }
        return safeApiCallNoBody { api.updateExercise(id, request) }
    }

    suspend fun deleteExercise(id: Int): ApiResult<Unit> {
        gate.requireOnline()?.let { return it }
        return safeApiCallNoBody { api.deleteExercise(id) }
    }

    suspend fun addLift(exerciseId: Int, day: String, kg: String): ApiResult<Unit> {
        gate.requireOnline()?.let { return it }
        return safeApiCallNoBody { api.addLift(exerciseId, CreateLiftRequest(day, kg)) }
    }

    suspend fun deleteLift(id: Int): ApiResult<Unit> {
        gate.requireOnline()?.let { return it }
        return safeApiCallNoBody { api.deleteLift(id) }
    }
}

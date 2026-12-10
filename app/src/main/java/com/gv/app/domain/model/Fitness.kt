package com.gv.app.domain.model

// The /fitness domain. Kilograms travel as strings ("74.30", NUMERIC on the server) and stay
// strings until they are drawn, like money on the web.

data class FitnessOverview(
    val weekly_target: Int = 3,
    val weight: WeightStats = WeightStats(),
    val workouts: WorkoutStats = WorkoutStats(),
    val exercises: List<Exercise> = emptyList(),
)

data class WeightStats(
    val goal_kg: String = "",
    val current_kg: String? = null,
    val lowest_kg: String? = null,
    val remaining_kg: String? = null,
)

data class WorkoutStats(
    val total: Int = 0,
    val this_week: Int = 0,
    val next_routine: String = "A",
    val streak_weeks: Int = 0,
)

data class Exercise(
    val id: Int,
    val routine: String,
    val position: Int,
    val name: String,
    val reps: String,
    val notes: String,
    val last_kg: String? = null,
    val best_kg: String? = null,
    val lifts: List<Lift> = emptyList(),
)

data class Lift(
    val id: Int,
    val exercise_id: Int,
    val lifted_on: String,
    val weight_kg: String,
)

data class CreateExerciseRequest(
    val routine: String,
    val name: String,
    val reps: String,
    val notes: String,
)

data class UpdateExerciseRequest(
    val name: String,
    val reps: String,
    val notes: String,
)

data class CreateLiftRequest(val lifted_on: String, val weight_kg: String)

data class CreateBodyWeightRequest(val measured_on: String, val weight_kg: String)

data class CreateWorkoutRequest(val done_on: String, val routine: String, val comment: String)

package com.gv.app.domain.model

/** [MANUAL] unless the web's Fitness page links the habit to its weigh-ins or gym sessions. */
object HabitSource {
    const val MANUAL = "manual"
    const val WEIGHT = "weight"
    const val WORKOUTS = "workouts"
}

/** Only on a [HabitSource.WEIGHT] habit: the last weigh-in up to the viewed day, and the goal. */
data class HabitWeight(
    val last_kg: String?,
    val measured_on: String?,
    val goal_kg: String,
)

data class HabitWithLog(
    val id: Int,
    val name: String,
    val description: String?,
    val frequency: String,
    val target_min: Double?,
    val target_max: Double?,
    val source: String,
    val log_value: Double?,
    val period_value: Double,
    val current_streak: Int,
    val longest_streak: Int,
    val weight: HabitWeight? = null,
)

data class LogHabitRequest(
    val habit_id: Int,
    val date: String,
    val value: Double,
)

/**
 * `POST /habits`. Only the name is required; the API defaults the rest. Nulls are omitted on the
 * wire, which is what "not given" means here.
 */
data class CreateHabitRequest(
    val name: String,
    val description: String?,
    val frequency: String?,
    val target_min: Double?,
    val target_max: Double?,
)

/**
 * `PUT /habits/{id}` replaces the habit: a target or description that is left out is cleared,
 * which is exactly what an emptied form field should do, so omitted nulls are correct here.
 */
data class UpdateHabitRequest(
    val name: String,
    val description: String?,
    val frequency: String,
    val target_min: Double?,
    val target_max: Double?,
)

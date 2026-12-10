package com.gv.app.ui.fitness

import com.gv.app.domain.model.Exercise
import com.gv.app.domain.model.Lift
import java.math.BigDecimal
import java.math.RoundingMode

val ROUTINES = listOf("A", "B", "C")

/**
 * A kilogram typed on a Spanish keypad ("42,5") as the API's two-decimal string, or null when it
 * is not a number in [min, max). The bounds are the API's; checking here only saves a round trip.
 */
fun parseKg(text: String, min: BigDecimal, max: BigDecimal): String? {
    val n = text.trim().replace(',', '.').toBigDecimalOrNull() ?: return null
    val kg = n.setScale(2, RoundingMode.HALF_EVEN)
    if (kg < min || kg >= max) return null
    return kg.toPlainString()
}

/** "60.00" → "60 kg", "42.50" → "42.5 kg"; null → "—". */
fun formatKg(kg: String?): String {
    val n = kg?.toBigDecimalOrNull() ?: return "—"
    return "${n.stripTrailingZeros().toPlainString()} kg"
}

/** The exercises of one routine, in the API's order. */
fun exercisesOf(all: List<Exercise>, routine: String): List<Exercise> =
    all.filter { it.routine == routine }.sortedWith(compareBy({ it.position }, { it.id }))

/** A lift next to the change from the one before it, newest first (the list the sheet shows). */
data class LiftRow(val lift: Lift, val delta: BigDecimal?)

fun liftRows(lifts: List<Lift>): List<LiftRow> {
    val ordered = lifts.sortedWith(compareBy({ it.lifted_on }, { it.id }))
    return ordered.mapIndexed { i, lift ->
        val prev = ordered.getOrNull(i - 1)?.weight_kg?.toBigDecimalOrNull()
        val cur = lift.weight_kg.toBigDecimalOrNull()
        LiftRow(lift, if (prev != null && cur != null) cur - prev else null)
    }.reversed()
}

/** "+2.5", "−5", "±0" for a delta; empty for the first lift. */
fun formatDelta(delta: BigDecimal?): String {
    if (delta == null) return ""
    val abs = delta.abs().stripTrailingZeros().toPlainString()
    return when (delta.signum()) {
        1 -> "+$abs"
        -1 -> "−$abs"
        else -> "±0"
    }
}

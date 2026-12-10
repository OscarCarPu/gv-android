package com.gv.app.ui.fitness

import com.gv.app.domain.model.Exercise
import com.gv.app.domain.model.Lift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class FitnessLogicTest {

    private val zero = BigDecimal.ZERO
    private val thousand = BigDecimal(1000)

    @Test
    fun `parseKg takes a decimal comma and rounds to two places`() {
        assertEquals("42.50", parseKg("42,5", zero, thousand))
        assertEquals("60.00", parseKg(" 60 ", zero, thousand))
        assertEquals("12.34", parseKg("12.345", zero, thousand)) // half-even, as the API quantizes
        assertEquals("0.00", parseKg("0", zero, thousand))
    }

    @Test
    fun `parseKg refuses what the API would`() {
        assertNull(parseKg("", zero, thousand))
        assertNull(parseKg("abc", zero, thousand))
        assertNull(parseKg("-1", zero, thousand))
        assertNull(parseKg("1000", zero, thousand))
        assertNull(parseKg("19,9", BigDecimal(20), BigDecimal(400)))
        assertEquals("20.00", parseKg("20", BigDecimal(20), BigDecimal(400)))
    }

    @Test
    fun `formatKg drops trailing zeros`() {
        assertEquals("60 kg", formatKg("60.00"))
        assertEquals("42.5 kg", formatKg("42.50"))
        assertEquals("—", formatKg(null))
    }

    @Test
    fun `exercisesOf keeps one routine in position order`() {
        val all = listOf(ex(1, "B", 1), ex(2, "A", 2), ex(3, "A", 1))
        assertEquals(listOf(3, 2), exercisesOf(all, "A").map { it.id })
    }

    @Test
    fun `liftRows are newest first with the change from the lift before`() {
        val rows = liftRows(
            listOf(lift(2, "2026-12-03", "55.00"), lift(1, "2026-11-26", "50.00"), lift(3, "2026-12-10", "52.50")),
        )
        assertEquals(listOf(3, 2, 1), rows.map { it.lift.id })
        assertEquals(listOf("−2.5", "+5", ""), rows.map { formatDelta(it.delta) })
        assertEquals("±0", formatDelta(BigDecimal("0.00")))
    }

    private fun ex(id: Int, routine: String, position: Int) =
        Exercise(id = id, routine = routine, position = position, name = "e$id", reps = "", notes = "")

    private fun lift(id: Int, day: String, kg: String) =
        Lift(id = id, exercise_id = 1, lifted_on = day, weight_kg = kg)
}

package com.gv.app.ui.tasks

import com.gv.app.domain.model.PlanBlockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Settling an overlap (gv-web's `conflictIds`, `planSaveSteps`, `EventPlanResolver`). Each case
 * is a save that would be refused half-way: a write ordered onto a block not yet moved away.
 */
class PlanConflictsTest {

    private val zone = ZoneOffset.UTC
    private fun h(hour: Int) = hour * 3_600_000L
    private fun span(id: Int, from: Int, to: Int) = IdSpan(id, h(from), h(to))
    private fun at(hour: Int) = LocalDateTime.of(1970, 1, 1, hour, 0)

    private fun block(id: Int, from: Int, to: Int, name: String = "B$id") = PlanBlockResponse(
        id = id, plan_date = "1970-01-01",
        started_at = "1970-01-01T%02d:00:00Z".format(from), ended_at = "1970-01-01T%02d:00:00Z".format(to),
        task_id = null, task_name = null, label = name, note = null, task_type = null,
        task_recurrence = null, task_started_at = null, task_finished_at = null,
    )

    // --- conflictIds ----------------------------------------------------------------------

    @Test
    fun `overlapping spans conflict, touching ones do not`() {
        assertEquals(setOf(1, 2), conflictIds(listOf(span(1, 9, 11), span(2, 10, 12), span(3, 12, 13))))
        assertTrue(conflictIds(listOf(span(1, 9, 10), span(2, 10, 11))).isEmpty())
    }

    // --- planSaveSteps --------------------------------------------------------------------

    @Test
    fun `a target that overlaps itself cannot be saved`() {
        assertNull(planSaveSteps(emptyList(), listOf(span(1, 9, 11), span(2, 10, 12))))
    }

    @Test
    fun `a block moves out of the way before the new one is created in its slot`() {
        val steps = planSaveSteps(
            current = listOf(span(1, 9, 10)),
            target = listOf(span(1, 10, 11), span(NEW_BLOCK_ID, 9, 10)),
        )!!
        assertEquals(listOf(1, NEW_BLOCK_ID), steps.map { it.id })
        assertTrue(steps.last().create)
        assertFalse(steps.first().create)
    }

    @Test
    fun `a swap parks one block so the other can take its slot`() {
        val steps = planSaveSteps(
            current = listOf(span(1, 9, 10), span(2, 10, 11)),
            target = listOf(span(1, 10, 11), span(2, 9, 10)),
        )!!
        assertTrue(steps.first().parking)
        // Replayed in order, no step ever overlaps what is on the server at that moment.
        val state = mutableMapOf(1 to span(1, 9, 10), 2 to span(2, 10, 11))
        for (s in steps) {
            val next = IdSpan(s.id, s.startMs, s.endMs)
            assertTrue(state.values.none { it.id != s.id && it.overlaps(next) })
            state[s.id] = next
        }
        assertEquals(span(1, 10, 11), state[1])
        assertEquals(span(2, 9, 10), state[2])
    }

    @Test
    fun `unchanged blocks are not written`() {
        assertEquals(emptyList<SaveStep>(), planSaveSteps(listOf(span(1, 9, 10)), listOf(span(1, 9, 10))))
    }

    // --- the resolve step ---------------------------------------------------------------

    @Test
    fun `a refused new block lists what it runs into, and nothing else`() {
        val blocks = listOf(block(1, 9, 10), block(2, 12, 13))
        val r = PlanResolution.begin(NEW_BLOCK_ID, "Write", at(9), at(11), blocks, zone)
        assertEquals(listOf(NEW_BLOCK_ID, 1), r.rows.map { it.id })
        assertFalse(r.ready)
        assertEquals(setOf(NEW_BLOCK_ID, 1), r.conflicts)
    }

    @Test
    fun `moving a block onto another pulls that one in too`() {
        val blocks = listOf(block(1, 9, 10), block(2, 12, 13))
        val r = PlanResolution.begin(NEW_BLOCK_ID, "Write", at(9), at(11), blocks, zone)
            .update(1, start = at(12), end = at(13))
        assertEquals(listOf(NEW_BLOCK_ID, 1, 2), r.rows.map { it.id })
    }

    @Test
    fun `deleting the block in the way makes it ready, and the delete comes first`() {
        val blocks = listOf(block(1, 9, 10))
        val r = PlanResolution.begin(NEW_BLOCK_ID, "Write", at(9), at(11), blocks, zone).toggleDelete(1)
        assertTrue(r.ready)
        assertEquals(setOf(1), r.deletedIds)
        assertEquals(listOf(NEW_BLOCK_ID), r.steps()!!.map { it.id })
    }

    @Test
    fun `the primary block cannot be deleted, and an inverted range is invalid`() {
        val r = PlanResolution.begin(NEW_BLOCK_ID, "Write", at(9), at(11), listOf(block(1, 9, 10)), zone)
        assertFalse(r.toggleDelete(NEW_BLOCK_ID).rows.first().deleted)
        assertEquals(setOf(1), r.update(1, start = at(14), end = at(13)).invalid)
    }

    @Test
    fun `an edited block is overridden by its row, not counted twice`() {
        val blocks = listOf(block(1, 9, 10), block(2, 10, 11))
        val r = PlanResolution.begin(2, "B2", at(9), at(10), blocks, zone)
        assertEquals(setOf(1, 2), r.conflicts)
        val fixed = r.update(1, start = at(10), end = at(11))
        assertTrue(fixed.ready)
        assertEquals(2, fixed.target.size)
    }

    @Test
    fun `the API's overlap refusal is recognised`() {
        assertTrue(isOverlapError("plan block overlaps with an existing one"))
        assertFalse(isOverlapError("task not found"))
    }

    @Test
    fun `overlaps already in the plan between other blocks are left alone`() {
        // A commitment's block skips the API's overlap check, so two can already overlap.
        val blocks = listOf(block(1, 9, 17, "Trabajo"), block(2, 10, 11), block(3, 20, 21))
        val r = PlanResolution.begin(NEW_BLOCK_ID, "Write", at(20), at(22), blocks, zone)
        assertEquals(listOf(NEW_BLOCK_ID, 3), r.rows.map { it.id })
        val fixed = r.toggleDelete(3)
        assertTrue(fixed.ready)
        assertEquals(listOf(NEW_BLOCK_ID), fixed.steps()!!.map { it.id })
    }
}

class DefaultBlockStartTest {
    private val today = java.time.LocalDate.of(2026, 12, 10)

    @Test
    fun `today starts at the next whole hour, capped at 23`() {
        assertEquals(java.time.LocalTime.of(21, 0), defaultBlockStart(today, today, java.time.LocalTime.of(20, 2)))
        assertEquals(java.time.LocalTime.of(23, 0), defaultBlockStart(today, today, java.time.LocalTime.of(23, 30)))
    }

    @Test
    fun `another day starts at nine`() {
        assertEquals(java.time.LocalTime.of(9, 0), defaultBlockStart(today.plusDays(1), today, java.time.LocalTime.of(20, 2)))
    }
}

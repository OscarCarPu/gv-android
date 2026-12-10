package com.gv.app.ui.calendar

import com.gv.app.domain.model.CalendarEvent
import com.gv.app.domain.model.PlanBlockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** An event's plan: what is asked for, when the event itself may be touched, and which block is its plan. */
class EventPlanTest {

    private val zone = ZoneId.of("Europe/Madrid")

    private fun event(
        name: String = "Dentist",
        startsAt: String = "2026-09-21T08:00:00Z", // 10:00 in Madrid
        endsAt: String = "2026-09-21T09:00:00Z",
    ) = CalendarEvent(id = 12, name = name, start_time = startsAt, end_time = endsAt)

    private fun at(h: Int, m: Int = 0) = LocalDateTime.of(2026, 9, 21, h, m)

    private fun check(
        e: CalendarEvent = event(),
        mode: PlanTaskMode = PlanTaskMode.NONE,
        taskId: Int? = null,
        name: String = "",
        start: LocalDateTime? = at(10),
        end: LocalDateTime? = at(11),
    ) = checkPlanFromEvent(e, mode, taskId, name, start, end, zone)

    // --- defaults -------------------------------------------------------------------------

    @Test
    fun `a timed event opens on its own times, in the phone's zone`() {
        val (s, e) = defaultPlanTimes(event(), zone)
        assertEquals(at(10), s)
        assertEquals(at(11), e)
    }

    // --- validation -----------------------------------------------------------------------

    @Test
    fun `the end must be after the start, and both are required`() {
        val bad = PlanFromEventCheck.Invalid(timeError = true, taskError = false)
        assertEquals(bad, check(start = at(11), end = at(10)))
        assertEquals(bad, check(start = at(10), end = at(10)))
        assertEquals(bad, check(start = null))
        assertEquals(bad, check(end = null))
    }

    @Test
    fun `a chosen task must actually be chosen`() {
        val bad = PlanFromEventCheck.Invalid(timeError = false, taskError = true)
        assertEquals(bad, check(mode = PlanTaskMode.EXISTING, taskId = null))
        assertEquals(bad, check(mode = PlanTaskMode.NEW, name = "   "))
        assertTrue(check(mode = PlanTaskMode.EXISTING, taskId = 4) is PlanFromEventCheck.Ok)
    }

    // --- what is sent ---------------------------------------------------------------------

    @Test
    fun `with no task the block is labelled with the event's title`() {
        assertEquals("Dentist", (check() as PlanFromEventCheck.Ok).label)
        assertEquals("Event", (check(e = event(name = "")) as PlanFromEventCheck.Ok).label)
    }

    @Test
    fun `with a task the block takes the task's name, not a label`() {
        assertNull((check(mode = PlanTaskMode.EXISTING, taskId = 4) as PlanFromEventCheck.Ok).label)
        val new = check(mode = PlanTaskMode.NEW, name = "  Book it ") as PlanFromEventCheck.Ok
        assertNull(new.label)
        assertEquals("Book it", new.newTaskName)
        assertNull(new.taskId)
    }

    @Test
    fun `times go out as instants in the phone's zone`() {
        val ok = check(start = at(10), end = at(11, 30)) as PlanFromEventCheck.Ok
        assertEquals("2026-09-21T08:00:00Z", ok.startsAt)
        assertEquals("2026-09-21T09:30:00Z", ok.endsAt)
    }

    // --- when the event itself moves --------------------------------------------------------

    @Test
    fun `an unchanged event is not rewritten`() {
        assertFalse((check() as PlanFromEventCheck.Ok).moveEvent)
    }

    @Test
    fun `the same instant in another offset is still unchanged`() {
        // The API writes a calendar's own offset; the picker yields Z. Same moment, no write.
        val e = event(startsAt = "2026-09-21T10:00:00+02:00", endsAt = "2026-09-21T11:00:00+02:00")
        assertFalse((check(e = e) as PlanFromEventCheck.Ok).moveEvent)
        assertFalse(eventTimesChanged(e, "2026-09-21T08:00:00Z", "2026-09-21T09:00:00Z"))
    }

    @Test
    fun `different times reschedule the event`() {
        assertTrue((check(start = at(10), end = at(12)) as PlanFromEventCheck.Ok).moveEvent)
    }

    // --- the event's plan: linked, candidates, drift (gv-web's eventPlan.ts) -------------------

    private fun block(
        id: Int,
        startsAt: String = "2026-09-21T08:00:00Z",
        endsAt: String = "2026-09-21T09:00:00Z",
        eventRef: String? = null,
        taskId: Int? = null,
    ) = PlanBlockResponse(
        id = id, plan_date = "2026-09-21", started_at = startsAt, ended_at = endsAt, task_id = taskId,
        task_name = null, label = "Block $id", note = null, event_ref = eventRef, task_type = null,
        task_recurrence = null, task_started_at = null, task_finished_at = null,
    )

    @Test
    fun `the linked block is the one whose event_ref is the event's id`() {
        val blocks = listOf(block(1), block(2, eventRef = "12"))
        assertEquals(2, linkedBlock(blocks, event())?.id)
        assertNull(linkedBlock(listOf(block(1, eventRef = "13")), event()))
    }

    @Test
    fun `candidates are unlinked blocks that share time with the event, edges excluded`() {
        val blocks = listOf(
            block(1, "2026-09-21T08:30:00Z", "2026-09-21T10:00:00Z"), // overlaps
            block(2, "2026-09-21T09:00:00Z", "2026-09-21T10:00:00Z"), // touches the end only
            block(3, "2026-09-21T08:00:00Z", "2026-09-21T09:00:00Z", eventRef = "99"), // linked elsewhere
        )
        assertEquals(listOf(1), linkCandidates(blocks, event()).map { it.id })
    }

    @Test
    fun `drift is a linked block whose hours differ from the event's, compared as instants`() {
        assertFalse(hoursDiffer(block(1, "2026-09-21T10:00:00+02:00", "2026-09-21T11:00:00+02:00"), event()))
        assertTrue(hoursDiffer(block(1, endsAt = "2026-09-21T09:30:00Z"), event()))
    }

    @Test
    fun `editing opens on the block's times and task, creating on the event's`() {
        val b = block(1, "2026-09-21T09:00:00Z", "2026-09-21T10:00:00Z", eventRef = "12", taskId = 7)
        assertEquals(at(11) to at(12), defaultPlanTimes(event(), zone, b))
        assertEquals(PlanTaskMode.EXISTING, initialTaskMode(b))
        assertEquals(PlanTaskMode.NONE, initialTaskMode(null))
    }

    @Test
    fun `buildItems flags a drifted plan block and keeps the block on the item`() {
        val items = buildItems(listOf(event()), listOf(block(5, endsAt = "2026-09-21T09:30:00Z", eventRef = "12")), CalendarSource.BOTH)
        val plan = items.single()
        assertEquals(ItemKind.PLAN, plan.kind)
        assertTrue(plan.drift)
        assertEquals(5, plan.block?.id)
    }

    @Test
    fun `a range shows its day once, or both days when it crosses midnight`() {
        assertEquals("Mon 21 Sep, 10:00 – 11:00", rangeLabel("2026-09-21T08:00:00Z", "2026-09-21T09:00:00Z", zone))
        assertEquals("Mon 21 Sep, 22:00 – 00:00", rangeLabel("2026-09-21T20:00:00Z", "2026-09-21T22:00:00Z", zone))
        assertEquals("Mon 21 Sep 22:00 – Tue 22 Sep 09:00", rangeLabel("2026-09-21T20:00:00Z", "2026-09-22T07:00:00Z", zone))
    }
}

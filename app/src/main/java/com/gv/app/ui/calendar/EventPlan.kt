package com.gv.app.ui.calendar

import com.gv.app.data.api.parseInstantOrNull
import com.gv.app.domain.model.CalendarEvent
import com.gv.app.domain.model.PlanBlockResponse
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * An event's plan, ported from gv-web's `EventPlanSheet` and `utils/eventPlan.ts`: the plan block
 * linked to an event (`event_ref`, the event id), created or edited from the event, optionally on
 * a task — an existing one, or one made on the spot — and optionally at other times than the
 * event's. Creating a plan at other times moves the event to them; editing one never moves it.
 */
enum class PlanTaskMode { NONE, EXISTING, NEW }

sealed interface PlanFromEventCheck {
    data class Ok(
        val startsAt: String,
        val endsAt: String,
        /** The task to attach, when an existing one was picked. */
        val taskId: Int?,
        /** A task to create first, when "new" was chosen. */
        val newTaskName: String?,
        /** Only for a block with no task: the plan row shows the event's own name. */
        val label: String?,
        /** Whether the *event* must be rescheduled to match. */
        val moveEvent: Boolean,
    ) : PlanFromEventCheck

    data class Invalid(val timeError: Boolean, val taskError: Boolean) : PlanFromEventCheck
}

/** The times the sheet opens on: the linked block's when editing one, else the event's own. */
fun defaultPlanTimes(
    event: CalendarEvent,
    zone: ZoneId = ZoneId.systemDefault(),
    block: PlanBlockResponse? = null,
): Pair<LocalDateTime, LocalDateTime> {
    val start = apiInstantToLocal(block?.started_at ?: event.start_time, zone)
        ?: LocalDateTime.now(zone).withMinute(0).withSecond(0).withNano(0)
    val end = apiInstantToLocal(block?.ended_at ?: event.end_time, zone) ?: start.plusHours(1)
    return start to end
}

/** The block linked to the event, if any. */
fun linkedBlock(blocks: List<PlanBlockResponse>, event: CalendarEvent): PlanBlockResponse? =
    blocks.firstOrNull { it.event_ref == event.id.toString() }

/** Unlinked blocks that share time with the event: the ones worth offering to link to it. */
fun linkCandidates(blocks: List<PlanBlockResponse>, event: CalendarEvent): List<PlanBlockResponse> {
    val es = parseInstantOrNull(event.start_time) ?: return emptyList()
    val ee = parseInstantOrNull(event.end_time) ?: return emptyList()
    return blocks.filter { b ->
        val bs = parseInstantOrNull(b.started_at)
        val be = parseInstantOrNull(b.ended_at)
        b.event_ref == null && bs != null && be != null && bs.isBefore(ee) && es.isBefore(be)
    }
}

/**
 * Whether a linked block no longer covers exactly its event's hours ("drift"): moving the event
 * moves the plan, but the plan can be edited on its own. Compared as instants, so `Z` and
 * `+01:00` spellings of the same moment are not drift.
 */
fun hoursDiffer(block: PlanBlockResponse, event: CalendarEvent): Boolean =
    parseInstantOrNull(block.started_at) != parseInstantOrNull(event.start_time) ||
        parseInstantOrNull(block.ended_at) != parseInstantOrNull(event.end_time)

/** How the task choice opens: the linked block's task when editing one with a task, else none. */
fun initialTaskMode(block: PlanBlockResponse?): PlanTaskMode =
    if (block?.task_id != null) PlanTaskMode.EXISTING else PlanTaskMode.NONE

/**
 * Whether the plan's times differ from the event's, compared as **instants**: the API may write
 * an offset (`+02:00`) where the picker yields `Z`, and comparing the strings would call an
 * unchanged event changed and send a needless write.
 */
fun eventTimesChanged(event: CalendarEvent, startsAt: String, endsAt: String): Boolean =
    parseInstantOrNull(event.start_time) != parseInstantOrNull(startsAt) ||
        parseInstantOrNull(event.end_time) != parseInstantOrNull(endsAt)

fun checkPlanFromEvent(
    event: CalendarEvent,
    mode: PlanTaskMode,
    selectedTaskId: Int?,
    newTaskName: String,
    start: LocalDateTime?,
    end: LocalDateTime?,
    zone: ZoneId = ZoneId.systemDefault(),
): PlanFromEventCheck {
    val timeError = start == null || end == null || !end.isAfter(start)
    val taskError = when (mode) {
        PlanTaskMode.NONE -> false
        PlanTaskMode.EXISTING -> selectedTaskId == null
        PlanTaskMode.NEW -> newTaskName.isBlank()
    }
    if (timeError || taskError) return PlanFromEventCheck.Invalid(timeError, taskError)

    val startsAt = localToApiInstant(start!!, zone)
    val endsAt = localToApiInstant(end!!, zone)
    val hasTask = mode != PlanTaskMode.NONE
    return PlanFromEventCheck.Ok(
        startsAt = startsAt,
        endsAt = endsAt,
        taskId = if (mode == PlanTaskMode.EXISTING) selectedTaskId else null,
        newTaskName = if (mode == PlanTaskMode.NEW) newTaskName.trim() else null,
        label = if (hasTask) null else event.name.ifBlank { "Event" },
        moveEvent = eventTimesChanged(event, startsAt, endsAt),
    )
}

package com.gv.app.data.repository

import com.gv.app.data.api.ApiService
import com.gv.app.domain.model.CalendarEvent
import com.gv.app.domain.model.CreateTaskRequest
import com.gv.app.domain.model.DayFreeBusy
import com.gv.app.domain.model.UpdateEventRequest
import com.gv.app.domain.model.CreateCommitmentRequest
import com.gv.app.domain.model.CreatePlanBlockRequest
import com.gv.app.domain.model.PlanBlockResponse
import com.gv.app.domain.model.RecurringCommitmentResponse
import com.gv.app.domain.model.UpdateCommitmentRequest
import com.gv.app.domain.model.UpdatePlanBlockRequest
import java.time.LocalDate

/**
 * Plan blocks and recurring commitments — the writes behind the Today tab's plan.
 *
 * Today's plan itself is part of [TaskRepository]'s cached snapshot, so a block write ends by
 * asking it to re-read: what the screen shows after an edit is what the server holds, not a
 * patched guess. Other days and the commitment list are read live (nothing is cached for them),
 * so a stale row can never be edited.
 */
class PlanRepository(
    private val api: ApiService,
    private val gate: OnlineGate,
    private val tasks: TaskRepository,
) {

    // ----- Blocks -----

    /** Blocks on one local day, earliest first. */
    suspend fun blocksOn(date: LocalDate): ApiResult<List<PlanBlockResponse>> =
        safeApiCall { api.getPlanRange(date.toString(), date.plusDays(1).toString()) }
            .map { range -> range.blocks.sortedBy { it.started_at } }

    /** Blocks in `[from, to)` — the calendar marks the events that already have one. */
    suspend fun blocksBetween(from: LocalDate, to: LocalDate): ApiResult<List<PlanBlockResponse>> =
        safeApiCall { api.getPlanRange(from.toString(), to.toString()) }.map { it.blocks }

    /** Free / busy hours per day, for the free-time panel. */
    suspend fun freeBusy(from: LocalDate, to: LocalDate): ApiResult<List<DayFreeBusy>> =
        safeApiCall { api.getFreeBusy(from.toString(), to.toString()) }.map { it.days }

    /**
     * An event's plan, created or edited (gv-web's `EventPlanSheet`).
     *
     * Creating: a task first if one was asked for, then the event's times if they changed, then
     * the block linked to the event. In that order, like the web, so a failure part-way leaves the
     * earlier steps done rather than a block pointing at nothing.
     *
     * Editing [editing]: a task first if asked for, then the block's times and task. The event is
     * left where it is — moving the event moves the plan, not the other way round.
     */
    suspend fun saveEventPlan(event: CalendarEvent, editing: PlanBlockResponse?, plan: PlanFromEventRequest): ApiResult<Unit> {
        gate.requireOnline()?.let { return it }
        if (editing != null) return editEventPlan(editing, plan)

        var taskId = plan.taskId
        if (plan.newTaskName != null) {
            val created = safeApiCall {
                api.createTask(CreateTaskRequest(null, plan.newTaskName, null, null, null, null, null))
            }
            if (created is ApiResult.Failure) return created
            taskId = (created as ApiResult.Success).data.id
        }

        if (plan.moveEvent) {
            val moved = safeApiCall {
                api.updateCalendarEvent(event.id, UpdateEventRequest(start_time = plan.startsAt, end_time = plan.endsAt))
            }
            if (moved is ApiResult.Failure) return moved
        }

        val block = safeApiCall {
            api.createPlanBlock(
                CreatePlanBlockRequest(
                    started_at = plan.startsAt,
                    ended_at = plan.endsAt,
                    task_id = taskId,
                    label = plan.label,
                    event_ref = event.id.toString(),
                ),
            )
        }
        if (block is ApiResult.Failure) {
            // A task made for this plan is useless without it, and a retry would make another.
            // Best effort: if even this fails, the task is at least visible to delete by hand.
            if (plan.newTaskName != null && taskId != null) runCatching { api.deleteTask(taskId) }
            return block
        }
        return block.map { }.thenReconcile()
    }

    private suspend fun editEventPlan(block: PlanBlockResponse, plan: PlanFromEventRequest): ApiResult<Unit> {
        var taskId = plan.taskId
        if (plan.newTaskName != null) {
            val created = safeApiCall {
                api.createTask(CreateTaskRequest(null, plan.newTaskName, null, null, null, null, null))
            }
            if (created is ApiResult.Failure) return created
            taskId = (created as ApiResult.Success).data.id
        }
        val updated = safeApiCall {
            api.updatePlanBlock(
                block.id,
                UpdatePlanBlockRequest(
                    started_at = plan.startsAt,
                    ended_at = plan.endsAt,
                    task_id = taskId,
                    clear_task = taskId == null,
                ),
            )
        }
        if (updated is ApiResult.Failure) {
            if (plan.newTaskName != null && taskId != null) runCatching { api.deleteTask(taskId) }
            return updated
        }
        return updated.map { }.thenReconcile()
    }

    /**
     * Writes a settled overlap (see `PlanConflicts.kt`): the blocks marked for deletion, then
     * [steps] in order — creating the new block from [create] when a step is its create — then
     * [edit], the primary block's other fields (task, label, note) when it already existed.
     * [moveEvent] (an event id and its new times) goes first, for a new event plan at other hours.
     * Stops at the first failure; what went through stays, and the cache is re-read either way.
     */
    suspend fun saveResolution(
        deleted: Set<Int>,
        steps: List<SaveStepWrite>,
        create: CreatePlanBlockRequest?,
        edit: Pair<Int, UpdatePlanBlockRequest>?,
        moveEvent: Triple<Int, String, String>? = null,
    ): ApiResult<Unit> {
        gate.requireOnline()?.let { return it }
        val result = run {
            moveEvent?.let { (id, start, end) ->
                val moved = safeApiCall { api.updateCalendarEvent(id, UpdateEventRequest(start_time = start, end_time = end)) }
                if (moved is ApiResult.Failure) return@run moved
            }
            for (id in deleted) {
                val r = safeApiCallNoBody { api.deletePlanBlock(id) }
                if (r is ApiResult.Failure) return@run r
            }
            for (s in steps) {
                val r = if (s.create) {
                    if (create == null) continue
                    safeApiCall { api.createPlanBlock(create.copy(started_at = s.startedAt, ended_at = s.endedAt)) }
                } else {
                    safeApiCall { api.updatePlanBlock(s.id, UpdatePlanBlockRequest(started_at = s.startedAt, ended_at = s.endedAt)) }
                }
                if (r is ApiResult.Failure) return@run r
            }
            edit?.let { (id, req) ->
                val r = safeApiCall { api.updatePlanBlock(id, req) }
                if (r is ApiResult.Failure) return@run r
            }
            ApiResult.Success(Unit)
        }
        tasks.reconcile()
        return result
    }

    /** Creates the task a plan asked for by name; its id, for the block to point at. */
    suspend fun createTaskForPlan(name: String): ApiResult<Int> {
        gate.requireOnline()?.let { return it }
        return safeApiCall { api.createTask(CreateTaskRequest(null, name, null, null, null, null, null)) }.map { it.id }
    }

    /** Best effort: removes a task made for a plan that then did not land. */
    suspend fun discardPlanTask(id: Int) {
        runCatching { api.deleteTask(id) }
        tasks.reconcile()
    }

    /** Links a block to an event, or unlinks it when [eventId] is null. */
    suspend fun linkBlock(blockId: Int, eventId: Int?): ApiResult<Unit> =
        updateBlock(
            blockId,
            if (eventId != null) UpdatePlanBlockRequest(event_ref = eventId.toString()) else UpdatePlanBlockRequest(clear_event_ref = true),
        )

    suspend fun createBlock(request: CreatePlanBlockRequest): ApiResult<Unit> {
        gate.requireOnline()?.let { return it }
        return safeApiCall { api.createPlanBlock(request) }.map { }.thenReconcile()
    }

    suspend fun updateBlock(id: Int, request: UpdatePlanBlockRequest): ApiResult<Unit> {
        gate.requireOnline()?.let { return it }
        return safeApiCall { api.updatePlanBlock(id, request) }.map { }.thenReconcile()
    }

    suspend fun deleteBlock(id: Int): ApiResult<Unit> {
        gate.requireOnline()?.let { return it }
        return safeApiCallNoBody { api.deletePlanBlock(id) }.thenReconcile()
    }

    /** Wipes every block that has not started yet — the "start the plan over" button. */
    suspend fun clearFutureBlocks(): ApiResult<Unit> {
        gate.requireOnline()?.let { return it }
        return safeApiCallNoBody { api.deleteFuturePlanBlocks() }.thenReconcile()
    }

    // ----- Commitments -----

    suspend fun commitments(): ApiResult<List<RecurringCommitmentResponse>> =
        safeApiCall { api.listCommitments() }

    suspend fun createCommitment(request: CreateCommitmentRequest): ApiResult<Unit> {
        gate.requireOnline()?.let { return it }
        return safeApiCall { api.createCommitment(request) }.map { }.thenReconcile()
    }

    suspend fun updateCommitment(id: Int, request: UpdateCommitmentRequest): ApiResult<Unit> {
        gate.requireOnline()?.let { return it }
        return safeApiCall { api.updateCommitment(id, request) }.map { }.thenReconcile()
    }

    suspend fun deleteCommitment(id: Int): ApiResult<Unit> {
        gate.requireOnline()?.let { return it }
        return safeApiCallNoBody { api.deleteCommitment(id) }.thenReconcile()
    }

    // ----- helpers -----

    /** A commitment generates blocks, so any commitment write can change today's plan too. */
    private suspend fun ApiResult<Unit>.thenReconcile(): ApiResult<Unit> {
        if (this is ApiResult.Success) tasks.reconcile()
        return this
    }
}

/** What [PlanRepository.createFromEvent] needs; the UI's checked form, without its UI types. */
data class PlanFromEventRequest(
    val startsAt: String,
    val endsAt: String,
    val taskId: Int?,
    val newTaskName: String?,
    val label: String?,
    val moveEvent: Boolean,
)

/** One ordered write of a resolution, with its times already as API instants. */
data class SaveStepWrite(val id: Int, val startedAt: String, val endedAt: String, val create: Boolean)

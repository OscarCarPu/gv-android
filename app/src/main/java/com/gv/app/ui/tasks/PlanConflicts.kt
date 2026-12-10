package com.gv.app.ui.tasks

import com.gv.app.data.api.parseInstantOrNull
import com.gv.app.domain.model.PlanBlockResponse
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Settling a plan block the API refused for overlapping others. Ported from gv-web's
 * `planAgenda.ts` (`conflictIds`, `planSaveSteps`) and `eventPlanResolver.svelte.ts`: the refused
 * block and every block it runs into are listed with editable times, conflicts are flagged as the
 * times change, and Save writes it all in one go, in an order where no single write overlaps.
 */

/** A block's span in epoch milliseconds; [id] is negative for a block not on the server yet. */
data class IdSpan(val id: Int, val startMs: Long, val endMs: Long) {
    fun overlaps(o: IdSpan): Boolean = startMs < o.endMs && o.startMs < endMs
    fun sameTimes(o: IdSpan): Boolean = startMs == o.startMs && endMs == o.endMs
}

/** The id the block being created goes by until the server gives it one. */
const val NEW_BLOCK_ID = -1

private const val MINUTE_MS = 60_000L

fun blockSpan(b: PlanBlockResponse): IdSpan? {
    val s = parseInstantOrNull(b.started_at) ?: return null
    val e = parseInstantOrNull(b.ended_at) ?: return null
    return IdSpan(b.id, s.toEpochMilli(), e.toEpochMilli())
}

/**
 * Ids of every span that overlaps another. Touching edges do not count. With [involving], only
 * overlaps where at least one side is in that set count: blocks a weekly commitment generated
 * skip the API's overlap check, so a real plan can already hold overlaps nobody is editing.
 */
fun conflictIds(spans: List<IdSpan>, involving: Set<Int>? = null): Set<Int> {
    val out = mutableSetOf<Int>()
    val sorted = spans.sortedBy { it.startMs }
    for (i in sorted.indices) {
        var j = i + 1
        while (j < sorted.size && sorted[j].startMs < sorted[i].endMs) {
            if (involving == null || sorted[i].id in involving || sorted[j].id in involving) {
                out += sorted[i].id
                out += sorted[j].id
            }
            j++
        }
    }
    return out
}

/** One write of a save: a create (POST) for a block not on the server, else a move (PUT). */
data class SaveStep(val id: Int, val startMs: Long, val endMs: Long, val parking: Boolean, val create: Boolean)

/**
 * The single-block writes that take the server from [current] to [target], ordered so none of
 * them overlaps what is on the server at that moment. A target id missing from [current] is a
 * create. A block whose target is still taken waits; when every remaining block waits on another
 * (a swap), one is parked in a free minute close to where it is. Null when [target] itself
 * overlaps. gv-web's `planSaveSteps`.
 */
fun planSaveSteps(current: List<IdSpan>, target: List<IdSpan>): List<SaveStep>? {
    if (conflictIds(target).isNotEmpty()) return null
    val state = LinkedHashMap<Int, IdSpan>().apply { current.forEach { put(it.id, it) } }
    val pending = target.filter { t -> state[t.id]?.sameTimes(t) != true }.sortedBy { it.startMs }.toMutableList()
    val steps = mutableListOf<SaveStep>()

    fun free(span: IdSpan) = state.values.none { it.id != span.id && it.overlaps(span) }

    var guard = 0
    while (pending.isNotEmpty() && guard < 4 * target.size + 4) {
        guard++
        val i = pending.indexOfFirst(::free)
        if (i != -1) {
            val t = pending.removeAt(i)
            steps += SaveStep(t.id, t.startMs, t.endMs, parking = false, create = t.id !in state)
            state[t.id] = t
            continue
        }
        val stuck = pending.firstOrNull { it.id in state } ?: return null
        val spot = parkingSpot(stuck.id, state, pending) ?: return null
        state[stuck.id] = spot
        steps += SaveStep(stuck.id, spot.startMs, spot.endMs, parking = true, create = false)
    }
    return if (pending.isEmpty()) steps else null
}

/** A free minute near the block's current start that no pending target needs either. */
private fun parkingSpot(id: Int, state: Map<Int, IdSpan>, pending: List<IdSpan>): IdSpan? {
    val origin = state[id] ?: return null
    val base = Math.floorDiv(origin.startMs, MINUTE_MS) * MINUTE_MS
    fun taken(span: IdSpan) =
        state.values.any { it.id != id && it.overlaps(span) } || pending.any { it.overlaps(span) }
    for (k in 0..12 * 60) {
        val starts = if (k == 0) listOf(base) else listOf(base - k * MINUTE_MS, base + k * MINUTE_MS)
        for (s in starts) {
            val span = IdSpan(id, s, s + MINUTE_MS)
            if (!taken(span)) return span
        }
    }
    return null
}

// --- the resolve step ----------------------------------------------------------------------

/** One block in the resolve list, with the times as being edited. */
data class ConflictRow(
    val id: Int,
    val label: String,
    val start: LocalDateTime,
    val end: LocalDateTime,
    /** The block the sheet is about (created or edited); the others are in its way. */
    val primary: Boolean,
    /** Marked for deletion on save. Only blocks in the way can be. */
    val deleted: Boolean = false,
)

/**
 * The resolve step's state over the loaded [blocks]: the [rows] being edited and what follows
 * from them. Immutable; every edit returns a new one with newly clashing blocks pulled in, so
 * moving one block onto another brings that one into the list too.
 */
data class PlanResolution(
    val rows: List<ConflictRow>,
    val blocks: List<PlanBlockResponse>,
    val zone: ZoneId = ZoneId.systemDefault(),
) {
    private fun ms(t: LocalDateTime) = t.atZone(zone).toInstant().toEpochMilli()

    private fun rowSpan(r: ConflictRow): IdSpan? =
        IdSpan(r.id, ms(r.start), ms(r.end)).takeIf { it.endMs > it.startMs }

    /** Every block as it would be after saving: rows override the server, deleted ones drop. */
    val target: List<IdSpan>
        get() {
            val byId = rows.associateBy { it.id }
            val out = mutableListOf<IdSpan>()
            for (b in blocks) {
                val row = byId[b.id]
                if (row?.deleted == true) continue
                (row?.let(::rowSpan) ?: blockSpan(b))?.let { out += it }
            }
            rows.firstOrNull { it.primary && blocks.none { b -> b.id == it.id } }?.let(::rowSpan)?.let { out += it }
            return out
        }

    /** The rows still in play: listed and not marked for deletion. */
    private val activeIds: Set<Int> get() = rows.filter { !it.deleted }.map { it.id }.toSet()

    /** Overlaps that involve a listed block; ones between blocks nobody is editing are left be. */
    val conflicts: Set<Int> get() = conflictIds(target, involving = activeIds)

    /** Rows whose times are not a valid range. */
    val invalid: Set<Int> get() = rows.filter { !it.deleted && rowSpan(it) == null }.map { it.id }.toSet()

    val ready: Boolean get() = conflicts.isEmpty() && invalid.isEmpty()

    val deletedIds: Set<Int> get() = rows.filter { it.deleted }.map { it.id }.toSet()

    val primary: ConflictRow get() = rows.first { it.primary }

    /** The server's blocks, minus the ones marked for deletion: what the save starts from. */
    val current: List<IdSpan> get() = blocks.filter { it.id !in deletedIds }.mapNotNull(::blockSpan)

    fun update(id: Int, start: LocalDateTime? = null, end: LocalDateTime? = null): PlanResolution =
        copy(rows = rows.map { if (it.id == id) it.copy(start = start ?: it.start, end = end ?: it.end) else it }).pullConflicts()

    fun toggleDelete(id: Int): PlanResolution =
        copy(rows = rows.map { if (it.id == id && !it.primary) it.copy(deleted = !it.deleted) else it }).pullConflicts()

    /** Adds a row for every loaded block that now clashes and is not listed yet. */
    fun pullConflicts(): PlanResolution {
        val listed = rows.map { it.id }.toSet()
        val clash = conflicts
        val extra = blocks.filter { it.id !in listed && it.id in clash }.mapNotNull { b ->
            val s = blockSpan(b) ?: return@mapNotNull null
            ConflictRow(
                id = b.id,
                label = b.task_name?.takeIf { it.isNotBlank() } ?: b.label,
                start = toLocal(s.startMs),
                end = toLocal(s.endMs),
                primary = false,
            )
        }
        return if (extra.isEmpty()) this else copy(rows = rows + extra)
    }

    /**
     * The writes Save makes after the deletes, or null while anything still overlaps. Only the
     * listed blocks are targets; every other block stays where it is and only gets in the way.
     */
    fun steps(): List<SaveStep>? = if (!ready) null else planSaveSteps(current, target.filter { it.id in activeIds })

    private fun toLocal(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime()

    companion object {
        /** Start with the primary block (id [NEW_BLOCK_ID] when it is new) and what it runs into. */
        fun begin(
            id: Int,
            label: String,
            start: LocalDateTime,
            end: LocalDateTime,
            blocks: List<PlanBlockResponse>,
            zone: ZoneId = ZoneId.systemDefault(),
        ): PlanResolution =
            PlanResolution(listOf(ConflictRow(id, label, start, end, primary = true)), blocks, zone).pullConflicts()
    }
}

/** [PlanResolution.steps] as the repository writes them, times as API instants. */
fun PlanResolution.stepWrites(): List<com.gv.app.data.repository.SaveStepWrite>? = steps()?.map {
    com.gv.app.data.repository.SaveStepWrite(
        id = it.id,
        startedAt = java.time.Instant.ofEpochMilli(it.startMs).toString(),
        endedAt = java.time.Instant.ofEpochMilli(it.endMs).toString(),
        create = it.create,
    )
}

/** The span to read blocks for around a block being settled: a day either side. */
fun nearbyDays(start: LocalDateTime, end: LocalDateTime): Pair<java.time.LocalDate, java.time.LocalDate> =
    start.toLocalDate().minusDays(1) to end.toLocalDate().plusDays(2)

/** Whether a failure is the API refusing a block for overlapping another. */
fun isOverlapError(message: String?): Boolean = message?.contains("overlaps", ignoreCase = true) == true

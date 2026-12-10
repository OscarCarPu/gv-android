package com.gv.app.ui.tasks

import com.gv.app.ui.common.GvDatePickerDialog
import com.gv.app.ui.common.GvTimePickerDialog
import com.gv.app.ui.common.FilterChip
import com.gv.app.ui.common.gvFieldColors
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Event
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.gv.app.domain.model.CreatePlanBlockRequest
import com.gv.app.domain.model.PlanBlockResponse
import com.gv.app.domain.model.UpdatePlanBlockRequest
import com.gv.app.ui.theme.GvColors
import com.gv.app.ui.theme.LocalSpacing
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TimeLabel: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)

/**
 * Wall-clock start / end of a plan block, resolved against the day it is anchored to. An end of
 * 00:00 means the end of that day, so it lands on the *next* midnight; without that, a block
 * running to midnight would end before it starts.
 */
internal fun blockInstants(day: LocalDate, start: LocalTime, end: LocalTime): Pair<LocalDateTime, LocalDateTime> {
    val endDay = if (end == LocalTime.MIDNIGHT) day.plusDays(1) else day
    return day.atTime(start) to endDay.atTime(end)
}

/** A tappable `HH:mm` that opens the clock dialog. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeField(label: String, value: LocalTime, modifier: Modifier = Modifier, onChange: (LocalTime) -> Unit) {
    val spacing = LocalSpacing.current
    var open by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = GvColors.TextMuted)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(GvColors.Bg)
                .border(1.dp, GvColors.BorderLight, RoundedCornerShape(8.dp))
                .clickable { open = true }
                .padding(horizontal = spacing.lg, vertical = spacing.lg),
        ) {
            Text(value.format(TimeLabel), style = MaterialTheme.typography.bodyMedium, color = GvColors.Text)
        }
    }
    if (open) {
        GvTimePickerDialog(label, value, onConfirm = { onChange(it); open = false }, onDismiss = { open = false })
    }
}

/** A read-only field that opens the task picker, in the same shape as the other fields. */
@Composable
internal fun TaskField(label: String, taskName: String?, enabled: Boolean = true, onClick: () -> Unit) {
    val spacing = LocalSpacing.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = GvColors.TextMuted)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(GvColors.Bg)
                .border(1.dp, GvColors.BorderLight, RoundedCornerShape(8.dp))
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = spacing.lg, vertical = spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = taskName ?: "Select a task…",
                style = MaterialTheme.typography.bodyMedium,
                color = if (taskName == null) GvColors.TextMuted else GvColors.Text,
                modifier = Modifier.weight(1f),
            )
            if (enabled) Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = GvColors.TextMuted)
        }
    }
}

/**
 * The block writes the editor needs; the Tasks plan and the calendar each provide them. Create
 * and update report the failure's message (null on success) so an overlap can open the resolve
 * step instead of a toast.
 */
interface PlanBlockWrites {
    fun createBlock(request: CreatePlanBlockRequest, onDone: (error: String?) -> Unit)
    fun updateBlock(id: Int, request: UpdatePlanBlockRequest, onDone: (error: String?) -> Unit)
    fun deleteBlock(id: Int, onDone: (Boolean) -> Unit)

    /** The plan blocks around a span (a day either side), read live; null when the read failed. */
    fun loadBlocksNear(start: LocalDateTime, end: LocalDateTime, onLoaded: (List<PlanBlockResponse>?) -> Unit)

    /** Writes a settled overlap; see [com.gv.app.data.repository.PlanRepository.saveResolution]. */
    fun saveResolution(
        resolution: PlanResolution,
        create: CreatePlanBlockRequest?,
        edit: Pair<Int, UpdatePlanBlockRequest>?,
        onDone: (error: String?) -> Unit,
    )
}

/**
 * Where a new block starts: the next whole hour today (the current one has begun), 09:00 on any
 * other day — the hour it is now means nothing for Friday. Capped at 23:00 so it ends today.
 */
internal fun defaultBlockStart(day: LocalDate, today: LocalDate, now: LocalTime): LocalTime =
    if (day == today) LocalTime.of((now.hour + 1).coerceAtMost(23), 0) else LocalTime.of(9, 0)

/**
 * Whether a block needs whole date-times to edit rather than hours on one day: it ends on a later
 * day, other than exactly at the next midnight (which the one-day form already spells as 00:00).
 * gv-web's `PlanBlockEditor` `multiDay`.
 */
internal fun spansSeveralDays(start: LocalDateTime, end: LocalDateTime): Boolean {
    val days = java.time.temporal.ChronoUnit.DAYS.between(start.toLocalDate(), end.toLocalDate())
    return days > 1 || (days == 1L && end.toLocalTime() != LocalTime.MIDNIGHT)
}

/**
 * Creates or edits a plan block. A block is either a task's slot or free time (a label of your
 * own); when editing, it keeps its own day, otherwise it lands on the day being viewed.
 *
 * As on the web's `PlanBlockEditor`: an existing block can be deleted here, unlinked from its
 * calendar event, and edited across several days; a block generated by a weekly commitment is one
 * occurrence, so a change or a delete applies to that day only (the API records the exception).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlanBlockSheet(
    block: PlanBlockResponse?,
    date: LocalDate,
    writes: PlanBlockWrites,
    loadTasks: suspend () -> PickerTasks,
    onDismiss: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val anchor = remember(block, date) {
        block?.plan_date?.takeIf { it.length >= 10 }?.let { runCatching { LocalDate.parse(it.substring(0, 10)) }.getOrNull() } ?: date
    }
    val initialStart = remember(block) { parseIso(block?.started_at) }
    val initialEnd = remember(block) { parseIso(block?.ended_at) }
    var multiDay by remember {
        mutableStateOf(initialStart != null && initialEnd != null && spansSeveralDays(initialStart, initialEnd))
    }
    val defaultStart = remember(anchor) { defaultBlockStart(anchor, LocalDate.now(), LocalTime.now()) }
    var startAt by remember { mutableStateOf(initialStart ?: anchor.atTime(defaultStart)) }
    var endAt by remember { mutableStateOf(initialEnd ?: startAt.plusHours(1)) }
    var unlink by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    var free by remember { mutableStateOf(block != null && block.task_id == null) }
    var taskId by remember { mutableStateOf(block?.task_id) }
    var taskName by remember { mutableStateOf(block?.task_name) }
    var label by remember { mutableStateOf(block?.label.orEmpty()) }
    var note by remember { mutableStateOf(block?.note.orEmpty()) }
    var start by remember {
        mutableStateOf(parseIso(block?.started_at)?.toLocalTime() ?: defaultStart)
    }
    var end by remember {
        mutableStateOf(parseIso(block?.ended_at)?.toLocalTime() ?: start.plusHours(1))
    }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    /** Set when the API refused the block for overlapping others: the sheet becomes the resolve step. */
    var resolution by remember { mutableStateOf<PlanResolution?>(null) }
    var resolveError by remember { mutableStateOf<String?>(null) }

    /** The block's fields besides its times, for a create… */
    fun createFields() = CreatePlanBlockRequest(
        started_at = "",
        ended_at = "",
        task_id = if (free) null else taskId,
        label = label.trim().ifEmpty { null },
        note = note.trim().ifEmpty { null },
    )

    /** …and for an update. */
    fun updateFields() = UpdatePlanBlockRequest(
        task_id = if (free) null else taskId,
        clear_task = free,
        label = label.trim().ifEmpty { null },
        note = note.trim().ifEmpty { null },
        clear_note = note.isBlank(),
        clear_event_ref = unlink,
    )

    fun saveResolved() {
        val res = resolution ?: return
        saving = true
        resolveError = null
        writes.saveResolution(
            res,
            create = if (block == null) createFields() else null,
            edit = block?.let { it.id to updateFields() },
        ) { err ->
            saving = false
            if (err == null) onDismiss() else resolveError = err
        }
    }

    fun save() {
        val (from, to) = if (multiDay) startAt to endAt else blockInstants(anchor, start, end)
        error = when {
            !to.isAfter(from) -> "End time must be after start time"
            !free && taskId == null -> "Choose a task or switch to free time"
            free && label.isBlank() -> "Describe what you will do during free time"
            else -> null
        }
        if (error != null) return
        saving = true
        val done: (String?) -> Unit = { err ->
            when {
                err == null -> { saving = false; onDismiss() }
                // Refused for overlapping: list what it runs into instead of a dead end.
                isOverlapError(err) -> writes.loadBlocksNear(from, to) { blocks ->
                    saving = false
                    if (blocks == null) {
                        error = err
                    } else {
                        val name = if (free) label.trim() else (taskName ?: label.trim())
                        resolution = PlanResolution.begin(block?.id ?: NEW_BLOCK_ID, name, from, to, blocks)
                        resolveError = null
                    }
                }
                else -> { saving = false; error = err }
            }
        }
        val startedAt = localDateTimeToIsoUtc(from)
        val endedAt = localDateTimeToIsoUtc(to)
        if (block == null) {
            writes.createBlock(createFields().copy(started_at = startedAt, ended_at = endedAt), done)
        } else {
            writes.updateBlock(block.id, updateFields().copy(started_at = startedAt, ended_at = endedAt), done)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GvColors.BgLight,
        contentColor = GvColors.Text,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.xl, vertical = spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.lg),
        ) {
            val res = resolution
            if (res != null) {
                ResolveConflictsContent(
                    resolution = res,
                    primaryTag = if (block == null) "new" else "this block",
                    saving = saving,
                    error = resolveError,
                    onChange = { resolution = it },
                    onBack = { resolution = null },
                    onSave = ::saveResolved,
                )
            } else {
                Column {
                    Text(if (block == null) "New block" else "Edit block", style = MaterialTheme.typography.titleMedium, color = GvColors.Text)
                    Text(formatRelativeDate(anchor), style = MaterialTheme.typography.labelMedium, color = GvColors.TextMuted)
                }

                if (block?.commitment_id != null) {
                    Text(
                        "Repeats every week. Changes and deleting here apply to this day only.",
                        style = MaterialTheme.typography.labelSmall,
                        color = GvColors.TextMuted,
                    )
                }

                if (block?.event_ref != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(GvColors.Bg)
                            .border(1.dp, GvColors.BorderLight, RoundedCornerShape(8.dp))
                            .padding(horizontal = spacing.lg, vertical = spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        Icon(Icons.Filled.Event, contentDescription = null, tint = if (unlink) GvColors.TextMuted else GvColors.Primary, modifier = Modifier.size(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${if (unlink) "Unlinked from" else "Linked to"} \u201c${block.event_name ?: "calendar event"}\u201d",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (unlink) GvColors.TextMuted else GvColors.Text,
                            )
                            if (!unlink) {
                                Text("Moving the event in the calendar moves this block.", style = MaterialTheme.typography.labelSmall, color = GvColors.TextMuted)
                            }
                        }
                        TextButton(onClick = { unlink = !unlink }) {
                            Text(if (unlink) "Undo" else "Unlink", color = GvColors.Primary)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    FilterChip("Task", !free) { free = false }
                    FilterChip("Free time", free) { free = true }
                }

                if (multiDay) {
                    DateTimeField("From", startAt) { startAt = it }
                    DateTimeField("Until", endAt) { endAt = it }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                        TimeField("From", start, Modifier.weight(1f)) { start = it }
                        TimeField("Until", end, Modifier.weight(1f)) { end = it }
                    }
                }
                Row(
                    modifier = Modifier.clickable {
                        // Carry the times across, as the web does when the box is ticked.
                        if (!multiDay) {
                            val (s, e) = blockInstants(anchor, start, end)
                            startAt = s
                            endAt = e
                        } else {
                            start = startAt.toLocalTime()
                            end = endAt.toLocalTime()
                        }
                        multiDay = !multiDay
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = multiDay, onCheckedChange = null)
                    Text("Spans several days", style = MaterialTheme.typography.labelMedium, color = GvColors.TextMuted, modifier = Modifier.padding(start = spacing.xs))
                }

                if (!free) {
                    TaskField("Task", taskName) { picking = true }
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(if (free) "What you will do" else "Label (optional)") },
                    placeholder = { Text(if (free) "lunch, walk, gym…" else "Defaults to the task name", color = GvColors.TextMuted) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = gvFieldColors(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    colors = gvFieldColors(),
                )

                error?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = GvColors.Danger) }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    if (block != null) {
                        OutlinedButton(onClick = { confirmDelete = true }, enabled = !saving, modifier = Modifier.weight(1f)) {
                            Text("Delete", color = GvColors.Danger)
                        }
                    } else {
                        OutlinedButton(onClick = onDismiss, enabled = !saving, modifier = Modifier.weight(1f)) {
                            Text("Cancel", color = GvColors.TextMuted)
                        }
                    }
                    Button(
                        onClick = ::save,
                        enabled = !saving,
                        colors = ButtonDefaults.buttonColors(containerColor = GvColors.Primary, contentColor = GvColors.Text),
                        modifier = Modifier.weight(1f),
                    ) { Text(if (block == null) "Create" else "Save") }
                }
            }
            Box(Modifier.padding(bottom = spacing.lg))
        }
    }

    if (confirmDelete && block != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = GvColors.BgLight,
            title = { Text("Delete block?", color = GvColors.Text) },
            text = {
                Text(
                    if (block.commitment_id != null) "Only this day's occurrence is removed." else (block.task_name ?: block.label),
                    color = GvColors.TextMuted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    saving = true
                    writes.deleteBlock(block.id) { ok ->
                        saving = false
                        if (ok) onDismiss()
                    }
                }) { Text("Delete", color = GvColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = GvColors.TextMuted) } },
        )
    }

    if (picking) {
        TaskPickerSheet(
            load = loadTasks,
            currentTaskId = taskId,
            onPick = {
                taskId = it.id
                taskName = it.name
                label = it.name
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

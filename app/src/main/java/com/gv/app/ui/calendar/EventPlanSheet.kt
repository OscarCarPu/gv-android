package com.gv.app.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import com.gv.app.domain.model.PlanBlockResponse
import com.gv.app.domain.model.CalendarEvent
import com.gv.app.ui.common.FilterChip
import com.gv.app.ui.common.gvFieldColors
import com.gv.app.ui.tasks.DateTimeField
import com.gv.app.ui.tasks.TaskField
import com.gv.app.ui.tasks.TaskPickerSheet
import com.gv.app.ui.tasks.NEW_BLOCK_ID
import com.gv.app.ui.tasks.PlanResolution
import com.gv.app.ui.tasks.ResolveConflictsContent
import com.gv.app.ui.tasks.isOverlapError
import com.gv.app.ui.theme.GvColors
import com.gv.app.ui.theme.LocalSpacing
import java.time.ZoneId

/**
 * An event's plan, as on the web's `EventPlanSheet`: creates the plan block linked to the event,
 * or edits [block], the one already linked. On no task, an existing one, or a new one made here,
 * at the event's times or different ones. Creating a plan at other times reschedules the event to
 * match; editing one leaves the event where it is.
 *
 * The web settles a plan the API refuses for overlapping other blocks in a second step; here the
 * refusal is shown in the sheet and the times can be changed (or the other block edited in Tasks).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventPlanSheet(event: CalendarEvent, block: PlanBlockResponse?, vm: CalendarViewModel, onDismiss: () -> Unit) {
    val spacing = LocalSpacing.current
    val zone = remember { ZoneId.systemDefault() }
    // Fixed when the sheet opens: a refresh after saving must not turn it into another editor.
    val editing = remember { block }
    val defaults = remember(event) { defaultPlanTimes(event, zone, editing) }
    val eventTimes = remember(event) { defaultPlanTimes(event, zone) }

    var mode by remember { mutableStateOf(initialTaskMode(editing)) }
    var taskId by remember { mutableStateOf(editing?.task_id) }
    var taskName by remember { mutableStateOf(editing?.task_name) }
    var newName by remember { mutableStateOf("") }
    var start by remember { mutableStateOf(defaults.first) }
    var end by remember { mutableStateOf(defaults.second) }
    var timeError by remember { mutableStateOf(false) }
    var taskError by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    /** Set when the API refused the plan for overlapping other blocks: the resolve step. */
    var resolution by remember { mutableStateOf<PlanResolution?>(null) }
    var resolvedCheck by remember { mutableStateOf<PlanFromEventCheck.Ok?>(null) }
    var resolveError by remember { mutableStateOf<String?>(null) }

    fun saveResolved() {
        val res = resolution ?: return
        val check = resolvedCheck ?: return
        saving = true
        resolveError = null
        vm.saveEventPlanResolved(event, editing, check, res) { error ->
            saving = false
            if (error == null) onDismiss() else resolveError = error
        }
    }

    fun submit() {
        when (val check = checkPlanFromEvent(event, mode, taskId, newName, start, end, zone)) {
            is PlanFromEventCheck.Invalid -> {
                timeError = check.timeError
                taskError = check.taskError
            }
            is PlanFromEventCheck.Ok -> {
                saving = true
                failure = null
                vm.saveEventPlan(event, editing, check) { error ->
                    when {
                        error == null -> { saving = false; onDismiss() }
                        isOverlapError(error) -> vm.loadBlocksNear(start, end) { blocks ->
                            saving = false
                            if (blocks == null) {
                                failure = error
                            } else {
                                val name = taskName?.takeIf { mode == PlanTaskMode.EXISTING }
                                    ?: newName.trim().takeIf { mode == PlanTaskMode.NEW }
                                    ?: event.name.ifBlank { "Event" }
                                resolvedCheck = check
                                resolution = PlanResolution.begin(editing?.id ?: NEW_BLOCK_ID, name, start, end, blocks, zone)
                            }
                        }
                        else -> { saving = false; failure = error }
                    }
                }
            }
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
                    primaryTag = if (editing != null) "this plan" else "new",
                    saving = saving,
                    error = resolveError,
                    onChange = { resolution = it },
                    onBack = { resolution = null },
                    onSave = ::saveResolved,
                )
            } else {
                Column {
                    Text(if (editing != null) "Edit plan" else "Create plan", style = MaterialTheme.typography.titleMedium, color = GvColors.Text)
                    Text(event.name.ifBlank { "(no title)" }, style = MaterialTheme.typography.labelMedium, color = GvColors.TextMuted)
                }

                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text("Task", style = MaterialTheme.typography.labelMedium, color = GvColors.TextMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        FilterChip("No task", mode == PlanTaskMode.NONE) { mode = PlanTaskMode.NONE; taskError = false }
                        FilterChip("Existing", mode == PlanTaskMode.EXISTING) { mode = PlanTaskMode.EXISTING; taskError = false }
                        FilterChip("New", mode == PlanTaskMode.NEW) { mode = PlanTaskMode.NEW; taskError = false }
                    }
                }

                when (mode) {
                    PlanTaskMode.NONE -> Unit
                    PlanTaskMode.EXISTING -> TaskField("Choose a task", taskName) { picking = true }
                    PlanTaskMode.NEW -> OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it; taskError = false },
                        label = { Text("New task name") },
                        singleLine = true,
                        isError = taskError,
                        modifier = Modifier.fillMaxWidth(),
                        colors = gvFieldColors(),
                    )
                }
                if (taskError && mode == PlanTaskMode.EXISTING) {
                    Text("Pick a task, or switch to \"No task\"", style = MaterialTheme.typography.labelMedium, color = GvColors.Danger)
                }

                DateTimeField("Starts", start) { start = it; timeError = false }
                DateTimeField("Ends", end) { end = it; timeError = false }
                if (timeError) {
                    Text("The end has to be after the start", style = MaterialTheme.typography.labelMedium, color = GvColors.Danger)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Icon(Icons.Filled.Event, contentDescription = null, tint = GvColors.TextMuted, modifier = Modifier.size(16.dp))
                    Text(
                        "Event: ${eventRangeLabel(event, zone)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = GvColors.TextMuted,
                        modifier = Modifier.weight(1f),
                    )
                    if (start != eventTimes.first || end != eventTimes.second) {
                        TextButton(onClick = { start = eventTimes.first; end = eventTimes.second; timeError = false }) {
                            Text("Use event hours", color = GvColors.Primary)
                        }
                    }
                }
                Text(
                    if (editing != null) {
                        "Changing the plan does not move the event; moving the event moves the plan."
                    } else {
                        "The event takes the plan\u2019s hours, and the plan follows the event when it moves."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = GvColors.TextMuted,
                )

                failure?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = GvColors.Danger) }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    OutlinedButton(onClick = onDismiss, enabled = !saving, modifier = Modifier.weight(1f)) {
                        Text("Cancel", color = GvColors.TextMuted)
                    }
                    Button(
                        onClick = ::submit,
                        enabled = !saving,
                        colors = ButtonDefaults.buttonColors(containerColor = GvColors.Primary, contentColor = GvColors.Text),
                        modifier = Modifier.weight(1f),
                    ) { Text(if (saving) "Saving…" else if (editing != null) "Save" else "Create plan") }
                }
            }
            Box(Modifier.padding(bottom = spacing.lg))
        }
    }

    if (picking) {
        TaskPickerSheet(
            load = vm::pickerTasks,
            currentTaskId = taskId,
            onPick = { taskId = it.id; taskName = it.name; taskError = false; picking = false },
            onDismiss = { picking = false },
        )
    }
}

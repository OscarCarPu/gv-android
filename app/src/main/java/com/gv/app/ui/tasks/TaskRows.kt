package com.gv.app.ui.tasks

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.Timer
import com.gv.app.ui.common.SmallButton
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gv.app.domain.model.TaskByDueDateResponse
import com.gv.app.ui.theme.GvColors
import com.gv.app.ui.theme.LocalSpacing
import java.time.LocalDate

// ---------- Small building blocks shared by every task row ----------

@Composable
internal fun StatusBadge(label: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.18f))
            .border(1.dp, color.copy(alpha = 0.3f), CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
internal fun PriorityBadge(priority: Int, color: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.18f))
            .border(1.dp, color.copy(alpha = 0.35f), CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text("P$priority", style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun MetaPill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(GvColors.Bg)
            .border(1.dp, GvColors.BorderLight, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

/** A small square icon button, for actions beside a row's text where a labelled button would not fit. */
@Composable
internal fun IconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    color: Color = GvColors.Primary,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) color else color.copy(alpha = 0.25f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = GvColors.Text.copy(alpha = if (enabled) 1f else 0.5f), modifier = Modifier.size(18.dp))
    }
}

/**
 * The timer buttons every task row shares, in the web's three-way flow: nothing running → one
 * play button; something running → **Assign** re-points the running entry at this task and
 * **Stop Start** finishes it and begins a new one on this task. [compact] draws them as icon
 * squares, for the Due Soon cards' side column.
 */
@Composable
internal fun TimerActions(
    recurring: Boolean,
    blocked: Boolean,
    timerRunning: Boolean,
    onStart: () -> Unit,
    onAssign: () -> Unit,
    onStopAndStart: () -> Unit,
    compact: Boolean = false,
) {
    val spacing = LocalSpacing.current
    if (compact) {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            if (timerRunning) {
                IconAction(Icons.AutoMirrored.Filled.ArrowForward, "Assign timer", onAssign, enabled = !blocked)
                IconAction(
                    Icons.Filled.PlayArrow,
                    if (recurring) "Renew and start timer" else "Stop and start timer",
                    onStopAndStart,
                    enabled = !blocked,
                    color = GvColors.Success,
                )
            } else {
                IconAction(Icons.Filled.Timer, "Start timer", onStart, enabled = !blocked)
            }
        }
        return
    }
    if (timerRunning) {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            SmallButton("Assign", onAssign, enabled = !blocked, icon = Icons.AutoMirrored.Filled.ArrowForward)
            SmallButton(
                label = if (recurring) "Renew Start" else "Stop Start",
                onClick = onStopAndStart,
                enabled = !blocked,
                color = GvColors.Success,
                icon = Icons.Filled.PlayArrow,
            )
        }
    } else {
        SmallButton("Timer", onStart, enabled = !blocked, icon = Icons.Filled.PlayArrow)
    }
}

// ---------- Due Soon row ----------

/**
 * One Due Soon task: what it is and why it is here, with the web's actions underneath —
 * Start / Done (Renew when recurring) for the task itself, then the timer buttons.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DueTaskRow(
    task: TaskByDueDateResponse,
    timerRunning: Boolean,
    onDetail: () -> Unit,
    onStart: () -> Unit,
    onFinish: () -> Unit,
    onStartTimer: () -> Unit,
    onAssignTimer: () -> Unit,
    onStopAndStart: () -> Unit,
    onDependentDetail: (taskId: Int) -> Unit = {},
    today: LocalDate = LocalDate.now(),
) {
    val spacing = LocalSpacing.current
    val started = !task.started_at.isNullOrBlank()
    val dueKey = dueDateOf(task)
    val overdue = dueKey != null && dueKey < today.toString()
    val recurring = task.task_type == "recurring"
    val urgency = buildUrgencyPhrase(task, today)

    // Overdue is red; urgent means "should have started", which is a different message and a
    // different colour — and a task that is both stays red.
    val borderColor = when {
        overdue -> GvColors.Danger.copy(alpha = 0.6f)
        task.urgent -> GvColors.Warning.copy(alpha = 0.6f)
        else -> GvColors.BorderLight
    }

    val strip = priorityColor(task.priority)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(GvColors.BgLight)
            // Priority strip: urgent tasks read at a glance. Drawn rather than laid out: a strip
            // child needs IntrinsicSize.Min, which measures the wrapping badge row as one line
            // and clipped its second.
            .drawBehind { drawRect(strip, size = Size(3.dp.toPx(), size.height)) }
            .border(1.dp, borderColor, RoundedCornerShape(10.dp)),
    ) {
        // What it is on the left; what to do with it in a compact cluster at the top right, so a
        // card is as tall as its text rather than text plus a row of buttons.
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onDetail)
                .padding(start = spacing.lg, end = spacing.sm, top = spacing.md, bottom = spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = task.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = GvColors.Text,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (task.blocked) {
                    Icon(Icons.Filled.Block, contentDescription = "Blocked", tint = GvColors.Danger, modifier = Modifier.padding(start = spacing.xs).size(16.dp))
                }
            }
            task.project_name?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = GvColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                StatusBadge(statusLabel(task.started_at, task.task_type, task.recurrence), taskTypeColor(task.task_type, started))
                PriorityBadge(task.priority, priorityColor(task.priority))
                task.due_at?.let { MetaPill(formatShortDate(it), GvColors.TextMuted) }
                if (task.time_spent > 0) MetaPill(formatDurationShort(task.time_spent), GvColors.TextMuted)
                // The urgency line already says how much is left; otherwise say it here.
                if (urgency == null) formatRemaining(task.remaining_hours)?.let { MetaPill("$it left", GvColors.Text) }
            }
            // What finishing this unblocks: each task that waits on it, with the hours it owes.
            task.dependent_hours.orEmpty().forEach { dep ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onDependentDetail(dep.id) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    Icon(Icons.Filled.SubdirectoryArrowRight, contentDescription = "Unblocks", tint = GvColors.TextMuted, modifier = Modifier.size(14.dp))
                    Text(dependentLabel(dep), style = MaterialTheme.typography.labelSmall, color = GvColors.TextMuted)
                }
            }
            urgency?.let {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = GvColors.Warning, modifier = Modifier.size(14.dp))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = GvColors.Warning)
                }
            }
        }
        Row(
            modifier = Modifier.padding(end = spacing.md, top = spacing.md, bottom = spacing.md),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            if (started) {
                SmallButton(if (recurring) "Renew" else "Done", onFinish, enabled = !task.blocked)
            } else {
                SmallButton("Start", onStart, enabled = !task.blocked, color = GvColors.Success)
            }
            TimerActions(
                recurring = recurring,
                blocked = task.blocked,
                timerRunning = timerRunning,
                onStart = onStartTimer,
                onAssign = onAssignTimer,
                onStopAndStart = onStopAndStart,
                compact = true,
            )
        }
    }
}

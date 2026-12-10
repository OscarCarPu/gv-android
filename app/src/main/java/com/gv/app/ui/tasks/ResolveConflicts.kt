package com.gv.app.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.gv.app.ui.theme.GvColors
import com.gv.app.ui.theme.LocalSpacing

/**
 * The resolve step, shared by the block editor and the calendar's event plan sheet: the refused
 * block and the blocks it runs into, each with editable times and (except the refused one) a
 * delete-on-save toggle. Save stays disabled, saying how many blocks overlap, until none do.
 * gv-web's "Make room for the plan" step.
 */
@Composable
internal fun ResolveConflictsContent(
    resolution: PlanResolution,
    /** Tag on the primary row: "new" for a block being created, "this block" when editing. */
    primaryTag: String,
    saving: Boolean,
    error: String?,
    onChange: (PlanResolution) -> Unit,
    onBack: (() -> Unit)?,
    onSave: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val conflicts = resolution.conflicts
    val invalid = resolution.invalid
    Column(verticalArrangement = Arrangement.spacedBy(spacing.lg)) {
        Column {
            Text("Make room", style = MaterialTheme.typography.titleMedium, color = GvColors.Text)
            Text(
                "It overlaps other blocks. Adjust the times or remove blocks until nothing is flagged, then save.",
                style = MaterialTheme.typography.labelSmall,
                color = GvColors.TextMuted,
            )
        }

        resolution.rows.forEach { row ->
            val clash = row.id in conflicts && !row.deleted
            val bad = row.id in invalid
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(GvColors.Bg)
                    .border(
                        1.dp,
                        when {
                            clash || bad -> GvColors.Danger.copy(alpha = 0.7f)
                            row.primary -> GvColors.Primary.copy(alpha = 0.6f)
                            else -> GvColors.BorderLight
                        },
                        RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = spacing.lg, vertical = spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(
                        row.label.ifBlank { "(no name)" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (row.deleted) GvColors.TextMuted else GvColors.Text,
                        textDecoration = if (row.deleted) TextDecoration.LineThrough else null,
                        modifier = Modifier.weight(1f),
                    )
                    if (row.primary) Text(primaryTag, style = MaterialTheme.typography.labelSmall, color = GvColors.Primary)
                    if (clash) {
                        Icon(Icons.Outlined.ErrorOutline, contentDescription = "Overlaps another block", tint = GvColors.Danger, modifier = Modifier.size(16.dp))
                    }
                    if (!row.primary) {
                        IconButton(onClick = { onChange(resolution.toggleDelete(row.id)) }, enabled = !saving) {
                            Icon(
                                if (row.deleted) Icons.AutoMirrored.Filled.Undo else Icons.Filled.Delete,
                                contentDescription = if (row.deleted) "Keep block" else "Delete block on save",
                                tint = if (row.deleted) GvColors.TextMuted else GvColors.Danger,
                            )
                        }
                    }
                }
                if (row.deleted) {
                    Text("Deleted on save", style = MaterialTheme.typography.labelSmall, color = GvColors.TextMuted)
                } else {
                    DateTimeField("Starts", row.start) { onChange(resolution.update(row.id, start = it)) }
                    DateTimeField("Ends", row.end) { onChange(resolution.update(row.id, end = it)) }
                    if (bad) Text("The end has to be after the start", style = MaterialTheme.typography.labelSmall, color = GvColors.Danger)
                }
            }
        }

        error?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = GvColors.Danger) }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            if (onBack != null) {
                OutlinedButton(onClick = onBack, enabled = !saving, modifier = Modifier.weight(1f)) {
                    Text("Back", color = GvColors.TextMuted)
                }
            }
            Button(
                onClick = onSave,
                enabled = !saving && resolution.ready,
                colors = ButtonDefaults.buttonColors(containerColor = GvColors.Primary, contentColor = GvColors.Text),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    when {
                        saving -> "Saving…"
                        conflicts.isNotEmpty() -> "${conflicts.size} blocks overlap"
                        else -> "Save"
                    },
                )
            }
        }
    }
}

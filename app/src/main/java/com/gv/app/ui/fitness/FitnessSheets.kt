package com.gv.app.ui.fitness

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gv.app.domain.model.Exercise
import com.gv.app.domain.model.Lift
import com.gv.app.ui.common.FilterChip
import com.gv.app.ui.common.SmallButton
import com.gv.app.ui.common.gvFieldColors
import com.gv.app.ui.money.DateField
import com.gv.app.ui.money.GvTextField
import com.gv.app.ui.money.KpiTile
import com.gv.app.ui.money.TileTone
import com.gv.app.ui.theme.GvColors
import com.gv.app.ui.theme.LocalSpacing
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ZERO = BigDecimal.ZERO
private val MAX_LIFT = BigDecimal(1000)
private val MIN_BODY = BigDecimal("20.01")
private val MAX_BODY = BigDecimal(400)
private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.UK)
private val SHORT_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.UK)

/** The bottom sheet every fitness form uses: scrolls, so the keyboard never hides the button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FitnessSheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val spacing = LocalSpacing.current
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
            Text(title, style = MaterialTheme.typography.titleLarge, color = GvColors.Text)
            content()
        }
    }
}

/** A day picker over the money form's [DateField], speaking `LocalDate`. */
@Composable
private fun DayField(value: LocalDate, onChange: (LocalDate) -> Unit) {
    DateField(
        label = "Date",
        value = value.atStartOfDay(),
        onChange = { picked: LocalDateTime ->
            val day = picked.toLocalDate()
            onChange(if (day.isAfter(LocalDate.now())) LocalDate.now() else day)
        },
    )
}

@Composable
private fun KgField(value: String, onChange: (String) -> Unit, error: Boolean, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text("Weight (kg)") },
        singleLine = true,
        isError = error,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        colors = gvFieldColors(),
        modifier = modifier,
    )
}

// ---------- One exercise: log, chart, history, edit ----------

@Composable
fun ExerciseSheet(
    exercise: Exercise,
    saving: Boolean,
    onDismiss: () -> Unit,
    onLog: (day: String, kg: String) -> Unit,
    onDeleteLift: (Int) -> Unit,
    onSave: (name: String, reps: String, notes: String) -> Unit,
    onDelete: () -> Unit,
) {
    val spacing = LocalSpacing.current
    var day by remember { mutableStateOf(LocalDate.now()) }
    var kgText by remember(exercise.id) { mutableStateOf(exercise.last_kg?.let { formatKg(it).removeSuffix(" kg") } ?: "") }
    var kgError by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var limit by remember { mutableStateOf(10) }
    val rows = liftRows(exercise.lifts)

    FitnessSheet(title = exercise.name, onDismiss = onDismiss) {
        val sub = listOfNotNull(ROUTINE_INFO[exercise.routine]?.title, exercise.reps.ifEmpty { null })
        Text(sub.joinToString(" · "), color = GvColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
        if (exercise.notes.isNotEmpty()) {
            Text(exercise.notes, color = GvColors.TextMuted, style = MaterialTheme.typography.bodySmall)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            KpiTile("Last", formatKg(exercise.last_kg), TileTone.NEUTRAL, Modifier.weight(1f))
            KpiTile("Best", formatKg(exercise.best_kg), TileTone.POS, Modifier.weight(1f))
            KpiTile("Logged", "${exercise.lifts.size}", TileTone.NEUTRAL, Modifier.weight(1f))
        }

        LiftChart(exercise.lifts)

        DayField(day) { day = it }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.md), verticalAlignment = Alignment.CenterVertically) {
            KgField(kgText, { kgText = it; kgError = false }, kgError, Modifier.weight(1f))
            SmallButton(
                label = "Log",
                enabled = !saving,
                onClick = {
                    val kg = parseKg(kgText, ZERO, MAX_LIFT)
                    if (kg == null) kgError = true else onLog(day.toString(), kg)
                },
            )
        }
        Text(
            "A second weight on the same day replaces the first.",
            color = GvColors.TextMuted,
            style = MaterialTheme.typography.labelSmall,
        )

        if (rows.isNotEmpty()) {
            Column {
                rows.take(limit).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = spacing.xxs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                    ) {
                        Text(
                            LocalDate.parse(row.lift.lifted_on).format(DAY_FORMAT),
                            color = GvColors.Text,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(formatKg(row.lift.weight_kg), fontFamily = FontFamily.Monospace, color = GvColors.Text)
                        Text(
                            formatDelta(row.delta),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall,
                            color = when (row.delta?.signum()) {
                                1 -> GvColors.Success
                                -1 -> GvColors.Danger
                                else -> GvColors.TextMuted
                            },
                            modifier = Modifier.padding(start = spacing.xs),
                        )
                        IconButton(onClick = { onDeleteLift(row.lift.id) }, enabled = !saving) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = GvColors.TextMuted)
                        }
                    }
                }
                if (rows.size > limit) {
                    com.gv.app.ui.common.ShowMore(rows.size - limit) { limit += 10 }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(GvColors.Bg)
                .clickable { editing = !editing }
                .padding(horizontal = spacing.lg, vertical = spacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Edit exercise", color = GvColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
            Text(if (editing) "−" else "+", color = GvColors.TextMuted, fontWeight = FontWeight.SemiBold)
        }
        if (editing) {
            ExerciseFields(
                initial = exercise,
                saving = saving,
                saveLabel = "Save",
                onSave = onSave,
                onDelete = onDelete,
            )
        }
    }
}

@Composable
private fun ExerciseFields(
    initial: Exercise?,
    saving: Boolean,
    saveLabel: String,
    onSave: (String, String, String) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val spacing = LocalSpacing.current
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var reps by remember(initial?.id) { mutableStateOf(initial?.reps ?: "") }
    var notes by remember(initial?.id) { mutableStateOf(initial?.notes ?: "") }
    var nameError by remember { mutableStateOf(false) }

    GvTextField(label = "Name", value = name, onValueChange = { name = it.take(100); nameError = false }, error = nameError)
    GvTextField(label = "Repetitions (e.g. 3 × 12)", value = reps, onValueChange = { reps = it.take(50) })
    GvTextField(label = "Notes", value = notes, onValueChange = { notes = it.take(300) }, singleLine = false)
    Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
        if (onDelete != null) {
            SmallButton("Delete", onDelete, Modifier.weight(1f), enabled = !saving, color = GvColors.Danger)
        }
        SmallButton(
            label = saveLabel,
            enabled = !saving,
            modifier = Modifier.weight(1f),
            onClick = {
                if (name.isBlank()) nameError = true else onSave(name.trim(), reps.trim(), notes.trim())
            },
        )
    }
}

@Composable
fun ExerciseFormSheet(
    routine: String,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, reps: String, notes: String) -> Unit,
) {
    FitnessSheet(title = "New exercise", onDismiss = onDismiss) {
        val info = ROUTINE_INFO[routine]
        if (info != null) {
            Text("${info.title} · ${info.focus}", color = GvColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
        }
        ExerciseFields(initial = null, saving = saving, saveLabel = "Add", onSave = onSave)
    }
}

// ---------- The chart ----------

/**
 * Weight lifted over time: a line over the lifts in date order, with the range on the left and
 * the first and last day underneath. Drawn by hand like the web's chart.
 */
@Composable
private fun LiftChart(lifts: List<Lift>) {
    val spacing = LocalSpacing.current
    val points = lifts.sortedWith(compareBy({ it.lifted_on }, { it.id }))
        .mapNotNull { l -> l.weight_kg.toFloatOrNull()?.let { LocalDate.parse(l.lifted_on) to it } }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(GvColors.Bg)
            .border(1.dp, GvColors.BorderLight, shape)
            .padding(spacing.lg),
    ) {
        if (points.isEmpty()) {
            Text(
                "No weight logged yet.",
                color = GvColors.TextMuted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.Center).padding(vertical = spacing.xxl),
            )
            return@Box
        }
        val minKg = points.minOf { it.second }
        val maxKg = points.maxOf { it.second }
        val lo = if (minKg == maxKg) minKg - 1f else minKg
        val hi = if (minKg == maxKg) maxKg + 1f else maxKg
        val first = points.first().first.toEpochDay()
        val last = points.last().first.toEpochDay()
        val span = (last - first).coerceAtLeast(1).toFloat()

        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Row {
                Column(
                    modifier = Modifier.height(140.dp).padding(end = spacing.md),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    AxisLabel(formatKg(BigDecimal(maxKg.toDouble()).toPlainString()))
                    AxisLabel(formatKg(BigDecimal(minKg.toDouble()).toPlainString()))
                }
                val line = GvColors.Primary
                val grid = GvColors.BorderLight
                Canvas(modifier = Modifier.weight(1f).height(140.dp)) {
                    val pad = 6.dp.toPx()
                    val w = size.width - pad * 2
                    val h = size.height - pad * 2
                    fun at(day: LocalDate, kg: Float) = Offset(
                        x = pad + if (points.size == 1) w / 2 else (day.toEpochDay() - first) / span * w,
                        y = pad + h - (kg - lo) / (hi - lo) * h,
                    )
                    drawLine(grid, Offset(0f, pad), Offset(size.width, pad), strokeWidth = 1f)
                    drawLine(grid, Offset(0f, pad + h), Offset(size.width, pad + h), strokeWidth = 1f)
                    val offsets = points.map { at(it.first, it.second) }
                    if (offsets.size > 1) {
                        val path = Path().apply {
                            moveTo(offsets.first().x, offsets.first().y)
                            offsets.drop(1).forEach { lineTo(it.x, it.y) }
                        }
                        val fill = Path().apply {
                            addPath(path)
                            lineTo(offsets.last().x, pad + h)
                            lineTo(offsets.first().x, pad + h)
                            close()
                        }
                        drawPath(
                            fill,
                            Brush.verticalGradient(listOf(line.copy(alpha = 0.25f), line.copy(alpha = 0f))),
                        )
                        drawPath(path, line, style = Stroke(width = 2.dp.toPx()))
                    }
                    offsets.forEach { drawCircle(line, radius = 3.dp.toPx(), center = it) }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                AxisLabel(points.first().first.format(SHORT_DAY))
                if (points.size > 1) AxisLabel(points.last().first.format(SHORT_DAY))
            }
        }
    }
}

@Composable
private fun AxisLabel(text: String) {
    Text(text, color = GvColors.TextMuted, style = MaterialTheme.typography.labelSmall)
}

// ---------- Body weight and sessions ----------

@Composable
fun BodyWeightSheet(
    last: String?,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (day: String, kg: String) -> Unit,
) {
    var day by remember { mutableStateOf(LocalDate.now()) }
    var kgText by remember { mutableStateOf(last?.let { formatKg(it).removeSuffix(" kg") } ?: "") }
    var kgError by remember { mutableStateOf(false) }

    FitnessSheet(title = "Log weight", onDismiss = onDismiss) {
        DayField(day) { day = it }
        KgField(kgText, { kgText = it; kgError = false }, kgError, Modifier.fillMaxWidth())
        Text(
            "A second entry on the same day replaces the first.",
            color = GvColors.TextMuted,
            style = MaterialTheme.typography.labelSmall,
        )
        SmallButton(
            label = "Save",
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val kg = parseKg(kgText, MIN_BODY, MAX_BODY)
                if (kg == null) kgError = true else onSave(day.toString(), kg)
            },
        )
    }
}

@Composable
fun SessionSheet(
    initialRoutine: String,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (day: String, routine: String, comment: String) -> Unit,
) {
    val spacing = LocalSpacing.current
    var day by remember { mutableStateOf(LocalDate.now()) }
    var routine by remember { mutableStateOf(initialRoutine) }
    var comment by remember { mutableStateOf("") }

    FitnessSheet(title = "Log session", onDismiss = onDismiss) {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            ROUTINES.forEach { id -> FilterChip(id, routine == id) { routine = id } }
        }
        ROUTINE_INFO[routine]?.let {
            Text(it.focus, color = GvColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
        }
        DayField(day) { day = it }
        GvTextField(label = "Comment (optional)", value = comment, onValueChange = { comment = it.take(500) })
        SmallButton(
            label = "Save",
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
            onClick = { onSave(day.toString(), routine, comment.trim()) },
        )
    }
}

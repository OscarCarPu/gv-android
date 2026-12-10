package com.gv.app.ui.fitness

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gv.app.domain.model.Exercise
import com.gv.app.domain.model.FitnessOverview
import com.gv.app.ui.common.FilterChip
import com.gv.app.ui.common.SmallButton
import com.gv.app.ui.money.KpiTile
import com.gv.app.ui.money.TileTone
import com.gv.app.ui.theme.GvColors
import com.gv.app.ui.theme.LocalSpacing

private sealed class FitnessSheet {
    data class OpenExercise(val id: Int) : FitnessSheet()
    data object NewExercise : FitnessSheet()
    data object BodyWeight : FitnessSheet()
    data object Session : FitnessSheet()
}

/**
 * The Fitness tab, built for the gym: the day's exercises with the last weight on each, and a
 * sheet per exercise to log what was lifted and see how it has gone. Session and body weight
 * logging sit in the header; the web's weight and compliance charts are not here.
 */
@Composable
fun FitnessScreen(vm: FitnessViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val routine by vm.routine.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var sheet by remember { mutableStateOf<FitnessSheet?>(null) }

    LaunchedEffect(vm) { vm.toast.collect { snackbar.showSnackbar(it) } }

    Box(modifier = Modifier.fillMaxSize().background(GvColors.Bg)) {
        when (val s = state) {
            is FitnessUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = GvColors.Primary)
            }
            is FitnessUiState.Error -> Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(s.message, color = GvColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = vm::refresh) { Text("Retry", color = GvColors.Primary) }
            }
            is FitnessUiState.Loaded -> {
                val current = routine ?: s.overview.workouts.next_routine
                FitnessContent(
                    overview = s.overview,
                    routine = current,
                    onRoutine = vm::selectRoutine,
                    onExercise = { sheet = FitnessSheet.OpenExercise(it.id) },
                    onNewExercise = { sheet = FitnessSheet.NewExercise },
                    onBodyWeight = { sheet = FitnessSheet.BodyWeight },
                    onSession = { sheet = FitnessSheet.Session },
                )

                when (val open = sheet) {
                    is FitnessSheet.OpenExercise -> {
                        val exercise = s.overview.exercises.firstOrNull { it.id == open.id }
                        if (exercise == null) {
                            sheet = null
                        } else {
                            ExerciseSheet(
                                exercise = exercise,
                                saving = saving,
                                onDismiss = { sheet = null },
                                onLog = { day, kg -> vm.addLift(exercise.id, day, kg) },
                                onDeleteLift = vm::deleteLift,
                                onSave = { name, reps, notes ->
                                    vm.updateExercise(exercise.id, name, reps, notes) {}
                                },
                                onDelete = { vm.deleteExercise(exercise.id) { sheet = null } },
                            )
                        }
                    }
                    FitnessSheet.NewExercise -> ExerciseFormSheet(
                        routine = current,
                        saving = saving,
                        onDismiss = { sheet = null },
                        onSave = { name, reps, notes ->
                            vm.addExercise(current, name, reps, notes) { sheet = null }
                        },
                    )
                    FitnessSheet.BodyWeight -> BodyWeightSheet(
                        last = s.overview.weight.current_kg,
                        saving = saving,
                        onDismiss = { sheet = null },
                        onSave = { day, kg -> vm.addBodyWeight(day, kg) { sheet = null } },
                    )
                    FitnessSheet.Session -> SessionSheet(
                        initialRoutine = current,
                        saving = saving,
                        onDismiss = { sheet = null },
                        onSave = { day, r, comment -> vm.logSession(day, r, comment) { sheet = null } },
                    )
                    null -> Unit
                }
            }
        }

        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter)) { data ->
            Snackbar(snackbarData = data, containerColor = GvColors.Surface, contentColor = GvColors.Text)
        }
    }
}

@Composable
private fun FitnessContent(
    overview: FitnessOverview,
    routine: String,
    onRoutine: (String) -> Unit,
    onExercise: (Exercise) -> Unit,
    onNewExercise: () -> Unit,
    onBodyWeight: () -> Unit,
    onSession: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val exercises = exercisesOf(overview.exercises, routine)
    val info = ROUTINE_INFO[routine]
    var showSession by rememberSaveable { mutableStateOf(false) }
    var showProgression by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                KpiTile(
                    title = "Weight",
                    value = formatKg(overview.weight.current_kg),
                    tone = TileTone.NEUTRAL,
                    modifier = Modifier.weight(1f),
                    sub = listOf("goal ${formatKg(overview.weight.goal_kg)}"),
                )
                KpiTile(
                    title = "This week",
                    value = "${overview.workouts.this_week}/${overview.weekly_target}",
                    tone = if (overview.workouts.this_week >= overview.weekly_target) TileTone.POS else TileTone.NEUTRAL,
                    modifier = Modifier.weight(1f),
                    sub = listOf("${overview.workouts.total} total"),
                )
                KpiTile(
                    title = "Streak",
                    value = "${overview.workouts.streak_weeks} wk",
                    tone = TileTone.NEUTRAL,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                SmallButton("Log session", onSession, Modifier.weight(1f))
                SmallButton("+ Weight", onBodyWeight, Modifier.weight(1f), color = GvColors.Surface)
            }
        }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = spacing.md),
            ) {
                ROUTINES.forEach { id ->
                    val next = id == overview.workouts.next_routine
                    FilterChip(label = if (next) "$id · next" else id, active = id == routine) { onRoutine(id) }
                }
            }
        }
        item {
            Text(
                text = if (info != null) "${info.title} · ${info.focus}" else routine,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = GvColors.Text,
                modifier = Modifier.padding(top = spacing.xs),
            )
        }
        item { Fold(SESSION_TITLE, showSession) { showSession = !showSession } }
        if (showSession) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs), modifier = Modifier.padding(horizontal = spacing.md)) {
                    SESSION_STEPS.forEachIndexed { i, step -> PlainLine("${i + 1}. $step") }
                    PlainLine(OPTIONAL_DAY, muted = true)
                }
            }
        }
        exerciseItems(exercises, onExercise)
        if (exercises.isEmpty()) {
            item { PlainLine("No exercises in this routine.", muted = true) }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(GvColors.BgLight)
                    .clickable(onClick = onNewExercise)
                    .padding(spacing.lg),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Icon(Icons.Filled.Add, null, tint = GvColors.TextMuted, modifier = Modifier.size(16.dp))
                Text(" Exercise", color = GvColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item { SectionLabel("Cardio (25 min)") }
        item {
            PlainLine(
                "Cinta inclinada, bici o elíptica, a un ritmo en el que puedas hablar con frases cortas.",
                muted = true,
            )
        }
        item { SectionLabel(STRETCHES_TITLE) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                STRETCHES.forEach { PlainLine("• $it") }
            }
        }
        item { Fold(PROGRESSION_TITLE, showProgression) { showProgression = !showProgression } }
        if (showProgression) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs), modifier = Modifier.padding(horizontal = spacing.md)) {
                    PROGRESSION.forEach { PlainLine(it, muted = true) }
                }
            }
        }
        item { Box(Modifier.padding(bottom = 64.dp)) }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.exerciseItems(
    exercises: List<Exercise>,
    onExercise: (Exercise) -> Unit,
) {
    items(exercises.size, key = { exercises[it].id }) { i ->
        ExerciseRow(index = i + 1, exercise = exercises[i], onClick = { onExercise(exercises[i]) })
    }
}

@Composable
private fun ExerciseRow(index: Int, exercise: Exercise, onClick: () -> Unit) {
    val spacing = LocalSpacing.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(GvColors.BgLight)
            .border(1.dp, GvColors.BorderLight, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = spacing.lg, vertical = spacing.mdx),
        horizontalArrangement = Arrangement.spacedBy(spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(GvColors.Primary.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Text("$index", color = GvColors.Primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(exercise.name, color = GvColors.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (exercise.reps.isNotEmpty()) {
                Text(
                    exercise.reps,
                    color = GvColors.Primary,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        val last = exercise.last_kg
        Text(
            text = if (last == null) "+ kg" else formatKg(last),
            color = if (last == null) GvColors.TextMuted else GvColors.Primary,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (last == null) FontWeight.Normal else FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (last == null) GvColors.Bg else GvColors.Primary.copy(alpha = 0.15f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun Fold(title: String, open: Boolean, onToggle: () -> Unit) {
    val spacing = LocalSpacing.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(GvColors.BgLight)
            .clickable(onClick = onToggle)
            .padding(horizontal = spacing.lg, vertical = spacing.md),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, color = GvColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
        Text(if (open) "−" else "+", color = GvColors.TextMuted, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        color = GvColors.TextMuted,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = LocalSpacing.current.md),
    )
}

@Composable
internal fun PlainLine(text: String, muted: Boolean = false) {
    Text(
        text,
        color = if (muted) GvColors.TextMuted else GvColors.Text,
        style = MaterialTheme.typography.bodyMedium,
    )
}

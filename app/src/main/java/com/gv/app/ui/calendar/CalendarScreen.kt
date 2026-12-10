package com.gv.app.ui.calendar

import androidx.compose.foundation.shape.CircleShape
import com.gv.app.domain.model.CalendarEvent
import com.gv.app.domain.model.PlanBlockResponse
import com.gv.app.ui.tasks.PlanBlockSheet
import com.gv.app.ui.common.SmallButton
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gv.app.ui.theme.GvColors
import com.gv.app.ui.theme.LocalSpacing
import java.time.LocalDate

/**
 * Calendar tab: events and plan blocks.
 *
 * Month shows a dot grid with the selected day's agenda beneath it; week and day share one time
 * grid. The source chips choose events, plan blocks or both (an event with a plan shows once).
 */
@Composable
fun CalendarScreen(vm: CalendarViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var sheet by remember { mutableStateOf<CalendarSheet?>(null) }

    LaunchedEffect(vm) { vm.toast.collect { snackbar.showSnackbar(it) } }

    // Coming back to the tab re-reads the range, which covers whatever changed elsewhere.
    LifecycleResumeEffect(vm) {
        vm.refresh()
        onPauseOrDispose { }
    }

    Box(Modifier.fillMaxSize().background(GvColors.Bg)) {
        Column(Modifier.fillMaxSize()) {
            CalendarHeader(
                state = state,
                vm = vm,
                onOpenPanel = { sheet = CalendarSheet.Panel },
                onNewEvent = { sheet = CalendarSheet.Event(EventSheetTarget.New(state.anchor, null)) },
            )

            if (state.loading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = GvColors.Primary,
                    trackColor = Color.Transparent,
                )
            }
            state.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelMedium,
                    color = GvColors.Danger,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GvColors.Danger.copy(alpha = 0.12f))
                        .padding(horizontal = LocalSpacing.current.xl, vertical = LocalSpacing.current.sm),
                )
            }

            Box(Modifier.weight(1f)) {
                when (state.mode) {
                    CalendarViewMode.MONTH -> MonthView(
                        state = state,
                        onSelectDay = vm::openDayInMonth,
                        onOpenDay = vm::openDay,
                        onItemClick = { item -> sheet = sheetFor(item) },
                    )

                    CalendarViewMode.WEEK, CalendarViewMode.DAY -> TimeGridView(
                        state = state,
                        onItemClick = { item -> sheet = sheetFor(item) },
                        onCreateAt = { day, hour ->
                            sheet = CalendarSheet.Event(EventSheetTarget.New(day, hour))
                        },
                        onOpenDay = vm::openDay,
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter),
        ) { data ->
            Snackbar(snackbarData = data, containerColor = GvColors.Surface, contentColor = GvColors.Text)
        }
    }

    when (val open = sheet) {
        is CalendarSheet.Panel -> CalendarsSheet(freeBusy = state.freeBusy, onDismiss = { sheet = null })

        is CalendarSheet.Event -> {
            val event = (open.target as? EventSheetTarget.Existing)?.event
            val linked = event?.let(state::linkedTo)
            EventSheet(
                target = open.target,
                vm = vm,
                linked = linked,
                candidates = if (event != null && linked == null) state.candidatesFor(event) else emptyList(),
                onPlan = { sheet = CalendarSheet.EventPlan(it, state.linkedTo(it)) },
                onDismiss = { sheet = null },
            )
        }

        is CalendarSheet.EventPlan -> EventPlanSheet(
            event = open.event,
            block = open.block,
            vm = vm,
            onDismiss = { sheet = null },
        )

        is CalendarSheet.Block -> PlanBlockSheet(
            block = open.block,
            date = state.anchor,
            writes = vm,
            loadTasks = vm::pickerTasks,
            onDismiss = { sheet = null },
        )

        null -> Unit
    }
}

private sealed interface CalendarSheet {
    data object Panel : CalendarSheet
    data class Event(val target: EventSheetTarget) : CalendarSheet
    /** The event's plan: create one, or edit [block], the one linked to it. */
    data class EventPlan(val event: CalendarEvent, val block: PlanBlockResponse?) : CalendarSheet
    /** A plan block with no event: the same block editor as Tasks. */
    data class Block(val block: PlanBlockResponse) : CalendarSheet
}

/** An item opens its event when it has one (a plan block linked to an event opens the event,
 *  as on the web), otherwise its plan block. */
private fun sheetFor(item: AgendaItem): CalendarSheet? =
    item.event?.let { CalendarSheet.Event(EventSheetTarget.Existing(it)) }
        ?: item.block?.let { CalendarSheet.Block(it) }

@Composable
private fun CalendarHeader(
    state: CalendarUiState,
    vm: CalendarViewModel,
    onOpenPanel: () -> Unit,
    onNewEvent: () -> Unit,
) {
    val spacing = LocalSpacing.current
    Column(Modifier.fillMaxWidth().background(GvColors.BgLight)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.md, vertical = spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { vm.shift(-1) }) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Previous",
                    tint = GvColors.TextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = state.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = GvColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { vm.shift(1) }) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Next",
                    tint = GvColors.TextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            SmallButton("New", onNewEvent, icon = Icons.Filled.Add)
            IconButton(onClick = onOpenPanel) {
                Icon(
                    Icons.Outlined.Tune,
                    contentDescription = "Free time",
                    tint = GvColors.TextMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.lg)
                .padding(bottom = spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            CalendarSource.entries.forEach { source ->
                ModeChip(
                    label = source.label,
                    active = source == state.source,
                    onClick = { vm.setSource(source) },
                    modifier = Modifier.weight(1f),
                    dots = when (source) {
                        CalendarSource.EVENTS -> listOf(kindColor(ItemKind.EVENT))
                        CalendarSource.PLANS -> listOf(kindColor(ItemKind.PLAN))
                        CalendarSource.BOTH -> listOf(kindColor(ItemKind.EVENT), kindColor(ItemKind.PLAN))
                    },
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.lg)
                .padding(bottom = spacing.md),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CalendarViewMode.entries.forEach { mode ->
                ModeChip(
                    label = mode.label,
                    active = mode == state.mode,
                    onClick = { vm.setMode(mode) },
                    modifier = Modifier.weight(1f),
                )
            }
            ModeChip(
                label = "Today",
                active = false,
                enabled = !state.isCurrentPeriod || state.anchor != LocalDate.now(),
                onClick = vm::goToday,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Colour dots before the label: the legend for what the chip shows. */
    dots: List<Color> = emptyList(),
) {
    val spacing = LocalSpacing.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) GvColors.Primary.copy(alpha = 0.18f) else Color.Transparent)
            .border(
                1.dp,
                if (active) GvColors.Primary else GvColors.BorderLight,
                RoundedCornerShape(8.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = spacing.md),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        dots.forEach { c ->
            Box(Modifier.padding(end = 4.dp).size(7.dp).clip(CircleShape).background(c))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = when {
                active -> GvColors.Primary
                enabled -> GvColors.TextMuted
                else -> GvColors.TextMuted.copy(alpha = 0.4f)
            },
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

package com.gv.app.ui.calendar

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gv.app.ui.theme.GvColors
import com.gv.app.ui.theme.LocalSpacing
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

private val WeekdayLabel = DateTimeFormatter.ofPattern("EEE", Locale.UK)
private val DayNumberLabel = DateTimeFormatter.ofPattern("d", Locale.UK)
private val AgendaDayLabel = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)

/** One hour of the time grid. Tall enough that a 30-minute meeting is still a readable box. */
private val HourHeight = 56.dp

/** How many colour dots a month cell shows before it stops adding them. */
private const val MaxDots = 4

/**
 * A plan block linked to an event: a calendar mark, or a warning when its hours have drifted
 * from the event's (gv-web's `cal-planned` / `drift`).
 */
@Composable
private fun LinkMarker(drift: Boolean, modifier: Modifier, tint: Color = if (drift) GvColors.Warning else GvColors.TextMuted) {
    Icon(
        imageVector = if (drift) Icons.Outlined.ErrorOutline else Icons.Filled.Event,
        contentDescription = if (drift) "Hours differ from the event" else "Linked to an event",
        tint = tint,
        modifier = modifier,
    )
}

/**
 * Events in blue, plan blocks in teal, so a day holding both reads at a glance. The source chips
 * carry the same two colours as their legend.
 */
internal fun kindColor(kind: ItemKind): Color = when (kind) {
    ItemKind.EVENT -> GvColors.Primary
    ItemKind.PLAN -> GvColors.Continuous
}

private fun itemColor(item: AgendaItem): Color = kindColor(item.kind)

// -------------------------------------------------------------------------------------------
// Month
// -------------------------------------------------------------------------------------------

/**
 * Month grid plus the selected day's agenda underneath.
 *
 * The grid carries colour dots rather than the text chips gv-web shows: a phone column is about
 * fifty points wide, where a title is clipped to two letters and reads as noise. The day list
 * below is where the detail goes, which also means a month is one tap from any day's plan instead
 * of a drill-in and a way back.
 */
@Composable
fun MonthView(
    state: CalendarUiState,
    onSelectDay: (LocalDate) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onItemClick: (AgendaItem) -> Unit,
) {
    val spacing = LocalSpacing.current
    val today = remember { LocalDate.now() }

    // Placing an event means parsing its instants, and a month grid asks 42 times. Bucketing
    // once per (events, days) keeps a tick of the clock or a scroll from re-parsing the month.
    val byDay = remember(state.items, state.days) {
        state.days.associateWith { day -> itemsOn(state.items, day) }
    }

    // One scrolling list: the grid scrolls away under the day's items, so a busy day gets the
    // whole screen instead of the quarter left under a fixed month.
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = spacing.huge)) {
        item(key = "weekdays") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.xs, vertical = spacing.xs),
            ) {
                state.days.take(7).forEach { day ->
                    Text(
                        text = day.format(WeekdayLabel),
                        style = MaterialTheme.typography.labelSmall,
                        color = GvColors.TextMuted,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }

        state.days.chunked(7).forEachIndexed { index, week ->
            item(key = "week-$index") {
                // Sized to its tallest cell, so a cell's fillMaxHeight() cannot take the screen.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.xs)
                        .height(IntrinsicSize.Min)
                        .heightIn(min = 52.dp),
                ) {
                    week.forEach { day ->
                        MonthCell(
                            day = day,
                            items = byDay[day].orEmpty(),
                            inMonth = day.month == state.anchor.month,
                            isToday = day == today,
                            isSelected = day == state.anchor,
                            onClick = { onSelectDay(day) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        item(key = "gap") { Spacer(Modifier.height(spacing.md)) }
        dayAgenda(
            day = state.anchor,
            ofDay = byDay[state.anchor] ?: itemsOn(state.items, state.anchor),
            onOpenDay = onOpenDay,
            onItemClick = onItemClick,
        )
    }
}

@Composable
private fun MonthCell(
    day: LocalDate,
    items: List<AgendaItem>,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxHeight()
            .padding(1.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) GvColors.Primary.copy(alpha = 0.14f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (isSelected) GvColors.Primary else Color.Transparent,
                shape = RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (isToday) GvColors.Primary else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = day.format(DayNumberLabel),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isToday -> Color.White
                    inMonth -> GvColors.Text
                    // Leading and trailing days stay visible but recede: they belong to the
                    // weeks the grid has to draw, not to the month being read.
                    else -> GvColors.TextMuted.copy(alpha = 0.5f)
                },
            )
        }
        Spacer(Modifier.height(spacing.xxs))
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.take(MaxDots).forEach { item ->
                Box(
                    Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(itemColor(item)),
                )
            }
            if (items.size > MaxDots) {
                Text(
                    text = "+",
                    style = MaterialTheme.typography.labelSmall,
                    color = GvColors.TextMuted,
                )
            }
        }
    }
}

/** The selected day's items as a list: the readable half of the month view. */
private fun LazyListScope.dayAgenda(
    day: LocalDate,
    ofDay: List<AgendaItem>,
    onOpenDay: (LocalDate) -> Unit,
    onItemClick: (AgendaItem) -> Unit,
) {
    item(key = "agenda-head") {
        val spacing = LocalSpacing.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenDay(day) }
                .padding(horizontal = spacing.xl, vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = day.format(AgendaDayLabel), style = MaterialTheme.typography.labelLarge, color = GvColors.Text)
            Text(text = "Open day", style = MaterialTheme.typography.labelSmall, color = GvColors.Primary)
        }
    }
    if (ofDay.isEmpty()) {
        item(key = "agenda-empty") {
            val spacing = LocalSpacing.current
            Text(
                text = "Nothing scheduled",
                style = MaterialTheme.typography.bodyMedium,
                color = GvColors.TextMuted,
                modifier = Modifier.padding(horizontal = spacing.xl, vertical = spacing.lg),
            )
        }
    } else {
        items(ofDay, key = { it.key }) { item ->
            val spacing = LocalSpacing.current
            Box(Modifier.padding(horizontal = spacing.xl, vertical = spacing.xs)) {
                AgendaRow(item = item, onClick = { onItemClick(item) })
            }
        }
    }
}

@Composable
private fun AgendaRow(item: AgendaItem, onClick: () -> Unit) {
    val spacing = LocalSpacing.current
    val color = itemColor(item)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(GvColors.BgLight)
            .border(1.dp, GvColors.BorderLight, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title.ifBlank { "(no title)" },
                style = MaterialTheme.typography.bodyLarge,
                color = GvColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    whenLabel(item),
                    if (item.kind == ItemKind.PLAN) "plan" else null,
                    if (item.drift) "hours differ from the event" else null,
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = GvColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (item.planned) {
            Text("✓", style = MaterialTheme.typography.labelMedium, color = GvColors.Success)
        } else if (item.kind == ItemKind.PLAN && item.event != null) {
            LinkMarker(item.drift, Modifier.size(16.dp))
        }
    }
}

// -------------------------------------------------------------------------------------------
// Week / Day
// -------------------------------------------------------------------------------------------

/**
 * The time grid, serving both week and day: a day is the same grid with one column.
 *
 * Opens on the working part of the day — an hour before the first event, or 08:00 when the day is
 * empty — because midnight is almost never what anyone came to look at.
 */
@Composable
fun TimeGridView(
    state: CalendarUiState,
    onItemClick: (AgendaItem) -> Unit,
    onCreateAt: (LocalDate, Int) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
) {
    val spacing = LocalSpacing.current
    val today = remember { LocalDate.now() }
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val compact = state.days.size > 1

    // Re-ticks so the "now" line moves; a line frozen where the screen opened is worse than none.
    val now by produceState(initialValue = LocalTime.now()) {
        while (true) {
            value = LocalTime.now()
            delay(30_000)
        }
    }

    // Same reason as the month grid: laying out a day parses every event in it, and this
    // composable re-runs whenever the now-line ticks.
    val perDay = remember(state.items, state.days) {
        state.days.associateWith { day -> layoutDay(state.items, day) }
    }

    val firstHour = remember(state.items, state.days) {
        state.days
            .mapNotNull { day -> itemsOn(state.items, day).firstOrNull() }
            .mapNotNull { apiInstantToLocal(it.startsAt)?.hour }
            .minOrNull()
            ?.let { (it - 1).coerceAtLeast(0) }
            ?: 8
    }
    // Keyed on the range, not on firstHour: re-running when the events change would drag the
    // grid back to the top under the user's finger every time a refresh landed.
    LaunchedEffect(state.mode, state.days.firstOrNull()) {
        scroll.scrollTo(with(density) { (HourHeight * firstHour).roundToPx() })
    }

    Column(Modifier.fillMaxSize()) {
        // Sticky header: weekday labels, which must not scroll away with the hours.
        Row(
            Modifier
                .fillMaxWidth()
                .background(GvColors.BgLight)
                .padding(bottom = spacing.xs),
        ) {
            Spacer(Modifier.width(GutterWidth))
            state.days.forEach { day ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenDay(day) }
                        .padding(horizontal = 1.dp, vertical = spacing.xs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (compact) day.format(WeekdayLabel) else day.format(AgendaDayLabel),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (day == today) GvColors.Primary else GvColors.TextMuted,
                        maxLines = 1,
                    )
                    if (compact) {
                        Text(
                            text = day.format(DayNumberLabel),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal,
                            color = if (day == today) GvColors.Primary else GvColors.Text,
                        )
                    }
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scroll),
        ) {
            HourGutter()
            state.days.forEach { day ->
                DayColumn(
                    day = day,
                    layout = perDay[day] ?: DayLayout(emptyList(), 1),
                    now = now.takeIf { day == today },
                    onItemClick = onItemClick,
                    onCreateAt = onCreateAt,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private val GutterWidth = 44.dp

@Composable
private fun HourGutter() {
    Column(Modifier.width(GutterWidth)) {
        (0 until 24).forEach { hour ->
            Box(Modifier.height(HourHeight).fillMaxWidth()) {
                Text(
                    text = "%02d:00".format(hour),
                    style = MaterialTheme.typography.labelSmall,
                    color = GvColors.TextMuted,
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun DayColumn(
    day: LocalDate,
    layout: DayLayout,
    now: LocalTime?,
    onItemClick: (AgendaItem) -> Unit,
    onCreateAt: (LocalDate, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .height(HourHeight * 24)
            .border(width = 0.5.dp, color = GvColors.Border),
    ) {
        val columnWidth = maxWidth

        // Hour slots first, so they sit under the events and a tap on empty space creates one
        // at the hour it landed on.
        Column {
            (0 until 24).forEach { hour ->
                Box(
                    Modifier
                        .height(HourHeight)
                        .fillMaxWidth()
                        .clickable { onCreateAt(day, hour) },
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(GvColors.Border),
                    )
                }
            }
        }

        if (now != null) {
            val top = HourHeight * ((now.hour * 60 + now.minute) / 60f)
            Box(
                Modifier
                    .offset(y = top)
                    .fillMaxWidth()
                    .height(1.5.dp)
                    .background(GvColors.Danger),
            )
        }

        layout.boxes.forEach { box ->
            val laneWidth = columnWidth / layout.lanes
            EventBoxCard(
                box = box,
                width = laneWidth,
                offsetX = laneWidth * box.lane,
                onClick = { onItemClick(box.item) },
            )
        }
    }
}

@Composable
private fun EventBoxCard(
    box: ItemBox,
    width: Dp,
    offsetX: Dp,
    onClick: () -> Unit,
) {
    val color = itemColor(box.item)
    val ink = Color.White
    val top = HourHeight * (box.topMinutes / 60f)
    val height = HourHeight * (box.heightMinutes / 60f)
    Column(
        modifier = Modifier
            .offset(x = offsetX, y = top)
            .width(width)
            .height(height)
            .padding(horizontal = 1.dp, vertical = 0.5.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(color)
            .clickable(onClick = onClick)
            .padding(horizontal = 3.dp, vertical = 2.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (box.item.kind == ItemKind.PLAN && box.item.event != null) {
                LinkMarker(box.item.drift, Modifier.size(12.dp).padding(top = 1.dp), tint = if (box.item.drift) GvColors.Warning else ink)
            }
            Text(
                text = box.item.title.ifBlank { "(no title)" },
                style = MaterialTheme.typography.labelSmall,
                color = ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium,
            )
        }
        // Only worth the line when the box is tall enough to show it without clipping.
        if (box.heightMinutes >= 45) {
            Text(
                text = eventTimeLabel(box.item.startsAt),
                style = MaterialTheme.typography.labelSmall,
                color = ink.copy(alpha = 0.85f),
                maxLines = 1,
            )
        }
    }
}

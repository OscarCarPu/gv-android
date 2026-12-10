package com.gv.app.ui.common

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerColors
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gv.app.ui.theme.GvColors
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/*
 * The app's date and time pickers, in one place so they all look and behave alike: the palette's
 * colours rather than Material's default purple, typed time entry first (four taps on a dial is
 * slow for "10:30"; the dial is one tap away), and English with Monday first whatever the phone's
 * language, since the rest of the app is English.
 */

/** The app's language for pickers: English, weeks starting on Monday. */
private val PickerLocale: Locale = Locale.UK

/**
 * Pickers in the app's language. Applied *inside* each dialog's content: a dialog is its own
 * window, whose ComposeView provides the phone's configuration afresh, so an override around the
 * dialog never reaches the picker. The context is swapped too, for Material's own strings
 * ("Hour", "Minute").
 */
@Composable
private fun WithPickerLocale(content: @Composable () -> Unit) {
    val base = LocalConfiguration.current
    val context = LocalContext.current
    val config = remember(base) { Configuration(base).apply { setLocale(PickerLocale) } }
    val localized = remember(context, config) { context.createConfigurationContext(config) }
    CompositionLocalProvider(
        LocalConfiguration provides config,
        LocalContext provides localized,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun gvTimePickerColors(): TimePickerColors = TimePickerDefaults.colors(
    clockDialColor = GvColors.Bg,
    clockDialSelectedContentColor = GvColors.Text,
    clockDialUnselectedContentColor = GvColors.TextMuted,
    selectorColor = GvColors.Primary,
    containerColor = GvColors.BgLight,
    periodSelectorBorderColor = GvColors.BorderLight,
    timeSelectorSelectedContainerColor = GvColors.Primary.copy(alpha = 0.25f),
    timeSelectorUnselectedContainerColor = GvColors.Bg,
    timeSelectorSelectedContentColor = GvColors.Text,
    timeSelectorUnselectedContentColor = GvColors.TextMuted,
)

/** A time picker dialog: typed hours and minutes, with a toggle to the dial. 24-hour. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GvTimePickerDialog(
    title: String,
    initial: LocalTime,
    onConfirm: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    var dial by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GvColors.BgLight,
        title = { Text(title, color = GvColors.Text) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                WithPickerLocale {
                    if (dial) {
                        TimePicker(state = state, colors = gvTimePickerColors())
                    } else {
                        TimeInput(state = state, colors = gvTimePickerColors())
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) {
                Text("OK", color = GvColors.Primary)
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                IconButton(onClick = { dial = !dial }) {
                    Icon(
                        if (dial) Icons.Filled.Keyboard else Icons.Filled.Schedule,
                        contentDescription = if (dial) "Type the time" else "Use the dial",
                        tint = GvColors.TextMuted,
                    )
                }
                TextButton(onClick = onDismiss) { Text("Cancel", color = GvColors.TextMuted) }
            }
        },
    )
}

/**
 * A date picker dialog in the app's colours and language. [initial] is preselected (today when
 * null); dates cross the picker as UTC midnights (see `DatePickerDates.kt`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GvDatePickerDialog(
    initial: LocalDate?,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    confirmLabel: String = "OK",
) {
    WithPickerLocale {
        val state = rememberDatePickerState(initialSelectedDateMillis = (initial ?: LocalDate.now()).toPickerMillis())
        val colors = DatePickerDefaults.colors(
            containerColor = GvColors.BgLight,
            titleContentColor = GvColors.TextMuted,
            headlineContentColor = GvColors.Text,
            weekdayContentColor = GvColors.TextMuted,
            dayContentColor = GvColors.Text,
            selectedDayContainerColor = GvColors.Primary,
            selectedDayContentColor = GvColors.Text,
            todayContentColor = GvColors.Primary,
            todayDateBorderColor = GvColors.Primary,
            selectedYearContainerColor = GvColors.Primary,
            navigationContentColor = GvColors.TextMuted,
        )
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = { state.selectedDateMillis?.let { onConfirm(pickerMillisToDate(it)) } ?: onDismiss() }) {
                    Text(confirmLabel, color = GvColors.Primary)
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = GvColors.TextMuted) } },
            colors = colors,
        ) {
            WithPickerLocale {
                DatePicker(
                    state = state,
                    colors = colors,
                    title = {
                        Text(
                            "Select date",
                            style = MaterialTheme.typography.labelLarge,
                            color = GvColors.TextMuted,
                            modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                        )
                    },
                )
            }
        }
    }
}

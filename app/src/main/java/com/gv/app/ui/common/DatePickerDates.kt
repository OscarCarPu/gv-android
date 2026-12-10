package com.gv.app.ui.common

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/*
 * Material's DatePicker reads and writes a date as the epoch millis of its **UTC** midnight.
 * Converting with the phone's zone instead is off by a day east of UTC (Spain: local midnight is
 * 23:00 UTC the day before), so the picker preselected yesterday and "OK" saved it. Every date
 * picker goes through these two.
 */

fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

fun pickerMillisToDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

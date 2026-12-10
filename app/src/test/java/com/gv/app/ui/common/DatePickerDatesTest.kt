package com.gv.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.TimeZone

/** The picker's dates are UTC midnights whatever the phone's zone; a local one is off by a day. */
class DatePickerDatesTest {

    @Test
    fun `a date round-trips in a zone east of UTC`() = inZone("Europe/Madrid") {
        val d = LocalDate.of(2026, 12, 11)
        assertEquals(1_796_947_200_000L, d.toPickerMillis()) // 2026-12-11T00:00Z
        assertEquals(d, pickerMillisToDate(d.toPickerMillis()))
    }

    @Test
    fun `a date round-trips in a zone west of UTC`() = inZone("America/New_York") {
        val d = LocalDate.of(2026, 12, 11)
        assertEquals(d, pickerMillisToDate(d.toPickerMillis()))
    }

    private fun inZone(id: String, block: () -> Unit) {
        val saved = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(id))
        try { block() } finally { TimeZone.setDefault(saved) }
    }
}

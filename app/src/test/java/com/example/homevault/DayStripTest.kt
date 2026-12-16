package com.example.homevault

import com.example.homevault.ui.planner.stripRange
import org.junit.Assert.assertEquals
import org.junit.Test

class DayStripTest {
    private val today = 20_000L

    @Test
    fun coversAMonthEitherSideOfToday() {
        val range = stripRange(today, today)
        assertEquals(today - 30, range.first)
        assertEquals(today + 30, range.last)
        assertEquals(61, range.count())
    }

    @Test
    fun stretchesToADayFurtherOut() {
        // A reminder can open a day beyond the month; the strip still shows it.
        assertEquals(today + 45, stripRange(today, today + 45).last)
        assertEquals(today - 40, stripRange(today, today - 40).first)
    }
}

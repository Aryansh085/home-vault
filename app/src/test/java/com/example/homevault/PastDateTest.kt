package com.example.homevault

import com.example.homevault.data.PAST_DATE_MESSAGE
import com.example.homevault.data.pastDateProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PastDateTest {
    private val today = 20_000L

    @Test
    fun newTasksOnlyFromToday() {
        assertNull(pastDateProblem(today, today, originalDay = null))
        assertNull(pastDateProblem(today + 5, today, originalDay = null))
        assertEquals(PAST_DATE_MESSAGE, pastDateProblem(today - 1, today, originalDay = null))
    }

    @Test
    fun aPastTaskCanBeEditedWhereItIsButNotMovedIntoThePast() {
        assertNull(pastDateProblem(today - 3, today, originalDay = today - 3))
        assertEquals("Can't move a task to a past date", pastDateProblem(today - 1, today, originalDay = today + 2))
        assertNull(pastDateProblem(today, today, originalDay = today - 3)) // moving it to today is fine
    }
}

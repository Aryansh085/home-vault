package com.example.homevault

import com.example.homevault.data.oldestTaskDayToDelete
import com.example.homevault.ui.planner.stripRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskCleanupTest {
    @Test
    fun deletesFromThirtyTwoDaysAgoAndKeepsEverythingTheStripShows() {
        val today = 20_000L
        assertEquals(today - 32, oldestTaskDayToDelete(today))
        // The strip reaches back 30 days; nothing it can show is deleted.
        assertTrue(stripRange(today, today).first > oldestTaskDayToDelete(today))
    }
}

package com.example.homevault

import com.example.homevault.data.REMIND_OFF
import com.example.homevault.data.Task
import com.example.homevault.data.alarmAt
import com.example.homevault.data.reminderDue
import com.example.homevault.data.startAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TaskReminderTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val day = LocalDate.of(2026, 12, 16)
    private fun at(h: Int, m: Int) = day.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private fun task(time: Int? = 10 * 60 + 30, remind: Int? = null) = Task(id = 1, title = "Call plumber", day = day.toEpochDay(), timeMinutes = time, remindMinutes = remind)

    @Test
    fun usesDefaultLead() {
        assertEquals(at(10, 30), task().startAt(zone))
        assertEquals(at(10, 20), task().alarmAt(10, now = at(9, 0), zone = zone))
    }

    @Test
    fun ownLeadOverridesDefault() {
        assertEquals(at(10, 0), task(remind = 30).alarmAt(10, now = at(9, 0), zone = zone))
        assertEquals(at(10, 30), task(remind = 0).alarmAt(10, now = at(9, 0), zone = zone))
    }

    @Test
    fun noReminderWithoutTimeOrWhenOffOrDone() {
        assertNull(task(time = null).alarmAt(10, at(9, 0), zone))
        assertNull(task(remind = REMIND_OFF).alarmAt(10, at(9, 0), zone))
        assertNull(task().copy(done = true).alarmAt(10, at(9, 0), zone))
    }

    @Test
    fun missedReminderFiresNowIfTaskNotStarted() {
        // Added at 10:25 for 10:30 with a 10-minute lead: remind straight away.
        assertEquals(at(10, 25), task().alarmAt(10, now = at(10, 25), zone = zone))
        // Task already started: too late to be useful.
        assertNull(task().alarmAt(10, now = at(10, 31), zone = zone))
    }

    @Test
    fun notRemindedTwice() {
        val reminded = task().copy(remindedFor = at(10, 20))
        assertNull(reminded.reminderDue(10, zone))
        // Moved later after the reminder: remind again for the new time.
        assertEquals(at(11, 50), reminded.copy(timeMinutes = 12 * 60).alarmAt(10, now = at(10, 25), zone = zone))
    }

    @Test
    fun snoozeWins() {
        val snoozed = task().copy(remindedFor = at(10, 20), snoozeUntil = at(10, 30))
        assertEquals(at(10, 30), snoozed.alarmAt(10, now = at(10, 21), zone = zone))
        // A snooze that ended while the phone was off still fires, but not hours later.
        assertEquals(at(10, 40), snoozed.alarmAt(10, now = at(10, 40), zone = zone))
        assertNull(snoozed.alarmAt(10, now = at(17, 0), zone = zone))
    }
}

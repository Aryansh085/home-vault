package com.example.homevault.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** One planner task on one day. */
@Entity(tableName = "tasks", indices = [Index("day")])
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    /** The day it's planned for, as [LocalDate.toEpochDay]: not tied to a time zone. */
    val day: Long,
    /** Start time as minutes after midnight; null = any time that day (no reminder). */
    val timeMinutes: Int? = null,
    /** Minutes before the start to remind: null = the default from Settings, [REMIND_OFF] = no reminder. */
    val remindMinutes: Int? = null,
    val done: Boolean = false,
    val doneAt: Long? = null,
    /** Set by "Snooze" on the notification: remind again at this time (epoch millis). */
    val snoozeUntil: Long? = null,
    /** The reminder time (epoch millis) that has already been notified, so it isn't sent twice. */
    val remindedFor: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Default minutes-before choices offered for task reminders. */
val taskLeadOptions = listOf(0, 5, 10, 15, 30, 60)

fun leadLabel(min: Int): String = when {
    min == 0 -> "At start time"
    min % 60 == 0 -> if (min == 60) "1 hour before" else "${min / 60} hours before"
    else -> "$min min before"
}

/** "Reminder 10 min before", "Reminder at start time". */
fun reminderText(lead: Int): String = "Reminder " + leadLabel(lead).replaceFirstChar(Char::lowercase)

fun Task.startAt(zone: ZoneId = ZoneId.systemDefault()): Long? = timeMinutes?.let {
    LocalDate.ofEpochDay(day).atTime(LocalTime.of(it / 60, it % 60)).atZone(zone).toInstant().toEpochMilli()
}

fun Task.leadMinutes(defaultLead: Int): Int? = when (remindMinutes) {
    null -> defaultLead
    REMIND_OFF -> null
    else -> remindMinutes
}

/** When this task's reminder is due (epoch millis), or null if there's nothing (more) to remind about. */
fun Task.reminderDue(defaultLead: Int, zone: ZoneId = ZoneId.systemDefault()): Long? {
    if (done) return null
    snoozeUntil?.let { return it }
    val start = startAt(zone) ?: return null
    val lead = leadMinutes(defaultLead) ?: return null
    val due = start - lead * 60_000L
    // Already reminded for this time or a later one (e.g. the time was moved earlier after the reminder).
    if (remindedFor != null && due <= remindedFor) return null
    return due
}

/**
 * When to set the alarm for this task, or null for none. A reminder that was missed (phone off,
 * or the task was added with less notice than the lead time) goes off right away, as long as the
 * task itself hasn't started yet, or a snooze ended within the last few hours.
 */
fun Task.alarmAt(defaultLead: Int, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
    val due = reminderDue(defaultLead, zone) ?: return null
    if (due > now) return due
    val start = startAt(zone)
    val stillUseful = if (snoozeUntil != null) now - snoozeUntil < SNOOZE_GRACE_MS else start != null && start > now
    return if (stillUseful) now else null
}

const val PAST_DATE_MESSAGE = "Can't add a task to a past date"

/**
 * Why [day] can't be saved, or null if it can. A new task can't go on a day that has passed, and an existing
 * one can't be moved to one; a task already on a past day can still be edited where it is.
 */
fun pastDateProblem(day: Long, today: Long, originalDay: Long?): String? = when {
    day >= today -> null
    originalDay == null -> PAST_DATE_MESSAGE
    day != originalDay -> "Can't move a task to a past date"
    else -> null
}

private const val SNOOZE_GRACE_MS = 6 * 60 * 60_000L

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE day = :day ORDER BY timeMinutes IS NULL, timeMinutes, id")
    fun observeDay(day: Long): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE day BETWEEN :from AND :to")
    fun observeBetween(from: Long, to: Long): Flow<List<Task>>

    /** Unfinished tasks from before [day]. */
    @Query("SELECT * FROM tasks WHERE day < :day AND done = 0 ORDER BY day, timeMinutes IS NULL, timeMinutes, id")
    fun observeUnfinishedBefore(day: Long): Flow<List<Task>>

    /** Deletes every task planned on [day] or earlier; returns how many went. */
    @Query("DELETE FROM tasks WHERE day <= :day")
    suspend fun deleteUpTo(day: Long): Int

    @Query("SELECT COUNT(*) FROM tasks")
    fun observeCount(): Flow<Int>

    /** Tasks that may need an alarm: timed, from yesterday on (a snooze can cross midnight). */
    @Query("SELECT * FROM tasks WHERE timeMinutes IS NOT NULL AND day >= :fromDay")
    suspend fun timedFrom(fromDay: Long): List<Task>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: Long): Task?

    @Insert
    suspend fun insert(task: Task): Long

    @Upsert
    suspend fun upsert(task: Task)

    @Delete
    suspend fun delete(task: Task)

    @Query("UPDATE tasks SET day = :toDay WHERE day < :toDay AND done = 0")
    suspend fun moveUnfinishedTo(toDay: Long): Int
}

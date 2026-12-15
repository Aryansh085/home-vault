package com.example.homevault.data

/** How long after a date has passed it stays in Alerts (and gets one "lapsed" notification). */
const val LAPSED_DAYS = 30

/**
 * Which reminder stage an event is in, or null if it needs no attention yet (or reminders are off).
 * An event goes "lead" (inside its window) → "week" → "day" → "lapsed"; each stage notifies once,
 * so a missed daily run never drops a reminder, it just fires at the next run.
 */
fun reminderStage(daysLeft: Long, lead: Int?): String? = when {
    lead == null -> null
    daysLeft < -LAPSED_DAYS -> null
    daysLeft < 0 -> "lapsed"
    daysLeft > lead -> null
    daysLeft <= 1 -> "day"
    daysLeft <= 7 -> "week"
    else -> "lead"
}

/** An event that needs attention now. [snoozedUntil] is set while the user has snoozed it. */
data class Alert(val event: DueEvent, val daysLeft: Long, val stage: String, val snoozedUntil: Long?)

/** Everything the Alerts tab shows and the daily check notifies about, soonest first. */
fun alertsFor(
    events: List<DueEvent>,
    daysLeft: (DueEvent) -> Long,
    lead: (DueEvent) -> Int?,
    done: Set<String>,
    snoozed: Map<String, Long>,
    now: Long,
): List<Alert> = events
    .filter { it.key !in done }
    .mapNotNull { e ->
        val d = daysLeft(e)
        reminderStage(d, lead(e))?.let { Alert(e, d, it, snoozed[e.key]?.takeIf { until -> until > now }) }
    }
    .sortedBy { it.daysLeft }

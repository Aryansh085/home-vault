package com.example.homevault.data

import com.example.homevault.util.toLocalDate
import com.example.homevault.util.toMillis
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

/** [defaultLead] = days before the date that reminders start, until the user changes it. */
enum class DueKind(val label: String, val settingLabel: String, val defaultLead: Int) {
    WARRANTY("Warranty ends", "Warranty ending", 30),
    RENEWAL("Renewal due", "Insurance & subscription renewal", 30),
    EXPIRY("Expires", "Document expiry", 60),
    AMC("AMC renewal", "AMC ending", 30),
    SERVICE("Service due", "Service due", 7),
}

/**
 * One upcoming date the user should hear about. [key] is stable for the same event and date, or, for a
 * service due by distance, for the same next-due reading: its date is only a projection that moves with
 * every odometer reading, and Done, Snooze and "already notified" must not be lost when it does.
 */
data class DueEvent(
    val kind: DueKind,
    val itemId: Long,
    val itemName: String,
    val date: Long,
    /** Per-record override of how many days ahead to remind; null = the default for [kind]. */
    val remindDays: Int? = null,
    /** Set when a service is due by distance rather than by date: the reading it is due at… */
    val dueKm: Int? = null,
    /** …and the latest reading known, if any. */
    val lastKm: Int? = null,
) {
    val key: String get() = if (dueKm != null) "${kind.name}:$itemId:km$dueKm" else "${kind.name}:$itemId:$date"
}

/**
 * Builds the dated events from everything stored:
 *  - each item's warranty end / policy renewal / document expiry (by category),
 *  - per item, the end of its latest AMC (older, renewed contracts are ignored),
 *  - per item, the next service on its most recent record: the next-due date, or the day the
 *    vehicle is expected to reach the next-due reading if that comes first.
 */
fun buildDueEvents(items: List<Item>, amcs: List<Amc>, services: List<ServiceRecord>): List<DueEvent> {
    val names = items.associate { it.id to it.name }
    val warranty = items.mapNotNull { item ->
        item.warrantyUntil?.let { DueEvent(item.category.fields.dueKind, item.id, item.name, it, item.remindDays) }
    }
    val amc = amcs.groupBy { it.itemId }.mapNotNull { (itemId, list) ->
        val latest = list.maxBy { it.endDate }
        names[itemId]?.let { DueEvent(DueKind.AMC, itemId, it, latest.endDate, latest.remindDays) }
    }
    val byId = items.associateBy { it.id }
    val service = services.groupBy { it.itemId }.mapNotNull { (itemId, list) ->
        val item = byId[itemId] ?: return@mapNotNull null
        val latest = list.maxBy { it.date }
        val km = kmStatus(item, list)
        val byKm = km?.projected
        val next = listOfNotNull(latest.nextDueDate, byKm).minOrNull() ?: return@mapNotNull null
        val dueByKm = byKm == next && latest.nextDueDate != next
        DueEvent(
            DueKind.SERVICE, itemId, item.name, next, latest.remindDays,
            dueKm = km?.dueKm?.takeIf { dueByKm }, lastKm = km?.last?.km?.takeIf { dueByKm },
        )
    }
    return (warranty + amc + service).sortedBy { it.date }
}

// ---- Distance-based service ------------------------------------------------------------------

/** One odometer reading: the day it was read (local-midnight millis) and the distance shown. */
data class OdoReading(val date: Long, val km: Int)

/** Where a vehicle stands against the next-due reading on its latest service record. */
data class KmStatus(
    val dueKm: Int,
    /** The most recent reading, from a service record or entered on its own. */
    val last: OdoReading?,
    /** The day it is expected to reach [dueKm]; null if there isn't enough history to tell. */
    val projected: Long?,
) {
    val kmLeft: Int? get() = last?.let { dueKm - it.km }
}

/** Every odometer reading known for [item], oldest first. [services] are that item's records. */
fun odometerReadings(item: Item, services: List<ServiceRecord>): List<OdoReading> =
    (services.mapNotNull { s -> s.odometerKm?.let { OdoReading(s.date, it) } } +
        listOfNotNull(item.odometerKm?.let { km -> item.odometerAt?.let { OdoReading(it, km) } }))
        .sortedWith(compareBy({ it.date }, { it.km }))

/** Null unless the latest of [services] (the item's records) sets a next-due reading. */
fun kmStatus(item: Item, services: List<ServiceRecord>): KmStatus? {
    val due = services.maxByOrNull { it.date }?.nextDueKm ?: return null
    val readings = odometerReadings(item, services)
    return KmStatus(due, readings.lastOrNull(), projectKmDate(readings, due))
}

/** Projections further out than this are too unreliable to remind about. */
private const val MAX_PROJECTION_DAYS = 730L

/**
 * The day a vehicle reaches [dueKm]. If a reading already shows it, that reading's day. Otherwise
 * the average daily distance between the oldest and newest readings is carried forward; that needs
 * at least a week between them and some distance driven. Null when it can't be told.
 */
fun projectKmDate(readings: List<OdoReading>, dueKm: Int): Long? {
    val sorted = readings.sortedWith(compareBy({ it.date }, { it.km }))
    sorted.firstOrNull { it.km >= dueKm }?.let { return it.date }
    val first = sorted.firstOrNull() ?: return null
    val last = sorted.last()
    val days = ChronoUnit.DAYS.between(first.date.toLocalDate(), last.date.toLocalDate())
    val driven = last.km - first.km
    if (days < 7 || driven <= 0) return null
    val daysToGo = ceil((dueKm - last.km) * days.toDouble() / driven).toLong()
    if (daysToGo > MAX_PROJECTION_DAYS) return null
    return last.date.toLocalDate().plusDays(daysToGo).toMillis()
}

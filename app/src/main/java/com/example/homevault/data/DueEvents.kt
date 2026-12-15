package com.example.homevault.data

/** [defaultLead] = days before the date that reminders start, until the user changes it. */
enum class DueKind(val label: String, val settingLabel: String, val defaultLead: Int) {
    WARRANTY("Warranty ends", "Warranty ending", 30),
    RENEWAL("Renewal due", "Insurance & subscription renewal", 30),
    EXPIRY("Expires", "Document expiry", 60),
    AMC("AMC renewal", "AMC ending", 30),
    SERVICE("Service due", "Service due", 7),
}

/** One upcoming date the user should hear about. [key] is stable for the same event and date. */
data class DueEvent(
    val kind: DueKind,
    val itemId: Long,
    val itemName: String,
    val date: Long,
    /** Per-record override of how many days ahead to remind; null = the default for [kind]. */
    val remindDays: Int? = null,
) {
    val key: String get() = "${kind.name}:$itemId:$date"
}

/**
 * Builds the dated events from everything stored:
 *  - each item's warranty end / policy renewal / document expiry (by category),
 *  - per item, the end of its latest AMC (older, renewed contracts are ignored),
 *  - per item, the next-due date on its most recent service record.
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
    val service = services.groupBy { it.itemId }.mapNotNull { (itemId, list) ->
        val latest = list.maxBy { it.date }
        val next = latest.nextDueDate ?: return@mapNotNull null
        names[itemId]?.let { DueEvent(DueKind.SERVICE, itemId, it, next, latest.remindDays) }
    }
    return (warranty + amc + service).sortedBy { it.date }
}

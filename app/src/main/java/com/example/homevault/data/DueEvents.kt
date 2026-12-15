package com.example.homevault.data

enum class DueKind(val label: String) {
    WARRANTY("Warranty ends"),
    RENEWAL("Renewal due"),
    EXPIRY("Expires"),
    AMC("AMC renewal"),
    SERVICE("Service due"),
}

/** One upcoming date the user should hear about. [key] is stable for the same event and date. */
data class DueEvent(
    val kind: DueKind,
    val itemId: Long,
    val itemName: String,
    val date: Long,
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
        item.warrantyUntil?.let { DueEvent(item.category.fields.dueKind, item.id, item.name, it) }
    }
    val amc = amcs.groupBy { it.itemId }.mapNotNull { (itemId, list) ->
        val latest = list.maxBy { it.endDate }
        names[itemId]?.let { DueEvent(DueKind.AMC, itemId, it, latest.endDate) }
    }
    val service = services.groupBy { it.itemId }.mapNotNull { (itemId, list) ->
        val next = list.maxBy { it.date }.nextDueDate ?: return@mapNotNull null
        names[itemId]?.let { DueEvent(DueKind.SERVICE, itemId, it, next) }
    }
    return (warranty + amc + service).sortedBy { it.date }
}

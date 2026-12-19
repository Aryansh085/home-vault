package com.example.homevault.data

/**
 * A vehicle's papers aren't linked by id: a paper belongs to a vehicle when its "Belongs to" / "Covers"
 * is that vehicle's registration number or name. Spaces, dashes and case don't matter, so
 * "MH 12 AB 1234", "mh12-ab-1234" and "MH12AB1234" are the same vehicle.
 */
enum class VehiclePaper(val label: String) {
    INSURANCE("Insurance"),
    PUC("PUC"),
    RC("RC"),
}

/** The categories a vehicle's papers are saved as. */
val VEHICLE_PAPER_CATEGORIES = setOf(Category.VEHICLE_INSURANCE, Category.VEHICLE_PAPERS)

/** Letters and digits only, lower case: how registration numbers and names are compared. */
fun plateKey(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

private val PUC_NAME = Regex("""\bpuc\b|pollution""", RegexOption.IGNORE_CASE)
private val RC_NAME = Regex("""\brc\b|registration""", RegexOption.IGNORE_CASE)

/** Which of Insurance / PUC / RC a paper is, by its category and name; null for FASTag, fitness etc. */
fun vehiclePaperKind(item: Item): VehiclePaper? = when {
    item.category == Category.VEHICLE_INSURANCE -> VehiclePaper.INSURANCE
    item.category != Category.VEHICLE_PAPERS -> null
    PUC_NAME.containsMatchIn(item.name) -> VehiclePaper.PUC
    RC_NAME.containsMatchIn(item.name) -> VehiclePaper.RC
    else -> null
}

/** What a vehicle's papers are filed under: its registration number, or its name if that's blank. */
fun vehicleRef(vehicle: Item): String = vehicle.location.trim().ifEmpty { vehicle.name.trim() }

/** Whether [paper] is one of [vehicle]'s papers. */
fun belongsToVehicle(paper: Item, vehicle: Item): Boolean {
    if (paper.category !in VEHICLE_PAPER_CATEGORIES) return false
    val key = plateKey(paper.location)
    if (key.isEmpty()) return false
    return key == plateKey(vehicle.location) || key == plateKey(vehicle.name)
}

/**
 * A vehicle with its Insurance, PUC and RC (the one valid longest, if there are several, e.g. after a renewal)
 * and any other papers of its: older PUCs, FASTag, fitness certificate…
 */
data class VehicleFolder(val vehicle: Item, val main: Map<VehiclePaper, Item>, val others: List<Item>) {
    val all: List<Item> get() = main.values.toList() + others
}

fun vehicleFolder(vehicle: Item, items: List<Item>): VehicleFolder {
    val papers = items.filter { belongsToVehicle(it, vehicle) }
    val main = papers.mapNotNull { p -> vehiclePaperKind(p)?.let { it to p } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, list) -> list.maxWith(compareBy<Item, Long?>(nullsFirst()) { it.warrantyUntil }.thenBy { it.id }) }
    val chosen = main.values.map { it.id }.toSet()
    return VehicleFolder(vehicle, main, papers.filter { it.id !in chosen }.sortedBy { it.name.lowercase() })
}

/** Registration numbers (or names) of the vehicles saved, for one-tap choices on vehicle papers. */
fun knownVehicles(items: List<Item>): List<String> =
    items.filter { it.category.group == Group.VEHICLE }.map { vehicleRef(it) }.filter { it.isNotEmpty() }.distinctBy { plateKey(it) }

/**
 * The papers to re-file when a vehicle is edited from [old] to [new]: papers are linked by registration
 * number or name only, so changing either would otherwise cut them loose. Each paper that belonged to
 * [old] and no longer matches [new] is moved under the new [vehicleRef]. A paper that also belongs to
 * another saved vehicle (two vehicles sharing a name) is left alone: it can't be told whose it is.
 */
fun refiledPapers(old: Item, new: Item, items: List<Item>): List<Item> {
    if (old.category.group != Group.VEHICLE || new.category.group != Group.VEHICLE) return emptyList()
    val ref = vehicleRef(new)
    if (ref.isEmpty()) return emptyList()
    val others = items.filter { it.category.group == Group.VEHICLE && it.id != old.id }
    return items
        .filter { belongsToVehicle(it, old) && !belongsToVehicle(it, new) }
        .filter { p -> others.none { belongsToVehicle(p, it) } }
        .map { it.copy(location = ref) }
}

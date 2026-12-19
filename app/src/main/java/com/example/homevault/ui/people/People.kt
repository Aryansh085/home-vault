package com.example.homevault.ui.people

import com.example.homevault.data.Category
import com.example.homevault.data.Group
import com.example.homevault.data.Item
import com.example.homevault.data.ItemDocument

/**
 * A person's folder is not stored anywhere: it is every paper (an item in the Documents group, or a
 * health, life or travel policy) whose "Belongs to" / "Covers" names that person, matched without caring
 * about case or spaces. A policy covering "Papa, Mummy" is in both their folders.
 */
data class Paper(val item: Item, val files: List<ItemDocument>)

data class Person(val key: String, val name: String, val papers: List<Paper>) {
    val fileCount: Int get() = papers.sumOf { it.files.size }
}

/** The key that "Papa", "papa" and " Papa " share. Empty for papers nobody is assigned to. */
fun personKey(name: String): String = name.trim().lowercase()

/** Insurance that covers people rather than things: it also shows in their folders. */
val Category.isPersonalInsurance: Boolean
    get() = this == Category.HEALTH_INSURANCE || this == Category.LIFE_INSURANCE || this == Category.TRAVEL_INSURANCE

/**
 * Whether adding [newExpiry] to a paper of the same name is a renewal (a new PUC, a renewed policy or
 * passport) rather than more details for the one already saved: both have a validity date and the new
 * one runs later. A renewal is saved as its own paper, so the old one keeps its number, date and pages.
 */
fun isRenewal(existing: Item, newExpiry: Long?): Boolean {
    val old = existing.warrantyUntil ?: return false
    return newExpiry != null && newExpiry > old
}

/** Whether an item belongs in Family documents at all. */
val Item.isFamilyPaper: Boolean
    get() = (category.group == Group.DOCUMENT && category != Category.VEHICLE_PAPERS) || category.isPersonalInsurance

private val MEMBER_SEPARATORS = Regex("""\s*(?:,|&|/|\band\b)\s*""", RegexOption.IGNORE_CASE)

/** Whose folders a paper goes in: one name for an ID, everyone a policy covers ("Papa, Mummy & Riya"). */
fun holdersOf(item: Item): List<String> =
    if (item.category.isPersonalInsurance) {
        item.location.split(MEMBER_SEPARATORS).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { personKey(it) }
    } else {
        listOf(item.location.trim())
    }

/** [location] with the person [oldKey] renamed to [newName]; the other people a policy covers stay. */
fun renameHolder(item: Item, oldKey: String, newName: String): String =
    if (item.category.isPersonalInsurance) {
        holdersOf(item).map { if (personKey(it) == oldKey) newName.trim() else it }.distinctBy { personKey(it) }.joinToString(", ")
    } else {
        newName.trim()
    }

/**
 * Everyone with at least one paper, A to Z. Papers with no owner come last, as a person with an empty key.
 * A person's name is spelt the way most of their papers spell it.
 */
fun peopleFrom(items: List<Item>, documents: List<ItemDocument>): List<Person> {
    val filesByItem = documents.groupBy { it.itemId }
    // (person's name as written, paper) for each person a paper belongs to.
    return items.asSequence()
        .filter { it.isFamilyPaper }
        .flatMap { item -> holdersOf(item).map { it to item } }
        // A policy that names nobody stays in My things only; an unassigned ID goes in "Not assigned".
        .filter { (holder, item) -> holder.isNotEmpty() || !item.category.isPersonalInsurance }
        .groupBy { (holder, _) -> personKey(holder) }
        .map { (key, pairs) ->
            val name = pairs.map { it.first }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
            Person(
                key = key,
                name = name,
                papers = pairs.map { it.second }.sortedBy { it.name.lowercase() }
                    .map { p -> Paper(p, filesByItem[p.id].orEmpty().sortedBy { it.addedAt }) },
            )
        }
        .sortedWith(compareBy<Person> { it.key.isEmpty() }.thenBy { it.key })
}

/** Line under a folder: "3 papers · 7 pages". */
fun folderSummary(person: Person): String {
    val papers = person.papers.size
    val pages = person.fileCount
    val p = if (papers == 1) "1 paper" else "$papers papers"
    return when (pages) {
        0 -> p
        1 -> "$p · 1 page"
        else -> "$p · $pages pages"
    }
}

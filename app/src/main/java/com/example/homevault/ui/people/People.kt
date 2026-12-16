package com.example.homevault.ui.people

import com.example.homevault.data.Group
import com.example.homevault.data.Item
import com.example.homevault.data.ItemDocument

/**
 * A person's folder is not stored anywhere: it is every paper (an item in the Documents group)
 * whose "Belongs to" is that person, matched without caring about case or spaces.
 */
data class Paper(val item: Item, val files: List<ItemDocument>)

data class Person(val key: String, val name: String, val papers: List<Paper>) {
    val fileCount: Int get() = papers.sumOf { it.files.size }
}

/** The key that "Papa", "papa" and " Papa " share. Empty for papers nobody is assigned to. */
fun personKey(name: String): String = name.trim().lowercase()

/**
 * Everyone with at least one paper, A to Z. Papers with no owner come last, as a person with an empty key.
 * A person's name is spelt the way most of their papers spell it.
 */
fun peopleFrom(items: List<Item>, documents: List<ItemDocument>): List<Person> {
    val filesByItem = documents.groupBy { it.itemId }
    return items.asSequence()
        .filter { it.category.group == Group.DOCUMENT }
        .groupBy { personKey(it.location) }
        .map { (key, papers) ->
            val name = papers.map { it.location.trim() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
            Person(
                key = key,
                name = name,
                papers = papers.sortedBy { it.name.lowercase() }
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

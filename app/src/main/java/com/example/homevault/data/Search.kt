package com.example.homevault.data

/** An item a search found. [where] says what matched ("Document: March bill"); null if it's on the row anyway. */
data class ItemHit(val item: Item, val where: String?)

private fun terms(query: String): List<String> = query.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }

/**
 * Items where every word of [query] appears somewhere: in the item's own fields, its notes, the
 * titles of its documents, its AMCs or its service records. Items matched by what their row shows come first;
 * otherwise [items]' order is kept. A blank query returns everything.
 */
fun searchItems(
    query: String,
    items: List<Item>,
    documents: List<ItemDocument>,
    amcs: List<Amc>,
    services: List<ServiceRecord>,
): List<ItemHit> {
    val words = terms(query)
    if (words.isEmpty()) return items.map { ItemHit(it, null) }
    val docs = documents.groupBy { it.itemId }
    val amcsBy = amcs.groupBy { it.itemId }
    val servicesBy = services.groupBy { it.itemId }

    return items.mapNotNull { item ->
        val f = item.category.fields
        // (label, text); a null label is the name.
        val fields = buildList<Pair<String?, String>> {
            add(null to item.name)
            add(f.brand to item.brand)
            add((f.model ?: "Model") to item.model)
            add(f.serial to item.serialNumber)
            add((f.location ?: "Location") to item.location)
            add((f.seller ?: "Bought from") to item.seller)
            add("Category" to item.category.label)
            add("Notes" to item.notes)
            docs[item.id].orEmpty().forEach { add("Document" to it.title) }
            amcsBy[item.id].orEmpty().forEach { add("AMC" to it.provider); add("AMC contract" to it.contractNumber) }
            servicesBy[item.id].orEmpty().forEach { add("Service" to it.description); add("Serviced by" to it.provider) }
        }.filter { it.second.isNotBlank() }

        if (!words.all { w -> fields.any { it.second.contains(w, ignoreCase = true) } }) return@mapNotNull null
        // Name, brand, model and location are on the result row already: no need to say so.
        val onRow = listOf(item.name, item.brand, item.model, item.location).joinToString("\n")
        val where = if (words.all { onRow.contains(it, ignoreCase = true) }) null else fields.firstOrNull { (label, text) ->
            label != null && words.any { text.contains(it, ignoreCase = true) }
        }?.let { (label, text) -> "$label: ${snippet(text, words)}" }
        ItemHit(item, where)
    }.sortedBy { it.where != null } // stable: keeps the given order within each half
}

/** Notes containing every word of [query], leaving out private notes (their text is locked). */
fun searchNotes(query: String, notes: List<Note>): List<Note> {
    val words = terms(query)
    if (words.isEmpty()) return emptyList()
    return notes.filter { n -> !n.hidden && words.all { "${n.title}\n${n.body}".contains(it, ignoreCase = true) } }
}

/** One line of [text] around the first match, at most about 60 characters. */
fun snippet(text: String, words: List<String>): String {
    val flat = text.replace(Regex("""\s+"""), " ").trim()
    if (flat.length <= 60) return flat
    val at = words.map { flat.indexOf(it, ignoreCase = true) }.filter { it >= 0 }.minOrNull() ?: 0
    val start = (at - 20).coerceAtLeast(0)
    val end = (start + 60).coerceAtMost(flat.length)
    return (if (start > 0) "…" else "") + flat.substring(start, end).trim() + (if (end < flat.length) "…" else "")
}

package com.example.homevault

import com.example.homevault.data.Category
import com.example.homevault.data.DocType
import com.example.homevault.data.Item
import com.example.homevault.data.ItemDocument
import com.example.homevault.ui.people.displayNumber
import com.example.homevault.ui.people.folderSummary
import com.example.homevault.ui.people.peopleFrom
import org.junit.Assert.assertEquals
import org.junit.Test

class PeopleTest {
    private fun paper(id: Long, name: String, owner: String, category: Category = Category.ID_DOCUMENT) =
        Item(id = id, name = name, category = category, location = owner)

    private fun file(id: Long, itemId: Long, at: Long) =
        ItemDocument(id = id, itemId = itemId, type = DocType.PHOTO, title = "Page", filePath = "/x/$id.jpg", mimeType = "image/jpeg", addedAt = at)

    @Test
    fun groupsPapersByOwnerIgnoringCaseAndSpaces() {
        val items = listOf(
            paper(1, "PAN card", "Papa"),
            paper(2, "Aadhaar card", " papa "),
            paper(3, "Passport", "Riya"),
            paper(4, "Degree", "Papa", Category.CERTIFICATE),
            paper(5, "TV", "Hall", Category.APPLIANCE), // not a paper
            paper(6, "Old receipt", ""),
        )
        val people = peopleFrom(items, emptyList())
        assertEquals(listOf("papa", "riya", ""), people.map { it.key })
        // Spelt the way most papers spell it, and papers A to Z.
        assertEquals("Papa", people[0].name)
        assertEquals(listOf("Aadhaar card", "Degree", "PAN card"), people[0].papers.map { it.item.name })
    }

    @Test
    fun filesAreInTheOrderTheyWereAdded() {
        val people = peopleFrom(
            listOf(paper(1, "Aadhaar card", "Riya")),
            listOf(file(10, 1, at = 300), file(11, 1, at = 100), file(12, 2, at = 50)),
        )
        assertEquals(listOf(11L, 10L), people.single().papers.single().files.map { it.id })
        assertEquals("1 paper · 2 pages", folderSummary(people.single()))
    }

    @Test
    fun aadhaarNumbersAreShownInGroupsOfFour() {
        assertEquals("1234 5678 9012", displayNumber("123456789012"))
        assertEquals("1234 5678 9012", displayNumber("1234 5678 9012"))
        // Anything else stays as typed.
        assertEquals("ABCDE1234F", displayNumber("ABCDE1234F"))
        assertEquals("12345", displayNumber("12345"))
    }
}

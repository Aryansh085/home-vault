package com.example.homevault

import com.example.homevault.data.Category
import com.example.homevault.data.DocType
import com.example.homevault.data.Item
import com.example.homevault.data.ItemDocument
import com.example.homevault.ui.people.displayNumber
import com.example.homevault.ui.people.folderSummary
import com.example.homevault.ui.people.peopleFrom
import com.example.homevault.ui.people.renameHolder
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

    @Test
    fun personalInsuranceShowsInTheFolderOfEveryoneItCovers() {
        val items = listOf(
            paper(1, "Family floater", "Papa, Mummy & Riya", Category.HEALTH_INSURANCE),
            paper(2, "Term plan", "Papa", Category.LIFE_INSURANCE),
            paper(3, "Car insurance", "MH12 AB 1234", Category.VEHICLE_INSURANCE), // a thing's, not a person's
            paper(4, "Travel cover", "", Category.TRAVEL_INSURANCE), // names nobody: My things only
            paper(5, "PAN card", "Papa"),
        )
        val people = peopleFrom(items, emptyList()).associateBy { it.key }
        assertEquals(setOf("papa", "mummy", "riya"), people.keys)
        assertEquals(listOf("Family floater", "PAN card", "Term plan"), people.getValue("papa").papers.map { it.item.name })
        assertEquals(listOf("Family floater"), people.getValue("riya").papers.map { it.item.name })
    }

    @Test
    fun renamingSomeoneKeepsTheOthersAPolicyCovers() {
        val floater = paper(1, "Family floater", "Papa, Mummy and Riya", Category.HEALTH_INSURANCE)
        assertEquals("Dad, Mummy, Riya", renameHolder(floater, "papa", "Dad"))
        assertEquals("Dad", renameHolder(paper(2, "PAN card", "Papa"), "papa", "Dad"))
    }
}

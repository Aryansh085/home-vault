package com.example.homevault

import com.example.homevault.data.Amc
import com.example.homevault.data.Category
import com.example.homevault.data.DocType
import com.example.homevault.data.DueKind
import com.example.homevault.data.Item
import com.example.homevault.data.ItemDocument
import com.example.homevault.data.Note
import com.example.homevault.data.OdoReading
import com.example.homevault.data.ServiceRecord
import com.example.homevault.data.buildDueEvents
import com.example.homevault.data.kmStatus
import com.example.homevault.data.projectKmDate
import com.example.homevault.data.searchItems
import com.example.homevault.data.searchNotes
import com.example.homevault.data.snippet
import com.example.homevault.util.toMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class KmProjectionTest {
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toMillis()

    @Test
    fun projectsFromAverageDistance() {
        // 1,000 km in 20 days = 50 km a day; 500 km to go = 10 more days.
        val readings = listOf(OdoReading(day(2026, 1, 1), 10_000), OdoReading(day(2026, 1, 21), 11_000))
        assertEquals(day(2026, 1, 31), projectKmDate(readings, 11_500))
    }

    @Test
    fun alreadyReachedIsTheDayOfThatReading() {
        val readings = listOf(
            OdoReading(day(2026, 1, 1), 10_000),
            OdoReading(day(2026, 2, 1), 15_200),
            OdoReading(day(2026, 3, 1), 16_000),
        )
        assertEquals(day(2026, 2, 1), projectKmDate(readings, 15_000))
    }

    @Test
    fun needsAWeekOfHistoryAndSomeDriving() {
        assertNull(projectKmDate(emptyList(), 5_000))
        assertNull(projectKmDate(listOf(OdoReading(day(2026, 1, 1), 1_000)), 5_000))
        assertNull(projectKmDate(listOf(OdoReading(day(2026, 1, 1), 1_000), OdoReading(day(2026, 1, 4), 1_300)), 5_000))
        assertNull(projectKmDate(listOf(OdoReading(day(2026, 1, 1), 1_000), OdoReading(day(2026, 3, 1), 1_000)), 5_000))
    }

    @Test
    fun ignoresProjectionsYearsAway() {
        // 10 km in a month: 10,000 km would take decades.
        assertNull(projectKmDate(listOf(OdoReading(day(2026, 1, 1), 1_000), OdoReading(day(2026, 2, 1), 1_010)), 11_000))
    }

    @Test
    fun serviceDueByDistanceWhenThatComesFirst() {
        val car = Item(id = 1, name = "Car", category = Category.VEHICLE, odometerKm = 9_000, odometerAt = day(2026, 2, 1))
        val service = ServiceRecord(
            id = 1, itemId = 1, date = day(2026, 1, 1), description = "Oil change",
            odometerKm = 6_000, nextDueKm = 10_000, nextDueDate = day(2026, 7, 1),
        )
        // 3,000 km in 31 days; 1,000 km to go is 11 days after 1 Feb.
        val e = buildDueEvents(listOf(car), emptyList(), listOf(service)).single()
        assertEquals(DueKind.SERVICE, e.kind)
        assertEquals(day(2026, 2, 12), e.date)
        assertEquals(10_000, e.dueKm)
        assertEquals(9_000, e.lastKm)
        assertEquals(1_000, kmStatus(car, listOf(service))!!.kmLeft)
    }

    @Test
    fun serviceDueByDateWhenThatComesFirst() {
        val car = Item(id = 1, name = "Car", category = Category.VEHICLE, odometerKm = 6_100, odometerAt = day(2026, 2, 1))
        val service = ServiceRecord(
            id = 1, itemId = 1, date = day(2026, 1, 1), description = "Oil change",
            odometerKm = 6_000, nextDueKm = 10_000, nextDueDate = day(2026, 7, 1),
        )
        val e = buildDueEvents(listOf(car), emptyList(), listOf(service)).single()
        assertEquals(day(2026, 7, 1), e.date)
        assertNull(e.dueKm)
    }

    @Test
    fun distanceAloneMakesAnEventOnceItCanBeProjected() {
        val service = ServiceRecord(id = 1, itemId = 1, date = day(2026, 1, 1), description = "a", odometerKm = 6_000, nextDueKm = 10_000)
        val noReading = Item(id = 1, name = "Car", category = Category.VEHICLE)
        assertTrue(buildDueEvents(listOf(noReading), emptyList(), listOf(service)).isEmpty())
        val withReading = noReading.copy(odometerKm = 10_200, odometerAt = day(2026, 3, 1))
        assertEquals(day(2026, 3, 1), buildDueEvents(listOf(withReading), emptyList(), listOf(service)).single().date)
    }
}

class SearchTest {
    private val fridge = Item(id = 1, name = "Fridge", brand = "Samsung", serialNumber = "RT28XYZ", location = "Kitchen")
    private val car = Item(id = 2, name = "Swift", category = Category.VEHICLE, location = "KA01AB1234", notes = "Spare key with neighbour")
    private val ac = Item(id = 3, name = "Bedroom AC", brand = "Samsung")
    private val items = listOf(ac, fridge, car)
    private val docs = listOf(ItemDocument(id = 1, itemId = 1, type = DocType.INVOICE, title = "Croma bill", filePath = "", mimeType = ""))
    private val amcs = listOf(Amc(itemId = 3, provider = "CoolCare", startDate = 0, endDate = 1))
    private val services = listOf(ServiceRecord(itemId = 2, date = 0, description = "Clutch plate replaced"))

    private fun find(q: String) = searchItems(q, items, docs, amcs, services)

    @Test
    fun findsByDocumentAmcServiceAndNotes() {
        assertEquals("Document: Croma bill", find("croma").single().where)
        assertEquals(3L, find("coolcare").single().item.id)
        assertEquals("Service: Clutch plate replaced", find("clutch").single().where)
        assertEquals("Notes: Spare key with neighbour", find("spare key").single().where)
        assertEquals("Serial number: RT28XYZ", find("rt28").single().where)
        // The registration number is on the row already.
        assertNull(find("ka01").single().where)
    }

    @Test
    fun everyWordMustMatchAndNameMatchesComeFirst() {
        assertEquals(listOf(3L, 1L), find("samsung").map { it.item.id })
        assertEquals(listOf(1L), find("samsung kitchen").map { it.item.id })
        assertTrue(find("samsung swift").isEmpty())
        // Matches on what the row shows come before matches found elsewhere.
        val hits = searchItems("e", items, docs, amcs, services)
        assertTrue(hits.indexOfFirst { it.where != null } > hits.indexOfLast { it.where == null })
    }

    @Test
    fun blankQueryReturnsEverything() {
        assertEquals(items, find("  ").map { it.item })
    }

    @Test
    fun privateNotesAreNotSearched() {
        val notes = listOf(
            Note(id = 1, title = "WiFi", body = "password is hunter2"),
            Note(id = 2, title = "Bank", body = "password stuff", hidden = true),
        )
        assertEquals(listOf(1L), searchNotes("password", notes).map { it.id })
        assertTrue(searchNotes("", notes).isEmpty())
    }

    @Test
    fun snippetCentresOnTheMatch() {
        val long = "Start of a long note. ".repeat(10) + "The gas agency number is 1906." + " More text.".repeat(10)
        val s = snippet(long, listOf("agency"))
        assertTrue(s, s.contains("agency") && s.startsWith("…") && s.length <= 62)
        assertEquals("short", snippet("  short ", listOf("x")))
    }
}

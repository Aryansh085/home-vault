package com.example.homevault

import com.example.homevault.data.Amc
import com.example.homevault.data.Category
import com.example.homevault.data.DueKind
import com.example.homevault.data.Group
import com.example.homevault.data.fields
import com.example.homevault.data.Item
import com.example.homevault.data.ServiceRecord
import com.example.homevault.data.buildDueEvents
import com.example.homevault.data.DueEvent
import com.example.homevault.data.alertsFor
import com.example.homevault.data.reminderStage
import com.example.homevault.scan.Hint
import com.example.homevault.scan.ScanResult
import com.example.homevault.scan.invoiceGuess
import com.example.homevault.scan.labelCandidates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class InvoiceParsingTest {
    @Test
    fun readsDateTotalAndSeller() {
        val scan = ScanResult(
            lines = listOf(
                "Croma Retail",
                "Tax Invoice",
                "Invoice Date: 12/03/2024",
                "Samsung 253L Refrigerator  1  24,990.00",
                "Sub Total 21,177.97",
                "Grand Total",
                "₹ 24,990.00",
                "Customer care 1800 123 4567",
            ),
            barcodes = emptyList(),
        )
        val g = scan.invoiceGuess()
        assertEquals(LocalDate.of(2024, 3, 12), g.date)
        assertEquals(24990.0, g.total!!, 0.001)
        assertEquals("Croma Retail", g.seller)
    }

    @Test
    fun readsNamedMonthDates() {
        val g = ScanResult(listOf("Bill dt. 5 Aug 2023", "Total Rs. 1,499"), emptyList()).invoiceGuess()
        assertEquals(LocalDate.of(2023, 8, 5), g.date)
        assertEquals(1499.0, g.total!!, 0.001)
    }

    @Test
    fun ignoresFutureDates() {
        val future = LocalDate.now().plusYears(2)
        val g = ScanResult(listOf("Valid till ${future.dayOfMonth}/${future.monthValue}/${future.year}"), emptyList()).invoiceGuess()
        assertNull(g.date)
    }
}

class LabelParsingTest {
    @Test
    fun ranksBarcodeThenLabelledValues() {
        val scan = ScanResult(
            lines = listOf("LG Electronics", "MODEL: FHM1207ZDL", "S/N: 304KWMD12345", "220-240V ~ 50Hz"),
            barcodes = listOf("304KWMD12345"),
        )
        val c = scan.labelCandidates()
        assertEquals("304KWMD12345", c[0].value)
        assertEquals(Hint.BARCODE, c[0].hint)
        assertTrue(c.any { it.value == "FHM1207ZDL" && it.hint == Hint.MODEL })
        // The same value is offered once, under its strongest hint.
        assertEquals(1, c.count { it.value == "304KWMD12345" })
    }
}

class DueEventsTest {
    private val item = Item(id = 1, name = "AC", warrantyUntil = 1_000)

    @Test
    fun usesLatestAmcAndLatestServiceOnly() {
        val events = buildDueEvents(
            items = listOf(item),
            amcs = listOf(
                Amc(id = 1, itemId = 1, provider = "Old", startDate = 0, endDate = 500),
                Amc(id = 2, itemId = 1, provider = "Renewed", startDate = 500, endDate = 5_000),
            ),
            services = listOf(
                ServiceRecord(id = 1, itemId = 1, date = 100, description = "a", nextDueDate = 200),
                ServiceRecord(id = 2, itemId = 1, date = 300, description = "b", nextDueDate = 3_000),
            ),
        )
        assertEquals(listOf(DueKind.WARRANTY, DueKind.SERVICE, DueKind.AMC), events.map { it.kind })
        assertEquals(listOf(1_000L, 3_000L, 5_000L), events.map { it.date })
    }

    @Test
    fun reminderKindFollowsCategory() {
        val events = buildDueEvents(
            listOf(
                Item(id = 1, name = "Fridge", category = Category.APPLIANCE, warrantyUntil = 1),
                Item(id = 2, name = "Car policy", category = Category.VEHICLE_INSURANCE, warrantyUntil = 2),
                Item(id = 3, name = "Passport", category = Category.ID_DOCUMENT, warrantyUntil = 3),
                Item(id = 4, name = "Broadband", category = Category.SUBSCRIPTION, warrantyUntil = 4),
                Item(id = 5, name = "Car", category = Category.VEHICLE, warrantyUntil = 5),
            ),
            emptyList(), emptyList(),
        )
        assertEquals(
            listOf(DueKind.WARRANTY, DueKind.RENEWAL, DueKind.EXPIRY, DueKind.RENEWAL, DueKind.WARRANTY),
            events.map { it.kind },
        )
    }

    @Test
    fun latestServiceWithoutNextDateMeansNothingDue() {
        val events = buildDueEvents(
            listOf(item.copy(warrantyUntil = null)),
            emptyList(),
            listOf(
                ServiceRecord(id = 1, itemId = 1, date = 100, description = "a", nextDueDate = 200),
                ServiceRecord(id = 2, itemId = 1, date = 300, description = "b", nextDueDate = null),
            ),
        )
        assertTrue(events.isEmpty())
    }
}

class ReminderStageTest {
    @Test
    fun stages() {
        assertNull(reminderStage(45, 30))
        assertEquals("lead", reminderStage(30, 30))
        assertEquals("week", reminderStage(7, 30))
        assertEquals("day", reminderStage(1, 30))
        assertEquals("day", reminderStage(0, 30))
        assertEquals("lapsed", reminderStage(-1, 30))
        assertNull(reminderStage(-31, 30))
        // A short window is respected: 3 days before means nothing at 5 days out.
        assertNull(reminderStage(5, 3))
        assertEquals("day", reminderStage(1, 3))
        // Reminders off for this event.
        assertNull(reminderStage(1, null))
        assertNull(reminderStage(-1, null))
    }
}

class AlertsTest {
    private fun ev(id: Long, date: Long, kind: DueKind = DueKind.RENEWAL) = DueEvent(kind, id, "Item $id", date)

    @Test
    fun filtersDoneMarksSnoozedAndRespectsOverrides() {
        val events = listOf(ev(1, 5), ev(2, 10), ev(3, 2), ev(4, 50), ev(5, 3))
        val alerts = alertsFor(
            events,
            daysLeft = { it.date },
            lead = { if (it.itemId == 5L) null else 30 }, // item 5 has reminders off
            done = setOf(events[1].key),
            snoozed = mapOf(events[2].key to 2_000L, events[0].key to 500L),
            now = 1_000L,
        )
        // 2 is done, 4 is outside the window, 5 is off; sorted soonest first.
        assertEquals(listOf(3L, 1L), alerts.map { it.event.itemId })
        assertEquals(2_000L, alerts[0].snoozedUntil) // still snoozed
        assertNull(alerts[1].snoozedUntil) // snooze already ended
    }
}

class CategoryTest {
    /** Category is stored by name; these must never change or saved items stop loading. */
    @Test
    fun originalNamesStillExist() {
        val names = Category.entries.map { it.name }
        listOf("APPLIANCE", "ELECTRONICS", "KITCHEN", "FURNITURE", "VEHICLE", "TOOLS", "OTHER")
            .forEach { assertTrue("$it missing", it in names) }
    }

    @Test
    fun onlyHomeAndVehiclesGetAmcAndService() {
        Category.entries.forEach { c ->
            val physical = c.group == Group.HOME || c.group == Group.VEHICLE
            assertEquals(c.name, physical, c.fields.hasAmc)
            assertEquals(c.name, physical, c.fields.hasService)
        }
    }
}


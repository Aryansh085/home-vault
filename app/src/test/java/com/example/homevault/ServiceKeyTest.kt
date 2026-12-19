package com.example.homevault

import com.example.homevault.data.Category
import com.example.homevault.data.Item
import com.example.homevault.data.ServiceRecord
import com.example.homevault.data.buildDueEvents
import com.example.homevault.util.toMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDate

class ServiceKeyTest {
    private val start = LocalDate.now().minusDays(60)
    private val car = Item(id = 1, name = "Car", category = Category.VEHICLE)
    private val service = ServiceRecord(id = 1, itemId = 1, date = start.toMillis(), description = "Service", odometerKm = 10_000, nextDueKm = 15_000)

    private fun eventWithReading(km: Int) =
        buildDueEvents(listOf(car.copy(odometerKm = km, odometerAt = LocalDate.now().toMillis())), emptyList(), listOf(service)).single()

    @Test
    fun distanceServiceKeepsItsKeyWhenTheProjectionMoves() {
        val a = eventWithReading(12_000)
        val b = eventWithReading(11_000) // driven less: projected further out
        assertNotEquals(a.date, b.date)
        assertEquals(a.key, b.key)
    }

    @Test
    fun newNextDueReadingIsANewEvent() {
        val a = eventWithReading(12_000)
        val later = service.copy(id = 2, date = LocalDate.now().minusDays(1).toMillis(), odometerKm = 15_100, nextDueKm = 20_000)
        val b = buildDueEvents(listOf(car.copy(odometerKm = 16_000, odometerAt = LocalDate.now().toMillis())), emptyList(), listOf(service, later))
            .single()
        assertNotEquals(a.key, b.key)
    }

    @Test
    fun dateBasedEventsStillKeyedByDate() {
        val d = LocalDate.now().plusDays(10).toMillis()
        val e = buildDueEvents(listOf(car), emptyList(), listOf(service.copy(nextDueKm = null, nextDueDate = d))).single()
        assertEquals("SERVICE:1:$d", e.key)
    }
}

package com.example.homevault

import com.example.homevault.data.Category
import com.example.homevault.data.Item
import com.example.homevault.data.refiledPapers
import com.example.homevault.data.vehicleFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleRefileTest {
    private val city = Item(id = 1, name = "Honda City", category = Category.VEHICLE, location = "MH 12 AB 1243")
    private fun paper(id: Long, owner: String, category: Category = Category.VEHICLE_PAPERS) =
        Item(id = id, name = "PUC $id", category = category, location = owner)

    @Test
    fun fixingTheRegistrationNumberKeepsThePapers() {
        val items = listOf(city, paper(10, "MH12AB1243"), paper(11, "Honda City"), paper(12, "mh 12 ab 1243", Category.VEHICLE_INSURANCE))
        val fixed = city.copy(location = "MH 12 AB 1234")
        val moved = refiledPapers(city, fixed, items)
        // Filed by the old number: moved. Filed by name: still matches, left as it is.
        assertEquals(setOf(10L, 12L), moved.map { it.id }.toSet())
        assertTrue(moved.all { it.location == "MH 12 AB 1234" })
        val after = items.map { i -> moved.firstOrNull { it.id == i.id } ?: i }.map { if (it.id == 1L) fixed else it }
        assertEquals(3, vehicleFolder(fixed, after).all.size)
    }

    @Test
    fun renamingAVehicleWithoutANumberKeepsThePapers() {
        val bike = Item(id = 2, name = "Splendor", category = Category.VEHICLE)
        val moved = refiledPapers(bike, bike.copy(name = "Splendor Plus"), listOf(bike, paper(10, "splendor")))
        assertEquals(listOf("Splendor Plus"), moved.map { it.location })
    }

    @Test
    fun sharedNameIsLeftAlone() {
        val other = Item(id = 3, name = "Honda City", category = Category.VEHICLE, location = "DL 1 C 1")
        val moved = refiledPapers(city, city.copy(name = "City ZX"), listOf(city, other, paper(10, "Honda City")))
        assertTrue(moved.isEmpty())
    }

    @Test
    fun nothingToDoForNonVehiclesOrUnchangedOnes() {
        val items = listOf(city, paper(10, "MH12AB1243"))
        assertTrue(refiledPapers(city, city.copy(notes = "x"), items).isEmpty())
        val fridge = Item(id = 5, name = "Fridge", location = "Kitchen")
        assertTrue(refiledPapers(fridge, fridge.copy(location = "Hall"), items).isEmpty())
    }
}

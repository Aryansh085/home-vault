package com.example.homevault

import com.example.homevault.data.Category
import com.example.homevault.data.Item
import com.example.homevault.data.VehiclePaper
import com.example.homevault.data.vehicleFolder
import com.example.homevault.data.vehiclePaperKind
import com.example.homevault.ui.people.peopleFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VehicleFolderTest {
    private val city = Item(id = 1, name = "Honda City", category = Category.VEHICLE, location = "MH 12 AB 1234")
    private val activa = Item(id = 2, name = "Activa", category = Category.VEHICLE, location = "MH14XY9")

    private fun paper(id: Long, name: String, owner: String, category: Category = Category.VEHICLE_PAPERS, until: Long? = null) =
        Item(id = id, name = name, category = category, location = owner, warrantyUntil = until)

    @Test
    fun papersAreMatchedByRegistrationOrNameIgnoringSpacesAndCase() {
        val items = listOf(
            city, activa,
            paper(10, "PUC", "mh12-ab-1234"),
            paper(11, "RC book", "Honda City"),
            paper(12, "Car insurance", "MH12AB1234", Category.VEHICLE_INSURANCE),
            paper(13, "PUC", "MH14XY9"), // the Activa's
            paper(14, "FASTag", "MH 12 AB 1234"),
        )
        val f = vehicleFolder(city, items)
        assertEquals(10L, f.main.getValue(VehiclePaper.PUC).id)
        assertEquals(11L, f.main.getValue(VehiclePaper.RC).id)
        assertEquals(12L, f.main.getValue(VehiclePaper.INSURANCE).id)
        assertEquals(listOf(14L), f.others.map { it.id })
    }

    @Test
    fun theNewestPucIsShownAndTheOldOneIsKeptUnderOthers() {
        val f = vehicleFolder(city, listOf(paper(20, "PUC", "Honda City", until = 100), paper(21, "PUC", "Honda City", until = 300)))
        assertEquals(21L, f.main.getValue(VehiclePaper.PUC).id)
        assertEquals(listOf(20L), f.others.map { it.id })
    }

    @Test
    fun kindsAreToldApartByName() {
        assertEquals(VehiclePaper.PUC, vehiclePaperKind(paper(1, "Pollution certificate", "x")))
        assertEquals(VehiclePaper.RC, vehiclePaperKind(paper(1, "Registration certificate", "x")))
        assertNull(vehiclePaperKind(paper(1, "FASTag", "x")))
        // "Fire NOC" etc. aren't vehicle papers at all.
        assertNull(vehiclePaperKind(paper(1, "PUC", "x", Category.CERTIFICATE)))
    }

    @Test
    fun vehiclePapersDontMakePeopleFolders() {
        val people = peopleFrom(listOf(paper(1, "PUC", "Honda City"), Item(id = 2, name = "PAN card", category = Category.ID_DOCUMENT, location = "Papa")), emptyList())
        assertEquals(listOf("papa"), people.map { it.key })
    }
}

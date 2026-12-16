package com.example.homevault

import com.example.homevault.data.Category
import com.example.homevault.data.Group
import com.example.homevault.data.pickableCategories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CategoryMergeTest {
    @Test
    fun everyRetiredCategoryMergesIntoAPickableOne() {
        Category.entries.filter { it.mergedInto != null }.forEach { c ->
            val target = Category.entries.firstOrNull { it.name == c.mergedInto }
            assertNotNull("${c.name} merges into unknown ${c.mergedInto}", target)
            assertNull("${c.name} merges into a retired category", target!!.mergedInto)
        }
    }

    @Test
    fun homeAndVehicleChoicesAreShort() {
        assertEquals(
            listOf("Electrical appliances", "Furniture", "Other"),
            pickableCategories.filter { it.group == Group.HOME }.map { it.label },
        )
        assertEquals(listOf("Vehicle"), pickableCategories.filter { it.group == Group.VEHICLE }.map { it.label })
    }

    @Test
    fun addItemLeavesPersonalIdsToFamilyDocuments() {
        assertEquals(false, com.example.homevault.data.addItemCategories.contains(com.example.homevault.data.Category.ID_DOCUMENT))
        // A vehicle's papers are added from the vehicle's page.
        assertEquals(false, com.example.homevault.data.addItemCategories.contains(com.example.homevault.data.Category.VEHICLE_PAPERS))
    }

    @Test
    fun addItemHasThreeSectionsAndEightChoices() {
        val sections = com.example.homevault.data.addItemSections
        assertEquals(listOf("Home", "Vehicles", "Bills"), sections.map { it.title })
        val all = com.example.homevault.data.addItemCategories
        assertEquals(8, all.size)
        assertEquals(listOf(Category.VEHICLE), sections.single { it.title == "Vehicles" }.categories)
        // Personal cover is added from Family documents; nothing retired is offered.
        listOf(Category.HEALTH_INSURANCE, Category.LIFE_INSURANCE, Category.TRAVEL_INSURANCE, Category.UTILITY, Category.VEHICLE_INSURANCE)
            .forEach { assertEquals("$it offered", false, it in all) }
        assertEquals(true, all.all { it.mergedInto == null })
    }

    @Test
    fun utilitiesMergeIntoBillsAndSubscriptions() {
        assertEquals("SUBSCRIPTION", Category.UTILITY.mergedInto)
        assertEquals("Bills & subscriptions", Category.SUBSCRIPTION.label)
    }
}

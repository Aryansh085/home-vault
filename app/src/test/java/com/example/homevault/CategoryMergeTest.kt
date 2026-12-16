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
        // Papers about things stay.
        assertEquals(true, com.example.homevault.data.addItemCategories.contains(com.example.homevault.data.Category.VEHICLE_PAPERS))
    }
}

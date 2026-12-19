package com.example.homevault

import com.example.homevault.data.Category
import com.example.homevault.data.Item
import com.example.homevault.ui.people.isRenewal
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RenewalTest {
    private val puc = Item(id = 1, name = "PUC", category = Category.VEHICLE_PAPERS, warrantyUntil = 1_000L)

    @Test
    fun laterValidityIsARenewal() = assertTrue(isRenewal(puc, 2_000L))

    @Test
    fun sameOrEarlierValidityFillsInTheExistingPaper() {
        assertFalse(isRenewal(puc, 1_000L))
        assertFalse(isRenewal(puc, 500L))
        assertFalse(isRenewal(puc, null)) // just more details or pages
    }

    @Test
    fun paperWithoutAValidityDateIsNeverRenewed() {
        // Aadhaar, PAN: picking it again adds to the one already saved.
        assertFalse(isRenewal(Item(id = 2, name = "Aadhaar card", category = Category.ID_DOCUMENT), 2_000L))
    }
}

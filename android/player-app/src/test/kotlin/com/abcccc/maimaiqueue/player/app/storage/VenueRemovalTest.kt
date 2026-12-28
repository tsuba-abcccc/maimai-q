package com.abcccc.maimaiqueue.player.app.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VenueRemovalTest {
    private val a = SavedVenue("https://a.example", "同名机厅", "A")
    private val b = SavedVenue("https://b.example", "同名机厅", "B")
    private val c = SavedVenue("https://c.example", "第三家", "C")

    @Test
    fun removingAnotherVenueKeepsTheCurrentOneEvenWithTheSameName() {
        assertEquals(a, venueAfterRemoval(listOf(a, b, c), a, b))
    }

    @Test
    fun removingTheCurrentVenueReturnsToTheLastOtherVenue() {
        assertEquals(b, venueAfterRemoval(listOf(a, b, c), c, c))
        assertEquals(b, venueAfterRemoval(listOf(a, b), a, a))
    }

    @Test
    fun removingTheLastVenueReturnsToWelcome() {
        assertNull(venueAfterRemoval(listOf(a), a, a))
    }
}

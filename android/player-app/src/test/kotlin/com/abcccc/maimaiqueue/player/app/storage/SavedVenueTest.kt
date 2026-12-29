package com.abcccc.maimaiqueue.player.app.storage

import com.abcccc.maimaiqueue.player.PlayerVenueDirectory
import com.abcccc.maimaiqueue.player.PlayerVenueKey
import com.abcccc.maimaiqueue.player.QrLinks
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedVenueTest {
    private val origin = "https://queue.test"
    private val instance = "00000000-0000-0000-0000-000000000001"
    private val a = SavedVenue(origin, "同名店", "AA234567", PlayerVenueKey(instance, instance.dropLast(1) + "2"))
    private val b = SavedVenue(origin, "同名店", "BB234567", PlayerVenueKey(instance, instance.dropLast(1) + "3"))

    @Test
    fun sameAddressAndNameCanKeepTwoQueueKeysAndOneLogin() {
        val list = updatedVenues(listOf(a), b)
        assertEquals(listOf(a, b), list)
        assertNotEquals(a.queueKey, b.queueKey)
        assertNotEquals(a.cacheName, b.cacheName)
        assertEquals(a.sessionKey, b.sessionKey)
        assertTrue(a.sharesSessionWithAnother(list))
        assertFalse(b.sharesSessionWithAnother(listOf(b)))
        assertEquals(b, venueAfterRemoval(list, a, a))
        assertEquals(a, venueAfterRemoval(list, a, b))
        val renamed = a.copy(name = "新名称")
        assertEquals(listOf(b, renamed), updatedVenues(list, renamed))
        assertEquals(renamed, SavedVenue.fromJson(renamed.toJson()))
    }

    @Test
    fun originOnlyRecordsUpgradeOnlyWithMatchingCode() {
        val old = a.copy(key = null)
        assertEquals(old, SavedVenue.fromJson(old.toJson()))
        assertEquals(old, a.legacySource(listOf(old)))
        assertNull(b.legacySource(listOf(old)))
        assertNull(a.legacySource(listOf(old.copy(code = ""))))
        assertEquals(listOf(b, a), updatedVenues(listOf(old, b), a))
        assertNull(SavedVenue.fromJson(a.toJson().apply { remove("venue_id") }))
        assertNull(SavedVenue.fromJson(a.toJson().put("instance_id", "invalid")))
    }

    @Test
    fun aDifferentServerMustNotInheritCredentialsOrContinueAScan() {
        val other = b.copy(origin = "https://other.test")
        val replaced = b.copy(key = b.key!!.copy(instanceId = a.key!!.venueId))
        for (target in listOf(other, replaced)) {
            assertNotEquals(a.sessionKey, target.sessionKey)
            assertFalse(a.sameServer(target))
        }
        assertTrue(a.sameServer(b))
    }

    @Test
    fun pendingSignInCannotResumeAnotherVenuesCode() {
        val registration = "$origin/queue-status?mobile_registration=${"t".repeat(40)}"
        val link = requireNotNull(QrLinks.parse("$registration&venue=BB234567"))
        assertFalse(a.matches(link))
        assertTrue(b.matches(link))
        assertFalse(b.copy(origin = "https://other.test").matches(link))
        assertTrue(a.matches(requireNotNull(QrLinks.parse(registration))))
    }

    @Test
    fun directoryLookupDoesNotSaveTheTargetBeforeConfirmation() {
        val rows = listOf(a, b).map {
            it.toJson().put("id", it.key!!.venueId).put("status", "ACTIVE")
        }
        val directory = PlayerVenueDirectory.parse(
            JSONObject().put("instance", JSONObject().put("instance_id", instance)).put("venues", JSONArray(rows))
        )
        val scan = requireNotNull(QrLinks.parse("$origin/?venue=BB234567&machine=B&on_site=29933044.cVenOjFP1EeQ-_ml"))
        assertFalse(a.matches(scan))
        assertTrue(b.matches(scan))
        assertEquals(b, directory.lookup(origin, a, scan.venueCode))
        assertEquals(a, directory.lookup(origin, a))
        assertNull(directory.lookup(origin, a, "CC234567"))
        assertNull(directory.lookup(origin, null))
    }
}

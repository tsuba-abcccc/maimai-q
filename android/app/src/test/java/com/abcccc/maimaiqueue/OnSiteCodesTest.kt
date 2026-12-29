package com.abcccc.maimaiqueue

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class OnSiteCodesTest {
    // The same values as cloud-server/app.py (on_site_code_key, on_site_code_signature) gives.
    private val token = "t".repeat(40)

    @Test
    fun theKeyAndSignatureAreTheServers() {
        val key = OnSiteCodes.key(token)
        assertEquals(
            "1058e279bf7be4f291f962d35fbbc4dcd30d789ff9ca02128f9164016ddb3258",
            key.joinToString("") { "%02x".format(it) }
        )
        assertEquals("5ZtSLLSm169DbrcW", OnSiteCodes.signature(key, "terminal-1", 29_933_333L, null))
        assertEquals("cVenOjFP1EeQxxml", OnSiteCodes.signature(key, "terminal-1", 29_933_333L, "A"))
    }

    @Test
    fun theLinkNamesTheMinuteAndTheMachine() {
        val codes = OnSiteCodes("https://queue.example.test/queue-status", OnSiteCodes.key(token), "terminal-1", 60_000L, 0L)
        assertEquals(
            "https://queue.example.test/queue-status?on_site=29933333.5ZtSLLSm169DbrcW",
            codes.link(29_933_333L, null)
        )
        assertEquals(
            "https://queue.example.test/queue-status?on_site=29933333.cVenOjFP1EeQxxml&machine=A",
            codes.link(29_933_333L, MachineId.A)
        )
    }

    @Test
    fun aVerifiedVenueReplacesStaleQrParametersBeforeTheFragment() {
        val id = "00000000-0000-0000-0000-000000000011"
        val venue = JSONObject().put("id", id).put("code", "QY234567")
        val payload = JSONObject().put("venue", venue)
        val codes = OnSiteCodes(
            "https://q.test/?entry=%2B&%76enue=OLD&venue=STALE&machine=B&account_binding=old&entry=#here",
            OnSiteCodes.key(token), "terminal-1", 60_000L, 0L, onSiteVenueCode(payload, id)
        )
        assertEquals(
            "https://q.test/?entry=%2B&entry=&venue=QY234567&on_site=29933333.cVenOjFP1EeQxxml&machine=A#here",
            codes.link(29_933_333L, MachineId.A)
        )
        assertEquals(
            "https://q.test/?entry=%2B&entry=&venue=QY234567&on_site=29933333.5ZtSLLSm169DbrcW#here",
            codes.link(29_933_333L, null)
        )
        assertThrows(IllegalArgumentException::class.java) { onSiteVenueCode(payload, "other") }
        venue.put("status", "DISABLED")
        assertThrows(IllegalArgumentException::class.java) { onSiteVenueCode(payload, id) }
        assertNull(onSiteVenueCode(JSONObject(), null))
    }

    @Test
    fun theMinutesAreTheServers() {
        // The tablet is 90 seconds behind the server.
        val codes = OnSiteCodes("https://x.test/", OnSiteCodes.key(token), "terminal-1", 60_000L, 90_000L)
        assertEquals(2L, codes.step(30_000L))
        assertEquals(60_000L, codes.millisUntilNextStep(30_000L))
        assertEquals(1L, codes.millisUntilNextStep(89_999L))
    }
}

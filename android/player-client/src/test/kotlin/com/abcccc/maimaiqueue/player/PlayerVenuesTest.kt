package com.abcccc.maimaiqueue.player

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerVenuesTest {
    private val instance = "00000000-0000-0000-0000-000000000001"
    private val a = PlayerVenueKey(instance, instance.dropLast(1) + "2")
    private val b = PlayerVenueKey(instance, instance.dropLast(1) + "3")
    private val first = JSONObject().put("id", a.venueId).put("name", "同名店")
        .put("status", "ACTIVE").put("code", "AA234567").put("city", "杭州")
        .put("description", "靠近车站。")
    private val second = JSONObject().put("id", b.venueId).put("name", "同名店")
        .put("status", "ACTIVE").put("code", "BB234567")
    private fun payload(vararg rows: JSONObject) = JSONObject()
        .put("instance", JSONObject().put("instance_id", instance))
        .put("venues", JSONArray(rows.toList()))

    @Test
    fun resolvesSavedIdentityAndLegacyLinksWithoutGuessing() {
        val directory = PlayerVenueDirectory.parse(payload(first, second))
        val (one, two) = directory.venues
        assertEquals("杭州", one.city)
        assertEquals("靠近车站。", one.description)
        assertEquals(VenueChoice.Choose, directory.resolve())
        assertEquals(VenueChoice.Selected(two), directory.resolve(legacyCode = second.getString("code")))
        assertEquals(VenueChoice.Selected(one), directory.resolve(a, scannedCode = one.code))
        assertEquals(VenueChoice.ConfirmScan(two), directory.resolve(a, scannedCode = two.code))
        assertEquals(VenueChoice.Unavailable, directory.resolve(a, scannedCode = "CC234567"))
        assertEquals(VenueChoice.Choose, directory.resolve(a.copy(instanceId = b.venueId), one.code))
        val single = PlayerVenueDirectory.parse(payload(second))
        assertEquals(VenueChoice.Selected(two), single.resolve())
        assertEquals(VenueChoice.Choose, single.resolve(a))
        assertEquals(VenueChoice.Choose, single.resolve(legacyCode = one.code))
        assertEquals(VenueChoice.Unavailable, PlayerVenueDirectory.parse(payload()).resolve())
        assertThrows(IllegalArgumentException::class.java) { PlayerVenueDirectory.parse(payload(first, first)) }
        assertThrows(IllegalArgumentException::class.java) {
            PlayerVenueDirectory.parse(payload(first.put("status", "DISABLED")))
        }
    }

    @Test
    fun publicDiscoveryDoesNotSendSessionOrVenueAndOnly404MeansLegacy() {
        val requests = mutableListOf<PlayerHttpRequest>()
        val api = PlayerApi("https://q.test", { request ->
            requests.add(request)
            val body = if (request.url.endsWith("/queue-instance")) {
                payload()
            } else {
                payload(first, second).apply { remove("instance") }
            }
            PlayerHttpResponse(200, body.toString())
        }, a) { "signed-in" }
        assertEquals(2, api.readVenueDirectory()?.venues?.size)
        assertEquals(2, requests.size)
        assertTrue(requests.all { "Authorization" !in it.headers && "X-Queue-Venue-ID" !in it.headers })
        fun server(status: Int) = PlayerApi("https://q.test", { PlayerHttpResponse(status, "{}") }) { null }
        assertNull(server(404).readVenueDirectory())
        assertThrows(PlayerApiException::class.java) { server(503).readVenueDirectory() }
        assertThrows(IllegalArgumentException::class.java) { server(200).readVenueDirectory() }
    }

    @Test
    fun interleavedScansAndRetriesKeepTheOriginalTarget() {
        val requests = mutableListOf<PlayerHttpRequest>()
        val api = PlayerApi("https://q.test", { request ->
            requests.add(request)
            PlayerHttpResponse(200, "{}")
        }) { "shared" }
        val left = api.forVenue(a)
        val right = api.forVenue(b)
        left.openOnSite(JSONObject())
        right.readQueueStatus()
        left.openOnSite(JSONObject())
        left.readScanSession("token")
        right.readScanSession("another")
        left.submitScan("token", JSONObject())
        left.readScanResult("token")
        assertEquals(listOf(a, b, a, a, b, a, a).map { it.venueId },
            requests.map { it.headers["X-Queue-Venue-ID"] })
        assertTrue(requests.all { it.headers["Authorization"] == "Bearer shared" })
    }
}

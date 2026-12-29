package com.abcccc.maimaiqueue

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ManagementVenuesTest {
    private val a = ManagedVenue("a", "001", "星港", "", "", true)
    private val b = a.copy(id = "b", code = "002")

    @Test
    fun chooseOnlyAnUnambiguousActiveVenue() {
        assertNull(selectedManagementVenue(emptyList(), null))
        assertNull(selectedManagementVenue(listOf(a, b), null))
        assertEquals("a", selectedManagementVenue(listOf(a), null))
        assertEquals("b", selectedManagementVenue(listOf(a, b), "b"))
        assertNull(selectedManagementVenue(listOf(a), "b"))
    }

    @Test
    fun disabledAndUnnamedVenuesStayInManagementOnly() {
        val directory = parseManagementDirectory(
            """{"instance":{"instance_id":"x","code":"abc","name":null},
                "venues":[{"id":"a","code":"001","status":"ACTIVE","name":"星港"},
                          {"id":"b","code":"002","status":"DISABLED","name":null}]}"""
        )
        assertEquals("x", directory.id)
        assertEquals(listOf(a), directory.active)
        assertEquals("未命名机厅", directory.venues.last().label)
    }

    @Test
    fun onlyRejectedDeletionsRequestProfileRecovery() {
        val result = JSONObject().put("type", "DELETE_PLAYER_PROFILE").put("status", "APPLIED")
        assertFalse(isRefusedProfileDeletion(result))
        assertTrue(isRefusedProfileDeletion(result.put("status", "REJECTED")))
        assertFalse(isRefusedProfileDeletion(result.put("type", "UPDATE_PLAYER_PROFILE")))
    }
}

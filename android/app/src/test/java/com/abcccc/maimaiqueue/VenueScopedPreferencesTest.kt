package com.abcccc.maimaiqueue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class VenueScopedPreferencesTest {
    @Test
    fun scopedPreferenceNameUsesBothStableIdsWithoutAColon() {
        val context = TerminalVenueContext(
            instanceId = "00000000-0000-0000-0000-000000000051",
            venueId = "00000000-0000-0000-0000-000000000052"
        )

        val name = venueScopedPreferencesName("queue_state", context)

        assertEquals(
            "queue_state_00000000-0000-0000-0000-000000000051_00000000-0000-0000-0000-000000000052",
            name
        )
        assertFalse(name.contains(':'))
    }
}

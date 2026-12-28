package com.abcccc.maimaiqueue.player

import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 更改游玩偏好: what counts as a change (the choice shown when the panel opens does not). */
class PreferenceChangeMadeTest {
    private fun registration(fields: JSONObject.() -> Unit = {}) = AccountRegistration.fromJson(
        JSONObject().put("registration_id", "r1").put("display_id", "北川").put("machine_id", "A")
            .put("machine_name", "左侧·机台 A").put("position", "WAITING").put("position_index", 1)
            .put("preference", "SOLO").put("machine_capacity", 2).put("machine_operational", true).apply(fields)
    )

    @Test
    fun theChoiceShownOnOpeningIsNotAChange() {
        val own = registration()
        // The commands still hold the preference (the website sends it), but nothing was changed.
        assertTrue(QueueActions.preferenceChangeCommands(own, PlayPreference.SOLO, passing = false).isNotEmpty())
        assertFalse(QueueActions.preferenceChangeMade(own, PlayPreference.SOLO, passing = false))
        assertFalse(QueueActions.preferenceChangeMade(own, PlayPreference.SOLO, pairedTick = false, passing = false))
    }

    @Test
    fun anotherPreferenceOrAnotherBoxIsAChange() {
        val own = registration()
        assertTrue(QueueActions.preferenceChangeMade(own, PlayPreference.OPEN_TO_JOIN))
        assertTrue(QueueActions.preferenceChangeMade(own, PlayPreference.SOLO, passing = true))
        assertTrue(QueueActions.preferenceChangeMade(own, PlayPreference.SOLO, pairedTick = true, passing = false))
    }

    @Test
    fun aFixedPairChangesOnlyOnceAPreferenceIsChosen() {
        val paired = registration { put("fixed_pair", true).put("fixed_pair_id", "p1") }
        assertFalse(QueueActions.preferenceChangeMade(paired, null, pairPassing = false))
        assertTrue(QueueActions.preferenceChangeMade(paired, null, pairPassing = true))
        // Choosing a preference releases the pair, also the one the registration already has.
        assertTrue(QueueActions.preferenceChangeMade(paired, PlayPreference.SOLO))
    }

    @Test
    fun withoutARegistrationNothingChanges() {
        assertFalse(QueueActions.preferenceChangeMade(null, PlayPreference.SOLO))
    }
}

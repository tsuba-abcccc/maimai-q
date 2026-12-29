package com.abcccc.maimaiqueue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerProfileFieldClockTest {
    @Test
    fun clockOrderUsesCounterThenStableWriterAndChangeIds() {
        val first = PlayerProfileFieldClock(3L, "writer-a", "change-a")
        assertTrue(PlayerProfileFieldClock(4L, "writer-z", "change-z") > first)
        assertTrue(PlayerProfileFieldClock(3L, "writer-b", "change-a") > first)
        assertTrue(PlayerProfileFieldClock(3L, "writer-a", "change-b") > first)
        assertEquals(0, first.compareTo(PlayerProfileFieldClock(3L, "writer-a", "change-a")))
    }

    @Test
    fun olderOrEqualIncomingClockCannotReplaceTheLocalClock() {
        val local = PlayerProfileFieldClock(5L, "writer-b", "change-b")
        val older = PlayerProfileFieldClock(5L, "writer-a", "change-z")

        assertFalse(shouldApplyPlayerProfileFieldClock(older, local))
        assertTrue(shouldApplyPlayerProfileFieldClock(local, null))
        assertFalse(shouldApplyPlayerProfileFieldClock(local, local))
    }

    @Test
    fun mergingClockMapsKeepsTheWinnerForEachField() {
        val local = mapOf(
            PlayerProfileSyncField.NICKNAME to PlayerProfileFieldClock(2L, "a", "old"),
            PlayerProfileSyncField.GENDER to PlayerProfileFieldClock(4L, "a", "same")
        )
        val incoming = mapOf(
            PlayerProfileSyncField.NICKNAME to PlayerProfileFieldClock(3L, "b", "new"),
            PlayerProfileSyncField.GENDER to PlayerProfileFieldClock(3L, "b", "older"),
            PlayerProfileSyncField.QQ_NUMBER to PlayerProfileFieldClock(1L, "b", "added")
        )

        assertEquals(
            mapOf(
                PlayerProfileSyncField.NICKNAME to incoming.getValue(PlayerProfileSyncField.NICKNAME),
                PlayerProfileSyncField.GENDER to local.getValue(PlayerProfileSyncField.GENDER),
                PlayerProfileSyncField.QQ_NUMBER to incoming.getValue(PlayerProfileSyncField.QQ_NUMBER)
            ),
            mergePlayerProfileFieldClocks(local, incoming)
        )
    }

    @Test
    fun localStampingAddsClocksOnlyToChangedFields() {
        val oldClock = PlayerProfileFieldClock(2L, "writer-a", "old")
        val previous = sampleProfile().copy(
            fieldClocks = mapOf(PlayerProfileSyncField.NICKNAME to oldClock)
        )
        val updated = previous.copy(nickname = "新昵称")
        var counter = 10L

        val stamped = stampChangedPlayerProfileFields(
            previous = previous,
            updated = updated,
            nextClock = {
                counter += 1L
                PlayerProfileFieldClock(counter, "writer-local", "change-$counter")
            }
        )

        assertEquals(11L, stamped.fieldClocks.getValue(PlayerProfileSyncField.NICKNAME).counter)
        assertEquals(oldClock, previous.fieldClocks.getValue(PlayerProfileSyncField.NICKNAME))
        assertEquals(
            oldClock,
            stampChangedPlayerProfileFields(previous, previous, { oldClock })
                .fieldClocks.getValue(PlayerProfileSyncField.NICKNAME)
        )
    }

    @Test
    fun aStaleDraftDoesNotDropUneditedClocksOrStampServerPermissions() {
        val clock = PlayerProfileFieldClock(300, "tablet-b", "previous")
        val original = sampleProfile().withFieldClock("nickname", clock)
        var observed = clock.counter
        val updated = stampChangedPlayerProfileFields(
            original, sampleProfile().copy(defaultPreference = ProfilePlayPreference.ASK_EVERY_TIME,
                terminalEditingAllowed = false)
        ) { PlayerProfileFieldClock(++observed, "tablet-a", "changed") }
        assertEquals(clock, updated.fieldClocks["nickname"])
        assertEquals(301L, updated.fieldClocks["default_preference"]?.counter)
        assertFalse("terminal_editing_allowed" in updated.fieldClocks)
    }

    private fun sampleProfile() = PlayerProfile(
        id = "profile-1",
        nickname = "旧昵称",
        gender = PlayerGender.UNDISCLOSED,
        defaultPreference = ProfilePlayPreference.OPEN_TO_JOIN
    )
}

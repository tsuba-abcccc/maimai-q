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
}

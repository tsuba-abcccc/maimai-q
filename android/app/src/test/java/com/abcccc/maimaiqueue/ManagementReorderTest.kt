package com.abcccc.maimaiqueue

import org.junit.Assert.assertEquals
import org.junit.Test

/** 调整等待顺序 by 单份登记 (1.4.0): what moves as one, and the numbers shown beside it. */
class ManagementReorderTest {
    private fun registration(id: String, pairId: String? = null) = ManagementRegistration(
        registrationId = id,
        displayId = id,
        profileId = null,
        qqNumber = null,
        preference = "OPEN_TO_JOIN",
        position = "WAITING",
        waitingPosition = null,
        pendingCheckIn = false,
        deferredOnce = false,
        temporarilyAway = false,
        fixedPair = pairId != null,
        fixedPairId = pairId,
        temporaryAwaySkippedTurns = 0,
        skipsOneTurn = false,
        deferOneRoundUsed = false,
        nextGroup = null
    )

    private fun positions(vararg registrations: List<ManagementRegistration>) =
        registrations.mapIndexed { index, list ->
            ManagementWaitingPosition(index + 1, list, estimatedWaitMinutes = null, commonPlayPreview = null)
        }

    private fun ids(units: List<ManagementReorderUnit>) = units.map { unit -> unit.registrations.map { it.registrationId } }

    @Test
    fun everyRegistrationMovesOnItsOwnAndRemembersItsPosition() {
        val units = managementReorderUnits(
            positions(listOf(registration("a"), registration("b")), listOf(registration("c")))
        )
        assertEquals(listOf(listOf("a"), listOf("b"), listOf("c")), ids(units))
        assertEquals(listOf(1, 1, 2), units.map { it.formerPosition })
    }

    @Test
    fun aSolePairCanSwapWithoutSeparating() {
        val units = managementReorderUnits(positions(listOf(registration("a", "p"), registration("b", "p"))))
        assertEquals(listOf(listOf("b"), listOf("a")), ids(units.reversed()))
    }

    @Test
    fun aFixedPairMovesAsOne() {
        val units = managementReorderUnits(
            positions(
                listOf(registration("a", "p"), registration("b", "p")),
                listOf(registration("c")),
                listOf(registration("d", "q"), registration("e", "q"))
            )
        )
        assertEquals(listOf(listOf("a", "b"), listOf("c"), listOf("d", "e")), ids(units))
        assertEquals(listOf(1, 2, 3), units.map { it.formerPosition })
    }

    @Test
    fun twoPairsSideBySideStayTwoPairs() {
        // Never three or four in one row, and two pairs that only stand next to each other stay apart.
        val units = managementReorderUnits(
            positions(
                listOf(registration("a", "p"), registration("b", "p")),
                listOf(registration("c", "q"), registration("d", "q"))
            )
        )
        assertEquals(listOf(listOf("a", "b"), listOf("c", "d")), ids(units))
    }

    @Test
    fun theNumbersFollowTheNewOrder() {
        val units = managementReorderUnits(
            positions(listOf(registration("a"), registration("b", "p"), registration("c", "p")), listOf(registration("d")))
        )
        // a, (b c), d moved to (b c), d, a: the pair is 1、2, d is 3, a is 4.
        val order = listOf(1, 2, 0)
        assertEquals(listOf("1、2", "3", "4"), order.indices.map { managementReorderUnitLabel(units, order, it) })
        val unchanged = listOf(0, 1, 2)
        assertEquals(listOf("1", "2、3", "4"), unchanged.indices.map { managementReorderUnitLabel(units, unchanged, it) })
    }
}

package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.player.QueueMachine
import com.abcccc.maimaiqueue.player.QueuePosition
import com.abcccc.maimaiqueue.player.QueueRegistration
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.player.RegistrationExtras
import com.abcccc.maimaiqueue.player.app.data.VenueScreenData
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueOperationTest {
    private fun player(id: String) = QueueRegistration(id, id, "OPEN_TO_JOIN")
    private fun position(index: Int, vararg people: QueueRegistration) = QueuePosition(
        registrations = people.toList(), fixedPair = false, estimatedWaitMinutes = 5,
        estimatedWaitUncertain = false, estimatedWaitUpperMinutes = null, capacity = 2,
        positionId = "p$index", commonPlayPreview = null, index = index
    )

    private val snapshot = QueueSnapshot.read(
        JSONObject("""{"machines":{"A":{"id":"A","name":"机台 A","operational":true}}}"""), 1000000L
    )
    private val target = player("柚子")
    private val first = position(1, player("星野"))
    private val second = position(2, target, player("小雨"))
    private val machine = snapshot.machines.first().copy(
        playing = listOf(player("小夏")), playingStartedAt = 500000L,
        waitingPositions = listOf(first, second)
    )

    private fun view(current: QueueMachine, extras: Map<String, RegistrationExtras> = emptyMap()) = QueueView(
        VenueScreenData(snapshot = snapshot.copy(machines = listOf(current)), queueRevision = 7, registrationExtras = extras),
        1000000L, true, "测试机厅", emptyMap()
    )

    private val operations = QueueOperations({ null }, { null }) {}
    private fun start(step: OperationStep = OperationStep.NoShow) {
        val playing = step == OperationStep.EndRound
        operations.start(step, machine, if (playing) machine.playing else listOf(target), playing, playing, view(machine))
    }

    private fun unchanged(current: QueueMachine, extras: Map<String, RegistrationExtras> = emptyMap()) =
        operations.viewOf(operations.flow!!, view(current, extras))!!.unchanged

    @Test
    fun rejectsChangedPositionOrNeighbourEvenWhenTheNextPlayersAreUnchanged() {
        start()
        val extra = position(3, player("阿雨"))
        assertFalse(unchanged(machine.copy(waitingPositions = listOf(first, extra, second))))
        assertFalse(unchanged(machine.copy(waitingPositions = listOf(first, position(2, target, player("阿雨"))))))
        assertFalse(unchanged(machine.copy(waitingPositions = listOf(first))))
    }

    @Test
    fun rejectsAChangedNoShowOrCheckInStatus() {
        start()
        fun withTarget(updated: QueueRegistration) = machine.copy(
            waitingPositions = listOf(first, position(2, updated, second.registrations.last()))
        )
        assertFalse(unchanged(withTarget(target.copy(noShowCount = 1))))
        assertFalse(unchanged(withTarget(target.copy(onlineRegistrationPendingCheckIn = true))))
        assertFalse(unchanged(withTarget(target.copy(fixedPair = true, fixedPairId = "pair"))))
        assertFalse(unchanged(machine, mapOf("柚子" to RegistrationExtras(deferOneRoundUsed = true))))
        assertFalse(unchanged(machine, mapOf("柚子" to RegistrationExtras(onlineRegistrationNotPlayed = true))))
    }

    @Test
    fun toleratesUpdatedWaitEstimatesAndUnrelatedRegistrations() {
        start()
        assertTrue(unchanged(machine.copy(waitingPositions = listOf(
            first, second.copy(estimatedWaitMinutes = 4, registrations = listOf(
                target.copy(ownEstimatedWaitMinutes = 4), second.registrations.last()
            )), position(3, player("阿雨"))
        ))))
    }

    @Test
    fun aNewRoundWithTheSamePlayersRequiresConfirmationAgain() {
        start(OperationStep.EndRound)
        assertTrue(operations.flow!!.fromMachineHeading)
        assertTrue(unchanged(machine))
        assertFalse(unchanged(machine.copy(playingStartedAt = 900000L)))
        assertFalse(unchanged(machine.copy(operational = false)))
        assertFalse(unchanged(machine.copy(waitingPositions = listOf(second))))
    }
}

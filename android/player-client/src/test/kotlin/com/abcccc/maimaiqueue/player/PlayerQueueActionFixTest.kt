package com.abcccc.maimaiqueue.player

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.4.1 (tmp/claude-work/fix-1.4.1-spec.md 二, 四): 结束本轮 on 位置 A1, the operations of another
 * player's single registration (补入至游玩位置 included), 结束本轮 on the machine's heading, and the
 * on-site code sent for the confirmation alone. Until the website's fixtures hold these cases.
 */
class PlayerQueueActionFixTest {
    private val now = 1_765_700_000_000L
    private val minute = 60_000L

    private fun registration(id: String, fixedPair: Boolean = false, pending: Boolean = false, deferred: Boolean = false) =
        QueueRegistration(
            displayId = "玩家$id",
            registrationId = id,
            preference = "OPEN_TO_JOIN",
            fixedPair = fixedPair,
            fixedPairId = if (fixedPair) "pair" else null,
            deferredOnce = deferred,
            onlineRegistrationPendingCheckIn = pending
        )

    private fun position(index: Int, vararg registrations: QueueRegistration) = QueuePosition(
        registrations = registrations.toList(),
        fixedPair = registrations.size == 2 && registrations.all { it.fixedPair },
        estimatedWaitMinutes = null,
        estimatedWaitUncertain = false,
        estimatedWaitUpperMinutes = null,
        capacity = 2,
        positionId = "p$index",
        commonPlayPreview = null,
        index = index
    )

    private fun machine(
        playing: List<QueueRegistration>,
        waiting: List<QueuePosition>,
        operational: Boolean = true,
        startedAt: Long? = now - 10 * minute,
        capacity: Int = 2
    ) = QueueMachine(
        id = "A",
        name = "机台 A",
        stableId = "s",
        groupId = null,
        remark = "",
        configuration = MachineConfiguration("", "MAIMAI_DX", "", "CHINA", "", "", false, capacity, 12, 15),
        capacity = capacity,
        synced = true,
        operational = operational,
        stopReason = null,
        stopReasonDetail = null,
        playingStartedAt = startedAt,
        playing = playing,
        waitingPositions = waiting,
        registrationCount = playing.size + waiting.sumOf { it.registrations.size },
        pairedMachineId = null
    )

    private fun access(
        own: String? = "own",
        reason: String? = null,
        operations: List<String> = emptyList()
    ) = PlayerQueueAccess(
        allowed = reason == null,
        reason = reason,
        reasonText = "",
        operatorName = "北川",
        registrationId = own,
        operations = operations
    )

    private val noExtras = emptyMap<String, RegistrationExtras>()

    // ---- 结束本轮 on 位置 A1 -----------------------------------------------------------------------

    @Test
    fun theGroupThatEntersNextOffersTheRoundsEndWithTheTerminalsSentence() {
        val a1 = position(0, registration("n1"))
        val a2 = position(1, registration("w2"))
        val machine = machine(listOf(registration("p1")), listOf(a1, a2))
        val actions = PlayerQueueActions.positionActions(access(), machine, a1.registrations, false, noExtras, now, true, false)!!
        val endRound = actions.endRound!!
        assertTrue(endRound.enabled)
        assertTrue(endRound.removeCurrent)
        assertEquals(
            "结束游玩位置 A 中的本轮游玩，并选择本轮玩家的登记与下一轮的处理方式。这个位置中的登记不属于本轮玩家。",
            endRound.description
        )
        // Not on 位置 A2, nor on 位置 A1 while nobody plays.
        assertNull(PlayerQueueActions.positionActions(access(), machine, a2.registrations, false, noExtras, now, true, false)!!.endRound)
        val idle = machine(emptyList(), listOf(a1, a2))
        assertNull(PlayerQueueActions.positionActions(access(), idle, a1.registrations, false, noExtras, now, true, false)!!.endRound)
        // The playing position's own part keeps no sentence.
        assertEquals("", PlayerQueueActions.positionActions(access(), machine, machine.playing, true, noExtras, now, true, false)!!.endRound!!.description)
    }

    @Test
    fun theRoundsEndOnA1FollowsThePlayingPosition() {
        val a1 = position(0, registration("own"))
        val playing = listOf(registration("p1"))
        // The player waits in 位置 A1, not in the playing position: the removal stays offered.
        val machine = machine(playing, listOf(a1))
        val own = PlayerQueueActions.positionActions(access(), machine, a1.registrations, false, noExtras, now, true, false)!!.endRound!!
        assertTrue(own.enabled)
        assertTrue(own.removeCurrent)
        // The player plays: no removal of the round, and grey during closing grace.
        val playingOwn = machine(listOf(registration("own")), listOf(position(0, registration("n1"))))
        val next = playingOwn.waitingPositions[0].registrations
        assertFalse(PlayerQueueActions.positionActions(access(), playingOwn, next, false, noExtras, now, true, false)!!.endRound!!.removeCurrent)
        val grace = PlayerQueueActions.positionActions(access(), playingOwn, next, false, noExtras, now, true, false, closingGrace = true)!!.endRound!!
        assertFalse(grace.enabled)
        assertEquals(PlayerQueueCopy.OWN_REMOVAL_TEXT, grace.reason)
        // A round that has just started, a stopped machine.
        val fresh = machine(playing, listOf(a1), startedAt = now - minute)
        assertEquals(
            PlayerQueueCopy.ROUND_JUST_STARTED_TEXT,
            PlayerQueueActions.positionActions(access(), fresh, a1.registrations, false, noExtras, now, true, false)!!.endRound!!.reason
        )
        val stopped = machine(playing, listOf(a1), operational = false)
        assertEquals(
            PlayerQueueCopy.QUEUE_MACHINE_STOPPED_REASON,
            PlayerQueueActions.positionActions(access(), stopped, a1.registrations, false, noExtras, now, true, false)!!.endRound!!.reason
        )
        // Under the scan gate: grey, the gate says why.
        val gated = PlayerQueueActions.positionActions(access(reason = "ON_SITE_CONFIRMATION_REQUIRED"), machine, a1.registrations, false, noExtras, now, true, false)!!
        assertTrue(gated.gate!!.scan)
        assertFalse(gated.endRound!!.enabled)
        assertEquals("", gated.endRound!!.reason)
    }

    // ---- 单份登记 ----------------------------------------------------------------------------------

    @Test
    fun onlyAnotherPlayersRegistrationOfThisMachineHasOperations() {
        val other = registration("o1")
        val machine = machine(listOf(registration("own"), other), listOf(position(0, registration("w1"))))
        assertNull(PlayerQueueActions.registrationActions(null, machine, other, true, noExtras, now, true, false))
        assertNull(PlayerQueueActions.registrationActions(access(), machine, machine.playing[0], true, noExtras, now, true, false))
        // Not one of this machine's (a preview of the other machine of a pair).
        assertNull(PlayerQueueActions.registrationActions(access(), machine, registration("elsewhere"), false, noExtras, now, true, false))
        val actions = PlayerQueueActions.registrationActions(access(), machine, other, true, noExtras, now, true, false)!!
        assertNull(actions.gate)
        assertEquals(RemovePart("移除登记", enabled = true, reason = ""), actions.remove)
    }

    @Test
    fun aFixedPairIsReportedAbsentTogetherAndNeverThroughTheOwnPartner() {
        // Review 2026-12-16: one of a fixed pair used to be reported alone.
        val partner = registration("p2", fixedPair = true)
        val reported = registration("p1", fixedPair = true)
        val machine = machine(listOf(registration("x")), listOf(position(0, reported, partner)))
        assertEquals(listOf("p1", "p2"), PlayerQueueActions.noShowRegistrationsOf(machine, reported).map { it.registrationId })
        assertEquals(listOf("x"), PlayerQueueActions.noShowRegistrationsOf(machine, machine.playing[0]).map { it.registrationId })
        val ownPair = PlayerQueueActions.registrationActions(access(own = "p2"), machine, reported, false, noExtras, now, true, false)!!
        assertEquals(NoShowPart("这组玩家未到场", PlayerQueueCopy.OWN_NO_SHOW_TEXT, enabled = false), ownPair.noShow)
        val othersPair = PlayerQueueActions.registrationActions(access(), machine, reported, false, noExtras, now, true, false)!!
        assertEquals(true, othersPair.noShow!!.enabled)
    }

    @Test
    fun oneWaitingRegistrationExplainsWhyOrderCannotBeAdjustedAndAFixedPairKeepsTheEntry() {
        val one = machine(listOf(registration("p1")), listOf(position(0, registration("only"))))
        val single = PlayerQueueActions.registrationActions(access(), one, one.waitingPositions[0].registrations[0], false, noExtras, now, true, false)!!
        assertEquals(PlayerQueueCopy.NO_ORDER_ADJUSTMENT_DESCRIPTION, single.correction!!.description)
        assertTrue(single.correction.onlyOnTerminal)

        val pair = machine(
            listOf(registration("p1")),
            listOf(position(0, registration("pair-a", fixedPair = true), registration("pair-b", fixedPair = true)))
        )
        val pairActions = PlayerQueueActions.registrationActions(access(), pair, pair.waitingPositions[0].registrations[0], false, noExtras, now, true, false)!!
        assertEquals("只能在现场终端上调整这份登记在等待顺序中的先后。", pairActions.correction!!.description)
        assertTrue(pairActions.correction.onlyOnTerminal)
    }

    @Test
    fun withdrawingOneRegistrationOfThePlayingPositionSaysWhatHappensToTheOther() {
        val alone = machine(listOf(registration("p1")), emptyList())
        assertEquals(
            CorrectionPart(PlayerQueueActions.RETURN_PLAYING_TO_WAITING_FRONT, "撤回至等待顺序", "将这份登记撤回等待顺序，游玩位置 A 会保持空缺。", true),
            PlayerQueueActions.registrationActions(access(), alone, alone.playing[0], true, noExtras, now, true, false)!!.correction
        )
        val pair = machine(listOf(registration("p1", fixedPair = true), registration("p2", fixedPair = true)), emptyList())
        assertEquals(
            "只撤回这份登记；确认后会解除固定组合，另一份登记继续留在游玩位置 A。",
            PlayerQueueActions.registrationActions(access(), pair, pair.playing[0], true, noExtras, now, true, false)!!.correction!!.description
        )
        val shared = machine(listOf(registration("p1"), registration("p2")), emptyList())
        assertEquals(
            "只撤回这份登记；另一份登记会继续留在游玩位置 A，双方游玩偏好保持不变。",
            PlayerQueueActions.registrationActions(access(), shared, shared.playing[1], true, noExtras, now, true, false)!!.correction!!.description
        )
        // A stopped machine: grey, its reason in place of the sentence.
        val stopped = machine(listOf(registration("p1")), emptyList(), operational = false)
        val correction = PlayerQueueActions.registrationActions(access(), stopped, stopped.playing[0], true, noExtras, now, true, false)!!.correction!!
        assertFalse(correction.enabled)
        assertEquals(PlayerQueueCopy.QUEUE_MACHINE_STOPPED_REASON, correction.description)
    }

    @Test
    fun theNoShowOfOneRegistrationFollowsTheTerminal() {
        val a1 = position(0, registration("n1"), registration("n2"))
        val a2 = position(1, registration("w1"))
        val machine = machine(listOf(registration("p1")), listOf(a1, a2))
        val playing = PlayerQueueActions.registrationActions(access(), machine, machine.playing[0], true, noExtras, now, true, false)!!
        assertEquals(NoShowPart("这名玩家未到场", "由现场其他玩家报告这名玩家未到场。", true), playing.noShow)
        // One of the group that enters next.
        assertTrue(PlayerQueueActions.registrationActions(access(), machine, a1.registrations[1], false, noExtras, now, true, false)!!.noShow!!.enabled)
        // Further back: not its turn yet. It still has the terminal-only order correction.
        val later = PlayerQueueActions.registrationActions(access(), machine, a2.registrations[0], false, noExtras, now, true, false)!!
        assertEquals(NoShowPart("这名玩家未到场", "现在还未轮到这名玩家游玩，不能记录为未到场。", false), later.noShow)
        assertEquals(PlayerQueueActions.ADJUST_WAITING_ORDER, later.correction!!.action)
        val pending = machine(listOf(registration("p1")), listOf(position(0, registration("x", pending = true))))
        assertNull(PlayerQueueActions.registrationActions(access(), pending, pending.waitingPositions[0].registrations[0], false, noExtras, now, true, false)!!.noShow)
    }

    @Test
    fun underTheScanGateEverythingIsGreyAndTheSentencesStay() {
        val machine = machine(listOf(registration("p1")), emptyList())
        val actions = PlayerQueueActions.registrationActions(access(reason = "ON_SITE_CONFIRMATION_REQUIRED"), machine, machine.playing[0], true, noExtras, now, true, false)!!
        assertEquals(PlayerQueueGate(true, PlayerQueueCopy.ON_SITE_CONFIRMATION_TITLE, PlayerQueueCopy.ON_SITE_CONFIRMATION_TEXT), actions.gate)
        assertFalse(actions.remove.enabled)
        assertFalse(actions.correction!!.enabled)
        assertEquals("将这份登记撤回等待顺序，游玩位置 A 会保持空缺。", actions.correction!!.description)
        assertFalse(actions.noShow!!.enabled)
        assertEquals("由现场其他玩家报告这名玩家未到场。", actions.noShow!!.description)
    }

    @Test
    fun movingIntoThePlayingPositionIsOfferedOnlyWhereTheTerminalCarriesItOut() {
        val move = PlayerQueueActions.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND
        val a1 = position(0, registration("n1"))
        val machine = machine(listOf(registration("p1")), listOf(a1, position(1, registration("w1"))))
        val next = a1.registrations[0]
        // A server or terminal that does not list the remote move still exposes terminal-only order correction.
        assertEquals(PlayerQueueActions.ADJUST_WAITING_ORDER, PlayerQueueActions.registrationActions(access(), machine, next, false, noExtras, now, true, false)!!.correction!!.action)
        val offered = PlayerQueueActions.registrationActions(access(operations = listOf(move)), machine, next, false, noExtras, now, true, false)!!.correction
        assertEquals(
            CorrectionPart(move, "补入至游玩位置", "如果现场已有两名玩家共同游玩，但屏幕上的游玩位置 A 中只有一份登记，可将这份登记补入其中。", true, secondaryDescription = "或者在现场终端上调整这份登记在等待顺序中的先后。"),
            offered
        )
        // Further back, with two playing, on a single-player machine and for a deferred registration,
        // the terminal-only order correction remains available.
        assertEquals(PlayerQueueActions.ADJUST_WAITING_ORDER, PlayerQueueActions.registrationActions(access(operations = listOf(move)), machine, machine.waitingPositions[1].registrations[0], false, noExtras, now, true, false)!!.correction!!.action)
        val full = machine(listOf(registration("p1"), registration("p2")), listOf(a1))
        assertEquals(PlayerQueueActions.ADJUST_WAITING_ORDER, PlayerQueueActions.registrationActions(access(operations = listOf(move)), full, next, false, noExtras, now, true, false)!!.correction!!.action)
        val solo = machine(listOf(registration("p1")), listOf(a1), capacity = 1)
        assertEquals(PlayerQueueActions.ADJUST_WAITING_ORDER, PlayerQueueActions.registrationActions(access(operations = listOf(move)), solo, next, false, noExtras, now, true, false)!!.correction!!.action)
        val deferredMachine = machine(listOf(registration("p1")), listOf(position(0, registration("d", deferred = true)), position(1, registration("w1"))))
        assertEquals(PlayerQueueActions.ADJUST_WAITING_ORDER, PlayerQueueActions.registrationActions(access(operations = listOf(move)), deferredMachine, deferredMachine.waitingPositions[0].registrations[0], false, noExtras, now, true, false)!!.correction!!.action)
        // A stopped machine: grey with its reason.
        val stopped = machine(listOf(registration("p1")), listOf(a1), operational = false)
        val grey = PlayerQueueActions.registrationActions(access(operations = listOf(move)), stopped, next, false, noExtras, now, true, false)!!.correction!!
        assertFalse(grey.enabled)
        assertEquals(PlayerQueueCopy.QUEUE_MACHINE_STOPPED_REASON, grey.description)
    }

    @Test
    fun theOperationsListIsReadFromTheAccountsQueue() {
        val access = PlayerQueueActions.readAccess(
            JSONObject(
                """{"player_queue_actions": {"available": true, "allowed": true, "operator_name": "北川", "registration_id": "own",
                   "operations": ["FINISH_ROUND", "move_waiting_registration_into_current_round", 3, ""]}}"""
            )
        )!!
        assertEquals(listOf("FINISH_ROUND", "MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND"), access.operations)
        val older = PlayerQueueActions.readAccess(JSONObject("""{"player_queue_actions": {"available": true, "allowed": true}}"""))!!
        assertEquals(emptyList<String>(), older.operations)
    }

    @Test
    fun aSingleRegistrationIsSentAlone() {
        val machine = machine(listOf(registration("p1"), registration("p2")), listOf(position(0, registration("n1"))))
        for (action in listOf(
            PlayerQueueActions.REMOVE_REGISTRATIONS,
            PlayerQueueActions.RETURN_PLAYING_TO_WAITING_FRONT,
            PlayerQueueActions.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND
        )) {
            val body = PlayerQueueActions.requestBody(action, machine, "q", 41, 3, listOf("p2"), requestId = "r")
            assertEquals(action, body.getString("action"))
            assertEquals(listOf("p2"), (0 until body.getJSONArray("registration_ids").length()).map { body.getJSONArray("registration_ids").getString(it) })
            assertFalse(body.has("no_show_resolution"))
        }
        val noShow = PlayerQueueActions.requestBody(PlayerQueueActions.MARK_NO_SHOW, machine, "q", 41, 3, listOf("p1"), PlayerQueueActions.NO_SHOW_REMOVE, "r")
        assertEquals(1, noShow.getJSONArray("registration_ids").length())
        assertEquals(PlayerQueueActions.NO_SHOW_REMOVE, noShow.getString("no_show_resolution"))
        assertEquals("登记已补入至游玩位置", PlayerQueueCopy.successTitle(PlayerQueueActions.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND))
    }

    // ---- 结束本轮 on the machine's heading -----------------------------------------------------------

    @Test
    fun theNextRoundIsStartedFromThePhoneOnlyWhereTheTerminalListsIt() {
        // Maintainer 2026-12-27: 进入游玩位置, and a no-show leaves the position empty with it.
        val waiting = listOf(position(1, registration("w1")))
        val empty = machine(emptyList(), waiting)
        val able = access(operations = listOf("ENTER_PLAYING_POSITION"))
        fun button(access: PlayerQueueAccess?, machine: QueueMachine, online: Boolean = true) =
            PlayerQueueActions.enterPlayingButton(access, machine, emptyMap(), online, busy = false)
        assertEquals(MachineRoundButton(true, "", null), button(able, empty))
        assertNull("an older terminal", button(access(), empty))
        assertNull("someone plays", button(able, machine(listOf(registration("p1")), waiting)))
        assertNull("nobody can enter", button(able, machine(emptyList(), emptyList())))
        assertEquals(false, button(able, empty, online = false)?.enabled)
        fun body(keeps: Boolean) = PlayerQueueActions.requestBody(
            PlayerQueueActions.MARK_NO_SHOW, empty, "q", 41, 3, listOf("p1"), PlayerQueueActions.NO_SHOW_REMOVE, keepsPlayingPositionEmpty = keeps
        )
        assertEquals(false, body(true).get("start_next_when_playing_becomes_empty"))
        assertEquals(false, body(false).has("start_next_when_playing_becomes_empty"))
        val enter = PlayerQueueActions.requestBody(PlayerQueueActions.ENTER_PLAYING_POSITION, empty, "q", 41, 3, keepsPlayingPositionEmpty = true)
        assertEquals(0, enter.getJSONArray("registration_ids").length())
        assertEquals(false, enter.has("start_next_when_playing_becomes_empty"))
    }

    @Test
    fun theMachinesRoundButtonTakesThePlayingPositionsRules() {
        val machine = machine(listOf(registration("p1")), listOf(position(0, registration("n1"))))
        assertNull(PlayerQueueActions.machineRoundButton(null, machine, now, true, false))
        assertNull(PlayerQueueActions.machineRoundButton(access(), machine(emptyList(), listOf(position(0, registration("n1")))), now, true, false))
        assertEquals(MachineRoundButton(true, "", null), PlayerQueueActions.machineRoundButton(access(), machine, now, true, false))
        assertEquals(
            MachineRoundButton(false, PlayerQueueCopy.ROUND_JUST_STARTED_TEXT, null),
            PlayerQueueActions.machineRoundButton(access(), machine(machine.playing, machine.waitingPositions, startedAt = now - minute), now, true, false)
        )
        val ownPlaying = machine(listOf(registration("own")), emptyList())
        assertEquals(MachineRoundButton(true, "", null), PlayerQueueActions.machineRoundButton(access(), ownPlaying, now, true, false))
        assertTrue(PlayerQueueActions.machineRoundButton(access(reason = "ON_SITE_CONFIRMATION_REQUIRED"), ownPlaying, now, true, false)!!.gate!!.scan)
        assertFalse(PlayerQueueActions.machineRoundButton(access(), ownPlaying, now, true, true)!!.enabled)
        assertEquals(
            MachineRoundButton(false, PlayerQueueCopy.OWN_REMOVAL_TEXT, null),
            PlayerQueueActions.machineRoundButton(access(), ownPlaying, now, true, false, closingGrace = true)
        )
        val scan = PlayerQueueActions.machineRoundButton(access(reason = "ON_SITE_CONFIRMATION_REQUIRED"), machine, now, true, false)!!
        assertFalse(scan.enabled)
        assertEquals("", scan.reason)
        assertTrue(scan.gate!!.scan)
        val offline = PlayerQueueActions.machineRoundButton(access(), machine, now, terminalOnline = false, busy = false)!!
        assertFalse(offline.enabled)
        assertEquals(PlayerQueueCopy.TERMINAL_OFFLINE_TEXT, offline.gate!!.text)
    }

    // ---- 仅确认 (the scan of 在现场扫码后可以操作) ---------------------------------------------------

    private val link = QrLinks.parse("https://q.example.com/queue-status?on_site=29933044.4VNhi1iTzGFXnBk1&machine=A")!!

    @Test
    fun theConfirmationAloneAsksForIt() {
        assertFalse(OnSiteCodeRequest.payload("r1", link).has("confirm_on_site"))
        val payload = OnSiteCodeRequest.payload("r1", link, confirmOnSite = true)
        assertTrue(payload.getBoolean("confirm_on_site"))
        assertTrue(payload.getBoolean("accepts_on_site_confirmed"))
    }

    @Test
    fun aRefusedConfirmationSaysWhy() {
        val refused = OnSiteAnswer.fromJson(
            JSONObject("""{"kind": "ON_SITE_CONFIRMED", "allowed": false, "reason": "NOT_QUEUED", "reason_text": "你当前没有正在排队的登记。"}""")
        )
        assertEquals(OnSiteAnswer.OnSiteConfirmed(null, null, allowed = false, reason = "NOT_QUEUED", reasonText = "你当前没有正在排队的登记。"), refused)
        val allowed = OnSiteAnswer.fromJson(
            JSONObject("""{"kind": "ON_SITE_CONFIRMED", "allowed": true, "reason": null, "reason_text": "", "registration_id": "r", "machine_id": "A"}""")
        ) as OnSiteAnswer.OnSiteConfirmed
        assertTrue(allowed.allowed)
        assertNull(allowed.reason)
        // A 1.4.0 server's answer, without the fields, is a confirmation.
        assertTrue((OnSiteAnswer.fromJson(JSONObject("""{"kind": "ON_SITE_CONFIRMED"}""")) as OnSiteAnswer.OnSiteConfirmed).allowed)
    }

    @Test
    fun olderServersAreAskedAgainWithoutTheNewestFieldFirst() {
        val unknown = PlayerApiException("请求包含不支持的字段。", status = 400)
        // A 1.4.0 server: knows accepts_on_site_confirmed, not confirm_on_site.
        val sent140 = mutableListOf<JSONObject>()
        val answer140 = OnSiteCodeRequest.sendToAnyServer(OnSiteCodeRequest.payload("req", link, confirmOnSite = true)) { payload ->
            sent140 += JSONObject(payload.toString())
            if (payload.has("confirm_on_site")) throw unknown
            JSONObject().put("kind", "ON_SITE_CONFIRMED")
        }
        assertEquals("ON_SITE_CONFIRMED", answer140.getString("kind"))
        assertEquals(listOf(true to true, false to true), sent140.map { it.has("confirm_on_site") to it.has("accepts_on_site_confirmed") })
        // A server before 1.4.0: neither.
        val sentOld = mutableListOf<JSONObject>()
        OnSiteCodeRequest.sendToAnyServer(OnSiteCodeRequest.payload("req", link, confirmOnSite = true)) { payload ->
            sentOld += JSONObject(payload.toString())
            if (payload.has("confirm_on_site") || payload.has("accepts_on_site_confirmed")) throw unknown
            JSONObject().put("kind", "JOIN").put("session_token", "t")
        }
        assertEquals(3, sentOld.size)
        assertEquals("req", sentOld.last().getString("request_id"))
        assertFalse(sentOld.last().has("accepts_on_site_confirmed"))
        // Refused a third time: that refusal is passed on.
        var sends = 0
        val given = runCatching {
            OnSiteCodeRequest.sendToAnyServer(OnSiteCodeRequest.payload("req", link, confirmOnSite = true)) { sends += 1; throw unknown }
        }.exceptionOrNull()
        assertEquals(unknown, given)
        assertEquals(3, sends)
        assertNotNull(given)
    }
}

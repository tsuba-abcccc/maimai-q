package com.abcccc.maimaiqueue

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 使用移动设备操作队列 on the terminal (PlayerQueueActions.kt, contract 七). */
class PlayerQueueActionsTest {
    @Test
    fun aRoundEndedByAPlayerCountsAsOnSiteForTheOthersButNotForThePlayer() {
        val actor = profiled(1, "北川", ACTOR_PROFILE_ID)
        val partner = profiled(2, "公开昵称", OTHER_PROFILE_ID)
        val next = registration(3, "下一位")
        val current = state(
            MachineQueue(playing = listOf(actor, partner), waiting = listOf(next), playingStartedAtMillis = 1_000L)
        )

        val decision = decidePlayerQueueAction(
            command(ManagementQueueAction.FINISH_ROUND, current, actorKey = 1),
            current,
            appliedAtMillis = 1_000L + 10 * 60_000L
        )

        val applied = decision as ManagementQueueActionDecision.Apply
        val queue = applied.state.queues.getValue("A")
        assertTrue(queue.playing.any { it.key == 3 })
        val byKey = queue.allRegistrations.associateBy { it.key }
        assertNull(byKey.getValue(1).onSiteConfirmedAtMillis)
        assertEquals(1_000L + 10 * 60_000L, byKey.getValue(2).onSiteConfirmedAtMillis)
    }

    @Test
    fun aRoundYoungerThanThreeMinutesIsNotEndedFromAway() {
        val current = state(
            MachineQueue(playing = listOf(registration(1, "甲")), waiting = listOf(registration(2, "乙")), playingStartedAtMillis = 1_000L)
        )
        for (action in listOf(
            ManagementQueueAction.FINISH_ROUND,
            ManagementQueueAction.END_ROUND_ONLY,
            ManagementQueueAction.REMOVE_CURRENT_ROUND_AND_START_NEXT
        )) {
            val decision = decidePlayerQueueAction(command(action, current), current, appliedAtMillis = 1_000L + 179_000L)
            assertEquals(PLAYER_ROUND_JUST_STARTED, (decision as ManagementQueueActionDecision.Reject).detail)
        }
        assertTrue(
            decidePlayerQueueAction(
                command(ManagementQueueAction.FINISH_ROUND, current),
                current,
                appliedAtMillis = 1_000L + 180_000L
            ) is ManagementQueueActionDecision.Apply
        )
    }

    @Test
    fun theReturnToTheWaitingOrderIsNotHeldBackByTheThreeMinutes() {
        val current = state(
            MachineQueue(playing = listOf(registration(1, "甲")), waiting = listOf(registration(2, "乙")), playingStartedAtMillis = 1_000L)
        )
        val decision = decidePlayerQueueAction(
            command(ManagementQueueAction.RETURN_PLAYING_TO_WAITING_FRONT, current, keys = listOf(1)),
            current,
            appliedAtMillis = 1_000L + 30_000L
        )
        assertTrue(decision.toString(), decision is ManagementQueueActionDecision.Apply)
    }

    @Test
    fun aPlayerRemovesOthersButNotTheirOwnRegistration() {
        val current = state(
            MachineQueue(
                playing = listOf(registration(1, "甲")),
                waiting = listOf(profiled(2, "北川", ACTOR_PROFILE_ID), registration(3, "丙")),
                playingStartedAtMillis = 1_000L
            )
        )
        val own = decidePlayerQueueAction(
            command(ManagementQueueAction.REMOVE_REGISTRATIONS, current, keys = listOf(2), actorKey = 2),
            current,
            appliedAtMillis = 900_000L
        )
        assertEquals(PLAYER_OWN_REMOVAL, (own as ManagementQueueActionDecision.Reject).detail)
        val other = decidePlayerQueueAction(
            command(ManagementQueueAction.REMOVE_REGISTRATIONS, current, keys = listOf(3), actorKey = 2),
            current,
            appliedAtMillis = 900_000L
        )
        assertTrue(other is ManagementQueueActionDecision.Apply)
    }

    @Test
    fun aPlayerDoesNotRemoveTheRoundTheyArePlayingIn() {
        val current = state(
            MachineQueue(
                playing = listOf(profiled(1, "北川", ACTOR_PROFILE_ID), registration(2, "乙")),
                waiting = listOf(registration(3, "丙")),
                playingStartedAtMillis = 1_000L
            )
        )
        val own = decidePlayerQueueAction(
            command(ManagementQueueAction.REMOVE_CURRENT_ROUND_AND_START_NEXT, current, actorKey = 1),
            current,
            appliedAtMillis = 900_000L
        )
        assertEquals(PLAYER_OWN_REMOVAL, (own as ManagementQueueActionDecision.Reject).detail)
        assertEquals("移除你的登记，请使用“退出排队”。", own.detail)

        // Ending the round normally stays possible; so does removing a round the player is not in.
        assertTrue(
            decidePlayerQueueAction(
                command(ManagementQueueAction.FINISH_ROUND, current, actorKey = 1),
                current,
                appliedAtMillis = 900_000L
            ) is ManagementQueueActionDecision.Apply
        )
        val waitingActor = state(
            MachineQueue(
                playing = listOf(registration(1, "甲"), registration(2, "乙")),
                waiting = listOf(profiled(3, "北川", ACTOR_PROFILE_ID)),
                playingStartedAtMillis = 1_000L
            )
        )
        val others = decidePlayerQueueAction(
            command(ManagementQueueAction.REMOVE_CURRENT_ROUND_AND_START_NEXT, waitingActor, actorKey = 3),
            waitingActor,
            appliedAtMillis = 900_000L
        )
        assertTrue(others.toString(), others is ManagementQueueActionDecision.Apply)
    }

    @Test
    fun aPlayerDoesNotReportTheirOwnPositionAsANoShow() {
        val current = state(
            MachineQueue(
                playing = listOf(profiled(1, "北川", ACTOR_PROFILE_ID).copy(fixedPartnerKey = 2), registration(2, "乙").copy(fixedPartnerKey = 1)),
                waiting = listOf(registration(3, "丙"), registration(4, "丁")),
                playingStartedAtMillis = 1_000L
            )
        )
        val own = decidePlayerQueueAction(
            command(ManagementQueueAction.MARK_NO_SHOW, current, keys = listOf(1, 2), actorKey = 1),
            current,
            appliedAtMillis = 900_000L
        )
        assertEquals("这个位置中有你的登记，不能记录为未到场。", (own as ManagementQueueActionDecision.Reject).detail)
        assertEquals(PLAYER_OWN_NO_SHOW, own.detail)
    }

    @Test
    fun aFixedPairIsReportedAbsentTogether() {
        // Review 2026-12-16: naming one of a pair used to defer both, or move one and break the pair.
        val current = state(
            MachineQueue(
                playing = listOf(registration(1, "甲")),
                waiting = listOf(
                    profiled(2, "北川", ACTOR_PROFILE_ID).copy(fixedPartnerKey = 3),
                    registration(3, "乙").copy(fixedPartnerKey = 2),
                    profiled(4, "丙", OTHER_PROFILE_ID),
                    registration(5, "丁")
                ),
                playingStartedAtMillis = 1_000L
            )
        )
        // Through the partner, the player would report their own pair.
        val ownPair = decidePlayerQueueAction(
            command(ManagementQueueAction.MARK_NO_SHOW, current, keys = listOf(3), actorKey = 2),
            current,
            appliedAtMillis = 900_000L
        )
        assertEquals(PLAYER_OWN_NO_SHOW, (ownPair as ManagementQueueActionDecision.Reject).detail)
        // Reported by another player, both move to the tail and stay a pair.
        val others = decidePlayerQueueAction(
            command(ManagementQueueAction.MARK_NO_SHOW, current, keys = listOf(3), actorKey = 4),
            current,
            appliedAtMillis = 900_000L
        ) as ManagementQueueActionDecision.Apply
        val waiting = others.state.queues.getValue("A").waiting
        assertEquals(listOf(4, 5), waiting.take(2).map { it.key })
        assertEquals(setOf(2, 3), waiting.drop(2).map { it.key }.toSet())
        assertEquals(3, waiting.first { it.key == 2 }.fixedPartnerKey)
        assertEquals(1, waiting.first { it.key == 2 }.noShowCount)
        assertEquals(1, waiting.first { it.key == 3 }.noShowCount)
    }

    @Test
    fun theTerminalChecksAgainThatThePlayerIsStillQueueingOnSite() {
        val queue = MachineQueue(
            playing = listOf(registration(1, "甲")),
            waiting = listOf(registration(2, "乙"), registration(3, "丙")),
            playingStartedAtMillis = 1_000L
        )
        // The player's registration left the queue after the server took the command.
        val gone = state(queue)
        val left = decidePlayerQueueAction(
            command(ManagementQueueAction.REMOVE_REGISTRATIONS, gone, keys = listOf(3), actorKey = 9),
            gone,
            appliedAtMillis = 900_000L
        )
        assertEquals(PLAYER_QUEUE_CHANGED, (left as ManagementQueueActionDecision.Reject).detail)

        // An online registration still waiting for its check-in does not count (plan 2.1).
        val pending = state(
            queue.copy(
                waiting = queue.waiting + profiled(9, "北川", ACTOR_PROFILE_ID).copy(
                    requiresOnSiteCheckIn = true,
                    wasOnlineRegistration = true,
                    onSiteCheckInStartedAtMillis = 800_000L
                )
            )
        )
        val unsigned = decidePlayerQueueAction(
            command(ManagementQueueAction.REMOVE_REGISTRATIONS, pending, keys = listOf(3), actorKey = 9),
            pending,
            appliedAtMillis = 900_000L
        )
        assertEquals(PLAYER_QUEUE_CHANGED, (unsigned as ManagementQueueActionDecision.Reject).detail)

        // At another machine counts, as everywhere (plan 2.1).
        val elsewhere = gone.copy(
            queues = linkedMapOf("A" to queue, "B" to MachineQueue(waiting = listOf(profiled(9, "北川", ACTOR_PROFILE_ID))))
        )
        val fromB = decidePlayerQueueAction(
            command(ManagementQueueAction.REMOVE_REGISTRATIONS, elsewhere, keys = listOf(3), actorKey = 9),
            elsewhere,
            appliedAtMillis = 900_000L
        )
        assertTrue(fromB.toString(), fromB is ManagementQueueActionDecision.Apply)
    }

    @Test
    fun advancingNeedsTheTerminalsConditionsAndNeverTheActorsOwnPosition() {
        val waiting = listOf(
            registration(3, "丙"), registration(4, "丁"),
            profiled(5, "北川", ACTOR_PROFILE_ID), registration(6, "己"),
            registration(7, "庚"), registration(8, "辛")
        )
        val current = state(
            MachineQueue(
                playing = listOf(registration(1, "甲"), registration(2, "乙")),
                waiting = waiting,
                playingStartedAtMillis = 1_000L
            )
        )
        val later = 1_000L + 25 * 60_000L
        val positions = current.queues.getValue("A").shownWaitingPositionKeys()
        val actorPosition = positions.first { 5 in it }
        val otherPosition = positions.last()

        val own = decidePlayerQueueAction(
            command(ManagementQueueAction.ADVANCE_TO_WAITING_POSITION, current, keys = actorPosition, actorKey = 5),
            current,
            appliedAtMillis = later
        )
        assertEquals(PLAYER_OWN_POSITION_ADVANCE, (own as ManagementQueueActionDecision.Reject).detail)

        // Not before 20 minutes, as the terminal's own menu.
        val early = decidePlayerQueueAction(
            command(ManagementQueueAction.ADVANCE_TO_WAITING_POSITION, current, keys = otherPosition, actorKey = 5),
            current,
            appliedAtMillis = 1_000L + 10 * 60_000L
        )
        assertEquals(PLAYER_QUEUE_CHANGED, (early as ManagementQueueActionDecision.Reject).detail)

        val advanced = decidePlayerQueueAction(
            command(ManagementQueueAction.ADVANCE_TO_WAITING_POSITION, current, keys = otherPosition, actorKey = 5),
            current,
            appliedAtMillis = later
        )
        assertTrue(advanced.toString(), advanced is ManagementQueueActionDecision.Apply)
    }

    @Test
    fun onlyTheSevenOperationsAndOnlyWhileTheTerminalTakesOnlineOperations() {
        val current = state(MachineQueue(waiting = listOf(registration(1, "甲"))))
        val notAllowed = decidePlayerQueueAction(
            command(ManagementQueueAction.CHANGE_PREFERENCE, current),
            current
        )
        assertEquals("现场终端不能执行这项操作。", (notAllowed as ManagementQueueActionDecision.Reject).detail)

        val closed = current.copy(websiteRemoteEnabled = false)
        val refused = decidePlayerQueueAction(
            command(ManagementQueueAction.REMOVE_REGISTRATIONS, closed, keys = listOf(1)),
            closed
        )
        assertEquals("现场终端已关闭与服务端同步，暂不能在线操作。", (refused as ManagementQueueActionDecision.Reject).detail)
    }

    @Test
    fun theManagementAppsWordingIsNotSaidToPlayers() {
        assertEquals(PLAYER_QUEUE_CHANGED, playerRejectionDetail("所选位置已经变化，请刷新管理端后再操作。"))
        assertEquals("这一轮刚刚开始，请稍后再结束本轮。", playerRejectionDetail("这一轮刚刚开始，请稍后再结束本轮。"))
    }

    @Test
    fun aCommandAppliedBeforeIsAcknowledgedAgain() {
        val current = state(MachineQueue(waiting = listOf(registration(1, "甲"))))
        val decision = decidePlayerQueueAction(
            command(ManagementQueueAction.REMOVE_REGISTRATIONS, current, keys = listOf(1)),
            current,
            appliedCommandIds = setOf(COMMAND_ID)
        )
        assertTrue(decision is ManagementQueueActionDecision.AlreadyApplied)
    }

    @Test
    fun theBannerSaysWhoDidItWithTheTerminalsOwnTitles() {
        val before = MachineQueue(
            playing = listOf(registration(1, "机台甲玩家")),
            waiting = listOf(registration(2, "公开昵称"))
        )
        val finished = MachineQueue(playing = listOf(registration(2, "公开昵称")), waiting = listOf(registration(1, "机台甲玩家")))
        val mobile = playerCommand(ManagementQueueAction.FINISH_ROUND, operationClient = PLAYER_APP_OPERATION_CLIENT)
        val finish = playerQueueActionFeedback(mobile, QueueAction.FinishRound("A"), before, state(finished))
        assertEquals("本轮已结束，下一轮已开始", finish.title)
        assertEquals("“北川”在移动端结束了本轮，现在由“公开昵称”进入游玩位置 A。", finish.detail)

        val web = playerCommand(ManagementQueueAction.RETURN_PLAYING_TO_WAITING_FRONT)
        val returned = playerQueueActionFeedback(
            web,
            QueueAction.ReturnPlayingToWaitingFront("A", setOf(1)),
            before,
            state(MachineQueue(waiting = listOf(registration(1, "机台甲玩家"), registration(2, "公开昵称"))))
        )
        assertEquals("登记已撤回至等待顺序", returned.title)
        assertEquals("“北川”在网页端将“机台甲玩家”的登记撤回至等待顺序，游玩位置 A 保持空缺。", returned.detail)

        val removed = playerQueueActionFeedback(
            mobile,
            QueueAction.RemoveRegistrations("A", setOf(2)),
            before,
            state(MachineQueue(playing = listOf(registration(1, "机台甲玩家"))))
        )
        assertEquals("登记已移除", removed.title)
        assertEquals("“北川”在移动端移除了“公开昵称”的登记。", removed.detail)
        assertTrue(removed.warning)

        val noShow = playerQueueActionFeedback(
            web,
            QueueAction.MarkNoShow("A", setOf(2), NoShowResolution.MOVE_TO_TAIL),
            before,
            state(before)
        )
        assertEquals("“北川”在网页端报告“公开昵称”未到场，这份登记已移至队尾。", noShow.detail)

        val advanced = playerQueueActionFeedback(
            mobile,
            QueueAction.AdvanceToWaitingPosition("A", setOf(2)),
            before,
            state(finished),
            targetPositionLabel = "A2"
        )
        assertEquals("游玩轮次已补记", advanced.title)
        assertEquals("“北川”在移动端将队列推进至位置 A2，现在由“公开昵称”进入游玩位置 A。", advanced.detail)
    }

    @Test
    fun theCommandIsReadWithItsPlayer() {
        val payload = JSONObject().apply {
            put("operation_source", "WEBSITE_REMOTE")
            put("operation_client", "MOBILE")
            put("queue_id", QUEUE_ID)
            put("queue_revision", 1)
            put("machine_configuration_revision", 1)
            put("action", "REMOVE_REGISTRATIONS")
            put("machine_id", "A")
            put("machine_stable_id", STABLE_A)
            put("expected_playing_registration_ids", JSONArray())
            put("expected_waiting_positions", JSONArray().put(JSONArray().put(publicRegistrationId(QUEUE_ID, 1))))
            put("registration_ids", JSONArray().put(publicRegistrationId(QUEUE_ID, 1)))
            put("actor_profile_id", ACTOR_PROFILE_ID)
            put("actor_name", "北川")
            put("actor_registration_id", publicRegistrationId(QUEUE_ID, 2))
        }
        val commands = parseRemoteTerminalCommands(
            JSONObject().put(
                "commands",
                JSONArray().put(
                    JSONObject()
                        .put("command_id", COMMAND_ID)
                        .put("type", "PLAYER_QUEUE_ACTION")
                        .put("created_at", 2_000L)
                        .put("payload", payload)
                )
            ).toString()
        )
        val command = commands.single() as PlayerQueueActionCommand
        assertEquals("北川", command.actorName)
        assertEquals(AuditLogSource.MOBILE_APP, command.auditLogSource)
        assertEquals(ManagementQueueAction.REMOVE_REGISTRATIONS, command.action.action)
        assertEquals(publicRegistrationId(QUEUE_ID, 2), command.actorRegistrationId)

        // An action a player may not send is not read at all.
        payload.put("action", "CHANGE_PREFERENCE")
        val refused = parseRemoteTerminalCommands(
            JSONObject().put(
                "commands",
                JSONArray().put(
                    JSONObject()
                        .put("command_id", COMMAND_ID)
                        .put("type", "PLAYER_QUEUE_ACTION")
                        .put("created_at", 2_000L)
                        .put("payload", payload)
                )
            ).toString()
        )
        assertTrue(refused.none { it is PlayerQueueActionCommand })
    }

    @Test
    fun theLogNamesThePlayerOnlyOnWhatThePlayerDid() {
        // The player ends the round; the online registration next in line had not checked in a
        // second time and the round end removed it on its own.
        val unsigned = registration(2, "线上玩家").copy(
            requiresOnSiteCheckIn = true,
            wasOnlineRegistration = true,
            isTemporary = false,
            temporaryAwaySkippedTurns = 1
        )
        val before = MachineQueue(
            playing = listOf(registration(1, "甲")),
            waiting = listOf(unsigned, registration(3, "丙"))
        )
        val after = MachineQueue(playing = listOf(registration(3, "丙")), waiting = listOf(registration(1, "甲")))
        val entries = createQueueAuditLogs(
            category = AuditLogCategory.MACHINE_A,
            machineLabel = "机台 A",
            before = before,
            after = after,
            source = AuditLogSource.MOBILE_APP,
            classifyAvailabilityOutcomes = true,
            semanticAction = QueueAction.FinishRound("A")
        )
        assertEquals(2, entries.size)
        val noted = entries.withOperatorNote("由“北川”操作。", playerCommand(ManagementQueueAction.FINISH_ROUND))
        val main = noted.single { it.parentId == null }
        val outcome = noted.single { it.parentId != null }
        assertTrue(main.detail, main.detail.endsWith("由“北川”操作。"))
        assertEquals(ACTOR_PROFILE_ID, main.actorProfileId)
        assertEquals("北川", main.actorName)
        assertEquals("自动移除登记", outcome.title)
        assertTrue(outcome.detail, "北川" !in outcome.detail)
        assertNull(outcome.actorProfileId)
        assertNull(outcome.actorName)

        // A single entry is the operation itself.
        val single = createQueueAuditLogs(
            category = AuditLogCategory.MACHINE_A,
            machineLabel = "机台 A",
            before = MachineQueue(waiting = listOf(registration(3, "丙"))),
            after = MachineQueue(),
            semanticAction = QueueAction.RemoveRegistrations("A", setOf(3))
        ).withOperatorNote("由“北川”操作。", null).single()
        assertTrue(single.detail.endsWith("由“北川”操作。"))
        assertNull(single.actorProfileId)
    }

    @Test
    fun aPlayerOperatesSingleRegistrationsAsTheTerminalMenuOffers() {
        // 1.4.1: one of the playing registrations, or one of a waiting position.
        val current = state(
            MachineQueue(
                playing = listOf(registration(1, "甲"), registration(2, "乙")),
                waiting = listOf(profiled(3, "北川", ACTOR_PROFILE_ID), registration(4, "丁")),
                playingStartedAtMillis = 1_000L
            )
        )
        val later = 1_000L + 10 * 60_000L
        val returned = decidePlayerQueueAction(
            command(ManagementQueueAction.RETURN_PLAYING_TO_WAITING_FRONT, current, keys = listOf(2), actorKey = 3),
            current,
            appliedAtMillis = later
        ) as ManagementQueueActionDecision.Apply
        assertEquals(listOf(1), returned.state.queues.getValue("A").playing.map { it.key })
        val removed = decidePlayerQueueAction(
            command(ManagementQueueAction.REMOVE_REGISTRATIONS, current, keys = listOf(1), actorKey = 3),
            current,
            appliedAtMillis = later
        ) as ManagementQueueActionDecision.Apply
        assertTrue(removed.state.queues.getValue("A").allRegistrations.none { it.key == 1 })
    }

    @Test
    fun aPlayerMovesAnotherWaitingRegistrationIntoTheRoundAsTheTerminalMenuOffers() {
        val current = state(
            MachineQueue(
                playing = listOf(registration(1, "甲")),
                waiting = listOf(registration(2, "乙"), profiled(3, "北川", ACTOR_PROFILE_ID)),
                playingStartedAtMillis = 1_000L
            )
        )
        val later = 1_000L + 10 * 60_000L
        val moved = decidePlayerQueueAction(
            command(ManagementQueueAction.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND, current, keys = listOf(2), actorKey = 3),
            current,
            appliedAtMillis = later
        )
        assertTrue(moved.toString(), moved is ManagementQueueActionDecision.Apply)
        val after = (moved as ManagementQueueActionDecision.Apply).state.queues.getValue("A")
        assertEquals(listOf(1, 2), after.playing.map { it.key })
        val feedback = playerQueueActionFeedback(
            command(ManagementQueueAction.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND, current, keys = listOf(2), actorKey = 3),
            moved.action,
            current.queues.getValue("A"),
            moved.state
        )
        assertEquals(
            PlayerQueueActionFeedback("登记已补入至游玩位置", "“北川”在网页端将“乙”的登记补入至游玩位置 A。“甲”和“乙”共同游玩。", warning = false),
            feedback
        )

        // Not one's own, not one that does not enter next, not on a machine for one.
        val own = state(
            MachineQueue(
                playing = listOf(registration(1, "甲")),
                waiting = listOf(profiled(3, "北川", ACTOR_PROFILE_ID), registration(4, "丙"), registration(2, "乙")),
                playingStartedAtMillis = 1_000L
            )
        )
        assertEquals(
            PLAYER_OWN_MOVE_INTO_PLAYING,
            (decidePlayerQueueAction(
                command(ManagementQueueAction.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND, own, keys = listOf(3), actorKey = 3),
                own,
                appliedAtMillis = later
            ) as ManagementQueueActionDecision.Reject).detail
        )
        assertEquals(
            PLAYER_QUEUE_CHANGED,
            (decidePlayerQueueAction(
                command(ManagementQueueAction.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND, own, keys = listOf(2), actorKey = 3),
                own,
                appliedAtMillis = later
            ) as ManagementQueueActionDecision.Reject).detail
        )
        val single = current.copy(machineCapacities = mapOf("A" to 1, "B" to 2))
        assertEquals(
            PLAYER_QUEUE_CHANGED,
            (decidePlayerQueueAction(
                command(ManagementQueueAction.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND, single, keys = listOf(2), actorKey = 3),
                single,
                appliedAtMillis = later
            ) as ManagementQueueActionDecision.Reject).detail
        )
    }

    @Test
    fun aPlayerLetsTheNextGroupEnterAnEmptyPlayingPosition() {
        // Maintainer 2026-12-27: also where the player's own registration is the one that enters.
        val empty = state(MachineQueue(waiting = listOf(profiled(3, "北川", ACTOR_PROFILE_ID), registration(2, "乙"), registration(4, "丙"))))
        val request = command(ManagementQueueAction.ENTER_PLAYING_POSITION, empty, actorKey = 3)
        val entered = decidePlayerQueueAction(request, empty, appliedAtMillis = 5_000L)
        assertTrue(entered.toString(), entered is ManagementQueueActionDecision.Apply)
        val applied = entered as ManagementQueueActionDecision.Apply
        assertEquals(listOf(3, 2), applied.state.queues.getValue("A").playing.map { it.key })
        assertEquals(
            PlayerQueueActionFeedback("登记已进入游玩位置", "“北川”在网页端开始了下一轮，现在由“北川”、“乙”进入游玩位置 A。", warning = false),
            playerQueueActionFeedback(request, applied.action, empty.queues.getValue("A"), applied.state)
        )

        // Not while someone plays, not without anybody who can enter.
        val playing = state(MachineQueue(playing = listOf(registration(1, "甲")), waiting = listOf(profiled(3, "北川", ACTOR_PROFILE_ID)), playingStartedAtMillis = 1_000L))
        assertEquals(
            PLAYER_QUEUE_CHANGED,
            (decidePlayerQueueAction(command(ManagementQueueAction.ENTER_PLAYING_POSITION, playing, actorKey = 3), playing, appliedAtMillis = 900_000L)
                as ManagementQueueActionDecision.Reject).detail
        )
        val nobody = state(MachineQueue())
        val refused = decidePlayerQueueAction(command(ManagementQueueAction.ENTER_PLAYING_POSITION, nobody), nobody, appliedAtMillis = 900_000L)
        assertTrue(refused.toString(), refused is ManagementQueueActionDecision.Reject)
        assertTrue((refused as ManagementQueueActionDecision.Reject).detail, "管理端" !in refused.detail)
    }

    @Test
    fun aNoShowLeavesThePlayingPositionEmptyWhereThePhoneAsksForIt() {
        val current = state(
            MachineQueue(
                playing = listOf(registration(1, "甲")),
                waiting = listOf(profiled(3, "北川", ACTOR_PROFILE_ID), registration(2, "乙")),
                playingStartedAtMillis = 1_000L
            )
        )
        fun report(resolution: NoShowResolution, startNext: Boolean): Pair<ManagementQueueActionDecision.Apply, PlayerQueueActionFeedback> {
            val base = command(ManagementQueueAction.MARK_NO_SHOW, current, keys = listOf(1), actorKey = 3)
            val request = base.copy(action = base.action.copy(noShowResolution = resolution, startNextWhenPlayingBecomesEmpty = startNext))
            val decision = decidePlayerQueueAction(request, current, appliedAtMillis = 360_000L)
            assertTrue(decision.toString(), decision is ManagementQueueActionDecision.Apply)
            val applied = decision as ManagementQueueActionDecision.Apply
            return applied to playerQueueActionFeedback(request, applied.action, current.queues.getValue("A"), applied.state)
        }
        for (resolution in listOf(NoShowResolution.DEFER_ONE_ROUND, NoShowResolution.MOVE_TO_TAIL, NoShowResolution.REMOVE)) {
            val (kept, banner) = report(resolution, startNext = false)
            assertTrue(resolution.name, kept.state.queues.getValue("A").playing.isEmpty())
            assertTrue(banner.detail, "已进入" !in banner.detail)
            // Pages of before say that the next round starts by itself, and it does.
            assertTrue(resolution.name, report(resolution, startNext = true).first.state.queues.getValue("A").playing.isNotEmpty())
        }
        val (_, deferred) = report(NoShowResolution.DEFER_ONE_ROUND, startNext = false)
        assertEquals("未到场，登记将暂缓一次", deferred.title)
        assertEquals("“北川”在网页端报告“甲”未到场，这份登记已回到队首，将暂缓一次。", deferred.detail)
    }

    @Test
    fun namedRemovalsComeBackWithAnUndo() {
        val before = MachineQueue(playing = listOf(registration(1, "甲")), waiting = listOf(registration(2, "乙")))
        assertEquals(setOf(1), QueueAction.RemoveCurrentRoundAndStartNext("A").namedRemovals(before))
        assertEquals(setOf(2), QueueAction.MarkNoShow("A", setOf(2), NoShowResolution.REMOVE).namedRemovals(before))
        assertTrue(QueueAction.MarkNoShow("A", setOf(2), NoShowResolution.MOVE_TO_TAIL).namedRemovals(before).isEmpty())
        assertNotNull(QueueAction.FinishRound("A").namedRemovals(before))
    }

    private fun reportOnPairedMachine(
        mixed: Boolean = false,
        full: Boolean = false,
        waiting: List<Registration> = emptyList(),
        resolution: NoShowResolution = NoShowResolution.REMOVE
    ): Pair<ManagementQueueActionDecision.Apply, PlayerQueueActionFeedback> {
        val arrival = profiled(1, "甲", OTHER_PROFILE_ID).copy(alsoQueuesAtPairedMachine = true)
        val playing = if (mixed) listOf(arrival, registration(2, "乙")) else listOf(arrival)
        val machine = MachineQueue(playing = playing, waiting = waiting, playingStartedAtMillis = 1_000L)
        val origin = MachineQueue(
            playing = listOf(profiled(3, "北川", ACTOR_PROFILE_ID)),
            waiting = if (full) (4..22).map { registration(it, "玩家$it") } else emptyList()
        )
        val current = state(machine).copy(
            queues = mapOf("A" to machine, "B" to origin),
            machinePartners = mapOf("A" to "B", "B" to "A"),
            machineNames = mapOf("B" to "右侧·机台 B"),
            pairedArrangements = mapOf(1 to PairedArrangementRecord(arrangedFromMachineId = "B")),
            nextRegistrationKey = 23
        )
        val request = command(ManagementQueueAction.MARK_NO_SHOW, current, keys = playing.map { it.key }, actorKey = 3)
        val report = request.copy(action = request.action.copy(noShowResolution = resolution))
        val decision = decidePlayerQueueAction(report, current, appliedAtMillis = 360_000L)
        assertTrue(decision.toString(), decision is ManagementQueueActionDecision.Apply)
        val result = decision as ManagementQueueActionDecision.Apply
        return result to playerQueueActionFeedback(report, result.action, machine, result.state)
    }

    @Test
    fun absentArrivalReturnsInsteadOfBeingRemoved() {
        val (result, banner) = reportOnPairedMachine()
        val returned = result.state.queues.getValue("B").waiting.single()
        assertEquals(1, returned.key)
        assertEquals(0, returned.noShowCount)
        assertTrue(!returned.alsoQueuesAtPairedMachine)
        assertEquals("登记已回到 右侧·机台 B", banner.title)
        assertTrue(banner.detail, banner.detail.contains("右侧·机台 B"))
        assertTrue(banner.detail, banner.detail.contains("未到场记录未增加"))
        assertTrue(result.detail, result.detail.contains("右侧·机台 B"))
        assertTrue(!banner.detail.contains("移除"))
    }

    @Test
    fun mixedNoShowNamesOnlyTheRegistrationActuallyRemoved() {
        val (result, banner) = reportOnPairedMachine(mixed = true)
        assertEquals(listOf(1), result.state.queues.getValue("B").waiting.map { it.key })
        assertTrue(result.state.queues.values.none { queue -> queue.allRegistrations.any { it.key == 2 } })
        assertEquals("已记录未到场", banner.title)
        for (text in listOf(banner.detail, result.detail)) {
            assertTrue(text, text.contains("“甲”自动转至 机台 A 后未到场，已回到 右侧·机台 B 原来的等待顺序"))
            assertTrue(text, text.contains("“乙”的登记已移除"))
        }
    }

    @Test
    fun pairedArrivalIsNotSentToTheTailOrDeferredWhenItReturns() {
        for (resolution in listOf(NoShowResolution.MOVE_TO_TAIL, NoShowResolution.DEFER_ONE_ROUND)) {
            val (result, banner) = reportOnPairedMachine(resolution = resolution)
            assertEquals("登记已回到 右侧·机台 B", banner.title)
            assertEquals(0, result.state.queues.getValue("B").waiting.single().noShowCount)
            assertTrue(result.detail, result.detail.contains("未到场记录未增加"))
            assertTrue(!result.detail.contains("队尾") && !result.detail.contains("暂缓"))
        }
    }

    @Test
    fun mixedNoShowReportsImmediateReentryAfterMovingToTheTail() {
        val (result, banner) = reportOnPairedMachine(mixed = true, resolution = NoShowResolution.MOVE_TO_TAIL)
        val local = result.state.queues.getValue("A").playing.single()
        assertEquals(2, local.key)
        assertEquals(1, local.noShowCount)
        assertEquals(0, result.state.queues.getValue("B").waiting.single().noShowCount)
        for (text in listOf(banner.detail, result.detail)) {
            assertTrue(text, text.contains("“甲”自动转至 机台 A 后未到场，已回到 右侧·机台 B 原来的等待顺序"))
            assertTrue(text, text.contains("“乙”的登记已移至队尾，随后重新进入游玩位置。"))
        }
    }

    @Test
    fun mixedNoShowMovesOnlyTheLocalRegistrationToTheTail() {
        val (result, banner) = reportOnPairedMachine(
            mixed = true,
            waiting = listOf(registration(4, "丙"), registration(5, "丁")),
            resolution = NoShowResolution.MOVE_TO_TAIL
        )
        assertTrue(!banner.detail.contains("重新进入"))
        val local = result.state.queues.getValue("A").waiting.single()
        assertEquals(2, local.key)
        assertEquals(1, local.noShowCount)
        assertTrue(banner.detail, banner.detail.contains("“乙”的登记已移至队尾"))
        assertTrue(result.detail, result.detail.contains("“甲”自动转至 机台 A 后未到场，已回到 右侧·机台 B 原来的等待顺序"))
    }

    @Test
    fun fullOriginDoesNotTriggerReturnFeedback() {
        val (result, banner) = reportOnPairedMachine(full = true)
        assertTrue(result.state.queues.values.none { queue -> queue.allRegistrations.any { it.key == 1 } })
        assertEquals("未到场，登记已移除", banner.title)
        assertTrue(!result.detail.contains("回到"))
    }

    private fun playerCommand(action: ManagementQueueAction, operationClient: String? = null) = PlayerQueueActionCommand(
        commandId = COMMAND_ID,
        operationClient = operationClient,
        action = baseCommand(action, emptyList(), emptyList(), emptyList()),
        actorProfileId = ACTOR_PROFILE_ID,
        actorName = "北川"
    )

    private fun command(
        action: ManagementQueueAction,
        state: RemoteQueueExecutionState,
        keys: List<Int> = emptyList(),
        actorKey: Int? = null
    ): PlayerQueueActionCommand {
        val queue = state.queues.getValue("A")
        return PlayerQueueActionCommand(
            commandId = COMMAND_ID,
            action = baseCommand(
                action,
                queue.playing.map { publicRegistrationId(QUEUE_ID, it.key) },
                queue.shownWaitingPositionKeys().map { position -> position.map { publicRegistrationId(QUEUE_ID, it) } },
                keys.map { publicRegistrationId(QUEUE_ID, it) }
            ),
            actorProfileId = ACTOR_PROFILE_ID,
            actorName = "北川",
            actorRegistrationId = actorKey?.let { publicRegistrationId(QUEUE_ID, it) }
        )
    }

    private fun baseCommand(
        action: ManagementQueueAction,
        playing: List<String>,
        waiting: List<List<String>>,
        registrationIds: List<String>
    ) = ManagementQueueActionCommand(
        commandId = COMMAND_ID,
        createdAtMillis = 2_000L,
        queueId = QUEUE_ID,
        queueRevision = 1L,
        machineConfigurationRevision = 1L,
        action = action,
        machineId = "A",
        machineStableId = STABLE_A,
        expectedPlayingRegistrationIds = playing,
        expectedWaitingPositionRegistrationIds = waiting,
        registrationIds = registrationIds,
        noShowResolution = NoShowResolution.MOVE_TO_TAIL.takeIf { action == ManagementQueueAction.MARK_NO_SHOW }
    )

    private fun state(machineA: MachineQueue) = RemoteQueueExecutionState(
        queueId = QUEUE_ID,
        queues = linkedMapOf("A" to machineA, "B" to MachineQueue()),
        machineStatuses = mapOf("A" to MachineStatus(), "B" to MachineStatus()),
        playerProfiles = emptyList(),
        nextRegistrationKey = 20,
        acceptingNewRegistrations = true,
        websiteRemoteEnabled = true,
        oneBotSyncEnabled = true,
        allowOnlineRegistration = true,
        allowDeferOneRound = true,
        allowTemporaryLeave = true,
        machineCapacities = mapOf("A" to 2, "B" to 2),
        machineStableIds = mapOf("A" to STABLE_A, "B" to "10000000000000000000000000000002")
    )

    private fun registration(key: Int, name: String) = Registration(
        key = key,
        displayId = name,
        preference = PlayPreference.OPEN_TO_JOIN,
        createdAtMillis = 500L
    )

    private fun profiled(key: Int, name: String, profileId: String) =
        registration(key, name).copy(isTemporary = false, playerProfileId = profileId)

    private companion object {
        const val QUEUE_ID = "00000000-0000-0000-0000-000000000001"
        const val COMMAND_ID = "00000000-0000-0000-0000-000000000701"
        const val ACTOR_PROFILE_ID = "00000000-0000-0000-0000-000000000901"
        const val OTHER_PROFILE_ID = "00000000-0000-0000-0000-000000000902"
        const val STABLE_A = "10000000000000000000000000000001"
    }
}

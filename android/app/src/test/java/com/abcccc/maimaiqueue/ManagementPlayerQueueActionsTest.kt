package com.abcccc.maimaiqueue

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 玩家操作现场队列 in the management app (1.4.0, M1–M4): reading, the sentences, the log's player. */
class ManagementPlayerQueueActionsTest {
    @Test
    fun theOverviewProfilesAndLogsCarryTheNewFieldsOnlyWhereTheServerSendsThem() {
        val overview = parseOverview(
            """{"venue": {}, "queue": {}, "player_queue_actions": {"enabled": true, "validity": "today", "terminal_supported": true},
               "profiles": [{"profile_id": "p1", "player_queue_actions_blocked": true}, {"profile_id": "p2", "player_queue_actions_blocked": false}, {"profile_id": "p3"}]}"""
        )
        assertEquals(ManagementPlayerQueueActionsState(enabled = true, validity = "TODAY", terminalSupported = true), overview.playerQueueActions)
        assertEquals(listOf(true, false, null), overview.profiles.map { it.playerQueueActionsBlocked })
        // A server before 1.4.0: no row, no switch.
        assertNull(parseOverview("""{"venue": {}, "queue": {}}""").playerQueueActions)

        val logs = parseLogs(
            """{"logs": [
                {"cursor": 2, "event_id": "e2", "title": "机台 A：本轮已结束，下一轮已开始", "detail": "“甲”的登记回到队尾。由“北川”操作。",
                 "actor_profile_id": "p1", "actor_name": "北川"},
                {"cursor": 1, "event_id": "e1", "title": "机台 A：本轮已结束", "detail": "“甲”的登记回到队尾。", "actor_profile_id": null}
            ]}"""
        ).logs
        assertEquals("p1", logs[0].actorProfileId)
        assertEquals("北川", logs[0].actorName)
        assertNull(logs[1].actorProfileId)
        assertNull(logs[1].actorName)
    }

    @Test
    fun theSettingsAndListAreReadAsTheWebConsoleReadsThem() {
        val read = parseManagementPlayerQueueActions(
            JSONObject(
                """{"enabled": false, "validity": "NEVER", "revision": 4, "terminal_supported": false, "blocked": [
                    {"profile_id": "p1", "public_player_id": "300218", "nickname": "阿哲", "qq_number": null, "avatar_url": "/api/avatars/a.png", "added_at": 1765324800000},
                    {"profile_id": "", "nickname": "无编号"},
                    {"profile_id": "p2", "nickname": "", "avatar": "/api/avatars/b.png"}
                ]}"""
            )
        )
        // An unknown 有效时间 is the default, 2 小时.
        assertEquals("HOURS_2", read.validity)
        assertEquals(4L, read.revision)
        assertFalse(read.terminalSupported)
        assertEquals(listOf("p1", "p2"), read.blocked.map { it.id })
        assertEquals("未命名玩家", read.blocked[1].nickname)
        assertEquals("/api/avatars/b.png", read.blocked[1].avatarUrl)
        assertNull(read.blocked[0].qqNumber)
    }

    @Test
    fun theRowThePageAndTheListSayWhatTheMockupsSay() {
        assertEquals("未开启", managementPlayerQueueActionsSummary(false, "HOURS_2"))
        assertEquals("已开启·2 小时", managementPlayerQueueActionsSummary(true, "HOURS_2"))
        assertEquals("已开启·当天", managementPlayerQueueActionsSummary(true, "TODAY"))
        assertEquals("已开启·不限", managementPlayerQueueActionsSummary(true, "UNLIMITED"))
        assertEquals(
            "已登录玩家账户、正在排队并且在现场确认过的玩家，可以使用移动设备结束本轮、进入游玩位置、记录未到场、移除登记、推进至指定等待位置、撤回至等待顺序和补入至游玩位置。操作日志会写明操作者。",
            managementPlayerQueueActionsIntro("HOURS_2")
        )
        assertTrue(managementPlayerQueueActionsIntro("UNLIMITED").startsWith("已登录玩家账户、正在排队的玩家，"))
        assertEquals(listOf("1 小时", "2 小时", "3 小时", "5 小时", "当天", "不限"), PLAYER_QUEUE_ACTION_VALIDITIES.map { it.second })

        // 2025-12-10 08:00 in Shanghai.
        val player = ManagementBlockedPlayer("p1", "300218", "阿哲", null, null, 1765324800000L)
        assertEquals("玩家编号 300218·12 月 10 日添加", managementBlockedPlayerDetail(player))
        assertEquals("12 月 10 日添加", managementBlockedPlayerDetail(player.copy(publicPlayerId = null)))
        assertEquals("", managementBlockedPlayerDetail(player.copy(publicPlayerId = null, addedAtMillis = null)))

        // The library fills in what the list left out.
        val library = parseOverview(
            """{"venue": {}, "queue": {}, "profiles": [{"profile_id": "p2", "nickname": "Yuki", "public_player_id": "451907", "avatar_url": "/y.png"}]}"""
        ).profiles.single()
        val view = managementBlockedPlayerView(ManagementBlockedPlayer("p2", null, "未命名玩家", null, null, null), library)
        assertEquals("Yuki", view.nickname)
        assertEquals("451907", view.publicPlayerId)
        assertEquals("/y.png", view.avatarUrl)
    }

    @Test
    fun theLogNamesThePlayerWhoDidItAsALink() {
        val entry = ManagementLogEntry(
            cursor = 1, eventId = "e", occurredAtMillis = 0, machineId = "A", machineName = null, type = "ROUND", title = "t",
            detail = "“机台甲玩家”未到场，已移至队尾。由“北川”操作。", operationSource = "MOBILE", registrationIds = emptyList(),
            actorProfileId = "p1", actorName = "北川"
        )
        assertEquals(Triple("“机台甲玩家”未到场，已移至队尾。由“", "北川", "”操作。"), managementLogActorParts(entry))
        // The last mention counts, where a registration has the same nickname.
        assertEquals(
            Triple("“北川”的登记回到队尾。由“", "北川", "”操作。"),
            managementLogActorParts(entry.copy(detail = "“北川”的登记回到队尾。由“北川”操作。"))
        )
        assertNull(managementLogActorParts(entry.copy(actorProfileId = null)))
        assertNull(managementLogActorParts(entry.copy(actorName = null)))
        assertNull(managementLogActorParts(entry.copy(detail = "“机台甲玩家”未到场，已移至队尾。")))
        // The terminal's 由“X”本人操作。 (1.4.1).
        assertEquals(
            Triple("“北川”退出了排队。由“", "北川", "”本人操作。"),
            managementLogActorParts(entry.copy(detail = "“北川”退出了排队。由“北川”本人操作。"))
        )
    }

    // ---- the settings page's draft ------------------------------------------------------------

    private fun settings(enabled: Boolean, validity: String, revision: Long) =
        ManagementPlayerQueueActions(enabled, validity, revision, terminalSupported = true, blocked = emptyList())

    @Test
    fun theDraftHoldsOnlyWhatDiffersFromTheSettingsRead() {
        val read = settings(false, "HOURS_2", 3)
        val switchedOn = managementPlayerQueueActionsEdited(null, read, true, "HOURS_2")
        assertEquals(ManagementPlayerQueueActionsDraft(true, "HOURS_2", read), switchedOn)
        // A second change keeps the base the first was made from.
        val newer = settings(false, "HOURS_2", 4)
        assertEquals(read, managementPlayerQueueActionsEdited(switchedOn, newer, true, "TODAY")?.base)
        // Changed back: nothing to save.
        assertNull(managementPlayerQueueActionsEdited(switchedOn, read, false, "HOURS_2"))
        // A reading that says what the draft says ends it; any other keeps it, base and all.
        assertNull(managementPlayerQueueActionsDraftAfterRead(switchedOn, settings(true, "HOURS_2", 4)))
        assertEquals(switchedOn, managementPlayerQueueActionsDraftAfterRead(switchedOn, settings(false, "HOURS_3", 4)))
        assertNull(managementPlayerQueueActionsDraftAfterRead(null, read))
    }

    @Test
    fun afterSettingsChangedOnlyTheFieldsThisAdminChangedKeepTheDraft() {
        val base = settings(false, "HOURS_2", 3)
        // This admin switched it on; another saved 有效时间 3 小时 meanwhile.
        val draft = ManagementPlayerQueueActionsDraft(true, "HOURS_2", base)
        val fresh = settings(false, "HOURS_3", 4)
        val rebased = managementPlayerQueueActionsRebased(draft, fresh)
        assertEquals(ManagementPlayerQueueActionsDraft(true, "HOURS_3", fresh), rebased)
        // Sent again, over revision 4, without undoing the other admin's 3 小时.
        assertEquals(4L, rebased?.base?.revision)

        // Both changed 有效时间: this admin's stays, to be saved over the other's.
        val both = managementPlayerQueueActionsRebased(ManagementPlayerQueueActionsDraft(false, "TODAY", base), settings(false, "HOURS_5", 4))
        assertEquals(ManagementPlayerQueueActionsDraft(false, "TODAY", settings(false, "HOURS_5", 4)), both)

        // The other admin saved what this one wanted, or the rest of the draft equals the new
        // settings: nothing left to save.
        assertNull(managementPlayerQueueActionsRebased(draft, settings(true, "HOURS_5", 4)))

        // Read again with nothing changed (a failure other than SETTINGS_CHANGED): the same draft.
        assertEquals(draft, managementPlayerQueueActionsRebased(draft, base))
    }
}

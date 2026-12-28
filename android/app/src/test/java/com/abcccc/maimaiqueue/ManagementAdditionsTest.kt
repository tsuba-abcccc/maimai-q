package com.abcccc.maimaiqueue

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The management additions (docs/plans/management-additions-api-2026-12.md): what the app reads
 * from the overview, the command list and the rollback preview, and the rules its pages follow.
 */
class ManagementAdditionsTest {
    // The overview (二, 四, 六, 八) ------------------------------------------------------------------

    @Test
    fun anOlderServerLeavesEveryAdditionOut() {
        val overview = parseOverview("""{"venue": {}, "queue": {}}""")
        assertEquals(0, overview.pendingCommandCount)
        assertNull(overview.terminalStatus)
        assertNull(overview.rollback)
        assertEquals(emptyList<String>(), overview.logDates)
    }

    @Test
    fun aMissingCapabilityCountsAsFalseExceptSigningOut() {
        val caps = parseOverview("""{"venue": {}, "queue": {}}""").capabilities
        assertFalse(caps.commandQueue)
        assertFalse(caps.venueNamesEdit)
        assertFalse(caps.terminalSizeEdit)
        assertFalse(caps.terminalUpdateCheck)
        assertFalse(caps.profileCreate)
        assertFalse(caps.profileQqEdit)
        assertFalse(caps.playerAccountUnbind)
        assertFalse(caps.batchTemporaryRegistrations)
        assertFalse(caps.queueRollback)
        assertTrue(caps.playerAccountSignOut)
    }

    @Test
    fun theCapabilitiesOfTheAdditionsAreRead() {
        val all = parseOverview(
            """{"venue": {}, "queue": {}, "capabilities": {"COMMAND_QUEUE": true, "VENUE_NAMES_EDIT": true,
               "TERMINAL_SIZE_EDIT": true, "TERMINAL_UPDATE_CHECK": true, "PROFILE_CREATE": true, "PROFILE_QQ_EDIT": true,
               "PLAYER_ACCOUNT_UNBIND": true, "PLAYER_ACCOUNT_SIGN_OUT": false, "BATCH_TEMPORARY_REGISTRATIONS": true,
               "QUEUE_ROLLBACK": true}}"""
        ).capabilities
        assertTrue(all.commandQueue)
        assertTrue(all.venueNamesEdit)
        assertTrue(all.terminalSizeEdit)
        assertTrue(all.terminalUpdateCheck)
        assertTrue(all.profileCreate)
        assertTrue(all.profileQqEdit)
        assertTrue(all.playerAccountUnbind)
        assertTrue(all.batchTemporaryRegistrations)
        assertTrue(all.queueRollback)
        assertFalse(all.playerAccountSignOut)
        val some = parseOverview("""{"venue": {}, "queue": {}, "capabilities": {"COMMAND_QUEUE": true, "QUEUE_ROLLBACK": false}}""").capabilities
        assertTrue(some.commandQueue)
        assertFalse(some.queueRollback)
        assertFalse(some.venueNamesEdit)
    }

    @Test
    fun aGreyEntrySaysTheServersSentence() {
        assertNull(managementAdditionReason(true))
        assertEquals("现场终端尚未更新，暂不能使用这项操作。", managementAdditionReason(false))
    }

    @Test
    fun aCommandCancelledElsewhereEndsWithTheBannerOfACancelHere() {
        assertEquals("已撤销修改终端名称", managementCancelledTitle("修改终端名称"))
    }

    @Test
    fun theOverviewReadsTheAdditions() {
        val overview = parseOverview(
            """{"venue": {}, "queue": {"queue_id": "q1"},
               "pending_command_count": 2,
               "terminal_status": {"online": true, "last_contact_at": 1765600000000, "last_successful_sync_at": 1765599990000,
                 "battery_percent": 82, "charging": true, "app_version": "1.3.0", "app_build": 90,
                 "device_model": "iPlay_20", "android_version": "11", "last_sync_error": null,
                 "size_level": 0, "terminal_name": "现场终端", "venue_name": "滨海万达店",
                 "today_offline_count": 1, "today_offline_minutes": 4,
                 "today_offline": [{"from": 1765580000000, "until": 1765580240000}, {"from": 1765590000000, "until": null}, {"until": 5}]},
               "rollback": {"queue_id": "q1", "available_since": 1765580000000, "latest_event_id": "e9"},
               "log_dates": ["2026-12-14", "2026-12-13", "not a date", "2026-12-13"]}"""
        )
        assertEquals(2, overview.pendingCommandCount)
        val status = overview.terminalStatus!!
        assertTrue(status.online)
        assertEquals(82, status.batteryPercent)
        assertEquals(true, status.charging)
        assertEquals("1.3.0", status.appVersion)
        assertEquals(90, status.appBuild)
        assertEquals("iPlay_20", status.deviceModel)
        assertEquals("11", status.androidVersion)
        assertNull(status.lastSyncError)
        assertEquals(0, status.sizeLevel)
        assertEquals("现场终端", status.terminalName)
        assertEquals("滨海万达店", status.venueName)
        assertEquals(1, status.todayOfflineCount)
        assertEquals(4, status.todayOfflineMinutes)
        // A period without its start is left out; one still going has no end.
        assertEquals(
            listOf(ManagementOfflinePeriod(1765580000000, 1765580240000), ManagementOfflinePeriod(1765590000000, null)),
            status.todayOffline
        )
        assertEquals(ManagementRollbackInfo("q1", 1765580000000, "e9"), overview.rollback)
        assertEquals(listOf("2026-12-14", "2026-12-13"), overview.logDates)
    }

    @Test
    fun thePendingCountIsAlsoReadFromTheQueueAndNeverNegative() {
        assertEquals(3, parseOverview("""{"venue": {}, "queue": {"pending_command_count": 3}}""").pendingCommandCount)
        assertEquals(0, parseOverview("""{"venue": {}, "pending_command_count": -1}""").pendingCommandCount)
    }

    @Test
    fun aTerminalThatKeptNoStatesHasNoRollbackTime() {
        val overview = parseOverview("""{"venue": {}, "rollback": {"queue_id": "q1", "available_since": null, "latest_event_id": null}}""")
        assertNull(overview.rollback!!.availableSinceMillis)
        assertNull(overview.rollback!!.latestEventId)
    }

    // The command list (二) --------------------------------------------------------------------------

    private val commandList = """{
        "waiting": [
          {"command_id": "c1", "type": "MANAGEMENT_QUEUE_ACTION", "state": "WAITING", "title": "暂缓一次", "subject": "小林·位置 A3",
           "source_label": "管理端", "created_at": 1765599940000, "completed_at": null, "result_detail": null, "cancellable": true, "sent_here": true},
          {"command_id": "c2", "type": "MANAGEMENT_QUEUE_ACTION", "state": "CLAIMED", "title": "退出排队", "subject": "公开昵称·位置 A1",
           "source_label": "网页端（玩家本人）", "created_at": 1765599990000, "completed_at": null, "result_detail": null, "cancellable": false, "sent_here": false},
          {"command_id": "", "state": "WAITING"}
        ],
        "recent": [
          {"command_id": "c3", "type": "MANAGEMENT_QUEUE_ACTION", "state": "REJECTED", "title": "补入至游玩位置", "subject": "Kai·位置 B1",
           "source_label": "管理端", "created_at": 1765599460000, "completed_at": 1765599470000, "result_detail": "现场队列位置已经变化。", "cancellable": false, "sent_here": true},
          {"command_id": "c4", "type": "MANAGEMENT_QUEUE_ACTION", "state": "cancelled", "title": "更改游玩偏好", "subject": "阿杰·位置 A4",
           "source_label": "管理端", "created_at": 1765599520000, "completed_at": 1765599530000, "result_detail": "已由管理端撤销。", "cancellable": false, "sent_here": true}
        ],
        "server_time": 1765600000000
    }"""

    @Test
    fun theCommandListIsRead() {
        val list = parseManagementCommandList(commandList)
        assertEquals(1765600000000, list.serverTimeMillis)
        // A command without its ID is left out.
        assertEquals(listOf("c1", "c2"), list.waiting.map { it.commandId })
        assertEquals(listOf("c3", "c4"), list.recent.map { it.commandId })
        val first = list.waiting.first()
        assertEquals("暂缓一次", first.title)
        assertEquals("小林·位置 A3", first.subject)
        assertEquals("管理端", first.sourceLabel)
        assertTrue(first.cancellable)
        assertTrue(first.sentHere)
        assertNull(first.completedAtMillis)
        assertEquals("CANCELLED", list.recent[1].state)
    }

    @Test
    fun cancelIsSentOnceAndItsButtonGoesOnceItIsTakenBack() {
        val command = parseManagementCommandList(commandList).waiting.first()
        val guard = ManagementCancelGuard()
        assertTrue(guard.offers(command))
        assertTrue(guard.begin(command.commandId))
        // A second tap while the first is being sent sends nothing, and the row hides 撤销.
        assertFalse(guard.begin(command.commandId))
        assertFalse(guard.offers(command))
        // Refused: 撤销 comes back.
        guard.finish(command.commandId, succeeded = false)
        assertTrue(guard.offers(command))
        // Taken back: 撤销 is gone at once, before the list is read again.
        assertTrue(guard.begin(command.commandId))
        guard.finish(command.commandId, succeeded = true)
        assertFalse(guard.offers(command))
        assertFalse(guard.begin(command.commandId))
    }

    @Test
    fun onlyAManagementOperationTheTerminalHasNotTakenCanBeCancelled() {
        val list = parseManagementCommandList(commandList)
        assertTrue(managementCommandCancellable(list.waiting[0]))
        // Taken by the terminal, or the player's own.
        assertFalse(managementCommandCancellable(list.waiting[1]))
        // Never one that says it can while it is no longer waiting.
        assertFalse(managementCommandCancellable(list.waiting[0].copy(state = "CLAIMED")))
        assertFalse(managementCommandCancellable(list.waiting[0].copy(state = "APPLIED")))
        list.recent.forEach { assertFalse(managementCommandCancellable(it)) }
    }

    @Test
    fun theStatusLinesAreTheContractsWords() {
        val list = parseManagementCommandList(commandList)
        assertEquals("等待现场终端取走" to ManagementCommandTone.WAITING, managementCommandStatus(list.waiting[0]))
        assertEquals("现场终端正在处理" to ManagementCommandTone.WAITING, managementCommandStatus(list.waiting[1]))
        assertEquals("现场终端未执行：现场队列位置已经变化。" to ManagementCommandTone.NOT_DONE, managementCommandStatus(list.recent[0]))
        assertEquals("已撤销" to ManagementCommandTone.CANCELLED, managementCommandStatus(list.recent[1]))
        assertEquals("现场终端已执行", managementCommandStatus(list.recent[0].copy(state = "APPLIED")).first)
        assertEquals("现场终端未在时限内执行", managementCommandStatus(list.recent[0].copy(state = "TIMED_OUT")).first)
    }

    @Test
    fun aRefusedCancelSaysWhyInTheServersWordsOrByTheCommandsState() {
        val claimed = ManagementApiException(409, "现场终端已开始处理，无法撤销。", "COMMAND_ALREADY_CLAIMED", null)
        assertEquals("现场终端已开始处理，无法撤销。", managementCancelRefusal(claimed).message)
        val finished = ManagementApiException(
            409,
            "服务端返回错误（HTTP 409），请稍后重试。",
            "COMMAND_FINISHED",
            """{"code": "COMMAND_FINISHED", "command": {"command_id": "c1", "state": "APPLIED"}}"""
        )
        assertEquals("现场终端已执行。", managementCancelRefusal(finished).message)
    }

    @Test
    fun timesAreCountedOnTheServersClock() {
        val now = 1765600000000
        assertEquals("刚刚", managementTimeAgo(now - 59_000, now))
        assertEquals("1 分钟前", managementTimeAgo(now - 60_000, now))
        assertEquals("59 分钟前", managementTimeAgo(now - 59 * 60_000L, now))
        val zone = ZoneId.of("Asia/Shanghai")
        assertEquals(managementClock(now - 61 * 60_000L, zone), managementTimeAgo(now - 61 * 60_000L, now, zone))
        // A clock a little ahead of the server's never says the future.
        assertEquals("刚刚", managementTimeAgo(now + 5_000, now))
    }

    // The rollback preview (六) ------------------------------------------------------------------------

    @Test
    fun thePreviewPayloadIsRead() {
        val preview = parseManagementRollbackPreview(
            """{"event_id": "e5", "event_time": 1765594860000, "event_title": "登记已创建", "event_source": "ON_SITE_TERMINAL",
               "latest_event_id": "e8",
               "undone": [{"event_id": "e8", "time": 1765595040000, "title": "登记已移除", "subject": "“阿杰”", "source": "MANAGEMENT_APP", "machine_name": "左侧·机台 A"},
                          {"event_id": "e6", "time": 1765594920000, "title": "本轮已结束", "subject": "", "source": "ON_SITE_TERMINAL", "machine_name": "左侧·机台 A"}],
               "undone_more": 2,
               "changes": [{"registration_id": "r1", "name": "阿杰", "kind": "RESTORED", "text": "恢复登记·位置 A4"},
                           {"registration_id": "r2", "name": "公开昵称", "kind": "MOVED", "text": "游玩位置 A → 位置 A1"}],
               "kept_after": [{"registration_id": "r9", "name": "Kai", "machine_name": "左侧·机台 A"}],
               "not_restored": [{"name": "小明", "reason": "这份登记因未签到已自动移除，本次回溯不会将其恢复。"}]}"""
        )!!
        assertEquals("e5", preview.eventId)
        assertEquals("e8", preview.latestEventId)
        assertEquals(1765594860000, preview.eventTimeMillis)
        assertEquals(listOf("登记已移除", "本轮已结束"), preview.undone.map { it.title })
        assertEquals("左侧·机台 A", preview.undone[1].machineName)
        assertEquals(4, preview.undoneCount)
        assertEquals(listOf("RESTORED", "MOVED"), preview.changes.map { it.kind })
        assertEquals("游玩位置 A → 位置 A1", preview.changes[1].text)
        assertEquals("Kai", preview.keptAfter.single().name)
        assertEquals(ManagementRollbackNotRestored("小明", "这份登记因未签到已自动移除，本次回溯不会将其恢复。"), preview.notRestored.single())
    }

    @Test
    fun aPreviewWithoutWhatTheRollbackNeedsIsNotOne() {
        assertNull(parseManagementRollbackPreview(null))
        assertNull(parseManagementRollbackPreview("not json"))
        // ROLLBACK_APPLY must be sent with the newest entry the preview was read at.
        assertNull(parseManagementRollbackPreview("""{"event_id": "e5"}"""))
        val bare = parseManagementRollbackPreview("""{"event_id": "e5", "latest_event_id": "e5"}""")!!
        assertEquals(0, bare.undoneCount)
        assertTrue(bare.changes.isEmpty())
    }

    @Test
    fun theCommandResultCarriesThePayload() {
        val result = parseCommandResult(
            """{"command_id": "c9", "status": "APPLIED", "result_detail": null, "completed_at": 5,
               "result_payload": {"event_id": "e1", "latest_event_id": "e2"}}"""
        )
        assertEquals("e1", parseManagementRollbackPreview(result.resultPayload)!!.eventId)
        assertNull(parseCommandResult("""{"command_id": "c9", "status": "PENDING"}""").resultPayload)
    }

    // Which entries can be rolled back (R1) -----------------------------------------------------------

    private fun entry(id: String, at: Long, kind: String? = null, visibility: String? = null, queueId: String? = null) = ManagementLogEntry(
        cursor = at,
        eventId = id,
        occurredAtMillis = at,
        machineId = "A",
        machineName = "左侧·机台 A",
        type = "REGISTRATION_ADDED",
        title = "登记已创建",
        detail = "",
        operationSource = "ON_SITE_TERMINAL",
        registrationIds = emptyList(),
        kind = kind,
        visibility = visibility,
        queueId = queueId
    )

    @Test
    fun onlyTheCurrentQueuesPublicEntriesFromTheKeptStatesOnCanBeRolledBack() {
        val rollback = ManagementRollbackInfo("q1", 1_000L, "e9")
        // An entry of the current queue (its queue_id), whatever day the list shows.
        assertTrue(managementLogEntryRollbackable(entry("e2", 2_000L, queueId = "q1"), rollback, "q1", listIsCurrentQueue = false))
        assertTrue(managementLogEntryRollbackable(entry("e2", 2_000L, queueId = "q1", visibility = "PUBLIC"), rollback, "q1", listIsCurrentQueue = false))
        // Without queue_id (an older server): only where the list is the current queue's.
        assertTrue(managementLogEntryRollbackable(entry("e1", 1_000L), rollback, "q1", listIsCurrentQueue = true))
        assertFalse(managementLogEntryRollbackable(entry("e1", 1_000L), rollback, "q1", listIsCurrentQueue = false))
        // Before the earliest kept state.
        assertFalse(managementLogEntryRollbackable(entry("e0", 999L, queueId = "q1"), rollback, "q1", listIsCurrentQueue = false))
        // Another queue of the same day, a rollback of another queue, or a terminal that keeps none.
        assertFalse(managementLogEntryRollbackable(entry("e1", 1_000L, queueId = "q0"), rollback, "q1", listIsCurrentQueue = true))
        assertFalse(managementLogEntryRollbackable(entry("e1", 1_000L, queueId = "q2"), rollback, "q2", listIsCurrentQueue = false))
        assertFalse(managementLogEntryRollbackable(entry("e1", 1_000L, queueId = "q1"), rollback.copy(availableSinceMillis = null), "q1", listIsCurrentQueue = false))
        assertFalse(managementLogEntryRollbackable(entry("e1", 1_000L, queueId = "q1"), null, "q1", listIsCurrentQueue = false))
        // An entry without its ID, one of the terminal's own records, or one not public.
        assertFalse(managementLogEntryRollbackable(entry("", 2_000L, queueId = "q1"), rollback, "q1", listIsCurrentQueue = false))
        assertFalse(managementLogEntryRollbackable(entry("s1", 2_000L, kind = "SETTINGS", queueId = "q1"), rollback, "q1", listIsCurrentQueue = false))
        assertFalse(managementLogEntryRollbackable(entry("s2", 2_000L, visibility = "MANAGEMENT", queueId = "q1"), rollback, "q1", listIsCurrentQueue = false))
    }

    @Test
    fun theOperationsAfterAnEntryAreTheSameQueuesPublicEntriesAboveIt() {
        val logs = listOf(
            entry("e4", 4_000L, queueId = "q1"),
            entry("s1", 3_500L, kind = "SETTINGS", visibility = "MANAGEMENT", queueId = "q1"),
            entry("x1", 3_200L, queueId = "q0"),
            entry("e3", 3_000L, queueId = "q1"),
            entry("e2", 2_000L, queueId = "q1")
        )
        assertEquals(0, managementOperationsAfter(logs, 0, complete = true, latestEventId = "e4"))
        // The other queue's entry and the terminal's own record are not counted.
        assertEquals(2, managementOperationsAfter(logs, 4, complete = true, latestEventId = "e4"))
        // A list filtered by source, or of another day, does not hold them all.
        assertNull(managementOperationsAfter(logs, 4, complete = false, latestEventId = "e4"))
        // None after it in the list, but the terminal has a newer entry: the list is behind, the
        // terminal's preview decides (not 无需回溯).
        assertNull(managementOperationsAfter(logs, 0, complete = true, latestEventId = "e5"))
        assertNull(managementOperationsAfter(logs, 0, complete = true, latestEventId = null))
        assertNull(managementOperationsAfter(logs, 9, complete = true, latestEventId = "e4"))
    }

    @Test
    fun entriesWrittenByOneOperationCountAsThatOperation() {
        // A round end and the 暂缓一次 it completed: two entries, one time; the terminal's newest is
        // the one it appended last, which the server may list second.
        val logs = listOf(
            entry("end", 5_000L, queueId = "q1"),
            entry("defer", 5_000L, queueId = "q1"),
            entry("batch", 4_000L, queueId = "q1")
        )
        assertEquals(0, managementOperationsAfter(logs, 1, complete = true, latestEventId = "defer"))
        assertEquals(0, managementOperationsAfter(logs, 0, complete = true, latestEventId = "defer"))
        assertEquals(2, managementOperationsAfter(logs, 2, complete = true, latestEventId = "defer"))
        // A newer operation the list does not show yet: the terminal decides.
        assertNull(managementOperationsAfter(logs, 0, complete = true, latestEventId = "later"))
    }

    @Test
    fun theRollbackPanelSaysWhyItCannotRead() {
        assertEquals("将排队状态回溯到这项操作刚完成时，此后 2 项操作对队列的改动将取消。", managementRollbackSentence(true, online = true, after = 2))
        assertEquals("将排队状态回溯到这项操作刚完成时。", managementRollbackSentence(true, online = true, after = null))
        assertEquals("当前排队状态与这项操作刚完成时相同，无需回溯。", managementRollbackSentence(true, online = true, after = 0))
        assertEquals("现场终端离线，暂时无法读取回溯后的变化。", managementRollbackSentence(true, online = false, after = 2))
        assertEquals("现场终端尚未更新，暂不能使用这项操作。", managementRollbackSentence(false, online = true, after = 2))
    }

    @Test
    fun theTerminalCanBeAskedOnlyWhenBothTheUploadAndTheContactSayOnline() {
        fun overview(terminalOnline: Boolean, statusOnline: Boolean?) = parseOverview(
            """{"venue": {}, "queue": {"queue_id": "q1"}, "terminal": {"online": $terminalOnline}""" +
                (statusOnline?.let { """, "terminal_status": {"online": $it}""" } ?: "") + "}"
        )
        assertTrue(overview(true, true).terminalOnline)
        assertTrue(managementRollbackOnline(overview(true, true), serverUnreachable = false))
        assertFalse(managementRollbackOnline(overview(true, true), serverUnreachable = true))
        assertFalse(managementRollbackOnline(overview(false, true), serverUnreachable = false))
        assertFalse(managementRollbackOnline(overview(true, false), serverUnreachable = false))
        assertFalse(managementRollbackOnline(overview(true, null), serverUnreachable = false))
    }

    // The log list: keys, more pages, reading the newest again --------------------------------------

    @Test
    fun rowsAreKeyedByCursorSoARepeatedEventIdIsNoClash() {
        val first = entry("e1", 1_000L).copy(cursor = 11L)
        val again = entry("e1", 1_000L).copy(cursor = 12L)
        assertEquals("log-11", managementLogKey(first))
        assertTrue(managementLogKey(first) != managementLogKey(again))
        // Appending keeps both rows of the same event and drops only a row already held.
        val list = managementAppendedLogs(listOf(again), listOf(again, first))
        assertEquals(listOf(12L, 11L), list.map { it.cursor })
        assertEquals(list.size, list.map(::managementLogKey).toSet().size)
    }

    @Test
    fun readingTheNewestAgainKeepsTheOlderPagesBelowIt() {
        fun at(cursor: Long) = entry("e$cursor", cursor * 1_000L).copy(cursor = cursor)
        val held = listOf(at(5), at(4), at(3), at(2), at(1))
        // Two new entries: the page reaches what the list held, the older pages stay.
        val merged = managementRefreshedLogs(held, null, ManagementLogsPage(listOf(at(7), at(6), at(5), at(4)), 4L))
        assertEquals(listOf(7L, 6L, 5L, 4L, 3L, 2L, 1L), merged.logs.map { it.cursor })
        assertNull(merged.nextCursor)
        // More new entries than a page: only the page, so nothing between is skipped.
        val far = managementRefreshedLogs(held, null, ManagementLogsPage(listOf(at(9), at(8)), 8L))
        assertEquals(listOf(9L, 8L), far.logs.map { it.cursor })
        assertEquals(8L, far.nextCursor)
        // A page with everything: the page alone.
        val all = managementRefreshedLogs(held, 1L, ManagementLogsPage(listOf(at(6), at(5), at(5)), null))
        assertEquals(listOf(6L, 5L), all.logs.map { it.cursor })
        assertNull(all.nextCursor)
    }

    @Test
    fun readingTheNewestAgainKeepsAnOlderEntryThatReachedTheServerLate() {
        fun at(cursor: Long, time: Long = cursor * 1_000L) = entry("e$cursor", time).copy(cursor = cursor)
        // The server lists by when each entry happened: the terminal's own record 30 reached it
        // after entries 4 and 5 but happened between 3 and 4.
        val held = listOf(at(5), at(4), at(30, 3_500L), at(3), at(2))
        val merged = managementRefreshedLogs(held, 2L, ManagementLogsPage(listOf(at(7), at(6), at(5), at(4)), 4L))
        assertEquals(listOf(7L, 6L, 5L, 4L, 30L, 3L, 2L), merged.logs.map { it.cursor })
        assertEquals(2L, merged.nextCursor)
    }

    // 批量创建临时登记 (C6) ---------------------------------------------------------------------------

    private fun machine(count: Int, operational: Boolean = true) = ManagementMachine(
        id = "A",
        name = "左侧·机台 A",
        stableId = "1".repeat(32),
        groupId = DEFAULT_MACHINE_GROUP_ID,
        capacity = 2,
        operational = operational,
        stopReason = if (operational) null else "MAINTENANCE",
        stopReasonDetail = null,
        configuration = MachineConfiguration(remark = "左侧", capacity = 2),
        registrationCount = count,
        playingStartedAtMillis = null,
        playing = emptyList(),
        waitingPositions = emptyList()
    )

    @Test
    fun theBatchCountRunsFromOneToWhatTheMachineCanStillTake() {
        assertEquals(15, managementBatchRemaining(machine(5)))
        assertEquals(2, managementBatchDefaultCount(machine(5)))
        assertEquals(1, managementBatchDefaultCount(machine(19)))
        assertEquals(0, managementBatchDefaultCount(machine(20)))
        assertTrue(managementBatchCountAllowed(machine(5), 1))
        assertTrue(managementBatchCountAllowed(machine(5), 15))
        assertFalse(managementBatchCountAllowed(machine(5), 16))
        assertFalse(managementBatchCountAllowed(machine(5), 0))
        assertFalse(managementBatchCountAllowed(machine(20), 1))
        assertFalse(managementBatchCountAllowed(machine(0, operational = false), 1))
    }

    @Test
    fun theMachineLinesAreTheMockupsWords() {
        assertEquals("当前 5 份登记，还可以创建 15 份", managementBatchMachineLine(machine(5)))
        assertEquals("当前没有登记，可以直接开始。", managementBatchMachineLine(machine(0)))
        assertEquals("机台已有 20 份登记，暂不能创建新的登记。", managementBatchMachineLine(machine(20)))
    }

    // Names, QQ numbers, days ----------------------------------------------------------------------

    @Test
    fun venueNamesTakeFortyCharactersAndTerminalNamesTwentyFour() {
        assertEquals("滨海万达店", managementValidName("  滨海万达店 ", 40))
        assertNull(managementValidName("   ", 40))
        val forty = managementNamesChange("滨海万达店", "店".repeat(40), "现场终端", "现场终端")
        assertEquals("店".repeat(40), forty.venueName)
        assertTrue(forty.sendable)
        val tooLong = managementNamesChange("滨海万达店", "店".repeat(41), "现场终端", "现场终端")
        assertEquals("机厅名称必须为 1 至 40 个字符。", tooLong.venueProblem)
        assertFalse(tooLong.sendable)
        val terminal = managementNamesChange("滨海万达店", "滨海万达店", "现场终端", "端".repeat(25))
        assertEquals("终端名称必须为 1 至 24 个字符。", terminal.terminalProblem)
        assertNull(terminal.venueProblem)
        assertEquals("端".repeat(24), managementNamesChange("滨海万达店", "滨海万达店", "现场终端", "端".repeat(24)).terminalName)
        assertEquals("终端名称必须为 1 至 24 个字符。", managementNamesChange("滨海万达店", "滨海万达店", "现场终端", " ").terminalProblem)
    }

    @Test
    fun onlyTheNameThatChangedIsCheckedAndSent() {
        // A long venue name nobody touched never stops the terminal name from being saved.
        val longVenue = "店".repeat(45)
        val change = managementNamesChange(longVenue, longVenue, "现场终端", " 前台终端 ")
        assertNull(change.venueName)
        assertNull(change.venueProblem)
        assertEquals("前台终端", change.terminalName)
        assertTrue(change.sendable)
        // Spaces around a name are no change; nothing changed sends nothing.
        val none = managementNamesChange("滨海万达店", " 滨海万达店 ", "现场终端", "现场终端")
        assertNull(none.venueName)
        assertNull(none.terminalName)
        assertFalse(none.sendable)
    }

    @Test
    fun qqNumbersFollowTheTerminalsRules() {
        val other = ManagementProfile(
            id = "p2", publicPlayerId = null, nickname = "北川", gender = "FEMALE", defaultPreference = "ASK_EVERY_TIME",
            qqNumber = "23456789", qqVisibility = "PUBLIC_WEBSITE", terminalEditingAllowed = true,
            visitedVenuesPublic = false, webAccountBound = false, profileRevision = 1, updatedAtMillis = 0
        )
        assertEquals("请输入 QQ 号。", managementQqProblem("", emptyList(), required = true))
        assertNull(managementQqProblem("", emptyList(), required = false))
        assertEquals("QQ 号应为 5 至 12 位数字。", managementQqProblem("1234", emptyList(), required = true))
        assertEquals("QQ 号应为 5 至 12 位数字。", managementQqProblem("1234567890123", emptyList(), required = true))
        assertEquals(MANAGEMENT_QQ_TAKEN, managementQqProblem("23456789", listOf(other), required = true))
        assertNull(managementQqProblem("12345", listOf(other), required = true))
        // Full-width or other scripts' digits are not a QQ number's.
        assertEquals("QQ 号应为 5 至 12 位数字。", managementQqProblem("１２３４５６", emptyList(), required = true))
    }

    @Test
    fun qqFieldsKeepOnlyAsciiDigits() {
        assertEquals("1356", managementQqDigits("1２3４5a 6-"))
        assertEquals("123456", managementQqDigits("12 34 56"))
        assertEquals("", managementQqDigits("١٢٣٤٥"))
        assertEquals("123456789012", managementQqDigits("1234567890123"))
    }

    @Test
    fun daysAreNamedAsTheJoinFlowNamesThem() {
        val today = LocalDate.of(2026, 12, 14)
        assertEquals("今天", managementLogDateLabel("2026-12-14", today))
        assertEquals("昨天", managementLogDateLabel("2026-12-13", today))
        assertEquals("12 月 10 日", managementLogDateLabel("2026-12-10", today))
        assertEquals("2025 年 12 月 31 日", managementLogDateLabel("2025-12-31", today))
        // Today first, even where the server lists no day yet; no day after today.
        assertEquals(
            listOf("2026-12-14", "2026-12-13", "2026-12-10"),
            managementLogDays(listOf("2026-12-10", "2026-12-13", "2026-12-13", "2026-12-15", "not a date"), today)
        )
        assertEquals(listOf("2026-12-14"), managementLogDays(emptyList(), today))
    }

    @Test
    fun theSizeLevelsAreNamedAsTheTerminalsAppDetails() {
        assertEquals("100%", managementSizeLevelLabel(0))
        assertEquals("121%", managementSizeLevelLabel(TERMINAL_SIZE_LEVELS.lastIndex))
        assertEquals("", managementSizeLevelLabel(null))
        assertEquals("", managementSizeLevelLabel(TERMINAL_SIZE_LEVELS.size))
        // As many as the terminal says it has (size_level_count), never more than this app knows.
        assertEquals(TERMINAL_SIZE_LEVELS.indices, managementSizeLevels(null))
        assertEquals(0 until 2, managementSizeLevels(ManagementTerminalStatus(online = true, sizeLevelCount = 2)))
        assertEquals(TERMINAL_SIZE_LEVELS.indices, managementSizeLevels(ManagementTerminalStatus(online = true, sizeLevelCount = 99)))
        assertEquals(
            0 until 3,
            managementSizeLevels(parseOverview("""{"venue": {}, "queue": {}, "terminal_status": {"online": true, "size_level_count": 3}}""").terminalStatus)
        )
    }

    @Test
    fun theConnectionBarsMarkOfflineTimeAndLeaveTheRestOfTheDayGrey() {
        val start = 0L
        val end = 24 * 60 * 60_000L
        val hour = 60 * 60_000L
        // Offline from 09:10 to 09:14, now 12:30.
        val slots = managementConnectionSlots(start, end, listOf(ManagementOfflinePeriod(9 * hour + 10 * 60_000L, 9 * hour + 14 * 60_000L)), 12 * hour + 30 * 60_000L)
        assertEquals(24, slots.size)
        assertEquals(ManagementConnectionSlot.OFFLINE, slots[9])
        assertEquals(ManagementConnectionSlot.ONLINE, slots[8])
        assertEquals(ManagementConnectionSlot.ONLINE, slots[12])
        assertEquals(ManagementConnectionSlot.LATER, slots[13])
        // Still offline: up to now.
        val still = managementConnectionSlots(start, end, listOf(ManagementOfflinePeriod(11 * hour, null)), 12 * hour + 30 * 60_000L)
        assertEquals(ManagementConnectionSlot.OFFLINE, still[12])
        val zone = ZoneId.of("UTC")
        assertEquals(listOf("00:00", "12:00", "24:00"), managementConnectionAxis(start, end, zone))
    }

    // The visual log (log visualisation, M1–M3) --------------------------------------------------------

    @Test
    fun theVisualLogIsReadAndOutcomesGoUnderTheirOperation() {
        val page = parseLogs(
            """{"logs": [
                {"cursor": 3, "event_id": "c", "parent_event_id": "m", "title": "未到场记录已清除", "operation": "other",
                 "registration_ids": ["p1"], "subjects": [{"registration_ids": ["p1"], "names": ["机台甲玩家"], "outcome": "unchanged"}]},
                {"cursor": 2, "event_id": "m", "title": "本轮已结束", "operation": "END_ROUND", "has_layout": true,
                 "registration_ids": ["p1", "p2"],
                 "subjects": [{"registration_ids": ["p1"], "names": ["机台甲玩家"], "outcome": "ENDED"},
                              {"registration_ids": ["p3", "p4"], "names": ["Rin"], "outcome": "PLAYING"},
                              {"registration_ids": ["p2"], "names": ["公开昵称"], "outcome": "ELSEWHERE"}]},
                {"cursor": 1, "event_id": "o", "title": "登记将暂缓一次", "machine_id": "A", "registration_ids": ["p5"]},
                {"cursor": 0, "event_id": "s", "title": "设置已修改", "kind": "SETTINGS", "registration_ids": []},
                {"cursor": -1, "event_id": "n", "title": "已开始新的队列", "operation": "OTHER", "registration_ids": ["p6"]}
            ]}"""
        )
        val (outcome, main, old, settings, newQueue) = page.logs
        assertEquals("END_ROUND", main.operation)
        assertEquals(listOf("ENDED"), main.subjects.map { it.outcome })
        assertEquals("OTHER", outcome.operation)
        val rows = managementLogRows(page.logs)
        assertEquals(listOf("m", "o", "s", "n"), rows.map { it.entry.eventId })
        assertEquals(listOf("c"), rows.first().outcomes.map { it.eventId })
        assertEquals("LAYOUT", managementLogDetailKind(main))
        assertEquals("LAYOUT", managementLogDetailKind(outcome))
        assertEquals("OLD", managementLogDetailKind(old))
        assertEquals("NONE", managementLogDetailKind(settings))
        // The whole venue's entries never say they kept no positions: a new terminal names there
        // registrations that no diagram shows (已开始新的队列, the ones it did not load).
        assertEquals("NONE", managementLogDetailKind(newQueue))
        assertEquals(OperationIcon.END_ROUND, managementLogIcon(main))
    }

    @Test
    fun theQueueRightAfterAnEntryIsReadForTheDiagram() {
        val machines = managementLogLayout(
            org.json.JSONObject(
                """{"machines": [{"machine_id": "A", "name": "左侧·机台 A", "positions": [
                    {"label": "游玩位置 A", "playing": true, "previous": "原 A1",
                     "tiles": [{"registration_id": "p2", "name": "公开昵称", "state": "单人游玩", "tone": "normal", "involved": true}]},
                    {"label": "原游玩位置 A", "departed": true, "previous": null,
                     "tiles": [{"registration_id": "p1", "name": "机台甲玩家", "state": "本轮已结束", "tone": "ENDED"}, {"name": ""}]},
                    {"label": "", "tiles": []}]},
                    {"machine_id": "B", "name": "", "positions": []}]}"""
            )
        )!!
        val machine = machines.single()
        assertEquals(listOf("游玩位置 A", "原游玩位置 A"), machine.positions.map { it.label })
        assertEquals("原 A1", machine.positions[0].previous)
        assertNull(machine.positions[1].previous)
        assertTrue(machine.positions[1].departed)
        assertEquals(com.abcccc.maimaiqueue.phone.LogDiagramTone.ENDED, machine.positions[1].tiles.single().tone)
        assertTrue(machine.positions[0].tiles.single().involved)
        assertNull(managementLogLayout(null))
        assertNull(managementLogLayout(org.json.JSONObject("""{"machines": []}""")))
    }

    @Test
    fun anEntryThatCannotBeRolledBackSaysWhy() {
        fun overview(queueId: String, open: Boolean = true) =
            parseOverview("""{"venue": {}, "queue": {"queue_id": "$queueId", "registration_open": $open}}""")
        val ofThisQueue = entry("e1", 5L, queueId = "q1")
        val before = "只能回溯到本次开启登记排队之后的操作。"
        assertEquals(MANAGEMENT_TERMINAL_NOT_UPDATED, managementRollbackBlockedSentence(false, ofThisQueue, overview("q1")))
        assertEquals(ROLLBACK_STATE_NOT_SAVED, managementRollbackBlockedSentence(true, ofThisQueue, overview("q1")))
        // Every opening of registration starts a new queue id: another queue is an earlier opening.
        assertEquals(before, managementRollbackBlockedSentence(true, ofThisQueue, overview("q2")))
        assertEquals(before, managementRollbackBlockedSentence(true, entry("e2", 5L), overview("q1")))
        // While registration is closed the terminal keeps no states at all, the closed queue's entries neither.
        assertEquals(ROLLBACK_REGISTRATION_CLOSED, managementRollbackBlockedSentence(true, ofThisQueue, overview("q1", open = false)))
    }
}

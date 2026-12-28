package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.player.AccountRegistration
import com.abcccc.maimaiqueue.player.QueueActions
import com.abcccc.maimaiqueue.player.QueueCommandOutcome
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.player.QueueSnapshotData
import com.abcccc.maimaiqueue.player.RemoteMachine
import com.abcccc.maimaiqueue.player.WaitEstimateCopy
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The player app's rules that follow the website (public-site/src/queue/QueueStatusPanel.vue,
 * QueueMachineCard.vue, MobileRegistrationFlow.vue, PlayerAccountDialog.vue), word for word.
 */
class WebsiteParityRulesTest {
    @Test
    fun registrationLogKeepsAnAffectedRollbackButNotTheStartupRestore() {
        val restore = QueueSnapshot.normalizeLogEvent(
            JSONObject().put("type", "QUEUE_RESTORED").put("title", "上次队列已恢复")
                .put("registration_ids", JSONArray().put("r1"))
        )
        assertFalse(restore.concernsRegistration("r1"))
        assertTrue(restore.copy(machineId = "A").concernsRegistration("r1"))
        val rollback = restore.copy(title = "排队状态已回溯")
        assertTrue(rollback.concernsRegistration("r1"))
        assertFalse(rollback.concernsRegistration("r2"))
        // As the server gives it since 1.4.0 (review 2026-12-21: it was left out).
        assertTrue(restore.copy(title = "回溯排队状态").concernsRegistration("r1"))
    }

    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = ZonedDateTime.of(2026, 12, 15, 20, 30, 15, 0, zone).toInstant().toEpochMilli()

    private fun registration(vararg fields: Pair<String, Any>): AccountRegistration = AccountRegistration.fromJson(
        JSONObject()
            .put("registration_id", "r1")
            .put("display_id", "星野")
            .put("machine_id", "A")
            .put("machine_name", "机台 A")
            .put("position", "WAITING")
            .apply { fields.forEach { (key, value) -> put(key, value) } }
    )

    private fun machine(id: String, vararg fields: Pair<String, Any>): RemoteMachine = RemoteMachine.fromJson(
        JSONObject().put("id", id).put("name", "机台 $id").apply { fields.forEach { (key, value) -> put(key, value) } }
    )

    private val machines = listOf(machine("A", "paired_machine_id" to "B"), machine("B", "paired_machine_id" to "A"), machine("C"))

    // 更改游玩偏好 (the website's ownOperations)

    @Test
    fun preferenceIsOfferedForTwoPlayersOrAPairedMachine() {
        assertTrue(preferenceEntryOffered(registration("machine_capacity" to 2), machines))
        assertFalse(preferenceEntryOffered(registration("machine_capacity" to 1), machines))
        assertTrue(preferenceEntryOffered(registration("machine_capacity" to 1, "paired_machine_id" to "B"), machines))
        // A paired machine the account's queue does not list has no name: nothing to tick.
        assertFalse(preferenceEntryOffered(registration("machine_capacity" to 1, "paired_machine_id" to "D"), machines))
    }

    // The result of a run that did not complete (the website's outcome banner)

    @Test
    fun aRefusalSaysWhatWasAppliedWhatWasNotAndToConfirmAgain() {
        val outcome = QueueCommandOutcome(
            source = "own",
            registrationId = "r1",
            kind = QueueCommandOutcome.Kind.ERROR,
            title = "操作未全部完成",
            notice = "已改为单人游玩。",
            error = "以下更改未完成：允许后方的登记越过。现场队列已经更新。"
        )
        assertEquals(
            "已改为单人游玩。以下更改未完成：允许后方的登记越过。现场队列已经更新。请刷新最新状态后重新确认。",
            ownOutcomeText(outcome)
        )
    }

    @Test
    fun anUnknownResultSaysWhatWasAppliedAndWhatIsNotKnown() {
        val outcome = QueueCommandOutcome(
            source = "own",
            registrationId = "r1",
            kind = QueueCommandOutcome.Kind.UNKNOWN,
            title = "暂时无法确认操作结果",
            notice = "已改为单人游玩。",
            error = "以下更改暂时无法确认是否已经完成：允许后方的登记越过。请在网络恢复后刷新查看登记的最新状态。"
        )
        assertEquals(
            "已改为单人游玩。以下更改暂时无法确认是否已经完成：允许后方的登记越过。请在网络恢复后刷新查看登记的最新状态。",
            ownOutcomeText(outcome)
        )
    }

    // 转至 (the website's detailTransferPrompt and submitDetailTransfer)

    @Test
    fun aTransferByHandOfARegistrationArrangedBetweenTwoMachinesSaysWhatItEnds() {
        val ticked = registration("also_queues_at_paired_machine" to true, "paired_machine_id" to "B")
        val toC = transferPairedNotice(ticked, machines, machines[2])
        assertEquals("“星野”已允许系统在 机台 A 和 机台 B 之间安排登记。转至 机台 C 后，将取消系统在 机台 A 和 机台 B 之间的安排。", toC)
        assertTrue(QueueActions.transferConfirmation(ticked, machines[2], toC)!!.details.contains(toC))
        assertEquals(
            "“星野”已允许系统在 机台 A 和 机台 B 之间安排登记。登记留在 机台 A 排队时，也可能被更早安排到 机台 B 游玩；转至 机台 B 后，只能加入其队尾。",
            transferPairedNotice(ticked, machines, machines[1])
        )
        assertEquals("", transferPairedNotice(registration("paired_machine_id" to "B"), machines, machines[2]))
    }

    @Test
    fun aTransferNamesTheTargetsStableIdWhenKnown() {
        val stable = "c".repeat(32)
        assertEquals(
            mapOf("target_machine_id" to "C", "expected_target_machine_stable_id" to stable),
            transferCommandExtra(machine("C", "stable_id" to stable))
        )
        assertEquals(mapOf("target_machine_id" to "C"), transferCommandExtra(machine("C")))
    }

    // The notice over an out-of-date queue

    @Test
    fun theNoticeNamesItsCause() {
        assertEquals("队列数据已过期", staleNoticeTitle(loadError = false))
        assertEquals("连接已中断", staleNoticeTitle(loadError = true))
        assertEquals("队列状态更新于今天 20:10，暂不显示预计等待时间。",
            staleNoticeText("今天 20:10", stale = true, loadError = false))
        assertEquals("队列状态更新于 20:30，恢复连接后会自动刷新。",
            staleNoticeText("20:30", stale = false, loadError = true))
        assertEquals("队列状态更新于 12 月 1 日 10:00，暂不显示预计等待时间。恢复连接后会自动刷新。",
            staleNoticeText("12 月 1 日 10:00", stale = true, loadError = true))
        assertEquals("暂不显示预计等待时间。", staleNoticeText("", stale = true, loadError = false))
    }

    @Test
    fun theTimeOfTheQueueIsSaidAsPeopleSayIt() {
        fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int) =
            ZonedDateTime.of(year, month, day, hour, minute, second, 0, zone).toInstant().toEpochMilli()
        assertEquals("20:29", capturedTimeText(at(2026, 12, 15, 20, 29, 50), stale = false, nowMillis = now, zone = zone))
        assertEquals("今天 08:05", capturedTimeText(at(2026, 12, 15, 8, 5, 9), stale = true, nowMillis = now, zone = zone))
        assertEquals("昨天 23:59", capturedTimeText(at(2026, 12, 14, 23, 59, 59), stale = true, nowMillis = now, zone = zone))
        assertEquals("前天 00:00", capturedTimeText(at(2026, 12, 13, 0, 0, 0), stale = true, nowMillis = now, zone = zone))
        assertEquals("12 月 1 日 10:00", capturedTimeText(at(2026, 12, 1, 10, 0, 0), stale = true, nowMillis = now, zone = zone))
        assertEquals("2025 年 12 月 31 日 10:00", capturedTimeText(at(2025, 12, 31, 10, 0, 0), stale = true, nowMillis = now, zone = zone))
        assertEquals("", capturedTimeText(null, stale = true, nowMillis = now, zone = zone))
    }

    // A machine's card (QueueMachineCard.vue)

    private fun snapshot(
        businessHours: JSONObject = JSONObject().put("enabled", false),
        age: Long = 10_000,
        machineA: JSONObject.() -> Unit = {}
    ): QueueSnapshotData =
        QueueSnapshot.read(
            JSONObject()
                .put("queue_id", "44444444-5555-4666-8777-888888888888")
                .put("registration_open", true)
                .put("business_hours", businessHours)
                .put("terminal", JSONObject().put("online", true))
                .put("received_at", now - age)
                .put(
                    "machines",
                    JSONObject().put(
                        "A",
                        JSONObject().put("id", "A").put("name", "机台 A").put("operational", true)
                            .put("playing", JSONArray()).put("waiting_positions", JSONArray())
                            .put("new_registration_estimated_wait_minutes", 25)
                            .apply(machineA)
                    )
                ),
            now
        )

    private fun waitOf(data: QueueSnapshotData): String {
        val state = QueueSnapshot.pageState(data, now)
        val machine = data.machines.first()
        return machineNewWaitText(state, machine, machine.newRegistrationWaitMinutes?.toInt())
    }

    @Test
    fun theNewRegistrationWaitIsLeftOutWhereTheWebsiteShowsNone() {
        assertEquals(WaitEstimateCopy.newRegistrationWaitText(25), waitOf(snapshot()))
        // 闭店收尾: no new registration is taken.
        val grace = JSONObject().put("enabled", true).put("outside", true).put("closing_grace", true)
        assertEquals("", waitOf(snapshot(grace)))
        assertEquals("", waitOf(snapshot { put("operational", false) }))
        assertEquals("", waitOf(snapshot { put("new_registration_estimated_wait_minutes", JSONObject.NULL) }))
        // An out-of-date queue: the terminal has not uploaded for 10 minutes.
        assertEquals("", waitOf(snapshot(age = 10 * 60_000)))
    }

    @Test
    fun aRoundJustStartedSaysSoAsTheTerminalDoes() {
        val started = snapshot { put("playing", JSONArray().put("星野")).put("playing_started_at", now - 20_000) }
        assertEquals("刚刚开始", playingStatus(started.machines.first(), terminalOnline = true, nowMillis = now))
        val later = snapshot { put("playing", JSONArray().put("星野")).put("playing_started_at", now - 5 * 60_000 - 1_000) }
        assertEquals("已游玩 5 分钟", playingStatus(later.machines.first(), terminalOnline = true, nowMillis = now))
        assertEquals("", playingStatus(snapshot().machines.first(), terminalOnline = true, nowMillis = now))
    }

    // Codes read by 扫码

    @Test
    fun theKeptProfileIsToldByItsNumberOrElseByItsQq() {
        assertTrue(keptProfileIsSame("100001", "30003000", "100001", "30003000"))
        assertFalse(keptProfileIsSame("100001", "30003000", "100002", "30003000"))
        // A profile still waiting for its number (等待分配) is the kept one by its QQ.
        assertTrue(keptProfileIsSame("100001", "30003000", null, "30003000"))
        assertTrue(keptProfileIsSame(null, "30003000", "", "30003000"))
        assertFalse(keptProfileIsSame("100001", "30003000", null, "40004000"))
    }

    @Test
    fun alreadyQueuedSaysTheRegistrationsStatusAsTheWebsiteDoes() {
        assertEquals(
            AlreadyQueuedStatus("约 25 分钟后游玩", "机台 A 的位置 A2"),
            alreadyQueuedStatus(registration("position_index" to 2, "estimated_wait_minutes" to 25))
        )
        assertEquals(AlreadyQueuedStatus("很快可以游玩", "机台 A 的位置 A1"), alreadyQueuedStatus(registration("position_index" to 1, "estimated_wait_minutes" to 0)))
        assertEquals(AlreadyQueuedStatus("正在排队", "机台 A 的位置 A3"), alreadyQueuedStatus(registration("position_index" to 3)))
        assertEquals(AlreadyQueuedStatus("现在轮到你游玩", "机台 A 的游玩位置 A"), alreadyQueuedStatus(registration("position" to "PLAYING")))
        // The others of the same position, from partner_display_ids (review 2026-12-16).
        assertEquals(
            AlreadyQueuedStatus("现在轮到你游玩", "机台 A 的游玩位置 A\n正在与“小雨”共同游玩"),
            alreadyQueuedStatus(registration("position" to "PLAYING", "partner_display_ids" to org.json.JSONArray(listOf("小雨"))))
        )
        assertEquals(
            "机台 A 的位置 A2\n将与“小雨”、“阿青”共同游玩",
            alreadyQueuedStatus(registration("position_index" to 2, "partner_display_ids" to org.json.JSONArray(listOf("小雨", "阿青")))).line
        )
        assertEquals(
            "线上登记仍待现场签到",
            alreadyQueuedStatus(registration("position_index" to 4, "online_registration_pending_check_in" to true)).title
        )
    }

    @Test
    fun aCodeThatCanOnlyCheckInIsTitledByTheServersReason() {
        assertEquals("现场当前未使用登记排队", checkInOnlyTitle("现场当前未使用登记排队。"))
        assertEquals("当前不接收新的排队登记", checkInOnlyTitle(null))
        assertEquals("当前不接收新的排队登记", checkInOnlyTitle(""))
    }
}

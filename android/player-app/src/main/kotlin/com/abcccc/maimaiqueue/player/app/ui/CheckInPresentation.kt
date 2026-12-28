package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.player.OnlineCheckInCopy
import com.abcccc.maimaiqueue.player.OnlineCheckInRule
import com.abcccc.maimaiqueue.player.PairedQueueCopy
import com.abcccc.maimaiqueue.player.QueueRegistration
import com.abcccc.maimaiqueue.player.QueueSnapshot

internal const val AFTER_CHECK_IN =
    "已签到的线上登记在游玩一轮之前不能延后。第一次轮到时未到场，只能移除登记，不能暂缓一次或移至队尾。"

internal data class CheckInPresentation(
    val heading: String,
    val notice: String,
    val rules: String,
)

/** Until when an online registration has to check in; null where the clock's origin is not known. */
private fun checkInDue(rule: OnlineCheckInRule, registration: QueueRegistration?, deadline: Long?): Long? =
    registration?.onlineCheckInStartedAt?.plus(rule.millis) ?: deadline ?: registration?.createdAt?.plus(rule.millis)

/**
 * The note about the check-in in a registration's sheet, one's own and other players' alike: until
 * when, then what happens at its turn. Everything else is in 签到规则 on one's own card.
 */
internal fun pendingCheckInNote(
    rule: OnlineCheckInRule,
    registration: QueueRegistration,
    operational: Boolean,
    deadline: Long? = null,
): String {
    // The clock stands still at a machine that is not in use: there is no time to name.
    if (!operational) return CHECK_IN_PAUSED
    val due = checkInDue(rule, registration, deadline)
    val limit = if (due == null) OnlineCheckInCopy.expiryText(rule) else "须在 ${PairedQueueCopy.clockTime(due)} 前完成签到。"
    return limit + OnlineCheckInCopy.turnNotice(rule, registration.temporaryAwaySkippedTurns)
}

private const val CHECK_IN_PAUSED = "机台停止使用期间，待签到计时暂停。恢复正常使用后会从头开始。"

// A lookup can lack the clock origin. Never count from the time the player opened the page.
internal fun checkInPresentation(
    rule: OnlineCheckInRule,
    registration: QueueRegistration?,
    operational: Boolean,
    kept: Boolean,
    self: Boolean = true,
    skipped: Int = registration?.temporaryAwaySkippedTurns ?: 0,
    deadline: Long? = null,
): CheckInPresentation {
    if (!operational) return CheckInPresentation(
        "机台已停止使用",
        CHECK_IN_PAUSED,
        "",
    )
    val started = registration?.onlineCheckInStartedAt ?: registration?.createdAt
    val due = checkInDue(rule, registration, deadline)
    val heading = due?.let { "${PairedQueueCopy.clockTime(it)} 前签到" }
        ?: "签到时限为 ${rule.minutes} 分钟"
    val notice = buildList {
        if (kept) add(OnlineCheckInCopy.KEPT_PROFILE_CHECK_IN_TITLE + "。")
        if (QueueSnapshot.hasRestartedOnlineCheckInWindow(registration)) add("待签到计时已重新开始。")
        add(OnlineCheckInCopy.turnNotice(rule, skipped))
    }.joinToString("\n")
    val rules = if (started == null) {
        OnlineCheckInCopy.expiryText(rule) + OnlineCheckInCopy.turnNotice(rule, skipped) +
            if (self) OnlineCheckInCopy.how(rule, profileKept = kept) else OnlineCheckInCopy.howForOther(rule)
    } else OnlineCheckInCopy.limitText(
        restarted = QueueSnapshot.hasRestartedOnlineCheckInWindow(registration),
        tellsHowToCheckIn = self,
        rule = rule,
        skippedTurns = skipped,
        profileKept = kept,
    ) + if (self) "" else OnlineCheckInCopy.howForOther(rule)
    return CheckInPresentation(heading, notice, "$rules\n\n$AFTER_CHECK_IN")
}

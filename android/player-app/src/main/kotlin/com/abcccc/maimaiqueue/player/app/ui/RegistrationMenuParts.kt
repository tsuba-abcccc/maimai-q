package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.ui.graphics.Color
import com.abcccc.maimaiqueue.AbsenceStatusColor
import com.abcccc.maimaiqueue.DialogToneRed
import com.abcccc.maimaiqueue.DialogToneTeal
import com.abcccc.maimaiqueue.NoShowStatusColor
import com.abcccc.maimaiqueue.OnlineRegistrationStatusColor
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.ResultOutcome
import com.abcccc.maimaiqueue.ResultRow
import com.abcccc.maimaiqueue.player.EstimateState
import com.abcccc.maimaiqueue.player.LogEvent
import com.abcccc.maimaiqueue.player.QueueMachine
import com.abcccc.maimaiqueue.player.QueueRegistration
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.player.RegistrationLocation
import com.abcccc.maimaiqueue.player.RegistrationPlace

// What the registration menus of 排队状态 share (the player's own and another player's, both drawn
// as the terminal's RegistrationMenuMain), and the rows of 确认后的变化 that several of the
// operations say alike.

/**
 * The top of a registration's menu: [headline], the bold line (its state in its colour, or the wait;
 * then skips and no-shows); [second], the wait under a state; [tone], the tint of the top.
 */
internal class RegistrationHead(val headline: List<Pair<String, Color>>, val second: String?, val tone: Color?)

/** The head of [location]'s registration, worded as the terminal's menu. */
internal fun registrationHead(view: QueueView, location: RegistrationLocation): RegistrationHead {
    val registration = location.registration
    val machine = location.machine
    val pending = registration.onlineRegistrationPendingCheckIn
    val online = view.state?.terminalOnline == true
    val state = when {
        pending -> "待签到" to OnlineRegistrationStatusColor
        registration.deferredOnce -> "将暂缓一次" to AbsenceStatusColor
        registration.skipsOneTurn -> "将轮空一次" to AbsenceStatusColor
        registration.temporarilyAway -> "暂时离开" to AbsenceStatusColor
        else -> null
    }
    val line = when {
        !online -> "队列状态待更新"
        location.kind == RegistrationPlace.PLAYING -> {
            val started = QueueSnapshot.parseDate(machine.playingStartedAt)
            val minutes = started?.let { maxOf(0L, Math.floorDiv(view.nowMillis - it, 60_000L)) }
            if (minutes != null && minutes > 0) "已游玩 $minutes 分钟" else "本轮刚刚开始"
        }
        !machine.operational -> "机台恢复正常使用后重新估算"
        registration.temporarilyAway -> null
        else -> QueueSnapshot.positionEstimateText(
            location.estimate,
            location.registrations,
            machine,
            location.estimateUncertain,
            EstimateState(view.state.snapshotStale, online)
        )
    }
    val counts = listOfNotNull(
        registration.temporaryAwaySkippedTurns.takeIf { it > 0 && !pending }?.let { "已轮空 $it 次" to AbsenceStatusColor },
        registration.noShowCount.takeIf { it > 0 }?.let { "未到场 $it 次" to NoShowStatusColor }
    )
    val postponed = registration.deferredOnce || registration.skipsOneTurn || registration.temporarilyAway
    return RegistrationHead(
        headline = listOfNotNull(state ?: line?.let { it to PrimaryText }) + counts,
        second = line.takeIf { state != null },
        tone = when {
            pending -> DialogToneTeal
            registration.noShowCount > 0 && !postponed -> DialogToneRed
            else -> null
        }
    )
}

/** The last few entries of a registration's log as the menu's rows. */
internal fun registrationMenuLogRows(logs: List<LogEvent>): List<com.abcccc.maimaiqueue.MenuLogRow> =
    com.abcccc.maimaiqueue.menuLogRows(
        QueueSnapshot.nestLogEvents(logs).map { row ->
            val event = row.event
            com.abcccc.maimaiqueue.MenuLogItem(
                event.title,
                QueueSnapshot.logClockText(event.occurredAt),
                logEntryIcon(event),
                QueueSnapshot.parseDate(event.occurredAt)
            )
        }
    )

/** The terminal's sentence under the counts of a registration with a no-show. */
internal const val NO_SHOW_CLEARS_NOTE = "正常完成一次游玩后，未到场记录会自动清除。"

internal const val OPEN_TO_JOIN_OUTCOME = "本次游玩偏好改为“允许他人加入”"

/** The other registration of [registration]'s fixed pair at [machine], or null. */
internal fun fixedPartnerOf(machine: QueueMachine, registration: QueueRegistration): QueueRegistration? {
    val pairId = registration.fixedPairId?.takeIf { it.isNotEmpty() } ?: return null
    return (machine.playing + machine.waitingPositions.flatMap { it.registrations })
        .firstOrNull { it.registrationId != registration.registrationId && it.fixedPairId == pairId }
}

/** What stays with a fixed partner once the pair is dissolved (the terminal's remainingPartnerAbsenceOutcome). */
private fun remainingPostponement(partner: QueueRegistration): String? = when {
    partner.deferredOnce -> "仍将暂缓一次，下一次轮到后自动解除"
    partner.skipsOneTurn -> "仍将轮空一次，下一次轮到时移至队尾"
    partner.temporarilyAway -> "仍为暂时离开，保留此前的轮空次数和共同轮空的次数，返回后需要手动取消"
    else -> null
}

/** 解除与“X”的固定组合 for the [partner] that stays; [stays]: where, with its new preference. */
internal fun pairDissolvedRow(partner: QueueRegistration, leavingName: String, stays: String, withPostponement: Boolean = true): ResultRow =
    ResultRow(
        OperationIcon.DISSOLVE_PAIR,
        PrimaryText,
        partner.displayId,
        listOfNotNull(
            ResultOutcome("解除与“$leavingName”的固定组合"),
            ResultOutcome(stays),
            remainingPostponement(partner)?.takeIf { withPostponement }?.let { ResultOutcome(it, AbsenceStatusColor) }
        )
    )

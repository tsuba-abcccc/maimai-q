package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.ActionColor
import androidx.compose.foundation.clickable
import com.abcccc.maimaiqueue.overSideMargins
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.Text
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
internal fun registrationHead(
    view: QueueView,
    location: RegistrationLocation,
    /** One's own registration: its state is blue, as on the card of 我的排队 (blue is one's own state). */
    own: Boolean = false,
): RegistrationHead {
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
        headline = listOfNotNull(state ?: line?.let { it to if (own && online) SystemBlue else PrimaryText }) + counts,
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

/** [pendingCheckInNote] under a registration's state: a plain grey note, the state above it has the colour. */
@Composable
internal fun PendingCheckInNote(view: QueueView, registration: QueueRegistration) {
    val rule = view.snapshot?.fields?.onlineCheckIn ?: com.abcccc.maimaiqueue.player.OnlineCheckInRule.BEFORE_1_1_0
    val machine = view.locations.firstOrNull { it.registration.registrationId == registration.registrationId }?.machine
    // One's own: the same time as on the card of 我的排队.
    val deadline = view.ownRegistration?.takeIf { it.registrationId == registration.registrationId }
        ?.let { com.abcccc.maimaiqueue.player.Reminders.checkInDeadline(it) }
    com.abcccc.maimaiqueue.MenuNote(pendingCheckInNote(rule, registration, machine?.operational != false, deadline))
}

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

/**
 * The 情形控件 of the phone: what is done in a special case, or to the whole queue or another
 * player's registration, each under the situation it is for (“……时”). Grey as in the other clients
 * and not a white card (maintainer 2026-12-27: “移动端我倾向于也给情形控件用灰色，和其他端保持一致，
 * 区分出层级”): the white cards are for the ordinary operations. Folded it is a rounded list inside
 * the margins; opening an item grows it, in one movement, into a band across the sheet. One item is
 * open at a time.
 */
@Composable
internal fun SituationBand(cells: List<com.abcccc.maimaiqueue.MenuBandCell>, modifier: Modifier = Modifier) {
    if (cells.isEmpty()) return
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val openTitle = open?.takeIf { title -> cells.any { it.title == title } }
    val spread by androidx.compose.animation.core.animateFloatAsState(
        if (openTitle != null) 1f else 0f, androidx.compose.animation.core.tween(SITUATION_MILLIS), label = "situations",
    )
    val line = com.abcccc.maimaiqueue.SituationLine
    // Folded, the words keep a card's inner margin; across the sheet, the line its title starts on.
    val side = SheetSideMargin * (1f - spread)
    val words = 16.dp + (TitleInset + SheetSideMargin - 16.dp) * spread
    Column(
        modifier.overSideMargins(SheetSideMargin).padding(horizontal = side, vertical = 4.dp).fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(CardCorner * (1f - spread)))
            .background(com.abcccc.maimaiqueue.SituationBackground)
            .drawWithContent {
                drawContent()
                val edge = line.copy(alpha = line.alpha * spread)
                drawLine(edge, Offset(0f, .5f), Offset(size.width, .5f), 1f)
                drawLine(edge, Offset(0f, size.height - .5f), Offset(size.width, size.height - .5f), 1f)
            }
    ) {
        cells.forEachIndexed { index, cell ->
            val isOpen = cell.title == openTitle
            if (index > 0) Box(Modifier.fillMaxWidth().height(androidx.compose.ui.unit.Dp.Hairline.coerceAtLeast(.5.dp)).background(line))
            ListRow(
                title = cell.title,
                modifier = Modifier.semantics { stateDescription = if (isOpen) "已展开" else "已收起" },
                titleColor = cell.titleColor,
                startAction = if (cell.icon != null) ({ LogRowIcon(cell.icon, cell.titleColor) }) else null,
                endActions = { FoldMark(isOpen) },
                insideMargin = androidx.compose.foundation.layout.PaddingValues(horizontal = words, vertical = 14.dp),
                divider = false,
                onClick = { open = if (isOpen) null else cell.title },
            )
            androidx.compose.animation.AnimatedVisibility(
                isOpen,
                enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(SITUATION_MILLIS)) +
                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(SITUATION_MILLIS)),
                exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(SITUATION_MILLIS)) +
                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(SITUATION_MILLIS / 2)),
            ) {
                Column(Modifier.fillMaxWidth().padding(bottom = if (cell.textAction == null) 16.dp else 4.dp)) {
                    Text(cell.description, color = SecondaryText, style = playerTextStyles.body1, modifier = Modifier.padding(horizontal = TitleInset + SheetSideMargin))
                    cell.button?.let { SituationButton(it, it.icon.takeIf { icon -> icon != cell.icon }, Modifier.padding(start = SheetSideMargin, end = SheetSideMargin, top = 12.dp)) }
                    cell.textAction?.let { SituationTextAction(it) }
                }
            }
        }
    }
}

private const val SITUATION_MILLIS = 280

/** A grey button still takes a press: it opens the scan under 在现场扫码后可以操作, or says why. */
@Composable
private fun pressOf(button: com.abcccc.maimaiqueue.BandButton): () -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    return {
        if (button.kind != com.abcccc.maimaiqueue.BandButtonKind.DISABLED) button.onClick()
        else button.onDisabledClick?.invoke() ?: com.abcccc.maimaiqueue.showDisabledActionReason(context, null, button.disabledReason)
    }
}

/** Red only for what removes or records an absence; every other operation is blue (docs/mobile-ui-guide.md, 色彩). */
private fun inkOf(button: com.abcccc.maimaiqueue.BandButton): Color = when (button.kind) {
    com.abcccc.maimaiqueue.BandButtonKind.DISABLED -> com.abcccc.maimaiqueue.DisabledText
    com.abcccc.maimaiqueue.BandButtonKind.DANGER -> com.abcccc.maimaiqueue.Destructive
    else -> SystemBlue
}

/** [icon]: none when the row over it shows the same one; a title and its button never carry the same icon. */
@Composable
private fun SituationButton(button: com.abcccc.maimaiqueue.BandButton, icon: com.abcccc.maimaiqueue.OperationIcon?, modifier: Modifier) {
    // White on the grey, as the terminal's; a grey one lies between the two.
    val ground = com.abcccc.maimaiqueue.CardBackground.let {
        if (button.kind == com.abcccc.maimaiqueue.BandButtonKind.DISABLED) androidx.compose.ui.graphics.lerp(com.abcccc.maimaiqueue.SituationBackground, it, .45f) else it
    }
    QueueQuietButton(button.text, icon, inkOf(button), modifier, ground, pressOf(button))
}

/** A lesser way under the button (移除登记 under 未到场): words alone, pressed over 48. */
@Composable
private fun SituationTextAction(button: com.abcccc.maimaiqueue.BandButton) {
    val press = pressOf(button)
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(ControlCorner))
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = press),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        IconLabel(button.text, button.icon, inkOf(button), playerTextStyles.body1)
    }
}

/**
 * 在现场扫码后可以操作, on a position's sheet and on a registration's alike: what has to be done
 * first and 扫码, in a card before the operations it opens; after the scan, what it came to.
 */
@Composable
internal fun OnSiteGateCard(
    gate: com.abcccc.maimaiqueue.player.PlayerQueueGate?,
    result: com.abcccc.maimaiqueue.phone.ResultBanner?,
    onScan: () -> Unit,
) {
    val title: String?
    val text: String
    val color: Color
    when {
        result != null -> {
            title = result.title.ifBlank { null }
            text = result.detail
            color = if (result.kind == com.abcccc.maimaiqueue.phone.BannerKind.SUCCESS) SystemBlue else com.abcccc.maimaiqueue.WarningText
        }
        gate != null -> {
            title = gate.title
            text = gate.text
            color = PrimaryText
        }
        else -> return
    }
    FormCard {
        ListRow(title = title, summary = text, titleColor = color, divider = false)
        if (result == null && gate?.scan == true) {
            QueueQuietButton("扫码", OperationIcon.SCAN, ActionColor, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), onClick = onScan)
        }
    }
}

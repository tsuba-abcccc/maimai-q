package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.layout.PaddingValues
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.DisabledBackground
import com.abcccc.maimaiqueue.OperationIconImage
import com.abcccc.maimaiqueue.TertiaryText
import com.abcccc.maimaiqueue.Text
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.AbsenceStatusColor
import com.abcccc.maimaiqueue.Destructive
import com.abcccc.maimaiqueue.DialogChoice
import com.abcccc.maimaiqueue.DialogChoiceList
import com.abcccc.maimaiqueue.DialogHeading
import com.abcccc.maimaiqueue.DialogNote
import com.abcccc.maimaiqueue.DialogResultList
import com.abcccc.maimaiqueue.OnlineRegistrationStatusColor
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.ResultOutcome
import com.abcccc.maimaiqueue.ResultPositionCard
import com.abcccc.maimaiqueue.ResultRow
import androidx.compose.runtime.remember
import com.abcccc.maimaiqueue.SoftBlue
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.player.CommandDelivery
import com.abcccc.maimaiqueue.player.PlayerApi
import com.abcccc.maimaiqueue.player.PlayerQueueActionSender
import com.abcccc.maimaiqueue.player.PlayerQueueActions
import com.abcccc.maimaiqueue.player.PlayerQueueCopy
import com.abcccc.maimaiqueue.player.PositionActions
import com.abcccc.maimaiqueue.player.QueueCommandOutcome
import com.abcccc.maimaiqueue.player.QueueMachine
import com.abcccc.maimaiqueue.player.QueueRegistration
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.player.app.data.VenueRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 玩家操作现场队列 (1.4.0; plan 5.1, mockup P1–P11): the parts a position's sheet adds, the
// confirmations of the five operations with the line naming who acts, and the sending, which is
// followed as the player's own operations are (a waiting sheet, then a banner or why not). The
// rules and sentences are PlayerQueueActions, the website's playerQueueActions.js in Kotlin.

/** A step of a confirmation (P5–P9); the last of [OperationFlow.steps] is shown. */
sealed interface OperationStep {
    /** 结束本轮 with its three ways (P5). */
    data object EndRound : OperationStep
    /** 移除这份登记？ (P6). */
    data object Remove : OperationStep
    /** 记录这名玩家未到场 with its three ways (P7). */
    data object NoShow : OperationStep
    /** 推进至此位置？ (P8). */
    data object Advance : OperationStep
    /** 撤回至等待顺序？ (P9). */
    data object Withdraw : OperationStep
    /** 补入至游玩位置？ (1.4.1, the management app's confirmation). */
    data object MoveIntoPlaying : OperationStep
}

/**
 * The confirmation open now: the steps taken, and what the player saw when it was opened, which
 * must still hold when it is sent (plan 4.1): the machine, the chosen registrations, the playing
 * ones and those who would enter next.
 */
data class OperationFlow(
    val steps: List<OperationStep>,
    /** Opened from 我的排队 (P1) rather than from a position's sheet. */
    val fromOwn: Boolean,
    val machineId: String,
    val isPlaying: Boolean,
    /** The registrations the operation was opened for. */
    val chosen: List<QueueRegistration>,
    /** Whom 未到场 reports: [chosen], and the fixed partner of a single one (noShowRegistrationsOf). */
    val reported: List<QueueRegistration>,
    val playingIds: List<String?>,
    val nextIds: List<String?>
) {
    val step: OperationStep get() = steps.last()
    /** What the shown step acts on. */
    val registrations: List<QueueRegistration> get() = if (step == OperationStep.NoShow) reported else chosen
    val registrationIds: List<String?> get() = registrations.map { it.registrationId }
}

/** What the open confirmation shows, from the queue as the app holds it now. */
class OperationFlowView(
    val machine: QueueMachine,
    /** The registrations as they are now; as they were seen when one of them has left meanwhile. */
    val registrations: List<QueueRegistration>,
    val next: List<QueueRegistration>,
    /** Where [next] waits (位置 A1), without ·固定组合: the terminal's sentence names the position. */
    val nextName: String,
    /** The registrations, the playing ones and the next group are still those the player saw. */
    val unchanged: Boolean
)

/** The sheet of these operations over 排队状态, in place of the position's sheet. */
sealed interface OperationSheet {
    data class Confirm(val flow: OperationFlow) : OperationSheet
    data class Waiting(val title: String) : OperationSheet
    data class Failed(val title: String, val heading: String, val text: String) : OperationSheet
    /**
     * 在现场扫码后可以操作 with 扫码 and 关闭 (1.4.1): a grey operation tapped while the player has
     * not confirmed being on site.
     */
    data object ScanGate : OperationSheet
}

/** The open confirmation or waiting, and the operation being followed. */
class QueueOperations(
    private val apiOf: () -> PlayerApi?,
    private val repositoryOf: () -> VenueRepository?,
    /** Shows the result banner of 排队状态 (the one the player's own operations use). */
    private val showBanner: (ResultBanner) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var sheet by mutableStateOf<OperationSheet?>(null)
    /** An operation is being followed; nothing else is sent meanwhile. */
    var running by mutableStateOf(false)
        private set
    /** The server has not answered yet and the same request is being sent again. */
    var confirming by mutableStateOf(false)
        private set

    val flow: OperationFlow? get() = (sheet as? OperationSheet.Confirm)?.flow

    /** Opens [step] for [registrations] of [machine]; [isPlaying]: the playing position. */
    fun start(
        step: OperationStep,
        machine: QueueMachine,
        registrations: List<QueueRegistration>,
        isPlaying: Boolean,
        fromOwn: Boolean,
        view: QueueView
    ) {
        if (registrations.isEmpty() || running) return
        sheet = OperationSheet.Confirm(
            OperationFlow(
                steps = listOf(step),
                fromOwn = fromOwn,
                machineId = machine.id,
                isPlaying = isPlaying,
                chosen = registrations,
                reported = registrations.singleOrNull()?.let { PlayerQueueActions.noShowRegistrationsOf(machine, it) } ?: registrations,
                playingIds = machine.playing.map { it.registrationId },
                nextIds = PlayerQueueActions.nextWaitingGroup(machine, view.data.registrationExtras).map { it.registrationId }
            )
        )
    }

    fun go(step: OperationStep) {
        val current = flow ?: return
        sheet = OperationSheet.Confirm(current.copy(steps = current.steps + step))
    }

    /** 取消 and 返回: one step back; from the first, back to the position's sheet (or 我的排队). */
    fun back() {
        val current = flow ?: run {
            sheet = null
            return
        }
        sheet = if (current.steps.size > 1) OperationSheet.Confirm(current.copy(steps = current.steps.dropLast(1))) else null
    }

    fun close() {
        sheet = null
    }

    /** A grey operation tapped under 在现场扫码后可以操作 (1.4.1): the dialog with 扫码. */
    fun showScanGate() {
        if (!running) sheet = OperationSheet.ScanGate
    }

    fun viewOf(flow: OperationFlow, view: QueueView): OperationFlowView? {
        val machine = view.machines.firstOrNull { it.id == flow.machineId } ?: return null
        val all = machine.playing + machine.waitingPositions.flatMap { it.registrations }
        val current = flow.registrations.mapNotNull { seen -> all.firstOrNull { it.registrationId == seen.registrationId } }
        val next = PlayerQueueActions.nextWaitingGroup(machine, view.data.registrationExtras)
        val nextIds = next.map { it.registrationId }.toSet()
        val nextIndex = machine.waitingPositions.indexOfFirst { position ->
            nextIds.isNotEmpty() && position.registrations.map { it.registrationId }.toSet() == nextIds
        }
        val whole = current.size == flow.registrations.size
        return OperationFlowView(
            machine = machine,
            registrations = if (whole) current else flow.registrations,
            next = next,
            nextName = if (nextIndex >= 0) "位置 ${machine.id}${nextIndex + 1}" else "",
            unchanged = whole &&
                machine.playing.map { it.registrationId } == flow.playingIds &&
                next.map { it.registrationId } == flow.nextIds
        )
    }

    /**
     * Sends [action] from the queue as the app holds it now, after checking that what the player
     * confirmed still holds; [closeDetail] closes the position's sheet under the confirmation.
     */
    fun submit(view: QueueView, action: String, resolution: String?, closeDetail: () -> Unit) {
        val pinned = flow ?: return
        if (running) return
        val api = apiOf() ?: return
        val current = viewOf(pinned, view)
        if (!pinned.fromOwn) closeDetail()
        val access = view.playerQueueAccess
        val gate = PlayerQueueActions.accessGate(access, view.operationsTerminalOnline)
        val fields = view.snapshot?.fields
        val queueId = fields?.queueId
        val revision = view.data.queueRevision
        if (access == null || gate != null || current == null || !current.unchanged || fields == null || queueId == null || revision == null) {
            sheet = null
            showBanner(ResultBanner(BannerKind.FAILURE, NOT_DONE, gate?.text ?: PlayerQueueCopy.QUEUE_CHANGED_TEXT))
            return
        }
        val body = PlayerQueueActions.requestBody(
            action = action,
            machine = current.machine,
            queueId = queueId,
            queueRevision = revision,
            machineConfigurationRevision = fields.machineConfigurationRevision,
            registrationIds = pinned.registrationIds.filterNotNull(),
            noShowResolution = resolution
        )
        val title = PlayerQueueCopy.successTitle(action, startsNext = pinned.nextIds.isNotEmpty())
        val waitingTitle = operationLabel(action, pinned.registrations.size > 1)
        running = true
        confirming = false
        sheet = OperationSheet.Waiting(waitingTitle)
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                PlayerQueueActionSender(api).send(body, title) { now -> scope.launch { confirming = now } }
            }
            running = false
            confirming = false
            val waiting = sheet is OperationSheet.Waiting
            when (outcome.kind) {
                QueueCommandOutcome.Kind.SUCCESS -> {
                    if (waiting) sheet = null
                    showBanner(ResultBanner(BannerKind.SUCCESS, outcome.title, outcome.detail))
                }
                QueueCommandOutcome.Kind.PENDING -> {
                    if (waiting) sheet = null
                    showBanner(ResultBanner(BannerKind.RUNNING, outcome.title, outcome.detail))
                }
                else -> if (waiting) {
                    sheet = OperationSheet.Failed(waitingTitle, outcome.title, outcome.detail)
                } else {
                    showBanner(ResultBanner(BannerKind.FAILURE, outcome.title, outcome.detail))
                }
            }
            // A 401 is read again there: the account's session has ended (登录已失效).
            repositoryOf()?.refresh()
            repositoryOf()?.refreshAfterChange(now = false)
        }
    }

    companion object {
        const val NOT_DONE = PlayerQueueActionSender.NOT_DONE_TITLE

        /** The operation's name, as its button names it, for the waiting sheet. */
        fun operationLabel(action: String, group: Boolean): String = when (action) {
            PlayerQueueActions.FINISH_ROUND -> "结束本轮"
            PlayerQueueActions.END_ROUND_ONLY -> "仅结束本轮"
            PlayerQueueActions.REMOVE_CURRENT_ROUND_AND_START_NEXT -> "移除本轮玩家的登记并开始下一轮"
            PlayerQueueActions.REMOVE_REGISTRATIONS -> if (group) "移除这组登记" else "移除登记"
            PlayerQueueActions.MARK_NO_SHOW -> if (group) "这组玩家未到场" else "这名玩家未到场"
            PlayerQueueActions.ADVANCE_TO_WAITING_POSITION -> "推进至指定等待位置"
            PlayerQueueActions.RETURN_PLAYING_TO_WAITING_FRONT -> "撤回至等待顺序"
            PlayerQueueActions.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND -> "补入至游玩位置"
            else -> "使用移动设备操作队列"
        }
    }
}

/**
 * What the scan of 在现场扫码后可以操作 came to (1.4.1), where the gate was on the sheet it went
 * back to, as the website shows it: 已在现场确认 in blue, or why not in the gate's grey.
 */
@Composable
fun OnSiteConfirmNotice(result: ResultBanner) {
    if (result.kind != BannerKind.SUCCESS) {
        OperationGate(null, result.detail, null)
        return
    }
    // Blue words on the sheet itself, not a tinted card.
    Column(Modifier.padding(top = 12.dp).fillMaxWidth()) {
        Text(result.title, color = SystemBlue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp)
        Text(result.detail, color = com.abcccc.maimaiqueue.SecondaryText, fontSize = 12.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 1.dp))
    }
}

/**
 * 结束本轮 in place of a machine's 新登记预计等待 (1.4.1, as the management app's QueueRoundButton):
 * soft blue, grey when it cannot be used; a grey one stays tappable so that it can say why.
 */
@Composable
fun MachineRoundButtonView(enabled: Boolean, onClick: () -> Unit) {
    val color = if (enabled) SystemBlue else TertiaryText
    // Keep unavailable actions tappable so the user can see the reason.
    Button(
        onClick = onClick,
        modifier = Modifier.padding(start = 8.dp),
        minHeight = 38.dp,
        insideMargin = PaddingValues(horizontal = 13.dp),
        colors = ButtonDefaults.buttonColors(color = if (enabled) SoftBlue else DisabledBackground),
    ) {
        OperationIconImage(OperationIcon.END_ROUND, color, 16.dp)
        Spacer(Modifier.width(6.dp))
        Text("结束本轮", color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * The confirmation, waiting or failure of these operations, over 排队状态; [onScan]: 扫码 of
 * 在现场扫码后可以操作 (1.4.1), the scan for the on-site confirmation alone.
 */
@Composable
fun QueueOperationSheets(operations: QueueOperations, view: QueueView, closeDetail: () -> Unit, onScan: () -> Unit = {}) {
    val sheet = operations.sheet ?: return
    val waiting = sheet is OperationSheet.Waiting
    AppSheet(onDismiss = { if (sheet is OperationSheet.Confirm) operations.back() else operations.close() }, dismissible = !waiting) {
        when (sheet) {
            OperationSheet.ScanGate -> {
                SheetTitle(PlayerQueueCopy.ON_SITE_CONFIRMATION_TITLE)
                SheetText(PlayerQueueCopy.ON_SITE_CONFIRMATION_TEXT)
                SheetPrimary("扫码", onClick = onScan)
            }
            is OperationSheet.Waiting -> {
                SheetTitle(sheet.title)
                SheetTopLine()
                Box(Modifier.fillMaxWidth().padding(top = 22.dp), contentAlignment = Alignment.Center) {
                    InfiniteProgressIndicator(color = SystemBlue, strokeWidth = 3.dp, size = 34.dp)
                }
                PageNote(
                    if (operations.confirming) CommandDelivery.CONFIRMING_OPERATION_NOTICE else PlayerQueueCopy.SUBMITTED_NOTICE,
                    centred = true
                )
                Spacer(Modifier.height(14.dp))
                BarButton("在后台等待", onClick = operations::close, secondary = true)
            }
            is OperationSheet.Failed -> {
                SheetTitle(sheet.title)
                SheetNotice(sheet.text, danger = true, title = sheet.heading)
            }
            is OperationSheet.Confirm -> {
                val flowView = operations.viewOf(sheet.flow, view)
                if (flowView == null) {
                    // The machine has gone from the queue since the confirmation opened.
                    SheetDismissAction { operations.close() }
                    SheetText(PlayerQueueCopy.QUEUE_CHANGED_TEXT)
                } else {
                    ConfirmContent(operations, view, sheet.flow, flowView, closeDetail)
                }
            }
        }
    }
}

@Composable
private fun ConfirmContent(operations: QueueOperations, view: QueueView, flow: OperationFlow, flowView: OperationFlowView, closeDetail: () -> Unit) {
    val machine = flowView.machine
    val registrations = flowView.registrations
    val group = registrations.size > 1
    val name = view.playerQueueAccess?.operatorName.orEmpty()
    val removalLine = PlayerQueueCopy.removalOperatorNote(name, group)
    fun send(action: String, resolution: String? = null) = operations.submit(view, action, resolution, closeDetail)
    when (flow.step) {
        OperationStep.EndRound -> EndRoundContent(operations, view, flowView, PlayerQueueCopy.operatorNote(name), name) { send(it) }
        OperationStep.Remove -> RemoveContent(operations, view, flow, flowView, removalLine) { send(PlayerQueueActions.REMOVE_REGISTRATIONS) }
        OperationStep.NoShow -> NoShowContent(operations, view, flow, flowView, removalLine) { send(PlayerQueueActions.MARK_NO_SHOW, it) }
        OperationStep.Advance -> AdvanceContent(machine, registrations, PlayerQueueCopy.affectedOperatorNote(name), operations::back) {
            send(PlayerQueueActions.ADVANCE_TO_WAITING_POSITION)
        }
        OperationStep.Withdraw -> {
            val pairedName = machine.pairedMachineId?.let { id -> view.machines.firstOrNull { it.id == id }?.name }
            WithdrawContent(machine, registrations, pairedName, PlayerQueueCopy.affectedOperatorNote(name), operations::back) {
                send(PlayerQueueActions.RETURN_PLAYING_TO_WAITING_FRONT)
            }
        }
        OperationStep.MoveIntoPlaying -> MoveIntoPlayingContent(machine, registrations, PlayerQueueCopy.affectedOperatorNote(name), operations::back) {
            send(PlayerQueueActions.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND)
        }
    }
}

// The confirmations below are the terminal's dialogs, one page each (maintainer 2026-12-22: phone and
// website “保持终端一致的”): what is asked, the choice where there is one, 确认后的变化 as a list, the
// line naming who acts, and 取消 beside 确认.

/** A phone cannot start a round (no 进入游玩位置 among these operations), so the terminal does. */
private fun emptiedRow(label: String) = ResultRow(OperationIcon.ENTER_PLAYING, place = "$label 会空出，需要在现场终端开始下一轮。")

/** Who enters next, with the card of its position as the terminal draws it, or that the position stays empty. */
private fun enterRow(flowView: OperationFlowView): ResultRow {
    val label = PlayerQueueCopy.playingPositionName(flowView.machine)
    val next = flowView.next
    if (next.isEmpty()) return emptiedRow(label)
    val names = next.map { it.displayId }
    if (flowView.nextName.isEmpty()) {
        return ResultRow(OperationIcon.ENTER_PLAYING, SystemBlue, names.joinToString("、"), listOf(ResultOutcome("进入$label", SystemBlue)))
    }
    val pair = next.size == 2 && next.all { it.fixedPair }
    return ResultRow(
        OperationIcon.ENTER_PLAYING,
        SystemBlue,
        outcomes = listOf(ResultOutcome("从${flowView.nextName} 进入$label", SystemBlue)),
        card = ResultPositionCard(flowView.nextName + if (pair) "·固定组合" else "", names)
    )
}

/**
 * The registrations a new round goes past, one row each (the terminal's passedResultRows): not
 * checked in, or postponed. Checking them in is for the terminal, so there is no button.
 */
private fun passedRows(flowView: OperationFlowView): List<ResultRow> {
    val nextIds = flowView.next.map { it.registrationId }.toSet()
    if (nextIds.isEmpty()) return emptyList()
    val ahead = PlayerQueueActions.ownWaitingPositions(flowView.machine).flatMap { it.registrations }.takeWhile { it.registrationId !in nextIds }
    return ahead.mapNotNull { registration ->
        val skips = registration.temporaryAwaySkippedTurns
        fun amber(text: String) =
            ResultRow(OperationIcon.POSTPONE, AbsenceStatusColor, registration.displayId, listOf(ResultOutcome(text, AbsenceStatusColor)))
        fun removed(text: String) =
            ResultRow(OperationIcon.REMOVE_REGISTRATION, Destructive, registration.displayId, listOf(ResultOutcome(text, Destructive)))
        when {
            registration.onlineRegistrationPendingCheckIn && skips == 0 -> ResultRow(
                OperationIcon.CHECK_IN,
                OnlineRegistrationStatusColor,
                registration.displayId,
                listOf(ResultOutcome("尚未签到，本次轮空并移至队尾", OnlineRegistrationStatusColor))
            )
            registration.onlineRegistrationPendingCheckIn -> removed("已轮空一次，仍未签到，会自动移除")
            registration.deferredOnce -> amber("暂缓一次，本次不进入游玩位置，等待顺序不变")
            (registration.skipsOneTurn || registration.temporarilyAway) && skips >= 3 -> removed("已轮空 3 次，会自动移除")
            registration.skipsOneTurn -> amber("轮空一次，本次移至队尾，轮空次数变为 ${skips + 1} 次")
            registration.temporarilyAway -> amber("暂时离开，本次轮空并移至队尾，轮空次数变为 ${skips + 1} 次")
            else -> null
        }
    }
}

/** 结束本轮 (the terminal's RoundEndConfirmation): the three ways as one choice, then what will happen. */
@Composable
private fun EndRoundContent(
    operations: QueueOperations,
    view: QueueView,
    flowView: OperationFlowView,
    operatorLine: String,
    operatorName: String,
    send: (String) -> Unit
) {
    val machine = flowView.machine
    val label = PlayerQueueCopy.playingPositionName(machine)
    val closingGrace = operationsClosingGrace(view)
    // Not over the player's own registration: 退出排队 removes it (PlayerQueueActions.positionActions).
    val removeCurrent = operationActions(view, machine, machine.playing, isPlaying = true, busy = operations.running)
        ?.endRound?.removeCurrent != false
    var chosen by remember(machine.id) { mutableStateOf(PlayerQueueActions.FINISH_ROUND) }
    // The closing period can begin while the sheet is open: from then on only removal ends the round.
    val selected = when {
        closingGrace -> PlayerQueueActions.REMOVE_CURRENT_ROUND_AND_START_NEXT
        !removeCurrent && chosen == PlayerQueueActions.REMOVE_CURRENT_ROUND_AND_START_NEXT -> PlayerQueueActions.FINISH_ROUND
        else -> chosen
    }
    val removing = selected == PlayerQueueActions.REMOVE_CURRENT_ROUND_AND_START_NEXT
    val minutes = QueueSnapshot.parseDate(machine.playingStartedAt)?.let { maxOf(0L, Math.floorDiv(view.nowMillis - it, 60_000L)) }
    val played = if (minutes == null || minutes <= 0L) "$label 本轮刚刚开始。" else "$label 本轮已游玩 $minutes 分钟。"
    SheetTitle("结束本轮", OperationIcon.END_ROUND)
    SheetText(if (closingGrace) played else played + "请选择结束方式。")
    SheetTopLine()
    if (closingGrace) com.abcccc.maimaiqueue.DialogWarning("闭店收尾期间，只能移除本轮玩家的登记并开始下一轮。")
    if (closingGrace && !removeCurrent) {
        // The only way to end the round here; 结束本轮 is grey for it, unless closing grace began meanwhile.
        DialogNote(PlayerQueueCopy.OWN_REMOVAL_TEXT, top = 10.dp)
        return
    }
    if (!closingGrace) {
        Spacer(Modifier.height(12.dp))
        DialogChoiceList(
            listOfNotNull(
                DialogChoice(PlayerQueueActions.FINISH_ROUND, "结束本轮并开始下一轮"),
                DialogChoice(PlayerQueueActions.REMOVE_CURRENT_ROUND_AND_START_NEXT, "移除本轮玩家的登记并开始下一轮").takeIf { removeCurrent },
                DialogChoice(PlayerQueueActions.END_ROUND_ONLY, "仅结束本轮")
            ),
            selected,
            onSelect = { chosen = it.key }
        )
    }
    DialogHeading("确认后的变化")
    val players = machine.playing.joinToString("、") { it.displayId }
    val keepsPlayers = selected == PlayerQueueActions.FINISH_ROUND && flowView.next.isEmpty()
    val only = selected == PlayerQueueActions.END_ROUND_ONLY
    DialogResultList(
        buildList {
            when {
                removing -> add(ResultRow(OperationIcon.REMOVE_REGISTRATION, Destructive, players, listOf(ResultOutcome("从队列中移除", Destructive))))
                keepsPlayers -> add(ResultRow(OperationIcon.END_ROUND, PrimaryText, players, listOf(ResultOutcome("继续游玩，游玩计时重新开始"))))
                else -> add(ResultRow(OperationIcon.END_ROUND, PrimaryText, players, listOf(ResultOutcome("回到队尾"))))
            }
            when {
                keepsPlayers -> Unit
                only -> add(emptiedRow(label))
                else -> {
                    add(enterRow(flowView))
                    addAll(passedRows(flowView))
                }
            }
        }
    )
    if (removing) DialogNote("玩家如需继续游玩，须重新加入排队。")
    OperatorNote(if (removing) PlayerQueueCopy.removalOperatorNote(operatorName, machine.playing.size > 1) else operatorLine)
    SheetActions(
        confirmText = "确认",
        onConfirm = { send(selected) },
        onCancel = operations::back,
        danger = removing,
        icon = if (removing) OperationIcon.REMOVE_REGISTRATION else OperationIcon.END_ROUND
    )
}

/** 移除这份登记？ (P6): the reminder, 未到场 as the 情形 玩家不在现场时, and what a fixed partner becomes. */
@Composable
private fun RemoveContent(
    operations: QueueOperations,
    view: QueueView,
    flow: OperationFlow,
    flowView: OperationFlowView,
    operatorLine: String,
    onConfirm: () -> Unit
) {
    val machine = flowView.machine
    val registrations = flowView.registrations
    val single = registrations.singleOrNull()
    SheetTitle(if (single == null) "移除这组登记？" else "移除这份登记？", OperationIcon.REMOVE_REGISTRATION)
    SheetText(
        if (single == null) {
            "确认后将同时移除这个位置中的 ${registrations.size} 份登记。玩家如需继续游玩，须重新加入排队。"
        } else {
            "确认后将移除“${single.displayId}”的登记。玩家如需继续游玩，须重新加入排队。"
        }
    )
    SheetTopLine()
    // A fixed pair is reported together, also from the sheet of one of the two.
    val reported = flow.reported
    val group = reported.size > 1
    com.abcccc.maimaiqueue.DialogWarning(PlayerQueueCopy.removalReminder(group))
    if (registrations.none { it.onlineRegistrationPendingCheckIn }) {
        val own = reported.any { it.registrationId == view.playerQueueAccess?.registrationId }
        val reason = if (own && machine.operational) {
            PlayerQueueCopy.OWN_NO_SHOW_TEXT
        } else {
            PlayerQueueActions.noShowReason(machine, reported, view.data.registrationExtras)
        }
        SheetFullWidth {
            com.abcccc.maimaiqueue.MenuBand(
                listOf(
                    listOf(
                        com.abcccc.maimaiqueue.MenuBandCell(
                            PlayerQueueCopy.NO_SHOW_SECTION_TITLE,
                            reason.ifEmpty { PlayerQueueCopy.removalNoShowExplanation(group) },
                            com.abcccc.maimaiqueue.BandButton(
                                if (group) "这组玩家未到场" else "这名玩家未到场",
                                { operations.go(OperationStep.NoShow) },
                                OperationIcon.NO_SHOW,
                                if (reason.isEmpty()) com.abcccc.maimaiqueue.BandButtonKind.DANGER else com.abcccc.maimaiqueue.BandButtonKind.DISABLED,
                                reason.ifEmpty { null }
                            )
                        )
                    )
                ),
                top = 12.dp,
                foldable = true
            )
        }
    }
    val partner = single?.let { fixedPartnerOf(machine, it) }
    if (single != null && partner != null) {
        DialogHeading("确认后的变化")
        DialogResultList(
            listOf(
                ResultRow(OperationIcon.REMOVE_REGISTRATION, Destructive, single.displayId, listOf(ResultOutcome("从队列中移除", Destructive))),
                pairDissolvedRow(partner, single.displayId, "留在原位置，$OPEN_TO_JOIN_OUTCOME")
            )
        )
    }
    OperatorNote(operatorLine)
    SheetActions(
        confirmText = "确认",
        onConfirm = onConfirm,
        onCancel = operations::back,
        danger = true,
        icon = OperationIcon.REMOVE_REGISTRATION
    )
}

/**
 * 记录这名玩家未到场 / 记录这组玩家未到场 (the terminal's NoShowChoiceDialog, in one column): the top
 * tinted as a no-show, the three ways as one choice with nothing chosen at first, what will happen,
 * and 取消 beside 确认.
 */
@Composable
private fun NoShowContent(
    operations: QueueOperations,
    view: QueueView,
    flow: OperationFlow,
    flowView: OperationFlowView,
    operatorLine: String,
    onConfirm: (String) -> Unit
) {
    ClearSheetHeader()
    val machine = flowView.machine
    val registrations = flowView.registrations
    val group = registrations.size > 1
    val playing = flow.isPlaying
    val label = PlayerQueueCopy.playingPositionName(machine)
    val allowDefer = view.data.accountQueue?.queue?.rules?.allowDeferOneRound ?: true
    val choices = PlayerQueueActions.noShowChoices(machine, registrations, playing, view.data.registrationExtras, allowDefer)
    val remove = PlayerQueueActions.NO_SHOW_REMOVE
    val removalOnly = choices.cards.any { it.reason == PlayerQueueCopy.ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE }
    var selected by remember(registrations.map { it.registrationId }) { mutableStateOf(if (removalOnly) remove else null) }
    val lead = if (group) {
        val fixedPair = registrations.size == 2 && registrations.all { it.fixedPair }
        val subject = PlayerQueueCopy.quotedNames(registrations)
        (if (fixedPair) "${subject}是固定组合，轮到时都不在现场。" else "${subject}轮到时都不在现场。") + "两份登记会一起处理。" +
            // Its sentence about an online registration already says what remains to be done.
            if (removalOnly) choices.intro else "请根据这组玩家是否仍会回来，选择处理方式。"
    } else {
        val registration = registrations.single()
        "“${registration.displayId}”轮到时不在现场，这是第 ${registration.noShowCount + 1} 次未到场。" +
            if (removalOnly) PlayerQueueCopy.ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY else "请根据玩家是否仍会回来，选择处理方式。"
    }
    SheetFullWidth {
        PlayerSheetHeading(com.abcccc.maimaiqueue.DialogToneRed) {
            com.abcccc.maimaiqueue.DialogTitle(if (group) "记录这组玩家未到场" else "记录这名玩家未到场", OperationIcon.NO_SHOW)
            com.abcccc.maimaiqueue.DialogLead(lead)
            if (choices.pairedNotice.isNotEmpty()) com.abcccc.maimaiqueue.DialogLead(choices.pairedNotice)
        }
    }
    Spacer(Modifier.height(18.dp))
    DialogChoiceList(
        choices.cards.map { card ->
            DialogChoice(
                card.resolution,
                card.title,
                // Its case (适用), or why it is grey.
                card.reason.ifEmpty { card.facts.first().second },
                enabled = card.reason.isEmpty(),
                disabledReason = card.reason.ifEmpty { null }
            )
        },
        selected,
        onSelect = { selected = it.key }
    )
    val choice = selected
    if (choice != null) {
        DialogHeading("确认后的变化")
        val tail = choice == PlayerQueueActions.NO_SHOW_MOVE_TO_TAIL
        val rows = if (choice == remove) {
            listOf(
                ResultRow(
                    OperationIcon.REMOVE_REGISTRATION,
                    Destructive,
                    registrations.joinToString("、") { it.displayId },
                    listOf(ResultOutcome("从队列中移除", Destructive))
                )
            )
        } else {
            val front = if (machine.waitingPositions.isNotEmpty()) "位置 ${machine.id}1" else "等待顺序最前"
            val moved = when {
                tail && playing -> "离开$label，移至队尾"
                tail -> "移至队尾"
                playing -> "暂缓一次，离开$label，回到$front"
                else -> "暂缓一次，等待顺序不变"
            }
            registrations.groupBy { it.noShowCount }.map { (count, same) ->
                ResultRow(
                    name = same.joinToString("、") { it.displayId },
                    outcomes = listOf(ResultOutcome(moved, AbsenceStatusColor), ResultOutcome("未到场次数变为 ${count + 1} 次", Destructive))
                )
            }
        }
        // From the playing position: who plays on, or, once it is empty, who enters. The terminal
        // starts the next round by itself after a player's no-show (start_next_when_playing_becomes_empty).
        val after = if (playing) {
            val remaining = machine.playing.filter { one -> registrations.none { it.registrationId == one.registrationId } }
            if (remaining.isNotEmpty()) {
                remaining.map { ResultRow(name = it.displayId, outcomes = listOf(ResultOutcome("继续本轮游玩"))) }
            } else {
                listOf(enterRow(flowView)) + passedRows(flowView)
            }
        } else {
            emptyList()
        }
        DialogResultList(rows + after)
        DialogNote(
            when {
                choice == remove -> "玩家如需继续游玩，须重新加入排队。"
                tail -> "之后按正常轮换再次轮到，不需要再操作。$NO_SHOW_CLEARS_NOTE"
                else -> "跳过一次后自动解除，游玩一轮之前不能再次暂缓。$NO_SHOW_CLEARS_NOTE"
            }
        )
    }
    OperatorNote(operatorLine)
    SheetActions(
        confirmText = "确认",
        onConfirm = { choice?.let(onConfirm) },
        onCancel = operations::back,
        danger = choice == remove,
        enabled = choice != null,
        disabledReason = "请先选择处理方式。",
        icon = OperationIcon.REMOVE_REGISTRATION.takeIf { choice == remove }
    )
}

/** 推进至此位置？ (P8, the terminal's AdvanceToPlayingConfirmation): who plays out and who enters, row by row. */
@Composable
private fun AdvanceContent(
    machine: QueueMachine,
    registrations: List<QueueRegistration>,
    operatorLine: String,
    onBack: () -> Unit,
    onConfirm: () -> Unit
) {
    val label = PlayerQueueCopy.playingPositionName(machine)
    val positions = PlayerQueueActions.ownWaitingPositions(machine)
    val ids = registrations.map { it.registrationId }.toSet()
    val index = positions.indexOfFirst { position -> position.registrations.any { it.registrationId in ids } }
    val name = if (index >= 0) "位置 ${machine.id}${index + 1}" else "所选位置"
    SheetTitle("推进至此位置？", OperationIcon.ADVANCE_TO_POSITION)
    SheetText("请确认现场已轮到$name 中的${PlayerQueueCopy.quotedNames(registrations)}游玩。")
    SheetTopLine()
    Spacer(Modifier.height(12.dp))
    DialogHeading("确认后的变化", first = true)
    DialogResultList(
        buildList {
            fun played(chosen: List<QueueRegistration>, text: String) {
                if (chosen.isNotEmpty()) add(ResultRow(OperationIcon.END_ROUND, PrimaryText, chosen.joinToString("、") { it.displayId }, listOf(ResultOutcome(text))))
            }
            played(machine.playing, "结束本轮，回到队尾")
            // Registrations held back are left to the note under the list, as the terminal's.
            positions.take(maxOf(index, 0)).forEach { position ->
                played(
                    position.registrations.filter {
                        !it.onlineRegistrationPendingCheckIn && !it.deferredOnce && !it.skipsOneTurn && !it.temporarilyAway
                    },
                    "补记一轮游玩，回到队尾"
                )
            }
            add(
                ResultRow(
                    OperationIcon.ADVANCE_TO_POSITION,
                    SystemBlue,
                    registrations.joinToString("、") { it.displayId },
                    listOf(ResultOutcome("从$name 进入$label", SystemBlue))
                )
            )
        }
    )
    DialogNote("暂缓一次、轮空一次、暂时离开和尚未签到的登记按各自规则处理，不记为已经游玩。")
    OperatorNote(operatorLine)
    SheetActions(confirmText = "确认", onConfirm = onConfirm, onCancel = onBack, icon = OperationIcon.ADVANCE_TO_POSITION)
}

/** 撤回至等待顺序？ (P9, the terminal's ReturnPlaying…Confirmation), of the whole position or of one of two. */
@Composable
private fun WithdrawContent(
    machine: QueueMachine,
    registrations: List<QueueRegistration>,
    pairedMachineName: String?,
    operatorLine: String,
    onBack: () -> Unit,
    onConfirm: () -> Unit
) {
    val label = PlayerQueueCopy.playingPositionName(machine)
    val single = registrations.singleOrNull()
    val remaining = single?.let { one -> machine.playing.firstOrNull { it.registrationId != one.registrationId } }
    SheetTitle("撤回至等待顺序？", OperationIcon.RETURN_TO_WAITING)
    SheetText(if (single == null) "请确认$label 中的玩家都没有参加本轮游玩。" else "请确认“${single.displayId}”没有参加本轮游玩。")
    SheetTopLine()
    Spacer(Modifier.height(12.dp))
    DialogHeading("确认后的变化", first = true)
    DialogResultList(
        buildList {
            add(
                ResultRow(
                    OperationIcon.RETURN_TO_WAITING,
                    SystemBlue,
                    registrations.joinToString("、") { it.displayId },
                    listOfNotNull(
                        ResultOutcome(if (single == null) "按原顺序回到队首，不记为已经游玩" else "回到队首，不记为已经游玩", SystemBlue),
                        ResultOutcome(OPEN_TO_JOIN_OUTCOME).takeIf { single?.fixedPair == true && remaining != null }
                    )
                )
            )
            when {
                remaining == null -> add(emptiedRow(label))
                single.fixedPair -> add(
                    pairDissolvedRow(remaining, single.displayId, "继续本轮游玩，$OPEN_TO_JOIN_OUTCOME", withPostponement = false)
                )
                else -> add(ResultRow(name = remaining.displayId, outcomes = listOf(ResultOutcome("继续本轮游玩"))))
            }
        }
    )
    PlayerQueueActions.withdrawPairedNotice(registrations, pairedMachineName).takeIf { it.isNotEmpty() }?.let { DialogNote(it) }
    OperatorNote(operatorLine)
    SheetActions(confirmText = "确认", onConfirm = onConfirm, onCancel = onBack, icon = OperationIcon.RETURN_TO_WAITING)
}

/** 补入至游玩位置？ (the terminal's MoveIntoPlayingConfirmation). */
@Composable
private fun MoveIntoPlayingContent(
    machine: QueueMachine,
    registrations: List<QueueRegistration>,
    operatorLine: String,
    onBack: () -> Unit,
    onConfirm: () -> Unit
) {
    val label = PlayerQueueCopy.playingPositionName(machine)
    val joining = registrations.first()
    val current = machine.playing.filter { it.registrationId != joining.registrationId }
    val currentNames = PlayerQueueCopy.quotedNames(current)
    val index = PlayerQueueActions.ownWaitingPositions(machine)
        .indexOfFirst { position -> position.registrations.any { it.registrationId == joining.registrationId } }
    val from = if (index >= 0) "从位置 ${machine.id}${index + 1} " else ""
    SheetTitle("补入至游玩位置？", OperationIcon.MOVE_INTO_PLAYING)
    SheetText(
        if (current.isEmpty()) "请确认现场“${joining.displayId}”已开始游玩。" else "请确认现场“${joining.displayId}”已与${currentNames}共同游玩。"
    )
    SheetTopLine()
    Spacer(Modifier.height(12.dp))
    DialogHeading("确认后的变化", first = true)
    DialogResultList(
        buildList {
            add(
                ResultRow(
                    OperationIcon.MOVE_INTO_PLAYING,
                    SystemBlue,
                    joining.displayId,
                    listOfNotNull(
                        ResultOutcome("${from}补入至$label" + if (current.isEmpty()) "" else "，与${currentNames}共同游玩", SystemBlue),
                        ResultOutcome(OPEN_TO_JOIN_OUTCOME).takeIf { joining.preference == "SOLO" && current.isNotEmpty() }
                    )
                )
            )
            current.filter { !it.fixedPair && it.preference == "SOLO" }.forEach {
                add(ResultRow(name = it.displayId, outcomes = listOf(ResultOutcome(OPEN_TO_JOIN_OUTCOME))))
            }
            fixedPartnerOf(machine, joining)?.let {
                add(pairDissolvedRow(it, joining.displayId, "仍在等待顺序中，$OPEN_TO_JOIN_OUTCOME", withPostponement = false))
            }
        }
    )
    OperatorNote(operatorLine)
    SheetActions(confirmText = "确认", onConfirm = onConfirm, onCancel = onBack, icon = OperationIcon.MOVE_INTO_PLAYING)
}

/** Whether the venue is in its closing grace, where a round ends only by removing its registrations. */
private fun operationsClosingGrace(view: QueueView): Boolean =
    view.snapshot?.fields?.businessHours?.let { QueueSnapshot.closingGrace(it, view.operationsTerminalOnline) } == true

/**
 * What a position's sheet offers (P2–P4, P10), with the closing grace that greys 结束本轮 over the
 * player's own registration; null for none. [busy]: an operation is being followed.
 */
private fun operationActions(
    view: QueueView,
    machine: QueueMachine,
    registrations: List<QueueRegistration>,
    isPlaying: Boolean,
    busy: Boolean
): PositionActions? = PlayerQueueActions.positionActions(
    view.playerQueueAccess,
    machine,
    registrations,
    isPlaying,
    view.data.registrationExtras,
    view.nowMillis,
    view.operationsTerminalOnline,
    busy,
    closingGrace = operationsClosingGrace(view)
)

/** 结束本轮 of 我的排队 while the player's registration plays (P1); null where not offered. */
fun ownEndRound(view: QueueView, operations: QueueOperations): OwnEndRound? {
    val location = view.resolution.location ?: return null
    if (location.kind != com.abcccc.maimaiqueue.player.RegistrationPlace.PLAYING) return null
    val machine = view.machines.firstOrNull { it.id == location.machine.id } ?: return null
    if (machine.playing.isEmpty()) return null
    val actions = operationActions(view, machine, machine.playing, isPlaying = true, busy = operations.running) ?: return null
    val endRound = actions.endRound ?: return null
    // Grey for the same reasons as on the position; a tap says why (the gate's first), and under
    // 在现场扫码后可以操作 opens its dialog with 扫码 (1.4.1).
    val reason = actions.gate?.text ?: endRound.reason
    return OwnEndRound(
        if (endRound.enabled) "" else reason.ifEmpty { PlayerQueueCopy.UNAVAILABLE_TEXT },
        onGate = if (actions.gate?.scan == true) operations::showScanGate else null
    ) {
        operations.start(OperationStep.EndRound, machine, machine.playing, isPlaying = true, fromOwn = true, view = view)
    }
}

/** 结束本轮 in place of a machine's 新登记预计等待 (1.4.1): whether it can be used, and its tap. */
class MachineRound(val enabled: Boolean, val onClick: () -> Unit)

/**
 * 结束本轮 on [machine]'s heading while the player queues here and someone plays (1.4.1); null
 * shows the estimate. A tap opens the end-round confirmation; grey, the dialog of 在现场扫码后可以
 * 操作 or the reason ([onExplain]).
 */
fun machineRound(
    view: QueueView,
    operations: QueueOperations,
    machine: QueueMachine,
    onExplain: (String, String, OperationIcon) -> Unit
): MachineRound? {
    val button = PlayerQueueActions.machineRoundButton(
        view.playerQueueAccess,
        machine,
        view.nowMillis,
        view.operationsTerminalOnline,
        operations.running,
        closingGrace = operationsClosingGrace(view)
    ) ?: return null
    return MachineRound(button.enabled) {
        when {
            button.enabled -> operations.start(OperationStep.EndRound, machine, machine.playing, isPlaying = true, fromOwn = true, view = view)
            button.gate?.scan == true -> operations.showScanGate()
            else -> onExplain(
                "结束本轮",
                button.gate?.text ?: button.reason.ifEmpty { PlayerQueueCopy.UNAVAILABLE_TEXT },
                OperationIcon.END_ROUND
            )
        }
    }
}

/** What the sheet of [machine]'s position [index] (null: its playing position) offers, and where its buttons lead. */
fun positionOperations(
    view: QueueView,
    operations: QueueOperations,
    machine: QueueMachine,
    index: Int?,
    onScan: () -> Unit
): PositionOperationsCallbacks {
    val playing = index == null
    val registrations = if (playing) machine.playing else machine.waitingPositions.getOrNull(index)?.registrations.orEmpty()
    val actions = operationActions(view, machine, registrations, playing, operations.running)
        ?: return PositionOperationsCallbacks(null)
    fun start(step: OperationStep, chosen: List<QueueRegistration>) =
        operations.start(step, machine, chosen, isPlaying = playing, fromOwn = false, view = view)
    return PositionOperationsCallbacks(
        actions = actions,
        onScan = onScan,
        // The playing position's, also from 位置 A1 (1.4.1).
        onEndRound = { operations.start(OperationStep.EndRound, machine, machine.playing, isPlaying = true, fromOwn = false, view = view) },
        onGate = operations::showScanGate,
        onRemove = { start(OperationStep.Remove, registrations) },
        onCorrection = {
            val advance = actions.correction?.action == PlayerQueueActions.ADVANCE_TO_WAITING_POSITION
            start(if (advance) OperationStep.Advance else OperationStep.Withdraw, registrations)
        },
        onNoShow = { start(OperationStep.NoShow, registrations) }
    )
}

/** What the player's own menu offers at [machine] beside its own operations, and where its buttons lead. */
class OwnOperationsCallbacks(
    val machine: QueueMachine,
    val actions: com.abcccc.maimaiqueue.player.OwnRegistrationActions,
    val onEndRound: () -> Unit,
    val onWithdraw: () -> Unit,
    val onGate: () -> Unit
)

/** The band of the player's own [registration] (PlayerQueueActions.ownActions); null for none. */
fun ownOperations(view: QueueView, operations: QueueOperations, registration: QueueRegistration): OwnOperationsCallbacks? {
    val location = view.resolution.location ?: return null
    val machine = view.machines.firstOrNull { it.id == location.machine.id } ?: return null
    val actions = PlayerQueueActions.ownActions(
        view.playerQueueAccess,
        machine,
        registration,
        location.kind == com.abcccc.maimaiqueue.player.RegistrationPlace.PLAYING,
        view.data.registrationExtras,
        view.nowMillis,
        view.operationsTerminalOnline,
        operations.running,
        closingGrace = operationsClosingGrace(view)
    ) ?: return null
    return OwnOperationsCallbacks(
        machine = machine,
        actions = actions,
        // The playing position's, also while the registration only enters next.
        onEndRound = { operations.start(OperationStep.EndRound, machine, machine.playing, isPlaying = true, fromOwn = false, view = view) },
        onWithdraw = { operations.start(OperationStep.Withdraw, machine, listOf(registration), isPlaying = true, fromOwn = false, view = view) },
        onGate = operations::showScanGate
    )
}

/**
 * What another player's registration [registration] of [machine] offers (1.4.1, the terminal's
 * registration menu) and where its buttons lead; null actions show the details alone.
 */
fun registrationOperations(
    view: QueueView,
    operations: QueueOperations,
    machine: QueueMachine,
    registration: QueueRegistration,
    isPlaying: Boolean,
    onScan: () -> Unit
): RegistrationOperationsCallbacks {
    val actions = PlayerQueueActions.registrationActions(
        view.playerQueueAccess,
        machine,
        registration,
        isPlaying,
        view.data.registrationExtras,
        view.nowMillis,
        view.operationsTerminalOnline,
        operations.running,
        closingGrace = operationsClosingGrace(view)
    ) ?: return RegistrationOperationsCallbacks(null)
    fun start(step: OperationStep, registrations: List<QueueRegistration> = listOf(registration)) =
        operations.start(step, machine, registrations, isPlaying = isPlaying, fromOwn = false, view = view)
    return RegistrationOperationsCallbacks(
        actions = actions,
        onScan = onScan,
        onRemove = { start(OperationStep.Remove) },
        onCorrection = {
            start(
                when (actions.correction?.action) {
                    PlayerQueueActions.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND -> OperationStep.MoveIntoPlaying
                    else -> OperationStep.Withdraw
                }
            )
        },
        // A fixed pair is reported together, as the terminal does (review 2026-12-16).
        onNoShow = { start(OperationStep.NoShow, PlayerQueueActions.noShowRegistrationsOf(machine, registration)) },
        onGate = operations::showScanGate
    )
}

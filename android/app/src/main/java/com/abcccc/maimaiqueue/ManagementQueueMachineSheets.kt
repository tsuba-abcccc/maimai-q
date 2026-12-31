package com.abcccc.maimaiqueue

import androidx.compose.foundation.background
import com.abcccc.maimaiqueue.phone.SheetTopLine
import com.abcccc.maimaiqueue.phone.SheetActions
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.AppSheet
import com.abcccc.maimaiqueue.phone.InputField
import com.abcccc.maimaiqueue.phone.RadioRow
import com.abcccc.maimaiqueue.phone.RowDivider
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SectionLabel
import com.abcccc.maimaiqueue.phone.SheetNotice
import com.abcccc.maimaiqueue.phone.SheetPrimary
import com.abcccc.maimaiqueue.phone.SheetText
import com.abcccc.maimaiqueue.phone.SheetTextButton
import com.abcccc.maimaiqueue.phone.SheetTitle

// 机台菜单 (mockup m_machine_sheet) and the round sheets: 结束本轮 with its three ways (the
// terminal's sentences) and 进入游玩位置. Every machine operation confirms first.

private enum class MachineStep { MENU, RESTART_PLAYING, RESTART_CHECK_IN, RESTART_ALL, CLEAR, STOP, RESUME }

@Composable
internal fun ManagementMachineSheet(scope: ManagementQueueSheetScope, machineId: String) {
    val machine = scope.machine(machineId)
    if (machine == null) {
        ManagementQueueSheetChanged(scope)
        return
    }
    var step by remember(machineId) { mutableStateOf(MachineStep.MENU) }
    // 清空全部登记 removes the registrations the operator saw when the confirmation opened, and
    // only while they are still all of the machine's: one who joined meanwhile is not removed
    // unseen, and the confirmation does not go on with another count.
    var clearPinned by remember(machineId) { mutableStateOf<Set<String>?>(null) }
    val toMenu = { step = MachineStep.MENU }
    val all = machine.playing + machine.waiting
    if ((step == MachineStep.STOP || step == MachineStep.RESUME) &&
        scope.overview.takeoverReason(scope.overview.capabilities.machineStatusEdit, needsSettings = true) != null
    ) {
        ManagementQueueSheetChanged(scope)
        return
    }
    if (step == MachineStep.CLEAR && clearPinned != all.map { it.registrationId }.toSet()) {
        ManagementQueueSheetChanged(scope)
        return
    }
    AppSheet(onDismiss = scope::close) {
        when (step) {
            MachineStep.MENU -> MachineMenu(scope, machine) { next ->
                if (next == MachineStep.CLEAR) clearPinned = all.map { it.registrationId }.toSet()
                step = next
            }
            MachineStep.RESTART_PLAYING -> MachineConfirm(
                scope, machine, "重新开始游玩计时？", "${machine.name} 的游玩计时将从现在重新开始。", "确认重新计时",
                ManagementQueueAction.RESTART_PLAYING_TIMER, "管理端重新开始游玩计时", "重新开始游玩计时", onBack = toMenu
            )
            MachineStep.RESTART_CHECK_IN -> MachineConfirm(
                scope, machine, "重新开始待签到计时？", "${machine.name} 所有待签到登记的现场签到时限将从现在重新计算。", "确认重新计时",
                ManagementQueueAction.RESTART_PENDING_CHECK_IN_TIMERS, "管理端重新开始待签到计时", "重新开始待签到计时", onBack = toMenu
            )
            MachineStep.RESTART_ALL -> MachineConfirm(
                scope, machine, "重新开始全部计时？", "${machine.name} 的游玩计时和待签到计时都将从现在重新开始。", "确认重新计时",
                ManagementQueueAction.RESTART_MACHINE_TIMERS, "管理端重新开始全部计时", "重新开始全部计时", onBack = toMenu
            )
            MachineStep.CLEAR -> MachineConfirm(
                scope, machine, "清空 ${machine.name} 的全部登记？",
                "确认后，${machine.name} 游玩位置和等待顺序中的 ${all.size} 份登记都将移除，其他机台的登记会保留，登记排队保持开启。此操作无法撤销。",
                "确认清空全部登记", ManagementQueueAction.REMOVE_REGISTRATIONS, MANAGEMENT_CLEAR_MACHINE_REASON, "清空全部登记",
                registrations = all, danger = true, onBack = toMenu
            )
            MachineStep.STOP -> StopMachineContent(scope, machine, onBack = toMenu)
            MachineStep.RESUME -> {
                SheetTitle("恢复正常使用 ${machine.name}？")
                SheetText("恢复后，现场终端会保留这台机台的排队登记。该机台的游玩计时和待签到计时会从头开始。")
                SheetActions(
                    confirmText = "确认",
                    onConfirm = {
                    scope.close()
                    scope.state.sendQueueMachineStatus(machine, operational = true, reason = null, detail = null)
                },
                    onCancel = toMenu,
                    cancelText = "返回"
                )
            }
        }
    }
}

@Composable
private fun MachineMenu(scope: ManagementQueueSheetScope, machine: ManagementMachine, onStep: (MachineStep) -> Unit) {
    val capabilities = scope.overview.capabilities
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            machine.name,
            color = PrimaryText,
            fontSize = QueueTextSize.DialogTitle,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 28.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        ManagementQueuePencil {
            scope.close()
            scope.state.open(ManagementPage.Settings("machines", machine.id))
        }
    }
    val groupName = scope.overview.terminalSettings.machineGroups.takeIf { it.size > 1 }
        ?.firstOrNull { it.id == machine.groupId }?.name
    Text(
        joinDetail("机台 ${machine.id}", groupName.orEmpty()),
        color = SecondaryText,
        fontSize = QueueTextSize.Body,
        lineHeight = 20.sp,
        modifier = Modifier.padding(top = 2.dp)
    )
    // As the terminal's 机台详情: the state in one sentence, amber when stopped; no tinted tags
    // (maintainer 2026-12-21: pills read “AI 味”).
    Text(
        if (machine.operational) {
            "当前正常使用。"
        } else {
            "已停止使用：${managementStopReasonLabel(machine.stopReason, machine.stopReasonDetail)}。"
        },
        color = if (machine.operational) SecondaryText else WarningText,
        fontSize = QueueTextSize.Body,
        lineHeight = 20.sp,
        modifier = Modifier.padding(top = 2.dp)
    )
    val configuration = machine.configuration
    RowGroup(top = 12.dp) {
        machineGameTypeDisplayName(configuration).takeIf { it.isNotBlank() }?.let {
            MachineFact("游戏类型", it)
            RowDivider()
        }
        MachineFact("游玩容量", "${machine.capacity} 人")
        RowDivider()
        // The terminal's 新登记预计等待 (newRegistrationEstimateLabel); a stopped machine has none.
        if (machine.operational) {
            MachineFact("新登记预计等待", managementNewRegistrationWait(machine))
            RowDivider()
        }
        MachineFact(
            "计划游玩时间",
            if (machine.capacity == 1) {
                "单人游玩 ${configuration.soloRoundMinutes} 分钟"
            } else {
                "单人游玩 ${configuration.soloRoundMinutes} 分钟；共同游玩 ${configuration.sharedRoundMinutes} 分钟"
            }
        )
    }
    SectionLabel("机台操作")
    val edit = if (scope.canEdit) "" else MANAGEMENT_QUEUE_NO_EDIT_REASON
    val running = edit.ifEmpty { if (machine.operational) "" else MANAGEMENT_QUEUE_MACHINE_STOPPED_REASON }
    // The state shown is the overview's: while a stop or a resume is with the terminal, the
    // button does not offer it again (or its opposite) on the old state.
    val statusReason = scope.overview.takeoverReason(capabilities.machineStatusEdit, needsSettings = true) ?: when {
        scope.state.pending.any { machine.id in it.keys && it.label.operation in setOf("停止使用", "恢复正常使用") } ->
            MANAGEMENT_QUEUE_WAITING_REASON
        else -> ""
    }
    val buttons = listOf(
        MachineButton(
            "调整等待顺序",
            when {
                !capabilities.queueReorder -> MANAGEMENT_QUEUE_NO_EDIT_REASON
                machine.waiting.size < 2 -> "等待中的登记少于 2 份，不需要调整顺序。"
                else -> ""
            }
        ) {
            scope.close()
            scope.state.open(ManagementPage.Reorder(machine.id))
        },
        if (machine.operational) {
            MachineButton("停止使用", statusReason) { onStep(MachineStep.STOP) }
        } else {
            MachineButton("恢复正常使用", statusReason) { onStep(MachineStep.RESUME) }
        },
        MachineButton(
            "重新开始游玩计时",
            running.ifEmpty { if (machine.playing.isEmpty()) "当前没有正在游玩的登记。" else "" }
        ) { onStep(MachineStep.RESTART_PLAYING) },
        MachineButton(
            "重新开始待签到计时",
            running.ifEmpty { if ((machine.playing + machine.waiting).none { it.pendingCheckIn }) "当前没有待签到的线上登记。" else "" }
        ) { onStep(MachineStep.RESTART_CHECK_IN) },
        MachineButton(
            "重新开始全部计时",
            running.ifEmpty { if (machine.registrationCount == 0) "当前没有登记。" else "" }
        ) { onStep(MachineStep.RESTART_ALL) },
        MachineButton(
            "清空全部登记",
            edit.ifEmpty { if (machine.registrationCount == 0) "当前没有登记。" else "" },
            danger = true
        ) { onStep(MachineStep.CLEAR) }
    )
    Column(Modifier.padding(top = 10.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        buttons.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { button ->
                    MachineGridButton(button, Modifier.weight(1f)) { reason -> scope.explain(button.title, reason, null) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    SheetTextButton("关闭", scope::close)
}

private class MachineButton(val title: String, val reason: String, val danger: Boolean = false, val onClick: () -> Unit)

/** A button of 机台操作 (.grid2): white with a blue border, red for 清空全部登记, grey when unavailable. */
@Composable
private fun MachineGridButton(button: MachineButton, modifier: Modifier, onDisabled: (String) -> Unit) {
    val enabled = button.reason.isEmpty()
    val shape = RoundedCornerShape(12.dp)
    val color = when {
        !enabled -> TertiaryText
        button.danger -> Destructive
        else -> SystemBlue
    }
    Row(
        modifier.height(44.dp).clip(shape)
            .background(if (enabled) CardBackground else DisabledBackground)
            .then(if (enabled) Modifier.border(1.dp, if (button.danger) Color(0xFFFFC9C5) else Color(0xFFB8D7FF), shape) else Modifier)
            .clickable { if (enabled) button.onClick() else onDisabled(button.reason) }
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(button.title, color = color, fontSize = QueueTextSize.Control, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.Center)
    }
}

/** A row of the machine's facts: label on the left, value on the right. */
@Composable
private fun MachineFact(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = SecondaryText, fontSize = QueueTextSize.Caption, lineHeight = 18.sp)
        Spacer(Modifier.width(12.dp))
        Text(value, color = PrimaryText, fontSize = QueueTextSize.Control, lineHeight = 20.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun MachineConfirm(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    title: String,
    text: String,
    confirm: String,
    action: ManagementQueueAction,
    reason: String,
    operation: String,
    registrations: List<ManagementRegistration> = emptyList(),
    danger: Boolean = false,
    onBack: () -> Unit
) {
    SheetTitle(title, if (danger) OperationIcon.REMOVE_REGISTRATION else null)
    SheetText(text)
    SheetActions(
        confirmText = confirm,
        onConfirm = {
        scope.send(
            ManagementTerminalActionRequest(
                action = action,
                machine = machine,
                registrationIds = registrations.map { it.registrationId },
                reason = reason
            ),
            operation,
            machine.name
        )
    },
        onCancel = onBack,
        danger = danger,
        icon = if (danger) OperationIcon.REMOVE_REGISTRATION else null,
        cancelText = "返回"
    )
}

private val QUEUE_STOP_REASONS = listOf(
    "NOT_POWERED_ON" to "机台未开机",
    "NETWORK_DISCONNECTED" to "机台断网",
    "MAINTENANCE" to "机台维护",
    "OTHER" to "其他原因"
)

/** 停止使用 from the machine's sheet of 排队登记. */
@Composable
private fun StopMachineContent(scope: ManagementQueueSheetScope, machine: ManagementMachine, onBack: () -> Unit) {
    ManagementStopMachineForm(machine, onCancel = onBack) { reason, detail ->
        scope.close()
        scope.state.sendQueueMachineStatus(machine, operational = false, reason = reason, detail = detail)
    }
}

/**
 * 停止使用 X？ as the terminal's 报告机台停止使用 for one machine (StopMachineChooser): what stopping
 * keeps, the reason as a grid with nothing chosen at first, the note of 其他原因, 取消 beside the red
 * 确认停止使用. Shared by 排队登记 and the machine's settings page.
 */
@Composable
internal fun ManagementStopMachineForm(
    machine: ManagementMachine,
    onCancel: () -> Unit,
    onConfirm: (reason: String, detail: String?) -> Unit
) {
    var reason by remember(machine.id) { mutableStateOf<String?>(null) }
    var detail by remember(machine.id) { mutableStateOf("") }
    SheetTitle("停止使用 ${machine.name}？")
    SheetText("停止使用期间，不能在这台机台加入排队。现有登记和等待顺序会保留，恢复正常使用后按原顺序继续，游玩计时从头开始。")
    SheetTopLine()
    Spacer(Modifier.height(12.dp))
    DialogHeading("原因", first = true)
    DialogChoiceGrid(
        // The terminal's order: 机台断网, 机台维护, 机台未开机, 其他原因.
        listOf("NETWORK_DISCONNECTED", "MAINTENANCE", "NOT_POWERED_ON", "OTHER").map { key ->
            DialogChoice(key, QUEUE_STOP_REASONS.first { it.first == key }.second)
        },
        selected = reason,
        onSelect = { reason = it.key }
    )
    if (reason == "OTHER") {
        DialogTextField(
            label = "原因说明（选填）",
            value = detail,
            onValueChange = { detail = managementLimitCodePoints(it.filterNot(Char::isISOControl), MAX_MACHINE_STOP_REASON_DETAIL_CHARACTERS) },
            placeholder = "例如：按钮失灵",
            hint = "停止原因会显示填写的内容；留空时显示“其他原因”。最多 $MAX_MACHINE_STOP_REASON_DETAIL_CHARACTERS 个字。"
        )
    }
    // The note of 其他原因 may be left empty, as on the terminal (maintainer 2026-12-21); then 其他原因
    // itself is sent, which every client shows as it shows no note, and terminals up to 1.4.3,
    // which refuse 其他原因 without a note, still carry it out.
    val chosen = reason
    SheetActions(
        confirmText = "确认停止使用",
        onConfirm = {
            if (chosen != null) onConfirm(chosen, if (chosen == "OTHER") detail.trim().ifEmpty { "其他原因" } else null)
        },
        onCancel = onCancel,
        danger = true,
        enabled = chosen != null,
        disabledReason = "请先选择原因。"
    )
}

/** Stops or resumes [machine] through the terminal (updateMachineStatus), with the banners. */
internal fun ManagementState.sendQueueMachineStatus(machine: ManagementMachine, operational: Boolean, reason: String?, detail: String?) {
    val current = overview ?: return
    if (current.takeoverReason(current.capabilities.machineStatusEdit, needsSettings = true) != null) return
    track(
        ManagementOperationLabel(
            if (operational) "恢复正常使用" else "停止使用",
            machine.name,
            if (operational) "${machine.name} 已恢复正常使用。" else "${machine.name} 已停止使用。"
        ),
        setOf(machine.id)
    ) { api ->
        api.updateMachineStatus(
            expectedQueueId = current.queueId,
            expectedPolicyRevision = current.terminalPolicy.revision,
            expectedMachineConfigurationRevision = current.machineConfigurationRevision,
            machine = machine,
            operational = operational,
            stopReason = reason,
            stopReasonDetail = detail,
            reason = if (operational) "管理端恢复机台" else "管理端停止机台"
        )
    }
}

// 结束本轮 and 进入游玩位置 ---------------------------------------------------------------------------

@Composable
internal fun ManagementEndRoundSheet(scope: ManagementQueueSheetScope, machineId: String) {
    // Who plays and who enters next when the sheet opened: the round is ended only while both
    // are as they were (the terminal does not apply a plan made for an older queue).
    val pin = remember(machineId) { scope.machine(machineId)?.let(::managementRoundPin) }
    val machine = scope.machine(machineId)
    if (machine == null || pin == null || pin.playing.isEmpty() || managementRoundPin(machine) != pin) {
        ManagementQueueSheetChanged(scope)
        return
    }
    if (ManagementRoundRefusal(scope, machine, "结束本轮", OperationIcon.END_ROUND)) return
    // One page as the terminal's (RoundEndConfirmation): the three ways as a single choice, what
    // will happen as a result list, 取消 beside 确认. The management app names no operator.
    var chosen by remember(machineId) { mutableStateOf("next") }
    val label = managementPositionName(machine, null)
    val grace = evaluateBusinessHours(scope.overview.terminalSettings.businessHours, scope.nowMillis).closingGracePeriod
    // The closing period can begin while the sheet is open: from then on only removal is allowed.
    val selected = if (grace) "remove" else chosen
    // The group that goes in next, as the terminal would let it in.
    val next = managementNextWaitingGroup(machine).takeIf { it.isNotEmpty() }
    val nextIndex = next?.first()?.let { first ->
        machine.waitingPositions.firstOrNull { position -> position.registrations.any { it.registrationId == first.registrationId } }?.index
    }
    val players = machine.playing.joinToString("、") { it.displayId }
    // Machine-level actions name no registration: the server refuses registration IDs for them.
    // `machine` equals the pin here, so its expected_playing_registration_ids are the pinned
    // players and the terminal refuses if the round changed meanwhile.
    fun request(action: ManagementQueueAction, reason: String) = ManagementTerminalActionRequest(
        action = action,
        machine = machine,
        reason = reason
    )
    AppSheet(onDismiss = scope::close) {
        SheetTitle("结束本轮", OperationIcon.END_ROUND)
        val minutes = managementPlayedMinutes(machine, scope.nowMillis)
        val played = if (minutes == null || minutes <= 0L) "$label 本轮刚刚开始。" else "$label 本轮已游玩 $minutes 分钟。"
        SheetText(if (grace) played else played + "请选择结束方式。")
        if (grace) SheetNotice("闭店收尾期间，只能移除本轮玩家的登记并开始下一轮。")
        SheetTopLine()
        Spacer(Modifier.height(12.dp))
        if (!grace) {
            DialogHeading("结束方式", first = true)
            DialogChoiceList(
                listOf(
                    DialogChoice("next", "结束本轮并开始下一轮"),
                    DialogChoice("remove", "移除本轮玩家的登记并开始下一轮"),
                    DialogChoice("only", "仅结束本轮")
                ),
                selected,
                onSelect = { chosen = it.key }
            )
        }
        val removing = selected == "remove"
        DialogHeading("确认后的变化", first = grace)
        val keepsPlayers = selected == "next" && next == null
        val rows = buildList {
            when {
                removing -> add(ResultRow(OperationIcon.REMOVE_REGISTRATION, Destructive, players, listOf(ResultOutcome("从队列中移除", Destructive))))
                keepsPlayers -> add(ResultRow(OperationIcon.END_ROUND, PrimaryText, players, listOf(ResultOutcome("继续游玩，游玩计时重新开始"))))
                else -> add(ResultRow(OperationIcon.END_ROUND, PrimaryText, players, listOf(ResultOutcome("回到队尾"))))
            }
            val group = next.takeIf { selected != "only" }
            when {
                keepsPlayers -> Unit
                group == null -> add(ResultRow(OperationIcon.ENTER_PLAYING, place = "$label 会空出，需要手动开始下一轮。"))
                else -> {
                    // The group with its home position card, as the terminal's (乙).
                    val positionName = nextIndex?.let { managementPositionName(scope.overview, machine, it) }
                    val pair = group.size == 2 && group.all { it.fixedPair }
                    add(
                        ResultRow(
                            OperationIcon.ENTER_PLAYING,
                            SystemBlue,
                            group.joinToString("、") { it.displayId }.takeIf { positionName == null },
                            listOf(ResultOutcome(if (positionName != null) "从$positionName 进入$label" else "进入$label", SystemBlue)),
                            card = positionName?.let { ResultPositionCard(it + if (pair) "·固定组合" else "", group.map { r -> r.displayId }) }
                        )
                    )
                }
            }
        }
        DialogResultList(rows)
        SheetActions(
            confirmText = "确认",
            onConfirm = {
                when (selected) {
                    "next" -> scope.send(request(ManagementQueueAction.FINISH_ROUND, "管理端结束本轮并开始下一轮"), "结束本轮", machine.name)
                    "only" -> scope.send(request(ManagementQueueAction.END_ROUND_ONLY, "管理端仅结束本轮"), "仅结束本轮", machine.name)
                    else -> scope.send(
                        request(ManagementQueueAction.REMOVE_CURRENT_ROUND_AND_START_NEXT, "管理端移除本轮登记并开始下一轮"),
                        "移除本轮玩家的登记并开始下一轮",
                        machine.name
                    )
                }
            },
            onCancel = scope::close,
            danger = removing,
            icon = if (removing) OperationIcon.REMOVE_REGISTRATION else OperationIcon.END_ROUND
        )
    }
}

@Composable
internal fun ManagementEnterPlayingSheet(scope: ManagementQueueSheetScope, machineId: String) {
    // Nobody plays and the same group would enter as when the sheet opened.
    val pin = remember(machineId) { scope.machine(machineId)?.let(::managementRoundPin) }
    val machine = scope.machine(machineId)
    if (machine == null || pin == null || pin.playing.isNotEmpty() || managementRoundPin(machine) != pin) {
        ManagementQueueSheetChanged(scope)
        return
    }
    if (ManagementRoundRefusal(scope, machine, "进入游玩位置", OperationIcon.ENTER_PLAYING)) return
    AppSheet(onDismiss = scope::close) {
        SheetTitle("进入游玩位置？", OperationIcon.ENTER_PLAYING)
        SheetText(managementEnterPlayingText(machine))
        SheetActions(
            confirmText = "确认",
            onConfirm = {
            scope.send(
                ManagementTerminalActionRequest(
                    action = ManagementQueueAction.ENTER_PLAYING_POSITION,
                    machine = machine,
                    reason = "管理端开始下一轮"
                ),
                "进入游玩位置",
                machine.name
            )
        },
            onCancel = scope::close,
            icon = OperationIcon.ENTER_PLAYING
        )
    }
}

/**
 * A round sheet over a machine that cannot act now: the operation and why (the terminal's
 * stopped sentence, the missing right, or nobody to enter), with 我知道了. True when shown.
 */
@Composable
private fun ManagementRoundRefusal(scope: ManagementQueueSheetScope, machine: ManagementMachine, title: String, icon: OperationIcon): Boolean {
    val reason = when {
        !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
        !machine.operational -> MANAGEMENT_QUEUE_MACHINE_STOPPED_REASON
        machine.playing.isEmpty() && managementNextWaitingGroup(machine).isEmpty() -> "当前没有可以进入游玩位置的登记。"
        else -> return false
    }
    AppSheet(onDismiss = scope::close) {
        SheetTitle(title, icon)
        SheetText(reason)
        SheetPrimary("我知道了", onClick = scope::close)
    }
    return true
}

/** 登记已满, or the terminal's formatJoinWaitEstimate: 暂时无法估算, 很快可以游玩 or 约 N 分钟. */
internal fun managementNewRegistrationWait(machine: ManagementMachine): String =
    if (machine.registrationCount >= 20) "登记已满" else formatJoinWaitEstimate(machine.newRegistrationWaitMinutes?.toLong())

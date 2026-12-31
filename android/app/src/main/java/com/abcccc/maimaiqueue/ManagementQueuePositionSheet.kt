package com.abcccc.maimaiqueue

import androidx.compose.foundation.clickable
import com.abcccc.maimaiqueue.phone.SheetTopLine
import com.abcccc.maimaiqueue.phone.SheetActions
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.abcccc.maimaiqueue.phone.SheetFullWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.FieldHelp
import com.abcccc.maimaiqueue.phone.InputField
import com.abcccc.maimaiqueue.phone.MenuCircleRow
import com.abcccc.maimaiqueue.phone.RowChevron
import com.abcccc.maimaiqueue.phone.RowDivider
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SectionLabel
import com.abcccc.maimaiqueue.phone.SheetNotice
import com.abcccc.maimaiqueue.phone.SheetPrimary
import com.abcccc.maimaiqueue.phone.SheetText
import com.abcccc.maimaiqueue.phone.SheetTextButton
import com.abcccc.maimaiqueue.phone.SheetTitle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import com.abcccc.maimaiqueue.phone.SectionLine

// 位置菜单 (mockup m_pos_sheet): the position's name and wait, the round buttons (结束本轮 or 进入游玩
// 位置, 转至, 组成 or 解除固定组合), its registrations (each opens its own sheet), and the two
// panels. 与朋友组成固定组合 of the old registration menu lives here as 组成固定组合.

internal sealed interface PositionStep {
    data object Menu : PositionStep
    data object TransferChoose : PositionStep
    data object PairConfirm : PositionStep
    data object Release : PositionStep
    data object Remove : PositionStep
    data object Advance : PositionStep
    data object Withdraw : PositionStep
    data object MoveIntoPlaying : PositionStep
    data object NoShow : PositionStep
    data object FriendMethod : PositionStep
    data object FriendExisting : PositionStep
    data object FriendCreate : PositionStep
    data object FriendProfile : PositionStep
    data class FriendProfileConfirm(val profileId: String) : PositionStep
}

@Composable
internal fun ManagementPositionSheet(scope: ManagementQueueSheetScope, sheet: ManagementQueueSheet.Position) {
    val playing = sheet.index == null
    // The registrations the operator chose, pinned when the sheet opens: every step acts on
    // them only. A refresh that puts others at the position (a round ended, someone left or
    // was moved) shows that the queue changed, once and for good, instead of acting on whoever
    // is there now. The same registrations further up or down are followed.
    val pinned = remember(sheet) {
        scope.machine(sheet.machineId)?.let { machine ->
            if (playing) machine.playing else machine.waitingPositions.firstOrNull { it.index == sheet.index }?.registrations
        }?.map { it.registrationId }
    }
    var changed by remember(sheet) { mutableStateOf(false) }
    val machine = scope.machine(sheet.machineId)
    val found = if (machine != null && pinned != null) managementPinnedPosition(machine, playing, pinned) else null
    if (changed || machine == null || found == null) {
        if (!changed) LaunchedEffect(Unit) { changed = true }
        ManagementQueueSheetChanged(scope)
        return
    }
    val index = found.index
    val registrations = found.registrations
    val rules = positionRules(scope, machine, index, registrations)
    // A step chosen earlier that no longer applies (a stopped machine, a position that is now
    // next) says that the queue changed, as above: going back to the menu silently would put
    // another operation, or the passing tick box, under the operator's next tap.
    var chosen by remember(sheet) {
        mutableStateOf<PositionStep>(if (sheet.friend && registrations.size == 1) PositionStep.FriendMethod else PositionStep.Menu)
    }
    // The folded band stays open when the operator comes back from one of its operations.
    val bandOpen = remember(sheet) { mutableStateOf<String?>(null) }
    if (!rules.allows(chosen, scope)) {
        LaunchedEffect(Unit) { changed = true }
        ManagementQueueSheetChanged(scope)
        return
    }
    val step = chosen
    val name = managementPositionName(scope.overview, machine, index)
    val subject = joinDetail(registrations.joinToString("、") { it.displayId }, name)
    val toMenu = { chosen = PositionStep.Menu }
    val single = registrations.singleOrNull()
    com.abcccc.maimaiqueue.phone.AppSheet(onDismiss = scope::close) {
        when (val current = step) {
            PositionStep.Menu -> PositionMenu(scope, machine, index, registrations, rules, bandOpen) { chosen = it }
            PositionStep.TransferChoose -> ManagementTransferSheet(scope, machine, registrations, subject, onCancel = toMenu)
            // As the terminal: 组成固定组合 opens 选择朋友的登记 with the other registration chosen.
            PositionStep.PairConfirm -> if (registrations.size == 2) {
                PairExistingContent(scope, machine, registrations[0], preselected = registrations[1].registrationId, onBack = toMenu)
            }
            PositionStep.Release -> ManagementReleaseFixedPairContent(
                registrations = registrations,
                playing = index == null,
                onConfirm = {
                    scope.send(
                        ManagementTerminalActionRequest(
                            action = ManagementQueueAction.RELEASE_FIXED_PAIR,
                            machine = machine,
                            registrationIds = registrations.map { it.registrationId },
                            reason = "管理端解除固定组合"
                        ),
                        "解除固定组合",
                        subject
                    )
                },
                onCancel = toMenu
            )
            PositionStep.Remove -> ManagementRemoveContent(
                scope,
                machine,
                registrations = registrations,
                group = single == null,
                fixedPartner = single?.let { managementFixedPartner(it, scope.allRegistrations) },
                noShowRegistrations = registrations,
                bannerSubject = subject,
                onNoShow = { chosen = PositionStep.NoShow },
                onCancel = toMenu
            )
            PositionStep.Advance -> if (index != null) ManagementAdvanceContent(scope, machine, index, registrations, subject, onCancel = toMenu)
            PositionStep.Withdraw -> ManagementWithdrawContent(scope, machine, registrations, wholePosition = true, subject, onCancel = toMenu)
            PositionStep.MoveIntoPlaying -> ManagementMoveIntoPlayingContent(scope, machine, registrations, subject, onCancel = toMenu)
            PositionStep.NoShow -> ManagementNoShowChoices(scope, machine, registrations, playing, subject, onCancel = toMenu)
            // 组成固定组合 for a position of one registration: with a registration already waiting,
            // or with a new one made for the friend (the terminal's 与朋友共同游玩).
            PositionStep.FriendMethod -> if (single != null) FriendMethod(scope, machine, single, onStep = { chosen = it }, onBack = toMenu)
            // Choosing the friend and confirming on one page, as the terminal's (选择朋友的登记).
            PositionStep.FriendExisting -> if (single != null) {
                PairExistingContent(scope, machine, single, preselected = null, onBack = { chosen = PositionStep.FriendMethod })
            }
            // As the terminal's (为朋友加入排队): one heading, the two ways as rows of one list, the
            // nickname field in its row, the friend's consent, then 确认.
            PositionStep.FriendCreate -> if (single != null) {
                var name by remember(single.registrationId) { mutableStateOf("") }
                var consent by remember(single.registrationId) { mutableStateOf(false) }
                val taken = scope.nameTaken(name)
                SheetTitle("为朋友加入排队", OperationIcon.FORM_PAIR)
                SheetText("为朋友加入排队后，“${single.displayId}”会移至 ${machine.name} 的队尾，与朋友的登记组成固定组合。")
                SheetTopLine()
                Spacer(Modifier.height(12.dp))
                DialogHeading("朋友的登记", first = true)
                DialogListBox {
                    DialogNavItem("使用玩家资料库", "朋友已有玩家资料时选择。", { chosen = PositionStep.FriendProfile })
                    DialogListDivider()
                    DialogNavItem("创建临时登记", "朋友没有玩家资料时选择。", {}) {
                        Spacer(Modifier.height(10.dp))
                        InputField(
                            value = name,
                            onValueChange = { name = managementLimitCodePoints(it.filterNot(Char::isISOControl), MANAGEMENT_REGISTRATION_NAME_LIMIT) },
                            placeholder = "输入昵称",
                            error = taken
                        )
                        FieldHelp(if (taken) "这个昵称已有一份有效登记。" else "昵称应便于现场辨认。", error = taken)
                    }
                }
                FriendConsent(consent) { consent = !consent }
                val trimmed = name.trim()
                SheetActions(
                    confirmText = "确认",
                    onConfirm = {
                        scope.send(
                            ManagementTerminalActionRequest(
                                action = ManagementQueueAction.CREATE_FIXED_PAIR_WITH_REGISTRATION,
                                machine = machine,
                                registrationIds = listOf(single.registrationId),
                                displayId = trimmed,
                                preference = "OPEN_TO_JOIN",
                                reason = "管理端创建临时登记并组成固定组合"
                            ),
                            "组成固定组合",
                            joinDetail("${single.displayId}、$trimmed", machine.name)
                        )
                    },
                    onCancel = { chosen = PositionStep.FriendMethod },
                    icon = OperationIcon.FORM_PAIR,
                    enabled = trimmed.isNotEmpty() && !taken && consent,
                    disabledReason = when {
                        trimmed.isEmpty() -> "请先输入朋友本次排队使用的昵称。"
                        taken -> "这个昵称已有一份有效登记。"
                        else -> "请先确认朋友本人同意。"
                    },
                    cancelText = "返回"
                )
            }
            PositionStep.FriendProfile -> {
                SheetTitle("使用玩家资料库")
                SheetText("选择朋友的玩家资料。")
                SheetTopLine()
                ManagementQueueProfileChooser(scope) { chosen = PositionStep.FriendProfileConfirm(it.id) }
                SheetTextButton("返回") { chosen = PositionStep.FriendCreate }
            }
            is PositionStep.FriendProfileConfirm -> {
                val profile = scope.overview.profiles.firstOrNull { it.id == current.profileId }
                var consent by remember(current.profileId) { mutableStateOf(false) }
                if (single == null) {
                    LaunchedEffect(Unit) { changed = true }
                } else if (profile == null) {
                    // A profile deleted meanwhile: back to the profiles, where a choice only opens
                    // another confirmation.
                    LaunchedEffect(Unit) { chosen = PositionStep.FriendProfile }
                } else {
                    SheetTitle("为朋友加入排队", OperationIcon.FORM_PAIR)
                    SheetText("使用“${profile.nickname}”的玩家资料为朋友加入排队后，“${single.displayId}”会移至 ${machine.name} 的队尾，与朋友的登记组成固定组合。")
                    SheetTopLine()
                    FriendConsent(consent) { consent = !consent }
                    SheetActions(
                        confirmText = "确认",
                        onConfirm = {
                            scope.send(
                                ManagementTerminalActionRequest(
                                    action = ManagementQueueAction.CREATE_FIXED_PAIR_WITH_REGISTRATION,
                                    machine = machine,
                                    registrationIds = listOf(single.registrationId),
                                    friendProfileId = profile.id,
                                    preference = if (profile.defaultPreference == "ASK_EVERY_TIME") "OPEN_TO_JOIN" else null,
                                    reason = "管理端为朋友加入排队"
                                ),
                                "组成固定组合",
                                joinDetail("${single.displayId}、${profile.nickname}", machine.name)
                            )
                        },
                        onCancel = { chosen = PositionStep.FriendProfile },
                        icon = OperationIcon.FORM_PAIR,
                        enabled = consent,
                        disabledReason = "请先确认朋友本人同意。",
                        cancelText = "返回"
                    )
                }
            }
        }
    }
}

/** Waiting registrations of the machine that can pair with [registration]. */
private fun friendCandidates(machine: ManagementMachine, registration: ManagementRegistration): List<ManagementRegistration> =
    machine.waiting.filter {
        it.registrationId != registration.registrationId && !it.fixedPair && !it.pendingCheckIn && !managementPostponed(it)
    }

/**
 * What the position menu offers now, as the terminal's position menu decides it, and why a grey
 * operation is grey (an empty reason: available; null: not offered).
 */
internal class PositionRules(
    val playReason: String,
    /** The position enters the playing position next (the terminal's nextGroupKeys). */
    val isNext: Boolean,
    /** 进入游玩位置 of an empty playing position: why it is grey, if it is. */
    val enterReason: String,
    val transferReason: String?,
    val pairReason: String?,
    val releaseReason: String?,
    val canAdvance: Boolean,
    val canMoveIn: Boolean,
    val canWithdraw: Boolean,
    val noShowReason: String?
) {
    /** Whether [step], chosen earlier, still applies; otherwise the sheet goes back to the menu. */
    fun allows(step: PositionStep, scope: ManagementQueueSheetScope): Boolean = when (step) {
        PositionStep.Menu -> true
        PositionStep.Remove -> scope.canEdit
        PositionStep.TransferChoose -> transferReason == ""
        PositionStep.Release -> releaseReason == ""
        PositionStep.PairConfirm, PositionStep.FriendMethod, PositionStep.FriendExisting,
        PositionStep.FriendCreate, PositionStep.FriendProfile, is PositionStep.FriendProfileConfirm -> pairReason == ""
        PositionStep.Advance -> canAdvance && playReason.isEmpty()
        PositionStep.MoveIntoPlaying -> canMoveIn && playReason.isEmpty()
        PositionStep.Withdraw -> canWithdraw && playReason.isEmpty()
        PositionStep.NoShow -> noShowReason == ""
    }
}

internal fun positionRules(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    index: Int?,
    registrations: List<ManagementRegistration>
): PositionRules {
    val playing = index == null
    val stopped = MANAGEMENT_QUEUE_MACHINE_STOPPED_REASON
    val pending = registrations.any { it.pendingCheckIn }
    val postponed = registrations.any { managementPostponed(it) }
    val group = registrations.size > 1
    val playReason = when {
        !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
        !machine.operational -> stopped
        else -> ""
    }
    val next = managementNextWaitingGroup(machine).map { it.registrationId }.toSet()
    val isNext = !playing && registrations.isNotEmpty() && registrations.map { it.registrationId }.toSet() == next
    val others = scope.otherMachines(machine)
    val transferReason = if (!playing && others.isNotEmpty() && registrations.isNotEmpty()) {
        when {
            !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
            pending -> "这个位置中有待签到的线上登记，签到后才能转至其他机台。"
            others.size == 1 -> managementTransferTargetReason(others[0], registrations)
            others.none { managementTransferTargetReason(it, registrations).isEmpty() } ->
                if (group) "其他机台当前都不能接收这些登记。" else "其他机台当前都不能接收这份登记。"
            else -> ""
        }
    } else {
        null
    }
    val isPair = registrations.size == 2 && registrations.all { it.fixedPair }
    val releaseReason = if (!playing && machine.capacity > 1 && isPair) {
        when {
            !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
            !machine.operational -> stopped
            pending -> "这个位置中有待签到的线上登记，签到后才能解除固定组合。"
            else -> ""
        }
    } else {
        null
    }
    val pairReason = if (!playing && machine.capacity > 1 && !isPair && registrations.size in 1..2) {
        val pendingOne = registrations.firstOrNull { it.pendingCheckIn }
        when {
            !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
            !machine.operational -> "当前机台已停止使用，恢复正常使用后才能组成固定组合。"
            pendingOne != null -> "“${pendingOne.displayId}”尚未完成现场签到，签到后才能组成固定组合。"
            postponed -> FIXED_PAIR_WHILE_POSTPONED_REASON
            else -> ""
        }
    } else {
        null
    }
    // 未到场 while the position plays or enters next; the terminal's order of reasons.
    val noShowReason = if (registrations.isNotEmpty() && !pending) {
        when {
            playReason.isNotEmpty() -> playReason
            else -> managementNoShowUnavailableReason(registrations).ifEmpty {
                when {
                    registrations.all { managementCanMarkNoShow(machine, it) } -> ""
                    group -> "现在还未轮到这个位置中的玩家游玩，不能记录为未到场。"
                    else -> "现在还未轮到这名玩家游玩，不能记录为未到场。"
                }
            }
        }
    } else {
        null
    }
    return PositionRules(
        playReason = playReason,
        isNext = isNext,
        enterReason = playReason.ifEmpty { if (next.isEmpty()) "当前没有可以进入游玩位置的登记。" else "" },
        transferReason = transferReason,
        pairReason = pairReason,
        releaseReason = releaseReason,
        canAdvance = managementCanAdvanceTo(machine, index, registrations, scope.nowMillis),
        canMoveIn = !playing && index == scope.firstWaitingIndex(machine) && machine.capacity > 1 && machine.playing.size == 1 &&
            registrations.size == 1 && registrations.all(::managementCanEnterPlaying),
        canWithdraw = playing && registrations.isNotEmpty(),
        noShowReason = noShowReason
    )
}

/**
 * A position's menu, drawn as the terminal's (PositionActions; maintainer 2026-12-22: the management
 * app follows the terminal, slight differences allowed): the name, a bold line of its state, its
 * registrations in order (each opens its own menu), the round buttons that act on the position and
 * the tick box under them, then the grey band of what other players present do, and 取消.
 */
@Composable
private fun PositionMenu(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    index: Int?,
    registrations: List<ManagementRegistration>,
    rules: PositionRules,
    bandOpen: androidx.compose.runtime.MutableState<String?>,
    onStep: (PositionStep) -> Unit
) {
    val context = LocalContext.current
    val playing = index == null
    val name = managementPositionName(scope.overview, machine, index)
    val playingLabel = managementPositionName(machine, null)
    val stopped = MANAGEMENT_QUEUE_MACHINE_STOPPED_REASON
    val pending = registrations.any { it.pendingCheckIn }
    val group = registrations.size > 1
    val playReason = rules.playReason
    val isPair = registrations.size == 2 && registrations.all { it.fixedPair }
    val soloAlone = registrations.singleOrNull()?.takeIf { !it.fixedPair && it.preference == "SOLO" }
    val isPhysicalWaitingPosition = !playing && index != null && machine.waitingPositions.any { position ->
        position.index == index && position.registrations.map { it.registrationId } == registrations.map { it.registrationId }
    }

    Text(name, color = PrimaryText, fontSize = QueueTextSize.DialogTitle, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    when {
        registrations.isEmpty() -> Text("这个位置当前没有登记。", color = SecondaryText, fontSize = QueueTextSize.Body, lineHeight = 20.sp)
        playing -> {
            val minutes = managementPlayedMinutes(machine, scope.nowMillis)
            val overtime = minutes != null && minutes > 20
            MenuHeadline(
                listOf((minutes?.takeIf { it > 0 }?.let { "已游玩 $it 分钟" } ?: "本轮刚刚开始") to (if (overtime) AbsenceStatusColor else PrimaryText))
            )
            if (overtime && machine.operational) MenuNote("本轮已超过 20 分钟，请确认游玩是否已结束。", AbsenceStatusColor)
        }
        else -> {
            // As the row of the tab shows it: timed with the previews of a pair.
            val shown = managementShownPositions(scope.overview, machine).firstOrNull { it.ownIndex == index }
            MenuHeadline(
                listOf(
                    when {
                        !machine.operational -> "机台恢复正常使用后重新估算"
                        registrations.any { it.temporarilyAway } -> "暂时离开，无法估算"
                        else -> formatPositionWaitEstimate(shown?.estimatedWaitMinutes?.toLong(), shown?.estimatedWaitUncertain == true)
                    } to PrimaryText
                )
            )
            if (isPair) MenuSecondLine("固定组合")
            if (machine.operational && shown?.estimatedWaitUncertain == true && registrations.none { it.temporarilyAway }) {
                MenuNote(UNCERTAIN_WAIT_NOTE)
            }
        }
    }
    if (playing && isPair) MenuSecondLine("固定组合")
    // While it lets others pass: who passes it, now or next, or only that it is turned on.
    val passingOn = machine.capacity == 2 && !playing && when {
        isPair -> registrations.all { it.allowsPassing }
        soloAlone != null -> soloAlone.allowsPassing
        else -> false
    }
    if (passingOn) {
        MenuNote(
            soloPassingStatusText(
                managementPassingState(scope.overview, registrations.first().registrationId),
                fixedPair = isPair
            ).annotated()
        )
    }
    if (registrations.isNotEmpty()) {
        // The registrations as one list; a row opens that registration's menu. 顺序 N counts the
        // whole waiting order, not the place inside the position (maintainer 2026-12-22).
        val shape = RoundedCornerShape(ControlRadius)
        Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(shape).border(1.dp, Separator, shape)) {
            registrations.forEachIndexed { i, registration ->
                if (i > 0) HorizontalDivider(color = DialogZoneLine, thickness = 1.dp)
                val order = machine.waiting.indexOfFirst { it.registrationId == registration.registrationId }.takeIf { it >= 0 }?.plus(1)
                val absence = when {
                    registration.deferredOnce -> "将暂缓一次"
                    registration.skipsOneTurn -> "将轮空一次"
                    registration.temporarilyAway -> "暂时离开"
                    else -> null
                }
                val (status, statusColor, tint) = when {
                    registration.pendingCheckIn -> Triple("待签到", OnlineRegistrationStatusColor, OnlineRegistrationStatusBackground)
                    absence != null -> Triple(absence, AbsenceStatusColor, null)
                    registration.noShowCount > 0 -> Triple("未到场 ${registration.noShowCount} 次", NoShowStatusColor, NoShowStatusBackground)
                    registrations.size == 1 -> Triple(managementPreferenceLabel(registration.preference), SecondaryText, null)
                    else -> Triple("", SecondaryText, null)
                }
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (tint != null) Modifier.background(tint) else Modifier)
                        .clickable { scope.go(ManagementQueueSheet.Registration(machine.id, registration.registrationId)) }
                        .heightIn(min = 48.dp)
                        .padding(start = 14.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (order != null) {
                        Text("顺序 $order", color = TertiaryText, fontSize = QueueTextSize.Caption, fontWeight = FontWeight.Medium, modifier = Modifier.width(46.dp))
                    }
                    Text(
                        registration.displayId,
                        color = PrimaryText,
                        fontSize = QueueTextSize.Control,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (status.isNotEmpty()) {
                        Text(
                            status,
                            color = statusColor,
                            fontSize = QueueTextSize.Caption,
                            fontWeight = if (statusColor == SecondaryText) FontWeight.Normal else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = TertiaryText.copy(alpha = .6f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
    // The round buttons that arrange the position: 转至, 组成 or 解除固定组合.
    val others = scope.otherMachines(machine)
    val actions = buildList {
        rules.transferReason?.let { reason ->
            add(
                MenuAction(
                    title = managementTransferLabel(others),
                    description = reason,
                    onClick = { onStep(PositionStep.TransferChoose) },
                    enabled = reason.isEmpty(),
                    icon = OperationIcon.TRANSFER
                )
            )
        }
        rules.pairReason?.let { reason ->
            add(
                MenuAction(
                    title = "组成固定组合",
                    description = reason,
                    onClick = { onStep(if (registrations.size == 2) PositionStep.PairConfirm else PositionStep.FriendMethod) },
                    enabled = reason.isEmpty(),
                    icon = OperationIcon.FORM_PAIR
                )
            )
        }
        rules.releaseReason?.let { reason ->
            add(MenuAction(title = "解除固定组合", description = reason, onClick = { onStep(PositionStep.Release) }, enabled = reason.isEmpty(), icon = OperationIcon.DISSOLVE_PAIR))
        }
    }
    // 允许后方的登记越过 under the round buttons, as the terminal's position menu: a fixed pair's
    // box, or that of a 单人游玩 registration alone in its position, at a waiting position of a
    // machine for two without a pending online registration, where the terminal carries it out.
    val capabilities = scope.overview.capabilities
    val passingOffered = !playing && !pending && machine.capacity == 2 && when {
        isPair -> capabilities.fixedPairPassingEdit
        soloAlone != null -> capabilities.allowsPassingEdit
        else -> false
    }
    if (actions.isNotEmpty() || passingOffered) {
        Spacer(Modifier.height(20.dp))
        HorizontalDivider(color = DialogZoneLine, thickness = 1.dp)
        Spacer(Modifier.height(18.dp))
        if (actions.isNotEmpty()) {
            MenuCircleRow(actions) { action -> showDisabledActionReason(context, action.title, action.description) }
        }
        if (passingOffered) {
            val ids = registrations.map { it.registrationId }.toSet()
            val actual = if (isPair) registrations.all { it.allowsPassing } else soloAlone!!.allowsPassing
            val waiting = scope.state.pending.any { operation -> operation.keys.any { it in ids } }
            // The value tapped stays shown until the overview shows it or the operation failed;
            // no other tap is taken while it is with the terminal.
            val requested = scope.state.requestedTicks
            val first = ids.first()
            val checked = managementShownTick(actual, requested[first], requested.pending(first, scope.state.pending), scope.nowMillis)
            val reason = when {
                !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
                !machine.operational -> stopped
                waiting -> MANAGEMENT_QUEUE_WAITING_REASON
                else -> ""
            }
            RowGroup(top = if (actions.isNotEmpty()) 16.dp else 0.dp) {
                // A tick box: the menu stays open and shows the new state once the terminal has it.
                ManagementPassingTick(scope, checked, fixedPair = isPair, reason = reason) {
                    scope.state.sendAllowsPassing(
                        machine.id,
                        registrations,
                        !checked,
                        joinDetail(registrations.joinToString("、") { it.displayId }, name)
                    )
                }
            }
        }
    }
    // The grey band: 结束本轮 or 进入游玩位置, then 推进至此位置 or 撤回至等待顺序 and 未到场 with
    // 移除 under it, one cell to a row on a phone.
    val roundCell = when {
        (playing || rules.isNext) && machine.playing.isNotEmpty() -> MenuBandCell(
            if (playing) "游玩结束时" else "游玩开始时",
            if (playing) "结束$playingLabel 的本轮游玩。" else "上一组游玩结束后，点按“结束本轮”，选择开始下一轮。",
            menuBandButton("结束本轮", OperationIcon.END_ROUND, { scope.go(ManagementQueueSheet.EndRound(machine.id)) }, playReason.ifEmpty { null })
                .let { if (it.kind == BandButtonKind.DISABLED) it else it.copy(kind = BandButtonKind.PRIMARY) }
        )
        (playing && machine.waiting.isNotEmpty()) || rules.isNext -> MenuBandCell(
            if (playing) "下一组玩家开始游玩时" else "游玩开始时",
            "将下一组可以游玩的登记移入$playingLabel。",
            menuBandButton("进入$playingLabel", OperationIcon.ENTER_PLAYING, { scope.go(ManagementQueueSheet.EnterPlaying(machine.id)) }, rules.enterReason.ifEmpty { null })
                .let { if (it.kind == BandButtonKind.DISABLED) it else it.copy(kind = BandButtonKind.PRIMARY) }
        )
        else -> null
    }
    val correctionCell = when {
        rules.canAdvance -> MenuBandCell(
            CORRECTION_SECTION_TITLE,
            "将这个位置中的登记移入$playingLabel，补记之前已完成的游玩轮次。",
            menuBandButton("推进至此位置", OperationIcon.ADVANCE_TO_POSITION, { onStep(PositionStep.Advance) }, playReason.ifEmpty { null }),
            icon = null,
            additionalDescription = "拖动等待位置的标题，即可交换它们的先后。"
        )
        rules.canWithdraw -> MenuBandCell(
            CORRECTION_SECTION_TITLE,
            if (group) "将整组按原顺序撤回至队首，$playingLabel 会保持空缺。"
            else "将这份登记撤回至队首，$playingLabel 会保持空缺。",
            menuBandButton("撤回至等待顺序", OperationIcon.RETURN_TO_WAITING, { onStep(PositionStep.Withdraw) }, playReason.ifEmpty { null }),
            icon = null
        )
        isPhysicalWaitingPosition && machine.waitingPositions.size >= 2 -> MenuBandCell(
            CORRECTION_SECTION_TITLE,
            "拖动等待位置的标题，即可交换它们的先后。",
            button = null,
            icon = null
        )
        else -> null
    }
    val noShowCell = rules.noShowReason?.let { reason ->
        val removeTitle = if (group) "移除这组登记" else "移除登记"
        MenuBandCell(
            NO_SHOW_SECTION_TITLE,
            reason.ifEmpty { "由现场其他玩家记录未到场，并处理${if (group) "这组登记" else "这份登记"}。" },
            menuBandButton(if (group) "这组玩家未到场" else "这名玩家未到场", OperationIcon.NO_SHOW, { onStep(PositionStep.NoShow) }, reason.ifEmpty { null }),
            // Removing is the lesser choice under 未到场 (maintainer 2026-12-21).
            textAction = if (scope.canEdit) {
                BandButton(removeTitle, { onStep(PositionStep.Remove) }, OperationIcon.REMOVE_REGISTRATION)
            } else {
                BandButton(removeTitle, {}, OperationIcon.REMOVE_REGISTRATION, BandButtonKind.DISABLED, MANAGEMENT_QUEUE_NO_EDIT_REASON)
            }
        )
    }
    SheetFullWidth {
        // On a phone every cell folds to its title (maintainer 2026-12-22).
        MenuBand(listOfNotNull(roundCell, noShowCell, correctionCell).map { listOf(it) }, foldable = true, openState = bandOpen)
    }
    Spacer(Modifier.height(13.dp))
    CancelAction("取消", scope::close)
}

/** 与朋友共同游玩: with a registration already waiting, or a new one for the friend. */
@Composable
private fun FriendMethod(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registration: ManagementRegistration,
    onStep: (PositionStep) -> Unit,
    onBack: () -> Unit
) {
    // As the terminal's first page (FriendPairFlowDialog, METHOD): the two ways as rows that open them.
    val candidates = friendCandidates(machine, registration)
    SheetTitle("与朋友共同游玩", OperationIcon.FORM_PAIR)
    SheetText("组成固定组合后，“${registration.displayId}”和朋友会在同一轮游玩。")
    SheetTopLine()
    Spacer(Modifier.height(12.dp))
    val selectReason = "当前没有可用于组成固定组合的其他等待登记。".takeIf { candidates.isEmpty() }
    val createReason = when {
        !scope.overview.registrationOpen -> "当前不接收新的排队登记。"
        machine.registrationCount >= 20 -> "当前机台已有 20 份登记，不能继续加入排队。"
        else -> null
    }
    DialogListBox {
        DialogNavItem(
            "选择朋友的登记",
            selectReason ?: "朋友已在当前机台排队时选择。",
            { onStep(PositionStep.FriendExisting) },
            enabled = selectReason == null,
            disabledReason = selectReason
        )
        DialogListDivider()
        DialogNavItem(
            "为朋友加入排队",
            createReason ?: "朋友还没有在当前机台排队时选择。",
            { onStep(PositionStep.FriendCreate) },
            enabled = createReason == null,
            disabledReason = createReason
        )
    }
    DialogNote("组成固定组合时，两份登记中较靠前的一份会后移，其他玩家不会因此延后。", top = 10.dp)
    Spacer(Modifier.height(8.dp))
    SheetTextButton("取消", onBack)
}

/** The terminal's tick that the friend agreed to be queued and paired. */
/**
 * 选择朋友的登记, as the terminal's: the friend's registration chosen from a list, what changes, the
 * consent of both, then 确认. From 组成固定组合 of a position the other registration is chosen
 * already ([preselected]), as on the terminal.
 */
@Composable
private fun PairExistingContent(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    single: ManagementRegistration,
    preselected: String?,
    onBack: () -> Unit
) {
    var friendId by remember(single.registrationId) { mutableStateOf(preselected) }
    var consent by remember(single.registrationId) { mutableStateOf(false) }
    val candidates = friendCandidates(machine, single)
    val friend = candidates.firstOrNull { it.registrationId == friendId }
    fun positionOf(registration: ManagementRegistration): Int? =
        machine.waitingPositions.firstOrNull { p -> p.registrations.any { it.registrationId == registration.registrationId } }?.index
    SheetTitle("选择朋友的登记", OperationIcon.FORM_PAIR)
    SheetText("选择朋友在 ${machine.name} 的登记，与“${single.displayId}”组成固定组合。")
    SheetTopLine()
    Spacer(Modifier.height(12.dp))
    DialogHeading("朋友的登记", first = true)
    DialogChoiceList(
        candidates.map { candidate ->
            DialogChoice(
                candidate.registrationId,
                candidate.displayId,
                joinDetail(managementPositionName(scope.overview, machine, positionOf(candidate)), managementPreferenceLabel(candidate.preference))
            )
        },
        friend?.registrationId,
        onSelect = {
            friendId = it.key
            consent = false
        }
    )
    if (friend != null) {
        DialogHeading("确认后的变化")
        DialogNote(
            if (positionOf(friend) == positionOf(single)) {
                "两份登记的游玩轮次不变。其他允许他人加入的登记可能重新组合，游玩轮次不会推迟。"
            } else {
                "组成固定组合时，两份登记中较靠前的一份会后移，其他玩家不会因此延后。"
            },
            top = 0.dp
        )
        DialogHeading("双方同意")
        DialogConsent(consent, "双方已经明确同意组成固定组合。", { consent = !consent })
    }
    SheetActions(
        confirmText = "确认",
        onConfirm = {
            val chosenFriend = friend ?: return@SheetActions
            scope.send(
                ManagementTerminalActionRequest(
                    action = ManagementQueueAction.CREATE_FIXED_PAIR,
                    machine = machine,
                    registrationIds = listOf(single.registrationId, chosenFriend.registrationId),
                    reason = "管理端组成固定组合"
                ),
                "组成固定组合",
                joinDetail("${single.displayId}、${chosenFriend.displayId}", machine.name)
            )
        },
        onCancel = onBack,
        icon = OperationIcon.FORM_PAIR,
        enabled = friend != null && consent,
        disabledReason = if (friend == null) "请先选择朋友的登记。" else "请先确认双方都同意组成固定组合。",
        cancelText = "返回"
    )
}

@Composable
private fun FriendConsent(checked: Boolean, onToggle: () -> Unit) {
    DialogConsent(checked, "朋友本人已经明确同意代为加入排队并组成固定组合。", onToggle)
}

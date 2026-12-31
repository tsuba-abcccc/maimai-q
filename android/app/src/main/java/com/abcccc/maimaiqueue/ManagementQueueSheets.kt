package com.abcccc.maimaiqueue

import androidx.compose.foundation.background
import com.abcccc.maimaiqueue.phone.SheetTopLine
import com.abcccc.maimaiqueue.phone.SheetActions
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.platform.LocalContext
import com.abcccc.maimaiqueue.phone.SheetFullWidth
import com.abcccc.maimaiqueue.phone.SheetSideMargin
import com.abcccc.maimaiqueue.phone.AppSheet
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.offset

// The sheets of 排队登记 (docs/plans/management-redesign-2026-12.md, 二; mockups m_reg_sheet,
// m_reg_sheet_checkin, m_pos_sheet, m_machine_sheet): one sheet a registration, a position or a
// machine, each with its steps (延后游玩, 更改游玩偏好, 转至, 移除, 未到场 and their confirmations)
// inside the same sheet. Every operation closes the sheet once sent; the result banner of
// ManagementState follows it. A grey operation says why in a sheet of its own (我知道了).

/** Which sheet is open over 排队登记. */
internal sealed interface ManagementQueueSheet {
    data class Registration(val machineId: String, val registrationId: String) : ManagementQueueSheet

    /** [index] the waiting position (from 1), null the playing position. */
    data class Position(
        val machineId: String,
        val index: Int?,
        /** Opens at 与朋友共同游玩 (from 更改游玩偏好) where the position holds one registration. */
        val friend: Boolean = false
    ) : ManagementQueueSheet
    data class Machine(val machineId: String) : ManagementQueueSheet
    data class EndRound(val machineId: String) : ManagementQueueSheet
    data class EnterPlaying(val machineId: String) : ManagementQueueSheet
}

/** What every sheet of 排队登记 needs: the data, sending, moving to another sheet, explaining. */
internal class ManagementQueueSheetScope(
    val state: ManagementState,
    val overview: ManagementOverview,
    val nowMillis: Long,
    val go: (ManagementQueueSheet?) -> Unit,
    val explain: (title: String, reason: String, icon: OperationIcon?) -> Unit
) {
    val canEdit: Boolean get() = overview.capabilities.queueEditAll

    fun machine(id: String): ManagementMachine? = overview.machines.firstOrNull { it.id == id }

    fun close() = go(null)

    /** Set by the first send: a second tap before the sheet has closed sends nothing. */
    private var sent = false

    /** Closes the sheet and sends [request]; the banner says the rest. */
    fun send(request: ManagementTerminalActionRequest, operation: String, subject: String, onDone: (() -> Unit)? = null) {
        if (sent) return
        sent = true
        close()
        state.queueAction(request, operation, subject, onDone)
    }

    fun otherMachines(machine: ManagementMachine): List<ManagementMachine> = overview.machines.filter { it.id != machine.id }

    fun pairedMachineName(machine: ManagementMachine): String? =
        machine.pairedMachineId?.let { id -> machine(id)?.name ?: "机台 $id" }

    val allRegistrations: List<ManagementRegistration>
        get() = overview.machines.flatMap { it.playing + it.waiting }

    /** Whether [name] is used by another registration of the venue (as the terminal compares). */
    fun nameTaken(name: String, exceptRegistrationId: String? = null): Boolean {
        val normalized = name.trim()
        if (normalized.isEmpty()) return false
        return allRegistrations.any {
            it.registrationId != exceptRegistrationId && it.displayId.trim().equals(normalized, ignoreCase = true)
        }
    }

    /** The first waiting position of [machine] (its index from 1), or null. */
    fun firstWaitingIndex(machine: ManagementMachine): Int? = machine.waitingPositions.firstOrNull()?.index
}

/** The current sheet, and the explanation of a grey operation over it. */
@Composable
internal fun ManagementQueueSheetHost(
    state: ManagementState,
    overview: ManagementOverview,
    sheet: ManagementQueueSheet,
    nowMillis: Long,
    onChange: (ManagementQueueSheet?) -> Unit
) {
    var explanation by remember(sheet) { mutableStateOf<Triple<String, String, OperationIcon?>?>(null) }
    val scope = ManagementQueueSheetScope(state, overview, nowMillis, onChange) { title, reason, icon ->
        explanation = Triple(title, reason, icon)
    }
    when (sheet) {
        is ManagementQueueSheet.Registration -> ManagementRegistrationSheet(scope, sheet)
        is ManagementQueueSheet.Position -> ManagementPositionSheet(scope, sheet)
        is ManagementQueueSheet.Machine -> ManagementMachineSheet(scope, sheet.machineId)
        is ManagementQueueSheet.EndRound -> ManagementEndRoundSheet(scope, sheet.machineId)
        is ManagementQueueSheet.EnterPlaying -> ManagementEnterPlayingSheet(scope, sheet.machineId)
    }
    explanation?.let { (title, reason, icon) ->
        AppSheet(onDismiss = { explanation = null }) {
            SheetTitle(title, icon)
            SheetText(reason)
            SheetPrimary("我知道了", onClick = { explanation = null })
        }
    }
}

/**
 * What a sheet was opened on is gone or no longer where it was, or the step the operator was
 * looking at no longer applies: it acts on nobody and says so in the terminal's words
 * (showStalePositionActionNotApplied). Never closed silently: the operator's next tap would
 * land on the list under it.
 */
@Composable
internal fun ManagementQueueSheetChanged(scope: ManagementQueueSheetScope) {
    AppSheet(onDismiss = scope::close) {
        SheetTitle("队列已更新")
        SheetText(MANAGEMENT_QUEUE_SHEET_CHANGED)
        SheetPrimary("我知道了", onClick = scope::close)
    }
}

internal const val MANAGEMENT_QUEUE_SHEET_CHANGED = "队列位置、组内登记或登记状态已发生变化，请重新选择后再操作。"

/** The terminal's stopped-machine sentence of the position menu and the machine's operations. */
internal const val MANAGEMENT_QUEUE_MACHINE_STOPPED_REASON = "当前机台已停止使用，暂不能执行这项操作。"

/**
 * The same in the registration menu: an online registration that has not checked in cannot
 * move to another machine either (the terminal's registration menu, handoff 8.70).
 */
internal fun managementRegistrationStoppedReason(registration: ManagementRegistration): String =
    if (registration.pendingCheckIn) "当前机台已停止使用，恢复正常使用前只能移除登记。" else MANAGEMENT_QUEUE_MACHINE_STOPPED_REASON

/** What 认领 does with the play preference, decided as the terminal decides it. */
internal sealed interface ManagementClaimPreference {
    /** No preference is sent: the registration keeps its own, and a fixed pair stays. */
    data object Keep : ManagementClaimPreference

    /** A machine for one: 单人游玩, as the terminal sends it there. */
    data object Solo : ManagementClaimPreference

    /** The profile's default differs from the registration's: asked first (ClaimPreferenceMismatchDialog). */
    data class Ask(val profilePreference: String) : ManagementClaimPreference
}

internal fun managementClaimPreference(
    capacity: Int,
    registration: ManagementRegistration,
    profileDefaultPreference: String
): ManagementClaimPreference = when {
    capacity == 1 -> ManagementClaimPreference.Solo
    profileDefaultPreference != "SOLO" && profileDefaultPreference != "OPEN_TO_JOIN" -> ManagementClaimPreference.Keep
    profileDefaultPreference != registration.preference -> ManagementClaimPreference.Ask(profileDefaultPreference)
    else -> ManagementClaimPreference.Keep
}

/** The other registration of [registration]'s fixed pair among [registrations], or null. */
internal fun managementFixedPartner(registration: ManagementRegistration, registrations: List<ManagementRegistration>): ManagementRegistration? {
    val pairId = registration.fixedPairId?.takeIf { registration.fixedPair } ?: return null
    return registrations.firstOrNull { it.registrationId != registration.registrationId && it.fixedPair && it.fixedPairId == pairId }
}

// The registration sheet ---------------------------------------------------------------------------

private sealed interface RegistrationStep {
    data object Menu : RegistrationStep
    data object Rename : RegistrationStep
    data object Claim : RegistrationStep
    data class ClaimConfirm(val profileId: String) : RegistrationStep
    data object Log : RegistrationStep
    data object Postpone : RegistrationStep
    data object Preference : RegistrationStep
    data object TransferChoose : RegistrationStep
    data object Remove : RegistrationStep
    data object NoShow : RegistrationStep
    data object Withdraw : RegistrationStep
    data object MoveIntoPlaying : RegistrationStep
}

@Composable
private fun ManagementRegistrationSheet(scope: ManagementQueueSheetScope, sheet: ManagementQueueSheet.Registration) {
    // Looked up anew on every refresh; a registration moved to another machine is followed there.
    val machine = scope.overview.machines.firstOrNull { machine ->
        (machine.playing + machine.waiting).any { it.registrationId == sheet.registrationId }
    }
    val registration = machine?.let { (it.playing + it.waiting).firstOrNull { r -> r.registrationId == sheet.registrationId } }
    // A registration that is gone (退出排队 or removed at the terminal meanwhile) says so, once and
    // for good, instead of closing under the operator's finger: the next tap would land on the
    // list and open another registration. So does a step that no longer applies.
    var changed by remember(sheet) { mutableStateOf(false) }
    if (changed || machine == null || registration == null) {
        if (!changed) LaunchedEffect(Unit) { changed = true }
        ManagementQueueSheetChanged(scope)
        return
    }
    var chosen by remember(sheet) { mutableStateOf<RegistrationStep>(RegistrationStep.Menu) }
    // The folded band stays open when the operator comes back from one of its operations.
    val bandOpen = remember(sheet) { mutableStateOf<String?>(null) }
    val playing = registration.position == "PLAYING"
    val index = if (playing) null else machine.waitingPositions.firstOrNull { position ->
        position.registrations.any { it.registrationId == registration.registrationId }
    }?.index
    // Where the registration stood when a step was chosen: a step chosen for the playing position
    // or for one machine is not carried out once the registration is elsewhere; nor one that no
    // longer applies (a stopped machine, a registration that is no longer next). The sheet then
    // says that the queue changed (the terminal's showStalePositionActionNotApplied).
    val place = machine.id to playing
    var chosenAt by remember(sheet) { mutableStateOf(place) }
    val rules = registrationRules(scope, machine, registration, index)
    if (chosen != RegistrationStep.Menu && (chosenAt != place || !rules.allows(chosen, scope, registration))) {
        LaunchedEffect(Unit) { changed = true }
        ManagementQueueSheetChanged(scope)
        return
    }
    val step = chosen
    // Named as the terminal's home screen names it (with the previews of a pair counted).
    val positionName = managementRegistrationPositionName(scope.overview, machine, registration)
    val subject = joinDetail(registration.displayId, positionName)
    // A fixed pair is reported together, as at the terminal (openRegistrationNoShow): settling a
    // no-show acts on both registrations, so both are listed and both are sent.
    val noShowRegistrations = managementFixedPartner(registration, machine.playing + machine.waiting)
        ?.let { partner -> (machine.playing + machine.waiting).filter { it.registrationId == registration.registrationId || it.registrationId == partner.registrationId } }
        ?: listOf(registration)
    val noShowSubject = if (noShowRegistrations.size > 1) {
        joinDetail(noShowRegistrations.joinToString("、") { it.displayId }, positionName)
    } else {
        subject
    }
    val toMenu = { chosen = RegistrationStep.Menu }
    AppSheet(onDismiss = scope::close) {
        when (val current = step) {
            RegistrationStep.Menu -> RegistrationMenu(
                scope,
                machine,
                registration,
                index,
                rules,
                bandOpen,
                onReorder = {
                    scope.close()
                    scope.state.open(ManagementPage.Reorder(machine.id))
                }
            ) {
                chosenAt = place
                chosen = it
            }
            RegistrationStep.Rename -> RenameContent(scope, machine, registration, positionName, onBack = toMenu)
            RegistrationStep.Claim -> {
                SheetTitle("认领临时登记")
                SheetText("选择用于认领“${registration.displayId}”的玩家资料。")
                SheetTopLine()
                ManagementQueueProfileChooser(scope) { chosen = RegistrationStep.ClaimConfirm(it.id) }
                SheetTextButton("返回", toMenu)
            }
            is RegistrationStep.ClaimConfirm -> {
                val profile = scope.overview.profiles.firstOrNull { it.id == current.profileId }
                if (profile == null) {
                    LaunchedEffect(Unit) { chosen = RegistrationStep.Claim }
                } else {
                    // As the terminal: no preference is sent unless the profile's default differs,
                    // and then it asks first; a machine for one sends 单人游玩. A preference sent
                    // dissolves a fixed pair even when it is the same, so it is never sent idly.
                    val claim = { preference: String? ->
                        scope.send(
                            ManagementTerminalActionRequest(
                                action = ManagementQueueAction.CLAIM_WITH_PLAYER_PROFILE,
                                machine = machine,
                                registrationIds = listOf(registration.registrationId),
                                profileId = profile.id,
                                preference = preference,
                                reason = "管理端关联临时登记与玩家资料"
                            ),
                            "认领临时登记",
                            subject
                        )
                    }
                    when (val decision = managementClaimPreference(machine.capacity, registration, profile.defaultPreference)) {
                        is ManagementClaimPreference.Ask -> ClaimPreferenceChoice(
                            profile,
                            registration,
                            decision.profilePreference,
                            managementFixedPartner(registration, machine.playing + machine.waiting),
                            onBack = { chosen = RegistrationStep.Claim },
                            onKeep = { claim(null) },
                            onUseDefault = { claim(decision.profilePreference) }
                        )
                        // As the terminal's confirmation (ClaimConfirmScreen), in one column.
                        else -> {
                            SheetTitle("认领临时登记")
                            SheetText("认领后，当前位置和等待顺序不会改变。")
                            SheetTopLine()
                            Spacer(Modifier.height(12.dp))
                            FlowListGroup {
                                FlowDetailRow("认领的登记", registration.displayId, first = true)
                                FlowDetailRow("认领后昵称", profile.nickname)
                                FlowDetailRow(
                                    "本次游玩偏好",
                                    if (registration.fixedPair) "与朋友共同游玩" else managementPreferenceLabel(registration.preference)
                                )
                            }
                            if (profile.defaultPreference == "ASK_EVERY_TIME") FlowNote("这份资料设为每次询问。认领后，本次将保留这份登记的游玩偏好。")
                            SheetActions(
                                confirmText = "确认",
                                onConfirm = { claim(if (decision == ManagementClaimPreference.Solo) "SOLO" else null) },
                                onCancel = { chosen = RegistrationStep.Claim },
                                cancelText = "返回"
                            )
                        }
                    }
                }
            }
            RegistrationStep.Log -> ManagementRegistrationLog(scope, registration, onBack = toMenu)
            RegistrationStep.Postpone -> ManagementPostponeChoices(scope, machine, registration, subject, onBack = toMenu)
            RegistrationStep.Preference -> ManagementPreferenceContent(scope, machine, registration, subject, onBack = toMenu)
            RegistrationStep.TransferChoose -> ManagementTransferSheet(scope, machine, listOf(registration), subject, onCancel = toMenu)
            RegistrationStep.Remove -> ManagementRemoveContent(
                scope,
                machine,
                registrations = listOf(registration),
                group = false,
                fixedPartner = managementFixedPartner(registration, scope.allRegistrations),
                noShowRegistrations = noShowRegistrations,
                bannerSubject = subject,
                onNoShow = { chosen = RegistrationStep.NoShow },
                onCancel = toMenu
            )
            RegistrationStep.NoShow -> ManagementNoShowChoices(scope, machine, noShowRegistrations, playing, noShowSubject, onCancel = toMenu)
            RegistrationStep.Withdraw -> ManagementWithdrawContent(scope, machine, listOf(registration), wholePosition = false, subject, onCancel = toMenu)
            RegistrationStep.MoveIntoPlaying -> ManagementMoveIntoPlayingContent(scope, machine, listOf(registration), subject, onCancel = toMenu)
        }
    }
}

/** 选择本次游玩偏好 before 认领 (the terminal's ClaimPreferenceMismatchDialog and its sentences). */
@Composable
private fun ClaimPreferenceChoice(
    profile: ManagementProfile,
    registration: ManagementRegistration,
    profilePreference: String,
    partner: ManagementRegistration?,
    onBack: () -> Unit,
    onKeep: () -> Unit,
    onUseDefault: () -> Unit
) {
    // As the terminal's (ClaimPreferenceMismatchDialog): keeping the current preference is chosen
    // first, so it takes one tap of 确认, as many as before.
    var keep by remember(registration.registrationId, profile.id) { mutableStateOf(true) }
    val current = if (registration.fixedPair) "与朋友共同游玩" else managementPreferenceLabel(registration.preference)
    val wanted = managementPreferenceLabel(profilePreference)
    SheetTitle("选择本次游玩偏好")
    SheetText("“${profile.nickname}”的玩家资料默认为“$wanted”，这份临时登记本次为“$current”。")
    SheetTopLine()
    Spacer(Modifier.height(12.dp))
    DialogChoiceList(
        listOf(
            DialogChoice("keep", "保留当前游玩偏好", "本次为“$current”。"),
            DialogChoice("default", "使用资料默认游玩偏好", "本次改为“$wanted”。")
        ),
        selected = if (keep) "keep" else "default",
        onSelect = { keep = it.key == "keep" }
    )
    if (!keep && partner != null) {
        DialogHeading("确认后的变化")
        DialogResultList(
            listOf(
                ResultRow(
                    OperationIcon.DISSOLVE_PAIR,
                    PrimaryText,
                    partner.displayId,
                    listOfNotNull(
                        ResultOutcome("解除与“${profile.nickname}”的固定组合"),
                        ResultOutcome("留在原位置，本次游玩偏好改为“允许他人加入”"),
                        managementRemainingPartnerOutcome(partner)?.let { ResultOutcome(it, AbsenceStatusColor) }
                    )
                )
            )
        )
    }
    DialogNote("这项选择不会修改玩家资料中的默认游玩偏好。", top = 10.dp)
    SheetActions(confirmText = "确认", onConfirm = { if (keep) onKeep() else onUseDefault() }, onCancel = onBack, cancelText = "返回")
}

/**
 * What the registration menu offers now, as the terminal's menu decides it: why its operations
 * are grey on a stopped machine, and the two panels.
 */
private class RegistrationRules(
    /** Empty while the machine is in use; otherwise the terminal's sentence. */
    val stoppedReason: String,
    val canMoveIn: Boolean,
    /** Null: 未到场 is not offered (a pending online registration); empty: it can be recorded. */
    val noShowReason: String?
) {
    /** Whether [step], chosen earlier, still applies; otherwise the sheet goes back to the menu. */
    fun allows(step: RegistrationStep, scope: ManagementQueueSheetScope, registration: ManagementRegistration): Boolean {
        val playing = registration.position == "PLAYING"
        val pending = registration.pendingCheckIn
        val running = scope.canEdit && stoppedReason.isEmpty()
        return when (step) {
            RegistrationStep.Menu, RegistrationStep.Log -> true
            RegistrationStep.Remove -> scope.canEdit
            RegistrationStep.TransferChoose -> scope.canEdit && !playing && !pending
            RegistrationStep.Rename, RegistrationStep.Preference -> running && !pending
            RegistrationStep.Claim, is RegistrationStep.ClaimConfirm -> running && !pending && registration.registrationType == "TEMPORARY"
            RegistrationStep.Postpone ->
                running && !playing && !pending && !managementPostponed(registration) && !registration.onlineRegistrationNotPlayed
            RegistrationStep.Withdraw -> running && playing
            RegistrationStep.MoveIntoPlaying -> running && canMoveIn
            RegistrationStep.NoShow -> noShowReason == ""
        }
    }
}

private fun registrationRules(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registration: ManagementRegistration,
    index: Int?
): RegistrationRules {
    val playing = index == null
    val stopped = if (machine.operational) "" else managementRegistrationStoppedReason(registration)
    val firstIndex = scope.firstWaitingIndex(machine)
    // The terminal's condition: one registration of the first waiting position, also of a pair
    // (the confirmation then says the fixed pair is released; maintainer 2026-12-21: “都按建议处理”).
    val canMoveIn = !playing && index == firstIndex && machine.capacity > 1 && machine.playing.size == 1 &&
        managementCanEnterPlaying(registration)
    // The terminal's order: stopped, then the registration's own state, then whether it is its turn.
    val noShowReason = if (registration.pendingCheckIn) null else when {
        !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
        stopped.isNotEmpty() -> stopped
        else -> managementNoShowUnavailableReason(listOf(registration)).ifEmpty {
            if (managementCanMarkNoShow(machine, registration)) "" else "现在还未轮到这名玩家游玩，不能记录为未到场。"
        }
    }
    return RegistrationRules(stopped, canMoveIn, noShowReason)
}

/** What 撤回至等待顺序 does to one registration of the playing position (the terminal's sentences). */
private fun withdrawDescription(machine: ManagementMachine, registration: ManagementRegistration): String {
    val label = managementPositionName(machine, null)
    return when {
        machine.playing.size < 2 -> "将这份登记撤回等待顺序，$label 会保持空缺。"
        registration.fixedPair -> "只撤回这份登记；确认后会解除固定组合，另一份登记继续留在$label。"
        else -> "只撤回这份登记；另一份登记会继续留在$label，双方游玩偏好保持不变。"
    }
}

/**
 * A registration's menu, drawn as the terminal's (RegistrationMenuMain; maintainer 2026-12-22: the
 * management app follows the terminal, slight differences allowed): the top with the nickname, a
 * bold line of its state and counts, who it plays with, its notes and the last few log entries;
 * the round buttons; what other players present do in the grey band; 取消.
 */
@Composable
private fun RegistrationMenu(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registration: ManagementRegistration,
    index: Int?,
    rules: RegistrationRules,
    bandOpen: androidx.compose.runtime.MutableState<String?>,
    onReorder: () -> Unit,
    onStep: (RegistrationStep) -> Unit
) {
    val context = LocalContext.current
    val playing = index == null
    val positionName = managementRegistrationPositionName(scope.overview, machine, registration)
    val subject = joinDetail(registration.displayId, positionName)
    // On a stopped machine only 移除登记 and 转至 stay (and the profile, the log), as in the
    // terminal's registration menu.
    val stopped = rules.stoppedReason
    val pendingCheckIn = registration.pendingCheckIn
    val profile = registration.profileId?.let { id -> scope.overview.profiles.firstOrNull { it.id == id } }
    val partner = managementFixedPartner(registration, machine.playing + machine.waiting)
    val group = partner != null

    // The last few entries of its log, read when the menu opens (the terminal has its log at hand).
    var logRows by remember(registration.registrationId) { mutableStateOf<List<MenuLogRow>>(emptyList()) }
    LaunchedEffect(registration.registrationId) {
        runCatching {
            scope.state.api().fetchLogs(scope.overview.queueId, before = null, limit = 50, registrationId = registration.registrationId)
        }.onSuccess { page ->
            // The rows its log page lists (an outcome goes with its entry), with the same titles.
            logRows = menuLogRows(managementLogRows(page.logs).map { it.entry.menuLogItem() })
        }
    }

    // The state first, in its colour, then the wait under it; skips and no-shows in their colours.
    val head = when {
        pendingCheckIn -> "待签到" to OnlineRegistrationStatusColor
        registration.deferredOnce -> "将暂缓一次" to AbsenceStatusColor
        registration.skipsOneTurn -> "将轮空一次" to AbsenceStatusColor
        registration.temporarilyAway -> "暂时离开" to AbsenceStatusColor
        else -> null
    }
    val stateLine = when {
        playing -> managementPlayedMinutes(machine, scope.nowMillis)?.takeIf { it > 0 }?.let { "已游玩 $it 分钟" } ?: "本轮刚刚开始"
        !machine.operational -> "机台恢复正常使用后重新估算"
        registration.temporarilyAway -> null
        else -> {
            // The wait of its position as the tab shows it (with the previews of a pair).
            val position = managementShownPositions(scope.overview, machine).firstOrNull { shown ->
                shown.registrations.any { it.registrationId == registration.registrationId }
            }
            formatPositionWaitEstimate(position?.estimatedWaitMinutes?.toLong(), position?.estimatedWaitUncertain == true)
        }
    }
    val counts = listOfNotNull(
        registration.temporaryAwaySkippedTurns.takeIf { it > 0 && !pendingCheckIn }?.let { "已轮空 $it 次" to AbsenceStatusColor },
        registration.noShowCount.takeIf { it > 0 }?.let { "未到场 $it 次" to NoShowStatusColor }
    )
    val headline = listOfNotNull(head ?: stateLine?.let { it to PrimaryText }) + counts
    val tone = when {
        pendingCheckIn -> DialogToneTeal
        registration.noShowCount > 0 && !managementPostponed(registration) -> DialogToneRed
        else -> null
    }

    SheetFullWidth {
        DialogTopArea(tone) {
            // The whole heading opens the player profile (›); the dashed nickname alone edits the
            // registration's nickname, as on the terminal (maintainer 2026-12-21).
            Row(
                // Not clipped to rounded corners, which would cut the first letter of the QQ line.
                Modifier.fillMaxWidth()
                    .then(
                        if (profile != null) {
                            Modifier.clickable {
                                scope.close()
                                scope.state.open(ManagementPage.Profile(profile.id))
                            }
                        } else {
                            Modifier
                        }
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                profile?.takeIf { !it.avatarUrl.isNullOrBlank() }?.let {
                    ManagementProfileAvatar(it, scope.state.endpoint, 56.dp, grey = false)
                    Spacer(Modifier.width(14.dp))
                }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val editable = scope.canEdit && !pendingCheckIn
                        Text(
                            registration.displayId,
                            color = PrimaryText,
                            fontSize = QueueTextSize.DialogTitle,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.weight(1f, fill = false).then(
                                if (editable) {
                                    Modifier.clickable {
                                        if (stopped.isEmpty()) onStep(RegistrationStep.Rename)
                                        else showDisabledActionReason(context, "修改登记昵称", stopped)
                                    }.dashedUnderline()
                                } else {
                                    Modifier
                                }
                            ).alignByBaseline()
                        )
                        GenderMark(profile?.gender, QueueTextSize.DialogTitle)
                    }
                    registration.qqNumber?.takeIf { it.isNotBlank() && registration.profileId != null }?.let { qq ->
                        Text("QQ：$qq", color = SecondaryText, fontSize = QueueTextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                }
                if (profile != null) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "查看玩家资料",
                        tint = TertiaryText.copy(alpha = .6f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            if (headline.isNotEmpty()) MenuHeadline(headline)
            stateLine?.takeIf { head != null }?.let { MenuSecondLine(it) }
            MenuSecondLine(
                managementPartnerTag(scope.overview, machine, registration)
                    ?: managementPreferenceLabel(registration.preference)
            )
            if (registration.noShowCount > 0) MenuNote(NO_SHOW_CLEARS_NOTE)
            // While the system may arrange it between the two machines: what holds it back, or the
            // move a preview announces (in blue), and where it is cancelled.
            managementPairedStatus(scope.overview, machine, registration, scope.nowMillis)?.let { MenuNote(it.annotated()) }
            // While it lets others pass: who passes it, now or next, or only that it is turned on.
            if (registration.allowsPassing && machine.capacity > 1 && (registration.fixedPair || registration.preference == "SOLO")) {
                MenuNote(
                    soloPassingStatusText(
                        managementPassingState(scope.overview, registration.registrationId),
                        fixedPair = registration.fixedPair
                    ).annotated()
                )
            }
            if (pendingCheckIn) {
                MenuNote(
                    buildAnnotatedString {
                        append(OnlineCheckInCopy.LIMIT)
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                            append(if (registration.temporaryAwaySkippedTurns > 0) OnlineCheckInCopy.TURN_AFTER_SKIP else OnlineCheckInCopy.TURN)
                        }
                    },
                    OnlineRegistrationStatusColor
                )
            }
            MenuLogBox(logRows, remember(logRows) { System.currentTimeMillis() }) { onStep(RegistrationStep.Log) }
            if (registration.registrationType == "TEMPORARY") {
                // What a temporary registration cannot do, and claiming it, as on the terminal.
                val claimReason = when {
                    !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
                    pendingCheckIn -> "这份线上登记尚未完成现场签到，签到后才能认领。"
                    else -> stopped
                }
                val shape = RoundedCornerShape(ControlRadius)
                Column(
                    Modifier.padding(top = 16.dp).fillMaxWidth().clip(shape).background(CardBackground)
                        .border(1.dp, Color(0xFFE1E1E6), shape)
                        .padding(start = 16.dp, end = 14.dp, top = 13.dp, bottom = 13.dp)
                ) {
                    Text("临时登记", color = PrimaryText, fontSize = QueueTextSize.Control, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        TEMPORARY_REGISTRATION_LIMITS,
                        color = SecondaryText,
                        fontSize = QueueTextSize.Caption,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                    // On a phone the button goes under the sentence, not beside it.
                    SecondaryButton(
                        "认领临时登记",
                        { onStep(RegistrationStep.Claim) },
                        Modifier.padding(top = 12.dp).fillMaxWidth().height(48.dp),
                        enabled = claimReason.isEmpty(),
                        disabledReason = claimReason
                    )
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(start = SheetSideMargin, end = SheetSideMargin, top = 18.dp)) {
            if (pendingCheckIn) {
                // 立即签到 first, twice as wide as 移除登记 (the terminal's 扫码签到 and 退出排队).
                val checkInReason = if (!scope.canEdit) MANAGEMENT_QUEUE_NO_EDIT_REASON else stopped
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(QueueSpacing.S)) {
                    MenuActionButton(
                        MenuAction(
                            "立即签到",
                            checkInReason,
                            {
                                scope.send(
                                    ManagementTerminalActionRequest(
                                        action = ManagementQueueAction.CHECK_IN,
                                        machine = machine,
                                        registrationIds = listOf(registration.registrationId),
                                        reason = "管理端立即签到"
                                    ),
                                    "立即签到",
                                    subject
                                )
                            },
                            enabled = checkInReason.isEmpty(),
                            accented = true,
                            accentColor = OnlineRegistrationStatusColor,
                            accentBackgroundColor = OnlineRegistrationStatusBackground,
                            icon = OperationIcon.CHECK_IN
                        ),
                        Modifier.weight(2f).fillMaxHeight()
                    )
                    MenuActionButton(
                        MenuAction(
                            "移除登记",
                            if (scope.canEdit) "" else MANAGEMENT_QUEUE_NO_EDIT_REASON,
                            { onStep(RegistrationStep.Remove) },
                            enabled = scope.canEdit,
                            destructive = true,
                            icon = OperationIcon.REMOVE_REGISTRATION
                        ),
                        Modifier.weight(1f).fillMaxHeight()
                    )
                }
            } else {
                MenuCircleRow(registrationMenuActions(scope, machine, registration, playing, positionName, subject, stopped, onStep)) { action ->
                    showDisabledActionReason(context, action.title, action.description)
                }
            }
        }
        // What other players present do: one cell to a row on a phone.
        val editReason = when {
            !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
            else -> stopped.ifEmpty { null }
        }
        // Waiting-order editing remains available on a stopped machine. The machine menu and the
        // existing reorder page already allow it, while the stop reason still applies to the
        // other queue operations in this registration menu.
        val reorderReason = if (scope.overview.capabilities.queueReorder) null else MANAGEMENT_QUEUE_NO_EDIT_REASON
        val canAdjustWaitingOrder = machine.waiting.size >= 2
        val noOrderAdjustmentDescription = "等待中的登记少于 2 份，不需要调整顺序。"
        val playingLabel = managementPositionName(machine, null)
        val correction = when {
            pendingCheckIn -> null
            rules.canMoveIn -> MenuBandCell(
                CORRECTION_SECTION_TITLE,
                "将这份登记补入至$playingLabel" +
                    (machine.playing.firstOrNull()?.let { "，与“${it.displayId}”共同游玩。" } ?: "。"),
                menuBandButton(MOVE_INTO_PLAYING_ACTION, OperationIcon.MOVE_INTO_PLAYING, { onStep(RegistrationStep.MoveIntoPlaying) }, editReason),
                icon = null,
                additionalDescription = "或者调整这份登记在等待顺序中的先后.".takeIf { canAdjustWaitingOrder },
                additionalButtons = if (canAdjustWaitingOrder) listOf(
                    BandButton(
                        "调整等待顺序",
                        onReorder,
                        kind = if (reorderReason == null) BandButtonKind.BLUE else BandButtonKind.DISABLED,
                        disabledReason = reorderReason
                    )
                ) else emptyList()
            )
            playing -> MenuBandCell(
                CORRECTION_SECTION_TITLE,
                withdrawDescription(machine, registration),
                menuBandButton("撤回至等待顺序", OperationIcon.RETURN_TO_WAITING, { onStep(RegistrationStep.Withdraw) }, editReason),
                icon = null
            )
            else -> MenuBandCell(
                CORRECTION_SECTION_TITLE,
                if (canAdjustWaitingOrder) "调整这份登记在等待顺序中的先后。" else noOrderAdjustmentDescription,
                if (canAdjustWaitingOrder) BandButton(
                    "调整等待顺序",
                    onReorder,
                    kind = if (reorderReason == null) BandButtonKind.BLUE else BandButtonKind.DISABLED,
                    disabledReason = reorderReason
                ) else null,
                icon = null
            )
        }
        val noShow = rules.noShowReason?.let { reason ->
            val who = if (group) "这组玩家" else "这名玩家"
            MenuBandCell(
                NO_SHOW_SECTION_TITLE,
                reason.ifEmpty {
                    "由现场其他玩家记录未到场，并处理这份登记。" +
                        (partner?.let { "这份登记与“${it.displayId}”是固定组合，两份登记会一起处理。" } ?: "")
                },
                menuBandButton("${who}未到场", OperationIcon.NO_SHOW, { onStep(RegistrationStep.NoShow) }, reason.ifEmpty { null })
            )
        }
        // On a phone every cell folds to its title (maintainer 2026-12-22).
        MenuBand(listOfNotNull(noShow, correction).map { listOf(it) }, foldable = true, openState = bandOpen)
        Column(Modifier.padding(start = SheetSideMargin, end = SheetSideMargin, top = 13.dp)) {
            CancelAction("取消", scope::close)
        }
    }
}

/** The round buttons of a registration's menu: only what applies; grey ones say why. */
private fun registrationMenuActions(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registration: ManagementRegistration,
    playing: Boolean,
    positionName: String,
    subject: String,
    stopped: String,
    onStep: (RegistrationStep) -> Unit
): List<MenuAction> {
    val others = scope.otherMachines(machine)
    return buildList {
        if (machine.capacity > 1 || machine.pairedMachineId != null) {
            val reason = when {
                !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
                stopped.isNotEmpty() -> stopped
                // Its boxes start from the overview, which does not show a change still with
                // the terminal (such as 允许后方的登记越过 from the position menu).
                scope.state.isPending(registration.registrationId) -> MANAGEMENT_QUEUE_WAITING_REASON
                else -> ""
            }
            add(
                MenuAction(
                    title = "更改游玩偏好",
                    description = reason,
                    onClick = { onStep(RegistrationStep.Preference) },
                    enabled = reason.isEmpty(),
                    icon = OperationIcon.CHANGE_PREFERENCE
                )
            )
        }
        if (others.isNotEmpty() && !playing) {
            val reason = when {
                !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
                others.size == 1 -> managementTransferTargetReason(others[0], listOf(registration))
                others.none { managementTransferTargetReason(it, listOf(registration)).isEmpty() } -> "其他机台当前都不能接收这份登记。"
                else -> ""
            }
            add(
                MenuAction(
                    title = managementTransferLabel(others),
                    description = reason,
                    onClick = {
                        onStep(RegistrationStep.TransferChoose)
                    },
                    enabled = reason.isEmpty(),
                    icon = OperationIcon.TRANSFER
                )
            )
        }
        if (!playing) {
            val cancel = when {
                registration.deferredOnce -> Triple("取消暂缓一次", ManagementQueueAction.CANCEL_DEFER_ONE_ROUND, "管理端取消暂缓一次")
                registration.skipsOneTurn -> Triple("取消轮空一次", ManagementQueueAction.CANCEL_SKIP_ONE_TURN, "管理端取消轮空一次")
                registration.temporarilyAway -> Triple("取消暂时离开", ManagementQueueAction.CANCEL_TEMPORARY_LEAVE, "管理端取消暂时离开")
                else -> null
            }
            if (cancel != null) {
                val (title, action, reasonText) = cancel
                val reason = if (!scope.canEdit) MANAGEMENT_QUEUE_NO_EDIT_REASON else stopped
                add(
                    MenuAction(
                        title = title,
                        description = reason,
                        onClick = {
                            scope.send(
                                ManagementTerminalActionRequest(
                                    action = action,
                                    machine = machine,
                                    registrationIds = listOf(registration.registrationId),
                                    reason = reasonText
                                ),
                                title,
                                subject
                            )
                        },
                        enabled = reason.isEmpty(),
                        icon = OperationIcon.POSTPONE
                    )
                )
            } else {
                val reason = when {
                    !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
                    stopped.isNotEmpty() -> stopped
                    registration.onlineRegistrationNotPlayed -> ONLINE_REGISTRATION_POSTPONE_REASON
                    else -> ""
                }
                add(
                    MenuAction(
                        title = "延后游玩",
                        description = reason,
                        onClick = { onStep(RegistrationStep.Postpone) },
                        enabled = reason.isEmpty(),
                        icon = OperationIcon.POSTPONE
                    )
                )
            }
        }
        add(
            MenuAction(
                title = "移除登记",
                description = if (scope.canEdit) "" else MANAGEMENT_QUEUE_NO_EDIT_REASON,
                onClick = { onStep(RegistrationStep.Remove) },
                destructive = true,
                enabled = scope.canEdit,
                icon = OperationIcon.REMOVE_REGISTRATION
            )
        )
    }
}

/** An entry of the server's log as a menu row shows it (MenuParts.kt in ui-common), titled as its log page. */
internal fun ManagementLogEntry.menuLogItem(): MenuLogItem = MenuLogItem(
    title = title,
    clock = if (occurredAtMillis > 0L) auditLogClockText(occurredAtMillis, MANAGEMENT_VENUE_ZONE) else "",
    icon = managementLogIcon(this),
    timestampMillis = occurredAtMillis.takeIf { it > 0L }
)

/** 修改登记昵称, as the player app's (A6), sent as RENAME_REGISTRATION. */
@Composable
private fun RenameContent(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registration: ManagementRegistration,
    positionName: String,
    onBack: () -> Unit
) {
    var text by remember(registration.registrationId) { mutableStateOf(registration.displayId) }
    var error by remember(registration.registrationId) { mutableStateOf("") }
    val taken = scope.nameTaken(text, registration.registrationId)
    // As the terminal's: the lead only says what is not obvious; the field says what a good name is.
    SheetTitle("修改登记昵称")
    if (registration.profileId != null) SheetText("只修改这份登记显示的昵称，不会修改玩家资料。")
    SheetTopLine()
    SectionLabel("昵称")
    InputField(
        value = text,
        onValueChange = {
            text = managementLimitCodePoints(it.filterNot(Char::isISOControl), MANAGEMENT_REGISTRATION_NAME_LIMIT)
            error = ""
        },
        placeholder = "例如：Rin",
        error = error.isNotEmpty() || taken,
        autoFocus = true
    )
    FieldHelp(error.ifEmpty { if (taken) "这个昵称已有一份有效登记。" else "请使用现场玩家能够认出的昵称。" }, error = error.isNotEmpty() || taken)
    val name = text.trim()
    SheetActions(
        confirmText = "确认",
        onConfirm = {
            if (name == registration.displayId) {
                scope.close()
            } else if (name.isNotEmpty() && !taken) {
                scope.send(
                    ManagementTerminalActionRequest(
                        action = ManagementQueueAction.RENAME_REGISTRATION,
                        machine = machine,
                        registrationIds = listOf(registration.registrationId),
                        displayId = name,
                        reason = "管理端修改登记昵称"
                    ),
                    "修改登记昵称",
                    // The banners name the registration as it is called once renamed.
                    joinDetail(name, positionName)
                )
            }
        },
        onCancel = onBack,
        // As the terminal's: grey while empty or taken, with the reason when tapped.
        enabled = name.isNotEmpty() && !taken,
        disabledReason = if (name.isEmpty()) "请先填写新的登记昵称。" else "这个昵称已有一份有效登记。"
    )
}

/** A registration's name: at most 18 characters, as on the terminal and the player app. */
internal const val MANAGEMENT_REGISTRATION_NAME_LIMIT = 18

// Shared pieces of the sheets ----------------------------------------------------------------------

/** 转至 右侧·机台 B when there is one other machine, otherwise 转至其他机台. */
internal fun managementTransferLabel(others: List<ManagementMachine>): String =
    if (others.size == 1) "转至 ${others[0].name}" else "转至其他机台"

/** Why [target] cannot take [registrations], or an empty string (the player app's sentences). */
internal fun managementTransferTargetReason(target: ManagementMachine, registrations: List<ManagementRegistration>): String = when {
    !target.operational -> "${target.name} 已停止使用，暂不能转入。"
    target.capacity == 1 && registrations.any { it.fixedPair } -> "${target.name} 仅能容纳一人游玩，请先解除固定组合再转入。"
    target.registrationCount + registrations.size > 20 && registrations.size > 1 ->
        "${target.name} 的登记将超过 20 份，暂不能转入。"
    target.registrationCount + registrations.size > 20 -> "${target.name} 的登记将超过 20 份，暂不能转入。"
    else -> ""
}

/** The pencil at the top right of a sheet. */
@Composable
internal fun ManagementQueuePencil(onClick: () -> Unit) {
    // As the mockup has it: the pen makes the title's line no taller, and its right edge is on the
    // content's edge. Its round 44-dp touch area stays, reaching past both (compared 2026-12-13).
    Box(
        Modifier.height(0.dp).wrapContentHeight(unbounded = true).offset(x = 11.5.dp)
            .size(44.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(ManagementQueuePencilIcon, contentDescription = null, tint = SystemBlue, modifier = Modifier.size(21.dp))
    }
}

/** A grey panel with its one button (ui-common's [com.abcccc.maimaiqueue.phone.QueuePanel], shared with the player app). */
@Composable
internal fun ManagementQueuePanel(
    title: String?,
    description: String?,
    top: Dp = 12.dp,
    button: @Composable () -> Unit
) = com.abcccc.maimaiqueue.phone.QueuePanel(title, description, top, button)

/** A white button of a panel; a grey one stays tappable so that it can say why. */
@Composable
internal fun ManagementQueuePanelButton(
    text: String,
    icon: OperationIcon?,
    danger: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) = com.abcccc.maimaiqueue.phone.QueuePanelButton(text, icon, danger, enabled, onClick)

/**
 * 移除这份登记？ / 移除这组登记？ as the terminal's (RemoveWithOperatorConfirmation with another
 * player chosen: the management app names no operator): the reminder, the way to record a no-show
 * right under it, and what happens to a fixed partner, which stays.
 */
@Composable
internal fun ManagementRemoveContent(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registrations: List<ManagementRegistration>,
    group: Boolean,
    fixedPartner: ManagementRegistration?,
    noShowRegistrations: List<ManagementRegistration>,
    bannerSubject: String,
    onNoShow: () -> Unit,
    onCancel: () -> Unit
) {
    val single = registrations.singleOrNull().takeIf { !group }
    SheetTitle(if (group) "移除这组登记？" else "移除这份登记？", OperationIcon.REMOVE_REGISTRATION)
    SheetText(
        if (single != null) "确认后将移除“${single.displayId}”的登记。玩家如需继续游玩，须重新加入排队。"
        else "确认后将同时移除这个位置中的 ${registrations.size} 份登记。玩家如需继续游玩，须重新加入排队。"
    )
    SheetTopLine()
    val noShowGroup = noShowRegistrations.size > 1
    DialogWarning(removalReminder(group = noShowGroup))
    val noShowTitle = if (noShowGroup) "这组玩家未到场" else "这名玩家未到场"
    val reason = managementRemovalNoShowReason(machine, noShowRegistrations)
    SheetFullWidth {
        MenuBand(
            listOf(
                listOf(
                    MenuBandCell(
                        NO_SHOW_SECTION_TITLE,
                        reason.ifEmpty { removalNoShowExplanation(noShowGroup) },
                        menuBandButton(noShowTitle, OperationIcon.NO_SHOW, onNoShow, reason.ifEmpty { null })
                    )
                )
            ),
            top = 12.dp,
            foldable = true
        )
    }
    if (single != null && fixedPartner != null) {
        DialogHeading("确认后的变化")
        DialogResultList(
            listOf(
                ResultRow(OperationIcon.REMOVE_REGISTRATION, Destructive, single.displayId, listOf(ResultOutcome("从队列中移除", Destructive))),
                ResultRow(
                    OperationIcon.DISSOLVE_PAIR,
                    PrimaryText,
                    fixedPartner.displayId,
                    listOfNotNull(
                        ResultOutcome("解除与“${single.displayId}”的固定组合"),
                        ResultOutcome("留在原位置，本次游玩偏好改为“允许他人加入”"),
                        managementRemainingPartnerOutcome(fixedPartner)?.let { ResultOutcome(it, AbsenceStatusColor) }
                    )
                )
            )
        )
    }
    SheetActions(
        confirmText = "确认",
        onConfirm = {
            scope.send(
                ManagementTerminalActionRequest(
                    action = ManagementQueueAction.REMOVE_REGISTRATIONS,
                    machine = machine,
                    registrationIds = registrations.map { it.registrationId },
                    reason = if (group) "管理端移除队列位置" else "管理端移除登记"
                ),
                if (group) "移除这组登记" else "移除登记",
                bannerSubject
            )
        },
        onCancel = onCancel,
        danger = true,
        icon = OperationIcon.REMOVE_REGISTRATION
    )
}

/** What stays with a fixed partner once the pair is dissolved, as the terminal's result row says it. */
internal fun managementRemainingPartnerOutcome(partner: ManagementRegistration): String? = when {
    partner.deferredOnce -> "仍将暂缓一次，下一次轮到后自动解除"
    partner.skipsOneTurn -> "仍将轮空一次，下一次轮到时移至队尾"
    partner.temporarilyAway -> "仍为暂时离开，保留此前的轮空次数和共同轮空的次数，返回后需要手动取消"
    else -> null
}

/** A row of a choice in a sheet: name, a line under it, the chevron; a grey one is not tappable. */
@Composable
internal fun ManagementQueueChoiceRow(
    title: String,
    description: String?,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        // The mockup's .lr: 64 high, the 15 title in semibold, the 13 line under it.
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 14.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) PrimaryText else TertiaryText, fontSize = QueueTextSize.Control, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
            if (!description.isNullOrEmpty()) {
                Text(
                    description,
                    color = if (enabled) SecondaryText else TertiaryText,
                    fontSize = QueueTextSize.Caption,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        if (enabled) RowChevron(18.dp)
    }
}

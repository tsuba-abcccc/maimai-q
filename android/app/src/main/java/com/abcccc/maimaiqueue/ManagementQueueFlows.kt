package com.abcccc.maimaiqueue

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import com.abcccc.maimaiqueue.phone.registrationLogTitle
import com.abcccc.maimaiqueue.phone.SheetTopLine
import com.abcccc.maimaiqueue.phone.SheetActions
import com.abcccc.maimaiqueue.phone.SheetFullWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import com.abcccc.maimaiqueue.phone.LogDayHeading
import com.abcccc.maimaiqueue.phone.LogListRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.InputField
import com.abcccc.maimaiqueue.phone.NoticeBox
import com.abcccc.maimaiqueue.phone.NoticeTone
import com.abcccc.maimaiqueue.phone.PageNote
import com.abcccc.maimaiqueue.phone.RadioRow
import com.abcccc.maimaiqueue.phone.RowChevron
import com.abcccc.maimaiqueue.phone.RowDivider
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SheetNotice
import com.abcccc.maimaiqueue.phone.SheetPrimary
import com.abcccc.maimaiqueue.phone.SheetText
import com.abcccc.maimaiqueue.phone.SheetTextButton
import com.abcccc.maimaiqueue.phone.SheetTitle
import com.abcccc.maimaiqueue.phone.TextLink
import com.abcccc.maimaiqueue.phone.TickRow
import kotlinx.coroutines.delay
import kotlin.coroutines.cancellation.CancellationException

// The steps the sheets of 排队登记 share: choosing a profile, a registration's log, 延后游玩,
// 更改游玩偏好, 转至 and 未到场, each with its confirmation. The sentences are those of the
// player app (player-client QueueActions, which the management app does not depend on) and of
// the terminal, with the player's nickname in place of 本人.

/** The profiles without a registration, searchable; [onPick] gets the one tapped. */
@Composable
internal fun ManagementQueueProfileChooser(scope: ManagementQueueSheetScope, onPick: (ManagementProfile) -> Unit) {
    var query by remember { mutableStateOf("") }
    val registered = scope.allRegistrations.mapNotNull { it.profileId }.toSet()
    val normalized = query.trim().lowercase()
    val available = scope.overview.profiles.filter { it.id !in registered }.sortedByDescending { it.updatedAtMillis }
    val shown = available.filter { profile ->
        normalized.isEmpty() || listOfNotNull(profile.nickname, profile.publicPlayerId, profile.qqNumber).any { it.lowercase().contains(normalized) }
    }
    Spacer(Modifier.padding(top = 6.dp))
    InputField(value = query, onValueChange = { query = it }, placeholder = "搜索昵称、QQ 号或玩家编号")
    when {
        scope.overview.profiles.isEmpty() -> PageNote("还没有玩家资料", centred = true, top = 18.dp)
        available.isEmpty() -> PageNote("玩家资料库中的玩家都已经有一份有效登记。", centred = true, top = 18.dp)
        shown.isEmpty() -> {
            PageNote("没有符合搜索条件的玩家", centred = true, top = 18.dp)
            PageNote("请尝试其他昵称、QQ 号或玩家编号。", centred = true, top = 4.dp)
        }
        else -> RowGroup(top = 12.dp) {
            shown.forEachIndexed { index, profile ->
                if (index > 0) RowDivider()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { onPick(profile) }
                        .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(profile.nickname, color = PrimaryText, fontSize = QueueTextSize.Control, fontWeight = FontWeight.Medium, lineHeight = 21.sp, modifier = Modifier.alignByBaseline())
                            GenderMark(profile.gender, QueueTextSize.Control)
                        }
                        Text(
                            joinDetail(
                                profile.publicPlayerId?.let { "玩家编号 $it" }.orEmpty(),
                                "默认游玩偏好：${managementPreferenceLabel(profile.defaultPreference)}"
                            ),
                            color = SecondaryText,
                            fontSize = QueueTextSize.Caption,
                            lineHeight = 17.sp
                        )
                    }
                    RowChevron(18.dp)
                }
            }
        }
    }
}

// 查看日志 -------------------------------------------------------------------------------------------

/**
 * A registration's log: the server filters the venue's log by registration_id; 查看更早的日志
 * reads the next page from nextCursor.
 */
@Composable
internal fun ManagementRegistrationLog(scope: ManagementQueueSheetScope, registration: ManagementRegistration, onBack: () -> Unit) {
    var logs by remember(registration.registrationId) { mutableStateOf<List<ManagementLogEntry>>(emptyList()) }
    var loading by remember(registration.registrationId) { mutableStateOf(true) }
    var failed by remember(registration.registrationId) { mutableStateOf(false) }
    var cursor by remember(registration.registrationId) { mutableStateOf<Long?>(null) }
    var exhausted by remember(registration.registrationId) { mutableStateOf(false) }
    var attempt by remember(registration.registrationId) { mutableIntStateOf(0) }
    LaunchedEffect(registration.registrationId, attempt) {
        loading = true
        failed = false
        runCatching {
            scope.state.api().fetchLogs(
                scope.overview.queueId,
                before = cursor,
                limit = 50,
                registrationId = registration.registrationId
            )
        }.onSuccess { page ->
            logs = logs + page.logs
            cursor = page.nextCursor
            exhausted = page.nextCursor == null
        }.onFailure { failed = true }
        loading = false
    }
    // An entry opened from the list (each row opens, plan 九); 返回 goes back to the list.
    var opened by remember(registration.registrationId) { mutableStateOf<ManagementLogEntry?>(null) }
    opened?.let { entry ->
        ManagementLogEntryBody(scope.state, entry) { profileId ->
            scope.close()
            scope.state.open(ManagementPage.Profile(profileId))
        }
        SheetTextButton("返回") { opened = null }
        return
    }
    SheetTitle(registrationLogTitle(registration.displayId), OperationIcon.LOG)
    SheetTopLine()
    when {
        loading && logs.isEmpty() -> PageNote("正在读取日志", centred = true, top = 18.dp)
        failed && logs.isEmpty() -> {
            PageNote("暂时无法读取日志，请稍后重试。", centred = true, top = 18.dp)
            TextLink("重新读取") { attempt += 1 }
        }
        logs.isEmpty() -> PageNote("这份登记还没有日志", centred = true, top = 18.dp)
        else -> {
            // Usually one day, without a heading; a log that runs over midnight is cut into days.
            val now = remember(logs) { System.currentTimeMillis() }
            val days = managementLogRows(logs).groupBy { auditLogDayLabel(it.entry.occurredAtMillis, now, MANAGEMENT_VENUE_ZONE) }.toList()
            days.forEachIndexed { dayIndex, (day, rows) ->
                if (days.size > 1) LogDayHeading(day, top = if (dayIndex == 0) 12.dp else 14.dp)
                Column(
                    Modifier.padding(top = if (days.size > 1) 8.dp else 12.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp)).border(1.dp, Separator, RoundedCornerShape(12.dp))
                ) {
                    rows.forEachIndexed { index, row ->
                        LogListRow(managementLogRowContent(row), divider = index > 0) { opened = row.entry }
                    }
                }
            }
        }
    }
    if (!exhausted && !(failed && logs.isEmpty()) && !(loading && logs.isEmpty())) {
        TextLink(if (loading) "正在读取" else "查看更早的日志") { if (!loading) attempt += 1 }
    }
    SheetTextButton("返回", onBack)
}

// 延后游玩 -------------------------------------------------------------------------------------------

/**
 * 延后游玩 on one page, as the terminal's (QueueAbsenceDialog, in one column on a phone): the three
 * ways as a single choice, what will happen as a result list, 取消 beside 确认.
 */
@Composable
internal fun ManagementPostponeChoices(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registration: ManagementRegistration,
    bannerSubject: String,
    onBack: () -> Unit
) {
    val policy = scope.overview.terminalPolicy
    val partner = managementFixedPartner(registration, scope.allRegistrations)
    val deferReason = when {
        !policy.allowDeferOneRound -> "系统规则不允许暂缓一次。"
        // As the engine: a fixed pair defers together, so either one's earlier deferral counts.
        managementDeferOneRoundUsed(listOf(registration), scope.allRegistrations) -> DEFER_ONE_ROUND_USED_REASON
        else -> null
    }
    val leaveReason = "系统规则不允许暂时离开。".takeUnless { policy.allowTemporaryLeave }
    var choice by remember(registration.registrationId) { mutableStateOf<ManagementQueueAction?>(null) }
    val subject = partner?.let { "“${registration.displayId}”和“${it.displayId}”" } ?: "“${registration.displayId}”"
    val names = listOfNotNull(registration.displayId, partner?.displayId).joinToString("、")
    val skipped = registration.temporaryAwaySkippedTurns
    SheetTitle("延后游玩", OperationIcon.POSTPONE)
    SheetText((if (partner != null) "${subject}是固定组合，两份登记会一起处理。" else "") + "暂不能游玩时，请选择延后方式。")
    SheetTopLine()
    Spacer(Modifier.height(12.dp))
    DialogHeading("延后方式", first = true)
    DialogChoiceList(
        listOf(
            DialogChoice(
                ManagementQueueAction.DEFER_ONE_ROUND.name,
                "暂缓一次",
                deferReason ?: "仍在现场，只是这一次轮到时还没有准备好。",
                enabled = deferReason == null,
                disabledReason = deferReason
            ),
            DialogChoice(ManagementQueueAction.SKIP_ONE_TURN.name, "轮空一次", "需要延后游玩，预计能在再次轮到前返回。"),
            DialogChoice(
                ManagementQueueAction.TEMPORARILY_LEAVE.name,
                "暂时离开",
                leaveReason ?: "需要离开现场一段时间。",
                enabled = leaveReason == null,
                disabledReason = leaveReason
            )
        ),
        choice?.name,
        onSelect = { choice = ManagementQueueAction.valueOf(it.key) }
    )
    val selected = choice
    var note: String? = null
    if (selected != null) {
        val skippedOutcome = ResultOutcome("已轮空 $skipped 次", AbsenceStatusColor)
            .takeIf { skipped > 0 && selected != ManagementQueueAction.DEFER_ONE_ROUND }
        val outcomes = when (selected) {
            ManagementQueueAction.DEFER_ONE_ROUND -> listOf("跳过这一次进入游玩位置的机会，等待顺序不变", "跳过一次后自动解除")
            // Few skip three times in a row, so the limit is only stressed once it is near.
            ManagementQueueAction.SKIP_ONE_TURN -> when {
                skipped >= 3 -> listOf("下一次轮到时自动移除，不会移至队尾", "轮到之前可以取消")
                skipped == 2 -> listOf("轮到时移至队尾，计第 3 次轮空", "移至队尾后自动解除；轮到之前可以取消")
                else -> listOf("轮到时移至队尾，计一次轮空", "移至队尾后自动解除；轮到之前可以取消")
            }
            else -> listOf(
                if (skipped >= 3) "下一次轮到时仍未取消，自动移除" else "每次轮到时移至队尾，计一次轮空",
                "离开期间不参与游玩组合"
            )
        }
        note = when (selected) {
            ManagementQueueAction.DEFER_ONE_ROUND -> null
            ManagementQueueAction.SKIP_ONE_TURN ->
                (if (skipped == 2) "此后再轮到时，如果仍设置了轮空一次或暂时离开，登记会自动移除。" else "") +
                    "轮空一次和暂时离开期间的轮空次数合并计算，游玩一轮后清零。"
            else -> "返回后，请手动取消暂时离开。" +
                (if (skipped < 3) "累计轮空 3 次后，再次轮到时仍未取消，登记会自动移除。" else "") +
                "轮空一次和暂时离开期间的轮空次数合并计算，游玩一轮后清零。"
        }
        val removedAtLimit = skipped >= 3 && selected != ManagementQueueAction.DEFER_ONE_ROUND
        DialogHeading("确认后的变化")
        DialogResultList(
            listOf(
                ResultRow(
                    OperationIcon.POSTPONE,
                    AbsenceStatusColor,
                    names,
                    listOfNotNull(skippedOutcome) + outcomes.mapIndexed { index, text ->
                        ResultOutcome(text, if (index == 0 && removedAtLimit) Destructive else SecondaryText)
                    }
                )
            )
        )
        note?.let { DialogNote(it) }
    }
    SheetActions(
        confirmText = "确认",
        onConfirm = {
            val action = selected ?: return@SheetActions
            val (operation, reason) = when (action) {
                ManagementQueueAction.DEFER_ONE_ROUND -> "暂缓一次" to "管理端暂缓一次"
                ManagementQueueAction.SKIP_ONE_TURN -> "轮空一次" to "管理端设置轮空一次"
                else -> "暂时离开" to "管理端设置暂时离开"
            }
            scope.send(
                ManagementTerminalActionRequest(
                    action = action,
                    machine = machine,
                    registrationIds = listOf(registration.registrationId),
                    reason = reason
                ),
                operation,
                bannerSubject
            )
        },
        onCancel = onBack,
        enabled = selected != null,
        disabledReason = "请先选择延后方式。",
        icon = OperationIcon.POSTPONE
    )
}

/**
 * Whether 暂缓一次 was used by [registrations] or their fixed partners among [all] and they have
 * not played since: the engine refuses another (DEFER_ONE_ROUND_ALREADY_USED over fixedGroupKeys).
 */
internal fun managementDeferOneRoundUsed(registrations: List<ManagementRegistration>, all: List<ManagementRegistration>): Boolean =
    registrations.any { registration ->
        registration.deferOneRoundUsed || managementFixedPartner(registration, all)?.deferOneRoundUsed == true
    }

// 更改游玩偏好 ---------------------------------------------------------------------------------------

/**
 * 更改游玩偏好 as the terminal's (RegistrationActionMode.PREFERENCE; plan doc: 点按即生效): the two
 * play preferences as radio rows applied on tap, 单人游玩's tick box inside its row, the tick box
 * for the two machines, then 与朋友共同游玩 under 其他方式. A tap sends at once: a new preference or
 * the box for the two machines closes the sheet with the banner; the passing box stays and shows
 * its new state once the terminal has it, as in the position menu. A member of a fixed pair is
 * asked first, as on the terminal: the choice releases the pair.
 */
@Composable
internal fun ManagementPreferenceContent(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registration: ManagementRegistration,
    bannerSubject: String,
    onBack: () -> Unit
) {
    var sent by remember(registration.registrationId) { mutableStateOf(false) }
    // The preference a member of a fixed pair chose: the pair is released only after the question
    // the position menu asks (the terminal's fixedPairPreferenceChange).
    var releasingFor by remember(registration.registrationId) { mutableStateOf<String?>(null) }
    val pairedName = scope.pairedMachineName(machine)
    val playing = registration.position == "PLAYING"
    val capabilities = scope.overview.capabilities
    val partner = managementFixedPartner(registration, scope.allRegistrations)
    val isPair = registration.fixedPair && partner != null
    val pairMembers = listOfNotNull(registration, partner.takeIf { isPair })
    val ids = pairMembers.map { it.registrationId }.toSet()
    val waiting = scope.state.pending.any { operation -> operation.keys.any { it in ids } }
    // Offered where the terminal carries out SET_ALLOWS_PASSING, on a machine for two (the terminal
    // refuses it on a machine for one): 单人游玩's own box, or the fixed pair's.
    val passingOffered = capabilities.allowsPassingEdit && machine.capacity == 2 && !isPair
    val pairPassingOffered = capabilities.fixedPairPassingEdit && machine.capacity == 2 && isPair
    val solo = !isPair && registration.preference == "SOLO"
    val open = !isPair && registration.preference == "OPEN_TO_JOIN"
    val waitingReason = MANAGEMENT_QUEUE_WAITING_REASON.takeIf { waiting }

    fun sendChain(steps: List<ManagementChainStep>) {
        if (sent || steps.isEmpty()) return
        sent = true
        scope.close()
        scope.state.sendManagementChain("更改游玩偏好", bannerSubject, ids + machine.id, steps, success = managementChainSuccess(steps))
    }

    fun choose(preference: String) {
        if (!isPair && registration.preference == preference) return
        val id = registration.registrationId
        sendChain(
            listOf(
                managementTerminalStep(
                    ManagementTerminalActionRequest(
                        action = ManagementQueueAction.CHANGE_PREFERENCE,
                        machine = machine,
                        registrationIds = listOf(id),
                        preference = preference,
                        reason = "管理端更改本次游玩偏好"
                    ),
                    change = "本次游玩偏好改为“${managementPreferenceLabel(preference)}”",
                    shows = { _, now -> managementRegistrationShows(now, id) { it.preference == preference && !it.fixedPair } }
                )
            )
        )
    }

    /** The passing box of [members], as the position menu draws it. */
    fun passingOption(members: List<ManagementRegistration>, fixedPair: Boolean): SoloPassingOption {
        val actual = members.all { it.allowsPassing }
        val requested = scope.state.requestedTicks
        val first = members.first().registrationId
        val checked = managementShownTick(actual, requested[first], requested.pending(first, scope.state.pending), scope.nowMillis)
        return SoloPassingOption(
            checked = checked,
            onToggle = { scope.state.sendAllowsPassing(machine.id, members, !checked, bannerSubject) },
            enabled = waitingReason == null,
            disabledReason = waitingReason,
            fixedPair = fixedPair,
            onShowDetails = { scope.explain(PASSING_DETAILS_TITLE, passingDetails(fixedPair).joinToString("\n\n"), null) }
        )
    }

    val releasing = releasingFor
    if (releasing != null && isPair) {
        ManagementReleaseFixedPairContent(
            registrations = pairMembers,
            chosenPreference = releasing,
            playing = playing,
            onConfirm = { choose(releasing) },
            onCancel = { releasingFor = null },
            disabledReason = waitingReason
        )
        return
    }
    val tapped = { preference: String -> if (isPair) releasingFor = preference else choose(preference) }

    SheetTitle("更改游玩偏好", OperationIcon.CHANGE_PREFERENCE)
    // In the playing position nothing changes this round, which can surprise the player. A temporary
    // registration that waits has nothing to be told (2026-12-27).
    when {
        playing && registration.profileId != null -> "新的选择只用于本次排队，本轮游玩结束后生效。"
        playing -> "新的选择在本轮游玩结束后生效。"
        registration.profileId != null -> "新的选择只用于本次排队。"
        else -> null
    }?.let { SheetText(it) }
    if (isPair) SheetText("改为单人游玩或允许他人加入时，双方的固定组合会同时解除。${fixedPairRetention(registration)}")
    SheetTopLine()
    Spacer(Modifier.height(12.dp))
    if (machine.capacity > 1) {
        FlowSectionLabel("本次游玩偏好", top = 0.dp)
        Spacer(Modifier.height(10.dp))
        FlowListGroup {
            val passing = passingOption(listOf(registration), fixedPair = false).takeIf { solo && passingOffered }
            FlowListRow(
                title = "单人游玩",
                description = "这份登记将独自占用一个等待位置。",
                onClick = { tapped("SOLO") },
                leading = { DialogRadio(solo) },
                selected = solo,
                enabled = waitingReason == null,
                disabledReason = waitingReason,
                continuesBelow = passing != null
            )
            passing?.let { SoloPassingChoice(it, nested = true) }
            FlowListRow(
                title = "允许他人加入",
                description = "与其他允许他人加入的登记组成共同游玩，通常可以缩短等待时间；每轮最多两人。",
                onClick = { tapped("OPEN_TO_JOIN") },
                leading = { DialogRadio(open) },
                dividerInset = FlowTextDividerInset,
                selected = open,
                enabled = waitingReason == null,
                disabledReason = waitingReason
            )
        }
    } else {
        SheetText("当前机台仅能容纳一人游玩，这份登记使用“单人游玩”。")
    }
    // The tick box belongs to the play preference of this one registration.
    if (pairedName != null) {
        val current = registration.alsoQueuesAtPairedMachine
        val reason = when {
            current -> null
            isPair -> PAIRED_MACHINE_ARRANGEMENT_FIXED_PAIR_REASON
            registration.profileId == null -> "临时登记关联玩家资料后，才能选择这一项。"
            else -> null
        } ?: waitingReason
        // The only group on a machine for one player: no heading there.
        if (machine.capacity > 1) FlowSectionLabel("机台")
        Spacer(Modifier.height(if (machine.capacity > 1) 10.dp else QueueSpacing.M))
        FlowPairedMachineChoice(
            PairedMachineQueueJoinOption(
                machineLabel = machine.name,
                pairedMachineLabel = pairedName,
                checked = current,
                onToggle = {
                    val id = registration.registrationId
                    val wants = !current
                    // A machine name is set off by spaces (the player app's preferenceChangeText).
                    val machines = "当前机台和 $pairedName "
                    sendChain(
                        listOf(
                            managementTerminalStep(
                                ManagementTerminalActionRequest(
                                    action = ManagementQueueAction.SET_PAIRED_MACHINE_QUEUEING,
                                    machine = machine,
                                    registrationIds = listOf(id),
                                    alsoQueuesAtPairedMachine = wants,
                                    reason = if (wants) "管理端允许系统在两台机台之间安排" else "管理端取消系统在两台机台之间安排"
                                ),
                                change = if (wants) "允许系统在${machines}之间安排登记" else "不再允许系统在${machines}之间安排登记",
                                shows = { _, now -> managementRegistrationShows(now, id) { it.alsoQueuesAtPairedMachine == wants } }
                            )
                        )
                    )
                },
                onShowDetails = {
                    val paragraphs = pairedMachineArrangementDetails(pairedName)
                    scope.explain(
                        PAIRED_MACHINE_ARRANGEMENT_DETAILS_TITLE,
                        paragraphs.joinToString("\n\n") { p -> (listOf(p.text) + p.items.map { "· $it" }).joinToString("\n") },
                        null
                    )
                },
                startsAfterNextRound = !current && !playing,
                disabledReason = reason
            )
        )
    }
    if (machine.capacity > 1) {
        FlowSectionLabel("其他方式")
        Spacer(Modifier.height(10.dp))
        val position = machine.waitingPositions.firstOrNull { position ->
            position.registrations.any { it.registrationId == registration.registrationId }
        }
        val index = position?.index
        // A new pair cannot be formed during the round or while this registration is postponed (the
        // terminal's reasons), nor for what the position's own menu refuses it for.
        val friendReason = if (isPair) null else if (playing) FRIEND_PAIR_WHILE_PLAYING_REASON else fixedPairPostponedReason(
            when {
                registration.temporarilyAway -> QueueAbsenceStatus.TEMPORARILY_AWAY
                registration.skipsOneTurn -> QueueAbsenceStatus.SKIP_ONE_TURN
                registration.deferredOnce -> QueueAbsenceStatus.DEFER_ONE_ROUND
                else -> QueueAbsenceStatus.NONE
            },
            "与朋友共同游玩"
        ) ?: position?.registrations?.singleOrNull()?.let {
            positionRules(scope, machine, index, listOf(it)).pairReason?.ifEmpty { null }
        }
        val pairPassing = passingOption(pairMembers, fixedPair = true).takeIf { pairPassingOffered }
        FlowListGroup {
            FlowListRow(
                title = "与朋友共同游玩",
                description = if (isPair) "当前与“${partner!!.displayId}”组成固定组合。" else friendReason ?: "与朋友组成固定组合，其他玩家不会因此延后。",
                // The pair is looked at, or formed, in its position's menu (the management app's flow).
                onClick = { scope.go(ManagementQueueSheet.Position(machine.id, index, friend = !isPair)) },
                leading = {
                    FlowRowIcon(OperationIcon.FORM_PAIR, enabled = friendReason == null) // the fixed pair's link, as on the terminal (2026-12-22)
                },
                selected = isPair,
                enabled = friendReason == null,
                disabledReason = friendReason,
                trailing = { FlowChevron() },
                continuesBelow = pairPassing != null
            )
            pairPassing?.let { SoloPassingChoice(it, nested = true) }
        }
    }
    Spacer(Modifier.height(8.dp))
    SheetTextButton("返回", onBack)
}

/**
 * The terminal's tick box 允许后方的登记越过 (SoloPassingChoice), as the player app draws it: the
 * sentence, the small text under it or why it cannot be changed now, and the question mark that
 * opens the explanation.
 */
@Composable
internal fun ManagementPassingTick(
    scope: ManagementQueueSheetScope,
    checked: Boolean,
    fixedPair: Boolean,
    reason: String,
    onToggle: () -> Unit
) {
    TickRow(
        checked = checked,
        title = if (fixedPair) FIXED_PAIR_PASSING_CHOICE else SOLO_PASSING_CHOICE,
        description = reason.ifEmpty { if (fixedPair) FIXED_PAIR_PASSING_HINT else SOLO_PASSING_HINT },
        enabled = reason.isEmpty(),
        onHelp = { scope.explain(PASSING_DETAILS_TITLE, passingDetails(fixedPair).joinToString("\n\n"), null) },
        onToggle = onToggle
    )
}

/** Said in place of the small text of a box while the terminal has not answered its last change. */
internal const val MANAGEMENT_QUEUE_WAITING_REASON = "$MANAGEMENT_WAITING_TITLE。"

/**
 * 允许后方的登记越过 on or off for [registrations] (one registration, or both of a fixed pair: the
 * terminal takes either for the two) by itself, from the position menu.
 */
internal fun ManagementState.sendAllowsPassing(
    machineId: String,
    registrations: List<ManagementRegistration>,
    enabled: Boolean,
    subject: String
) {
    val step = managementPassingStep(registrations, enabled) ?: return
    val ids = registrations.map { it.registrationId }
    val requested = requestedTicks
    sendManagementChain(
        "更改游玩偏好",
        subject,
        ids.toSet() + machineId,
        listOf(step),
        onDone = { requested.succeeded(ids, System.currentTimeMillis()) }
    )
    // The operation ManagementState.track has just added (it adds it before it sends).
    requested.request(ids, ManagementRequestedTick(enabled, pending.lastOrNull()))
}

/**
 * A tick box set by a tap and sent: the [operation] that carries it, and [succeededAtMillis]
 * once the terminal has carried it out.
 */
internal data class ManagementRequestedTick(
    val value: Boolean,
    val operation: ManagementPendingOperation?,
    val succeededAtMillis: Long? = null
)

/**
 * The values tick boxes were set to by a tap, by registration. The box shows its value from the
 * tap until the overview shows it, instead of going back and forth while the terminal's queue
 * is on its way (found on 2026-12-13: the box went back ~10 s after the terminal had done it).
 */
internal class ManagementRequestedTicks {
    private val ticks = mutableStateMapOf<String, ManagementRequestedTick>()

    fun request(ids: Collection<String>, tick: ManagementRequestedTick) {
        ids.forEach { ticks[it] = tick }
    }

    fun succeeded(ids: Collection<String>, atMillis: Long) {
        ids.forEach { id -> ticks[id]?.let { ticks[id] = it.copy(succeededAtMillis = atMillis) } }
    }

    operator fun get(id: String): ManagementRequestedTick? = ticks[id]

    /**
     * Whether the operation of [id]'s tap is still followed by ManagementState.track (known by when
     * it was sent, whatever it has learnt since, such as its command); without it, any of [id]'s.
     */
    fun pending(id: String, pending: List<ManagementPendingOperation>): Boolean {
        val tick = ticks[id] ?: return false
        val sent = tick.operation ?: return pending.any { id in it.keys }
        return pending.any { it.sentAtMillis == sent.sentAtMillis && it.keys == sent.keys && it.label == sent.label }
    }

    /** Forgets the values the overview shows (a later change at the terminal is then shown as it is). */
    fun forgetShown(overview: ManagementOverview) {
        val shown = overview.machines.flatMap { it.playing + it.waiting }.associateBy { it.registrationId }
        ticks.keys.toList().forEach { id ->
            if (shown[id]?.allowsPassing == ticks[id]?.value) ticks.remove(id)
        }
    }
}

private val managementRequestedTicks = java.util.WeakHashMap<ManagementState, ManagementRequestedTicks>()

/** The tick boxes of this app's queue sent and not yet shown by the overview. */
internal val ManagementState.requestedTicks: ManagementRequestedTicks
    get() = managementRequestedTicks.getOrPut(this) { ManagementRequestedTicks() }

/** How long a box keeps its value after the terminal has done it while the overview lags behind. */
internal const val MANAGEMENT_REQUESTED_TICK_HOLD_MILLIS = 120_000L

/**
 * What a tick box shows: the overview's [actual] value, or the one [requested] by its last tap
 * while the operation of that tap is [pending], and for a while after the terminal has done it
 * until the overview shows it. A refused or failed operation (no success) shows the overview's
 * value again.
 */
internal fun managementShownTick(actual: Boolean, requested: ManagementRequestedTick?, pending: Boolean, nowMillis: Long): Boolean {
    if (requested == null || requested.value == actual) return actual
    if (pending) return requested.value
    val succeededAt = requested.succeededAtMillis ?: return actual
    return if (nowMillis - succeededAt < MANAGEMENT_REQUESTED_TICK_HOLD_MILLIS) requested.value else actual
}

// Commands sent one after another ------------------------------------------------------------------

/**
 * One command of a chain (更改游玩偏好 with its tick boxes, 创建登记 with 保存为默认游玩偏好).
 * [change] names what it changes, as the player app's preferenceChangeText, for the banner when the
 * chain stops; [success] is the green banner's title when the command comes first; [shows] tells
 * whether the server's queue ([before] the one the command was decided on) shows it carried out, which
 * the next command waits for (null where nothing follows it); [send] sends it, decided on the queue
 * as the server holds it.
 */
internal class ManagementChainStep(
    val change: String,
    val success: String,
    val shows: ((before: ManagementOverview, now: ManagementOverview) -> Boolean)?,
    val send: suspend (ManagementApi, ManagementOverview) -> ManagementCommandResult
)

/** The chain stopped part of the way: the red banner's [title] and [detail] (ManagementState.track). */
internal class ManagementChainStopped(val title: String, val detail: String) : Exception(detail)

/** How many times, a second apart, the server's queue is read for the terminal's upload. */
internal const val MANAGEMENT_CHAIN_SYNC_ATTEMPTS = 20

/** Said when the terminal carried out a command but its queue did not reach the server in time. */
internal const val MANAGEMENT_CHAIN_NOT_SYNCED = "现场终端尚未同步更改后的队列，请稍后刷新查看。"

private const val MANAGEMENT_QUEUE_CHANGED_REASON = "确认期间现场队列或登记已经变化，请重新查询后再操作。"
private const val MANAGEMENT_SEND_FAILED = "请求没有送达服务端，请稍后再试。"
private const val MANAGEMENT_TERMINAL_DID_NOT_EXECUTE = "现场终端没有执行这次操作。"
private const val MANAGEMENT_RESULT_UNKNOWN_CHECK = "请在网络恢复后刷新查看登记的最新状态。"

/**
 * Sends [steps] one after another under one banner. Each command after the first waits until the
 * terminal has carried out the one before and the server holds a queue uploaded after it (see
 * [awaitManagementQueue]), and is then decided on that queue: the terminal and the server check every
 * command against the queue it was decided on. When the chain stops, the banner says, in the player
 * app's words, what was done and what was not. [success] is the green banner's title: the
 * operation as a whole, as the operator chose it, not its first change.
 */
internal fun ManagementState.sendManagementChain(
    operation: String,
    subject: String,
    keys: Set<String>,
    steps: List<ManagementChainStep>,
    success: String = managementChainSuccess(steps),
    onDone: (() -> Unit)? = null
) {
    if (steps.isEmpty()) return
    val decidedOn = overview
    track(ManagementOperationLabel(operation, subject, success), keys, onDone) { api ->
        runManagementChain(api, steps, decidedOn)
    }
}

/** The title of a chain's green banner: a single command's own sentence; for several, the caller names the whole. */
internal fun managementChainSuccess(steps: List<ManagementChainStep>): String =
    steps.singleOrNull()?.success ?: "操作已完成。"

/** 更改游玩偏好 with several changes, titled as the player app titles it. */
internal const val MANAGEMENT_PREFERENCE_CHANGED = "游玩偏好已更改。"

private suspend fun ManagementState.runManagementChain(
    api: ManagementApi,
    steps: List<ManagementChainStep>,
    decidedOn: ManagementOverview?
): ManagementCommandResult {
    // One command: as every other operation, followed by ManagementState.track itself.
    if (steps.size == 1) return steps[0].send(api, decidedOn ?: api.fetchOverview())
    val applied = mutableListOf<String>()
    fun changes(from: Int): String = steps.drop(from).joinToString("；") { it.change }
    fun unsent(from: Int): String = if (from < steps.size) "以下更改尚未提交：${changes(from)}。" else ""
    fun stop(detail: String, title: String = if (applied.isEmpty()) "操作未完成" else "操作未全部完成"): Nothing {
        refresh()
        throw ManagementChainStopped(title, applied.joinToString("") + detail)
    }
    var queue = decidedOn ?: api.fetchOverview()
    for ((index, step) in steps.withIndex()) {
        val initial = try {
            sendManagementChainStep(api, step, queue, retriesNewerQueue = index > 0)
        } catch (error: CancellationException) {
            throw error
        } catch (error: ManagementApiException) {
            stop("以下更改未完成：${changes(index)}。${managementSentence(error.message ?: MANAGEMENT_SEND_FAILED)}")
        } catch (error: Exception) {
            stop("以下更改未完成：${changes(index)}。$MANAGEMENT_SEND_FAILED")
        }
        var result = initial
        var attempts = 0
        while (managementCommandWaiting(result) && initial.commandId.isNotEmpty() && attempts < 30) {
            delay(1_000L)
            attempts += 1
            result = try {
                api.fetchCommand(initial.commandId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                stop("以下更改暂时无法确认是否已经完成：${step.change}。$MANAGEMENT_RESULT_UNKNOWN_CHECK${unsent(index + 1)}")
            }
        }
        when {
            result.status.equals("REJECTED", true) || result.status.equals("FAILED", true) ->
                stop("以下更改未完成：${changes(index)}。${managementSentence(result.detail ?: MANAGEMENT_TERMINAL_DID_NOT_EXECUTE)}")
            // Withdrawn from 等待执行的操作 meanwhile, here or on another device: not done, and
            // the rest is not sent (review 2026-12-16; it used to count as done).
            result.status.equals("CANCELLED", true) ->
                stop("以下更改已撤销：${step.change}。${unsent(index + 1)}")
            managementCommandWaiting(result) -> {
                // The last one may still be carried out: ManagementState.track follows it on by its
                // own command, as any single command.
                if (index == steps.lastIndex) return result.copy(commandId = initial.commandId)
                stop(
                    "以下更改仍在等待现场终端处理：${step.change}。请稍后刷新查看。${unsent(index + 1)}",
                    title = "操作未全部完成"
                )
            }
        }
        // This app's own sentence: it names a machine by its full name, as the banners do
        // (the terminal's answer says 机台 A).
        applied += managementSentence(step.success)
        if (index == steps.lastIndex) return result
        val before = queue
        val shows = step.shows
        queue = if (shows == null) {
            api.fetchOverview()
        } else {
            awaitManagementQueue(
                revisionBefore = before.queueRevision,
                read = { runCatching { api.fetchOverview() }.getOrNull() },
                revision = { it.queueRevision },
                shows = { shows(before, it) }
            ) ?: stop("${unsent(index + 1)}$MANAGEMENT_CHAIN_NOT_SYNCED")
        }
    }
    error("a chain always returns from its last command")
}

/**
 * Sends [step] decided on [queue]. A command after the first may find that the terminal uploaded its
 * queue once more meanwhile (it saves the command's receipt after the change itself), which the
 * server refuses for a terminal action as a changed queue before it creates the command: it is then
 * decided again on the newer queue, a second later, up to three times.
 */
private suspend fun sendManagementChainStep(
    api: ManagementApi,
    step: ManagementChainStep,
    queue: ManagementOverview,
    retriesNewerQueue: Boolean
): ManagementCommandResult {
    var current = queue
    repeat(3) {
        try {
            return step.send(api, current)
        } catch (error: ManagementApiException) {
            if (!retriesNewerQueue || error.statusCode != 409 || error.message != MANAGEMENT_SERVER_QUEUE_CHANGED) throw error
        }
        delay(1_000L)
        val newer = runCatching { api.fetchOverview() }.getOrNull()
        if (newer != null && newer.queueRevision > current.queueRevision) current = newer
    }
    return step.send(api, current)
}

/** The server's refusal of a terminal action decided on an older queue than it holds. */
private const val MANAGEMENT_SERVER_QUEUE_CHANGED = "现场队列或机台配置已经更新，请刷新后重试。"

/**
 * Reads the server's queue, a second apart, until it holds one uploaded after the terminal carried
 * out the command before: newer than the queue that command was decided on ([revisionBefore]; the
 * terminal counts up with every change it saves) and showing the command's change ([shows]). The
 * upload is the terminal's own and may come seconds after its answer, before it, or (as a heartbeat)
 * only later; the change in the queue is what tells. A reading that fails counts as one without it.
 * Null when it has not come after [attempts] readings.
 */
internal suspend fun <T : Any> awaitManagementQueue(
    revisionBefore: Long,
    read: suspend () -> T?,
    revision: (T) -> Long,
    shows: (T) -> Boolean,
    attempts: Int = MANAGEMENT_CHAIN_SYNC_ATTEMPTS,
    pause: suspend () -> Unit = { delay(1_000L) }
): T? {
    repeat(attempts) { attempt ->
        if (attempt > 0) pause()
        val queue = read() ?: return@repeat
        if (revision(queue) > revisionBefore && shows(queue)) return queue
    }
    return null
}

private fun managementCommandWaiting(result: ManagementCommandResult): Boolean =
    result.status.uppercase() in setOf("PENDING", "PROCESSING", "IN_PROGRESS")

/** [text] trimmed, with a full stop unless it ends in one (the player app's sentence). */
private fun managementSentence(text: String): String {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.last() in "。？！") trimmed else "$trimmed。"
}

/** The machine and the registration [registrationId] in [overview], wherever it is now. */
private fun managementFindRegistration(overview: ManagementOverview, registrationId: String): Pair<ManagementMachine, ManagementRegistration>? {
    overview.machines.forEach { machine ->
        (machine.playing + machine.waiting).firstOrNull { it.registrationId == registrationId }?.let { return machine to it }
    }
    return null
}

/**
 * SET_ALLOWS_PASSING through queue-commands, with the terminal's result sentence. Null when there is
 * no registration.
 */
internal fun managementPassingStep(registrations: List<ManagementRegistration>, enabled: Boolean): ManagementChainStep? {
    val registration = registrations.firstOrNull() ?: return null
    val ids = registrations.map { it.registrationId }
    val who = if (registration.fixedPair) "这组固定组合" else "这份登记"
    val fromNextRound = if (registration.position == "PLAYING") "，本轮游玩结束后生效" else ""
    return ManagementChainStep(
        change = if (enabled) "允许后方的登记越过$who" else "不再允许后方的登记越过$who",
        success = if (enabled) {
            "已允许后方的登记越过${who}与前方的登记共同游玩$fromNextRound。"
        } else {
            "${who}不再允许后方的登记越过$fromNextRound。"
        },
        shows = { _, now -> ids.all { id -> managementFindRegistration(now, id)?.second?.allowsPassing == enabled } }
    ) { api, queue ->
        val (machine, current) = managementFindRegistration(queue, registration.registrationId)
            ?: throw ManagementApiException(409, MANAGEMENT_QUEUE_CHANGED_REASON)
        api.queueAction(
            profileId = null,
            operation = "SET_ALLOWS_PASSING",
            queueId = queue.queueId,
            registration = current,
            machine = machine,
            machineConfigurationRevision = queue.machineConfigurationRevision,
            allowsPassing = enabled
        )
    }
}

/**
 * A terminal action of a chain: [request] with its machine as [queue] has it, so that the expected
 * positions and the queue's revision are those of the queue the command is decided on.
 */
internal fun managementTerminalStep(
    request: ManagementTerminalActionRequest,
    change: String,
    shows: ((before: ManagementOverview, now: ManagementOverview) -> Boolean)?
): ManagementChainStep = ManagementChainStep(
    change = change,
    success = managementQueueActionSuccess(request),
    shows = shows
) { api, queue ->
    val machine = queue.machines.firstOrNull { it.id == request.machine.id }
        ?: throw ManagementApiException(409, MANAGEMENT_QUEUE_CHANGED_REASON)
    api.terminalQueueAction(queue, request.copy(machine = machine))
}

/**
 * The green banner's title for [request]: the title the terminal's own banner gives the same
 * operation (对象 + 已 + 结果, copy consistency 2026-12-21), naming machines by their full name as
 * the banner's detail does (左侧·机台 A, not 机台 A). A transfer names where it went, as the
 * terminal's own banner after a transfer (登记已转至 右侧·机台 B), with the machine, since the
 * position the registrations take is known only once the terminal has carried it out. Creating
 * a registration and the timers keep their sentences, which the terminal has no banner for.
 */
/** The reason 清空全部登记 sends with REMOVE_REGISTRATIONS; the server names the command after it. */
internal const val MANAGEMENT_CLEAR_MACHINE_REASON = "管理端清空本机全部登记"

internal fun managementQueueActionSuccess(request: ManagementTerminalActionRequest): String = when (request.action) {
    ManagementQueueAction.ADD_TEMPORARY_REGISTRATION,
    ManagementQueueAction.ADD_PROFILE_REGISTRATION -> "已加入排队"
    ManagementQueueAction.TRANSFER_REGISTRATIONS -> request.targetMachine?.let { target ->
        (if (request.registrationIds.size > 1) "多份登记已转至 " else "登记已转至 ") + "${target.name}。"
    } ?: "登记已转至其他机台"
    ManagementQueueAction.FINISH_ROUND -> "本轮已结束，下一轮已开始"
    ManagementQueueAction.END_ROUND_ONLY -> "本轮已结束"
    ManagementQueueAction.REMOVE_CURRENT_ROUND_AND_START_NEXT -> "本轮登记已移除"
    ManagementQueueAction.ENTER_PLAYING_POSITION -> "登记已进入游玩位置"
    // Named as the machine menu's buttons 重新开始游玩计时／待签到计时／全部计时 (copy consistency 2026-12-21).
    ManagementQueueAction.RESTART_PLAYING_TIMER -> "游玩计时已重新开始"
    ManagementQueueAction.RESTART_PENDING_CHECK_IN_TIMERS -> "待签到计时已重新开始"
    ManagementQueueAction.RESTART_MACHINE_TIMERS -> "全部计时已重新开始"
    ManagementQueueAction.RETURN_PLAYING_TO_WAITING_FRONT -> "登记已撤回至等待顺序"
    ManagementQueueAction.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND -> "登记已补入至游玩位置"
    ManagementQueueAction.ADVANCE_TO_WAITING_POSITION -> "游玩轮次已补记"
    ManagementQueueAction.DEFER_ONE_ROUND -> "登记将暂缓一次"
    ManagementQueueAction.CANCEL_DEFER_ONE_ROUND -> "登记已取消暂缓一次"
    ManagementQueueAction.SKIP_ONE_TURN -> "登记将轮空一次"
    ManagementQueueAction.CANCEL_SKIP_ONE_TURN -> "登记已取消轮空一次"
    ManagementQueueAction.TEMPORARILY_LEAVE -> "登记已设为暂时离开"
    ManagementQueueAction.CANCEL_TEMPORARY_LEAVE -> "登记已取消暂时离开"
    ManagementQueueAction.CHANGE_PREFERENCE,
    ManagementQueueAction.SET_PAIRED_MACHINE_QUEUEING -> "游玩偏好已更改"
    ManagementQueueAction.CREATE_FIXED_PAIR,
    ManagementQueueAction.CREATE_FIXED_PAIR_WITH_REGISTRATION -> "固定组合已建立"
    ManagementQueueAction.RELEASE_FIXED_PAIR -> "固定组合已解除"
    ManagementQueueAction.MARK_NO_SHOW -> when (request.noShowResolution) {
        NO_SHOW_DEFER, NO_SHOW_DEFER_GROUP -> "未到场，登记将暂缓一次"
        NO_SHOW_MOVE_TO_TAIL -> "未到场，登记已移至队尾"
        NO_SHOW_REMOVE -> "未到场，登记已移除"
        else -> "已记录未到场"
    }
    ManagementQueueAction.CHECK_IN -> "线上登记已签到"
    ManagementQueueAction.REMOVE_REGISTRATIONS ->
        if (request.reason == MANAGEMENT_CLEAR_MACHINE_REASON) "${request.machine.name} 的全部登记已移除" else "登记已移除"
    ManagementQueueAction.MOVE_WAITING_POSITION,
    ManagementQueueAction.REPLACE_WAITING_POSITIONS,
    ManagementQueueAction.REPLACE_REGISTRATION_ORDER -> "等待顺序已调整"
    ManagementQueueAction.BATCH_CREATE_TEMPORARY_REGISTRATIONS -> "临时登记已批量创建"
    else -> managementQueueActionDetail(request.action, request.machine.id)
}

/** Whether [registrationId] is in [overview] with [check] true. */
internal fun managementRegistrationShows(
    overview: ManagementOverview,
    registrationId: String,
    check: (ManagementRegistration) -> Boolean
): Boolean = managementFindRegistration(overview, registrationId)?.second?.let(check) == true

/** What a fixed pair keeps of its postponement when it is released (player app). */
private fun fixedPairRetention(registration: ManagementRegistration): String = when {
    registration.deferredOnce -> "两份登记的暂缓一次不会因解除固定组合而取消。"
    registration.skipsOneTurn -> "两份登记的轮空一次不会因解除固定组合而取消。"
    registration.temporarilyAway ->
        "两份登记的暂时离开不会因解除固定组合而取消。共同轮空的次数计入两份登记，此前的轮空次数各自保留。"
    else -> ""
}

/** Why the playing registration cannot form a pair now (the player app's sentence). */
private const val FRIEND_PAIR_WHILE_PLAYING_REASON =
    "这份登记处于游玩位置。请在本轮结束、这份登记回到等待顺序后，再组成固定组合。"

/**
 * 解除固定组合？ as the terminal's ReleaseFixedPairConfirmation: what happens to the round in one
 * sentence, then what changes for each registration. The first of [registrations] takes
 * [chosenPreference], the other one 允许他人加入.
 */
@Composable
internal fun ManagementReleaseFixedPairContent(
    registrations: List<ManagementRegistration>,
    chosenPreference: String = "OPEN_TO_JOIN",
    playing: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    disabledReason: String? = null
) {
    SheetTitle("解除固定组合？", OperationIcon.DISSOLVE_PAIR)
    SheetText(
        if (playing) "本轮游玩照常进行，解除在本轮游玩结束后生效。"
        else "解除后，等待位置会重新划分，两份登记不一定再在同一轮游玩。"
    )
    SheetTopLine()
    Spacer(Modifier.height(12.dp))
    DialogHeading("确认后的变化", first = true)
    DialogResultList(
        registrations.mapIndexed { at, registration ->
            val preference = managementPreferenceLabel(if (at == 0) chosenPreference else "OPEN_TO_JOIN")
            ResultRow(name = registration.displayId, outcomes = listOf(ResultOutcome("本次游玩偏好改为“$preference”")))
        }
    )
    registrations.firstOrNull()?.let(::fixedPairRetention)?.takeIf(String::isNotEmpty)?.let { DialogNote(it) }
    SheetActions(
        confirmText = "确认",
        onConfirm = onConfirm,
        onCancel = onCancel,
        enabled = disabledReason == null,
        disabledReason = disabledReason.orEmpty(),
        icon = OperationIcon.DISSOLVE_PAIR
    )
}

// 转至 -----------------------------------------------------------------------------------------------

/**
 * 转至其他机台？ on one page, as the terminal's (MachineTransferDestinationChooser): the machines as a
 * single choice with what is there and the wait after moving, then what else changes, 取消 beside
 * 确认. The only other machine comes chosen.
 */
@Composable
internal fun ManagementTransferSheet(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registrations: List<ManagementRegistration>,
    bannerSubject: String,
    onCancel: () -> Unit
) {
    val destinations = scope.otherMachines(machine)
    var selectedId by remember(machine.id) { mutableStateOf(destinations.singleOrNull()?.id) }
    val target = destinations.firstOrNull { it.id == selectedId }
    val names = registrations.joinToString("和") { "“${it.displayId}”" }
    val index = machine.waitingPositions.firstOrNull { position ->
        position.registrations.any { it.registrationId == registrations.first().registrationId }
    }?.index
    val where = index?.let { "${machine.name} 的${managementPositionName(scope.overview, machine, it)}" } ?: machine.name
    SheetTitle("转至其他机台？", OperationIcon.TRANSFER)
    SheetText("${names}当前在 $where。转至其他机台后会排在队尾，原来的位置不会保留。")
    SheetTopLine()
    Spacer(Modifier.height(12.dp))
    DialogHeading("机台", first = true)
    if (destinations.isEmpty()) {
        DialogNote("当前没有其他已配置的机台。", Destructive, top = 0.dp)
    } else {
        DialogChoiceList(
            destinations.map { destination ->
                val reason = managementTransferTargetReason(destination, registrations)
                val here = if (destination.registrationCount == 0) {
                    "当前没有登记"
                } else {
                    "${destination.waitingPositions.count { it.registrations.isNotEmpty() }} 个等待位置·${destination.registrationCount} 份登记"
                }
                val wait = managementNewRegistrationWait(destination)
                // As the terminal's row, so the sentence has no second 后.
                val after = when {
                    wait.endsWith("可以游玩") -> "，转入后$wait"
                    wait.startsWith("约") -> "，转入后预计等待$wait"
                    else -> ""
                }
                DialogChoice(
                    destination.id,
                    destination.name,
                    reason.ifEmpty { null }?.removePrefix("${destination.name} ")?.removePrefix("的") ?: "$here$after。",
                    enabled = reason.isEmpty(),
                    disabledReason = reason.ifEmpty { null }
                )
            },
            selectedId,
            onSelect = { selectedId = it.key }
        )
    }
    if (target != null) {
        // What else moving there changes: partners left behind, a machine for one player, the
        // paired machine's arrangement, a postponement that moving settles.
        val moving = registrations.map { it.registrationId }.toSet()
        val partners = registrations.mapNotNull { registration ->
            managementFixedPartner(registration, scope.allRegistrations)
                ?.takeIf { it.registrationId !in moving }
                ?.let { registration to it }
        }
        if (partners.isNotEmpty()) {
            DialogHeading("确认后的变化")
            DialogResultList(
                partners.map { (moved, partner) ->
                    ResultRow(
                        OperationIcon.DISSOLVE_PAIR,
                        PrimaryText,
                        partner.displayId,
                        listOf(
                            ResultOutcome("解除与“${moved.displayId}”的固定组合"),
                            ResultOutcome("留在 ${machine.name}，本次游玩偏好改为“允许他人加入”")
                        )
                    )
                }
            )
        }
        if (target.capacity == 1) {
            DialogNote(
                "${target.name} 仅能容纳一人游玩，转入后使用“单人游玩”。玩家资料中的默认游玩偏好不会改变；" +
                    "之后转回支持共同游玩的机台时，登记仍会保持“单人游玩”，需要时请手动更改本次游玩偏好。",
                top = 10.dp
            )
        }
        scope.pairedMachineName(machine)?.let { pairedName ->
            pairedMachineTransferNotice(
                registrations.filter { it.alsoQueuesAtPairedMachine }.map { it.displayId },
                machine.name,
                pairedName,
                target.id == machine.pairedMachineId,
                target.name
            )
        }?.let { DialogNote(it, top = 10.dp) }
        managementTransferAbsenceNote(registrations, breaksFixedPair = partners.isNotEmpty())?.let { DialogNote(it, top = 10.dp) }
    }
    val reason = target?.let { managementTransferTargetReason(it, registrations) }.orEmpty()
    SheetActions(
        confirmText = "确认",
        onConfirm = {
            val chosen = target ?: return@SheetActions
            scope.send(
                ManagementTerminalActionRequest(
                    action = ManagementQueueAction.TRANSFER_REGISTRATIONS,
                    machine = machine,
                    registrationIds = registrations.map { it.registrationId },
                    targetMachine = chosen,
                    reason = if (registrations.size == 1) "管理端将登记转至其他机台" else "管理端将等待位置转至其他机台"
                ),
                "转至 ${chosen.name}",
                bannerSubject
            )
        },
        onCancel = onCancel,
        icon = OperationIcon.TRANSFER,
        enabled = target != null && reason.isEmpty(),
        disabledReason = reason.ifEmpty { "请先选择要转至的机台。" }
    )
}

/** What moving does to a postponement, as the terminal's machineTransferAbsenceNotice says it. */
internal fun managementTransferAbsenceNote(registrations: List<ManagementRegistration>, breaksFixedPair: Boolean): String? {
    val away = registrations.filter { it.temporarilyAway }
    return when {
        away.isNotEmpty() -> if (breaksFixedPair) {
            "两份登记仍为暂时离开。共同轮空的次数计入两份登记，此前的轮空次数各自保留。返回后，请手动取消暂时离开。"
        } else {
            "暂时离开状态和已轮空 ${away.maxOf { it.temporaryAwaySkippedTurns }} 次会保留；转入后仍需手动取消。"
        }
        registrations.any { it.skipsOneTurn } -> when {
            breaksFixedPair -> "转入的登记已在队尾，不再轮空；留在原机台的登记仍将轮空一次。"
            registrations.size == 1 -> "这份登记转入后已在队尾，不再轮空。"
            else -> "这些登记转入后已在队尾，不再轮空。"
        }
        registrations.any { it.deferredOnce } -> when {
            breaksFixedPair -> "转入的登记不再暂缓；留在原机台的登记仍将暂缓一次。"
            registrations.size == 1 -> "这份登记转入后不再暂缓。"
            else -> "这些登记转入后不再暂缓。"
        }
        else -> null
    }
}

// 未到场 ---------------------------------------------------------------------------------------------

private const val NO_SHOW_DEFER = "DEFER_ONE_ROUND"
private const val NO_SHOW_DEFER_GROUP = "DEFER_GROUP_ONE_ROUND"
private const val NO_SHOW_MOVE_TO_TAIL = "MOVE_TO_TAIL"
private const val NO_SHOW_REMOVE = "REMOVE"

/**
 * 记录这名玩家未到场 / 记录这组玩家未到场 on one page, as the terminal's (NoShowChoiceDialog, in one
 * column on a phone): the top tinted as a no-show, the three ways as a single choice with nothing
 * chosen at first, what will happen as a result list, 取消 beside 确认.
 */
@Composable
internal fun ManagementNoShowChoices(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registrations: List<ManagementRegistration>,
    playing: Boolean,
    bannerSubject: String,
    onCancel: () -> Unit
) {
    val group = registrations.size > 1
    val removalOnly = registrations.any { it.onlineRegistrationNotPlayed }
    // Settling a no-show by deferring defers the whole fixed pair, as the engine checks it.
    val deferUsed = managementDeferOneRoundUsed(registrations, scope.allRegistrations)
    val allowDefer = scope.overview.terminalPolicy.allowDeferOneRound
    val label = managementPositionName(machine, null)
    val fixedPair = group && registrations.size == 2 && registrations.all { it.fixedPair }
    val repeated = registrations.any { it.noShowCount > 0 }
    val players = if (group) "这组玩家" else "玩家"
    val whole = if (group) "整组" else ""
    var selected by remember(registrations.map { it.registrationId }) { mutableStateOf(if (removalOnly) NO_SHOW_REMOVE else null) }
    val deferKey = if (group) NO_SHOW_DEFER_GROUP else NO_SHOW_DEFER
    val deferReason = when {
        removalOnly -> ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE
        deferUsed -> if (group) "组内有登记已暂缓过一次，游玩一轮之后才能再次暂缓。" else DEFER_ONE_ROUND_USED_REASON
        !allowDefer -> "系统规则不允许暂缓一次。"
        else -> null
    }
    val lead = if (group) {
        val subject = registrations.joinToString("和") { "“${it.displayId}”" }
        buildString {
            append(if (fixedPair) "${subject}是固定组合，轮到时都不在现场。" else "${subject}轮到时都不在现场。")
            append("两份登记会一起处理。")
            if (removalOnly) {
                append("组内有已完成签到、尚未游玩的线上登记。$ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY")
                append(
                    if (fixedPair) "需要保留另一份登记时，请先解除固定组合，再分别对两份登记记录未到场。"
                    else "需要保留另一份登记时，请分别对两份登记记录未到场。"
                )
            } else {
                append("请选择处理方式。")
            }
        }
    } else {
        val registration = registrations.single()
        "“${registration.displayId}”轮到时不在现场，这是第 ${registration.noShowCount + 1} 次未到场。" +
            if (removalOnly) ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY else "请选择处理方式。"
    }
    SheetFullWidth {
        DialogTopArea(DialogToneRed) {
            DialogTitle(if (group) "记录这组玩家未到场" else "记录这名玩家未到场", OperationIcon.NO_SHOW)
            DialogLead(lead)
            if (registrations.any { it.alsoQueuesAtPairedMachine }) DialogLead(PAIRED_MACHINE_ARRIVAL_NO_SHOW_GENERAL_NOTICE)
        }
    }
    Spacer(Modifier.height(18.dp))
    DialogHeading("处理方式", first = true)
    DialogChoiceList(
        listOf(
            DialogChoice(
                deferKey,
                "${whole}暂缓一次",
                deferReason ?: "${players}暂时不在现场，预计很快回来。",
                enabled = deferReason == null,
                disabledReason = deferReason
            ),
            DialogChoice(
                NO_SHOW_MOVE_TO_TAIL,
                "${whole}移至队尾",
                if (removalOnly) ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE else noShowMoveToTailFits(players, repeated),
                enabled = !removalOnly,
                disabledReason = ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE
            ),
            DialogChoice(NO_SHOW_REMOVE, if (group) "移除整组登记" else "移除登记", noShowRemoveFits(players, repeated || removalOnly))
        ),
        selected,
        onSelect = { selected = it.key }
    )
    val choice = selected
    if (choice != null) {
        DialogHeading("确认后的变化")
        val rows = if (choice == NO_SHOW_REMOVE) {
            listOf(
                ResultRow(
                    OperationIcon.REMOVE_REGISTRATION,
                    Destructive,
                    registrations.joinToString("、") { it.displayId },
                    listOf(ResultOutcome("从队列中移除", Destructive))
                )
            )
        } else {
            val front = machine.waitingPositions.firstOrNull()?.index?.let { managementPositionName(scope.overview, machine, it) } ?: "队首"
            val moved = when {
                choice == deferKey && playing -> "暂缓一次，离开$label，回到$front"
                choice == deferKey -> "暂缓一次，等待顺序不变"
                playing -> "离开$label，移至队尾"
                else -> "移至队尾"
            }
            registrations.groupBy { it.noShowCount }.map { (count, same) ->
                ResultRow(
                    name = same.joinToString("、") { it.displayId },
                    outcomes = listOf(
                        ResultOutcome(moved, AbsenceStatusColor),
                        ResultOutcome("未到场次数变为 ${count + 1} 次", Destructive)
                    )
                )
            }
        }
        // Whoever else is in the playing position plays on; left empty, it stays so until someone
        // starts the next round.
        val stillPlaying = machine.playing.filter { one -> registrations.none { it.registrationId == one.registrationId } }
        val place = when {
            !playing -> emptyList()
            stillPlaying.isNotEmpty() -> stillPlaying.map { ResultRow(name = it.displayId, outcomes = listOf(ResultOutcome("继续本轮游玩"))) }
            else -> listOf(ResultRow(OperationIcon.ENTER_PLAYING, place = "$label 会空出，需要手动开始下一轮。"))
        }
        DialogResultList(rows + place)
        DialogNote(
            when (choice) {
                deferKey -> "跳过一次后自动解除，游玩一轮之前不能再次暂缓。$NO_SHOW_CLEARS_NOTE"
                NO_SHOW_MOVE_TO_TAIL -> NO_SHOW_CLEARS_NOTE
                else -> "玩家如需继续游玩，须重新加入排队。"
            }
        )
    }
    SheetActions(
        confirmText = "确认",
        onConfirm = {
            val resolution = choice ?: return@SheetActions
            scope.send(
                ManagementTerminalActionRequest(
                    action = ManagementQueueAction.MARK_NO_SHOW,
                    machine = machine,
                    registrationIds = registrations.map { it.registrationId },
                    noShowResolution = resolution,
                    startNextWhenPlayingBecomesEmpty = !playing,
                    reason = "管理端处理未到场"
                ),
                "记录未到场",
                bannerSubject
            )
        },
        onCancel = onCancel,
        danger = choice == NO_SHOW_REMOVE,
        enabled = choice != null,
        disabledReason = "请先选择处理方式。",
        icon = OperationIcon.REMOVE_REGISTRATION.takeIf { choice == NO_SHOW_REMOVE }
    )
}

// 撤回 / 补入 / 推进 ----------------------------------------------------------------------------------

/** 撤回至等待顺序？ as the terminal's (ReturnPlaying…Confirmation): one sentence, then what happens as a list. */
@Composable
internal fun ManagementWithdrawContent(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registrations: List<ManagementRegistration>,
    wholePosition: Boolean,
    bannerSubject: String,
    onCancel: () -> Unit
) {
    val label = managementPositionName(machine, null)
    val openToJoin = "本次游玩偏好改为“允许他人加入”"
    val registration = registrations.singleOrNull().takeIf { !wholePosition }
    val remaining = registration?.let { one -> machine.playing.firstOrNull { it.registrationId != one.registrationId } }
    SheetTitle("撤回至等待顺序？", OperationIcon.RETURN_TO_WAITING)
    SheetText(
        if (registration == null) "请确认$label 中的玩家都没有参加本轮游玩。"
        else "请确认“${registration.displayId}”没有参加本轮游玩。"
    )
    SheetTopLine()
    Spacer(Modifier.height(12.dp))
    DialogHeading("确认后的变化", first = true)
    DialogResultList(
        buildList {
            if (registration == null) {
                add(
                    ResultRow(
                        OperationIcon.RETURN_TO_WAITING,
                        SystemBlue,
                        registrations.joinToString("、") { it.displayId },
                        listOf(ResultOutcome("按原顺序回到队首，不记为已经游玩", SystemBlue))
                    )
                )
                add(ResultRow(OperationIcon.ENTER_PLAYING, place = "$label 会空出，需要手动开始下一轮。"))
            } else {
                add(
                    ResultRow(
                        OperationIcon.RETURN_TO_WAITING,
                        SystemBlue,
                        registration.displayId,
                        listOfNotNull(
                            ResultOutcome("回到队首，不记为已经游玩", SystemBlue),
                            ResultOutcome(openToJoin).takeIf { registration.fixedPair && remaining != null }
                        )
                    )
                )
                when {
                    remaining == null -> add(ResultRow(OperationIcon.ENTER_PLAYING, place = "$label 会空出，需要手动开始下一轮。"))
                    registration.fixedPair -> add(
                        ResultRow(
                            OperationIcon.DISSOLVE_PAIR,
                            PrimaryText,
                            remaining.displayId,
                            listOf(ResultOutcome("解除与“${registration.displayId}”的固定组合"), ResultOutcome("继续本轮游玩，$openToJoin"))
                        )
                    )
                    else -> add(ResultRow(name = remaining.displayId, outcomes = listOf(ResultOutcome("继续本轮游玩"))))
                }
            }
        }
    )
    if (registration == null) DialogNote("如需调整等待顺序或更改本次游玩偏好，请在撤回后操作。")
    scope.pairedMachineName(machine)?.let { pairedName ->
        pairedMachinePlaceGivenUpNotice(
            registrations.filter { it.alsoQueuesAtPairedMachine && !it.skipsPairedMachineThisRound }.map { it.displayId },
            "撤回",
            pairedName
        )
    }?.let { DialogNote(it) }
    SheetActions(
        confirmText = "确认",
        onConfirm = {
            scope.send(
                ManagementTerminalActionRequest(
                    action = ManagementQueueAction.RETURN_PLAYING_TO_WAITING_FRONT,
                    machine = machine,
                    registrationIds = registrations.map { it.registrationId },
                    reason = "管理端将游玩登记退回队首"
                ),
                "撤回至等待顺序",
                bannerSubject
            )
        },
        onCancel = onCancel,
        icon = OperationIcon.RETURN_TO_WAITING
    )
}

/** 补入至游玩位置？ as the terminal's (MoveIntoPlayingConfirmation). */
@Composable
internal fun ManagementMoveIntoPlayingContent(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registrations: List<ManagementRegistration>,
    bannerSubject: String,
    onCancel: () -> Unit
) {
    val label = managementPositionName(machine, null)
    val openToJoin = "本次游玩偏好改为“允许他人加入”"
    val joining = registrations.first()
    val current = machine.playing.filter { it.registrationId != joining.registrationId }
    val currentNames = managementQuotedNames(current)
    val front = machine.waitingPositions.firstOrNull { position -> position.registrations.any { it.registrationId == joining.registrationId } }
        ?.index?.let { managementPositionName(scope.overview, machine, it) }
    val partner = managementFixedPartner(joining, machine.playing + machine.waiting)
    SheetTitle("$MOVE_INTO_PLAYING_ACTION？", OperationIcon.MOVE_INTO_PLAYING)
    SheetText(
        if (current.isEmpty()) "请确认现场“${joining.displayId}”已开始游玩。"
        else "请确认现场“${joining.displayId}”已与${currentNames}共同游玩。"
    )
    SheetTopLine()
    Spacer(Modifier.height(12.dp))
    DialogHeading("确认后的变化", first = true)
    DialogResultList(
        buildList {
            val from = front?.let { "从$it " } ?: ""
            add(
                ResultRow(
                    OperationIcon.MOVE_INTO_PLAYING,
                    SystemBlue,
                    joining.displayId,
                    listOfNotNull(
                        ResultOutcome(
                            "${from}补入至$label" + if (current.isEmpty()) "" else "，与${currentNames}共同游玩",
                            SystemBlue
                        ),
                        ResultOutcome(openToJoin).takeIf { joining.preference == "SOLO" && current.isNotEmpty() }
                    )
                )
            )
            current.filter { !it.fixedPair && it.preference == "SOLO" }.forEach {
                add(ResultRow(name = it.displayId, outcomes = listOf(ResultOutcome(openToJoin))))
            }
            if (partner != null) {
                add(
                    ResultRow(
                        OperationIcon.DISSOLVE_PAIR,
                        PrimaryText,
                        partner.displayId,
                        listOf(ResultOutcome("解除与“${joining.displayId}”的固定组合"), ResultOutcome("仍在等待顺序中，$openToJoin"))
                    )
                )
            }
        }
    )
    SheetActions(
        confirmText = "确认",
        onConfirm = {
            scope.send(
                ManagementTerminalActionRequest(
                    action = ManagementQueueAction.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND,
                    machine = machine,
                    registrationIds = registrations.map { it.registrationId },
                    reason = "管理端补入至游玩位置"
                ),
                MOVE_INTO_PLAYING_ACTION,
                bannerSubject
            )
        },
        onCancel = onCancel,
        icon = OperationIcon.MOVE_INTO_PLAYING
    )
}

/** 推进至此位置？ as the terminal's (AdvanceToPlayingConfirmation): row by row, who plays out and who enters. */
@Composable
internal fun ManagementAdvanceContent(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    index: Int,
    registrations: List<ManagementRegistration>,
    bannerSubject: String,
    onCancel: () -> Unit
) {
    val label = managementPositionName(machine, null)
    val name = managementPositionName(scope.overview, machine, index)
    val names = registrations.joinToString("和") { "“${it.displayId}”" }
    SheetTitle("推进至此位置？", OperationIcon.ADVANCE_TO_POSITION)
    SheetText("请确认现场已轮到$name 中的${names}游玩。")
    SheetTopLine()
    Spacer(Modifier.height(12.dp))
    DialogHeading("确认后的变化", first = true)
    DialogResultList(
        buildList {
            if (machine.playing.isNotEmpty()) {
                add(
                    ResultRow(
                        OperationIcon.END_ROUND,
                        PrimaryText,
                        machine.playing.joinToString("、") { it.displayId },
                        listOf(ResultOutcome("结束本轮，回到队尾"))
                    )
                )
            }
            // Registrations held back are left to the note under the list, as the terminal's.
            machine.waitingPositions.filter { it.index < index }.forEach { position ->
                val available = position.registrations.filter(::managementCanEnterPlaying)
                if (available.isNotEmpty()) {
                    add(
                        ResultRow(
                            OperationIcon.END_ROUND,
                            PrimaryText,
                            available.joinToString("、") { it.displayId },
                            listOf(ResultOutcome("补记一轮游玩，回到队尾"))
                        )
                    )
                }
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
    SheetActions(
        confirmText = "确认",
        onConfirm = {
            scope.send(
                ManagementTerminalActionRequest(
                    action = ManagementQueueAction.ADVANCE_TO_WAITING_POSITION,
                    machine = machine,
                    registrationIds = registrations.map { it.registrationId },
                    reason = "管理端推进至指定等待位置"
                ),
                "推进至指定等待位置",
                bannerSubject
            )
        },
        onCancel = onCancel,
        icon = OperationIcon.ADVANCE_TO_POSITION
    )
}

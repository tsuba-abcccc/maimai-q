package com.abcccc.maimaiqueue

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.HeaderButton
import com.abcccc.maimaiqueue.phone.NoticeBox
import com.abcccc.maimaiqueue.phone.NoticeTone
import com.abcccc.maimaiqueue.phone.PageGutter
import com.abcccc.maimaiqueue.phone.PositionRow
import com.abcccc.maimaiqueue.phone.RegistrationTile
import com.abcccc.maimaiqueue.phone.TabPageHeader
import kotlinx.coroutines.delay
import java.time.ZoneId

// 排队登记 of the management app (docs/plans/management-redesign-2026-12.md, 二 排队状态; mockup
// m_queue): the venue and its terminal, the result banner, the notices, and the machine cards drawn
// as the player app draws them. A registration, a position or a machine opens its
// own sheet (ManagementQueueSheets.kt); 创建登记 and 调整等待顺序 are full pages.

/** The plus of 添加 (blocked players, player profiles); 加入排队 has OperationIcon.JOIN_QUEUE. */
internal val ManagementQueuePlusIcon: ImageVector by lazy {
    strokeIcon("ManagementQueuePlus", OperationIconPath("M12 5v14M5 12h14"))
}

/** The pencil at the top right of a sheet (app-pencil of the mockup). */
internal val ManagementQueuePencilIcon: ImageVector by lazy {
    strokeIcon("ManagementQueuePencil", OperationIconPath("M4 20h4L19 9a2.83 2.83 0 0 0-4-4L4 16v4zM13.5 6.5l4 4"))
}

/** The three lines a position is dragged by on 调整等待顺序. */
internal val ManagementQueueDragIcon: ImageVector by lazy {
    strokeIcon("ManagementQueueDrag", OperationIconPath("M5 8h14M5 12h14M5 16h14"))
}

/** Why every queue operation is grey when the management identity may not change the queue. */
internal const val MANAGEMENT_QUEUE_NO_EDIT_REASON = "当前管理身份没有修改队列的权限。"

/** The tab 排队登记. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ManagementQueueTab(state: ManagementState) {
    val overview = state.overview
    // Tick boxes show the value tapped until the overview shows it (requestedTicks).
    LaunchedEffect(overview) { overview?.let(state.requestedTicks::forgetShown) }
    var sheet by remember { mutableStateOf<ManagementQueueSheet?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var selectedGroupId by remember { mutableStateOf<String?>(null) }
    val nowMillis = rememberManagementQueueClock()
    // The 30-second refresh runs in ManagementApp, for every tab.
    Box(Modifier.fillMaxSize().background(PageBackground).statusBarsPadding()) {
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                if (state.configured) {
                    refreshing = true
                    state.refresh { refreshing = false }
                }
            },
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = PageGutter).padding(bottom = 24.dp)
            ) {
                val createReason = overview?.let { managementCreateRegistrationReason(it) } ?: ""
                TabPageHeader("排队登记") {
                    HeaderButton(
                        "加入排队",
                        enabled = overview != null && createReason.isEmpty(),
                        icon = OperationIcon.JOIN_QUEUE.imageVector,
                        secondary = true
                    ) {
                        when {
                            overview == null -> Unit
                            createReason.isEmpty() -> state.open(ManagementPage.CreateRegistration)
                            else -> state.fail(createReason, "暂不能加入排队")
                        }
                    }
                }
                VenuePickerLink(state)
                if (overview == null) {
                    Text(
                        if (state.loading) "正在读取" else "暂时无法读取排队状态，下拉可重新读取。",
                        color = TertiaryText,
                        fontSize = QueueTextSize.Body,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 40.dp)
                    )
                } else {
                    QueueVenueLines(overview, state.serverUnreachable, !state.canChoose)
                    // A1 of management-additions: operations waiting for the terminal.
                    ManagementPendingCommandsRow(state, overview)
                    QueueNotices(overview, nowMillis, state.serverUnreachable, state::viewTest)
                    val groups = overview.terminalSettings.machineGroups.filter { group ->
                        overview.machines.any { it.groupId == group.id }
                    }
                    val groupId = selectedGroupId?.takeIf { id -> groups.any { it.id == id } }
                        ?: overview.terminalSettings.defaultMachineGroupId.takeIf { id -> groups.any { it.id == id } }
                        ?: groups.firstOrNull()?.id
                    if (groups.size > 1) {
                        QueueGroupSwitcher(groups, groupId, overview.machines) { selectedGroupId = it }
                    }
                    val machines = if (groups.size > 1) overview.machines.filter { it.groupId == groupId } else overview.machines
                    machines.forEach { machine ->
                        QueueMachineCard(state, overview, machine, nowMillis, onSheet = { sheet = it })
                    }
                }
            }
        }
    }
    val current = sheet
    if (current != null && overview != null) {
        ManagementQueueSheetHost(state, overview, current, nowMillis, onChange = { sheet = it })
    }
}

/**
 * Where a closed 登记排队 can be opened again: the 设置 tab only offers the switch when the terminal
 * has been taken over and the token may control registration (ManagementSettingsAccess).
 */
internal fun managementRegistrationReopenPlace(overview: ManagementOverview): String =
    if (ManagementSettingsAccess(overview).can(overview.capabilities.registrationControl)) {
        "可在现场终端或管理端的“设置”中开启。"
    } else {
        "请在现场终端开启。"
    }

/** Why 创建登记 is grey, or an empty string. */
internal fun managementCreateRegistrationReason(overview: ManagementOverview): String = when {
    !overview.capabilities.queueEditAll -> MANAGEMENT_QUEUE_NO_EDIT_REASON
    !overview.registrationOpen -> "登记排队已关闭。${managementRegistrationReopenPlace(overview)}"
    overview.machines.none { it.operational } -> "当前没有正常使用的机台。"
    else -> ""
}

/** The current time, renewed every 15 seconds: enough for 已游玩 N 分钟. */
@Composable
internal fun rememberManagementQueueClock(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            now = System.currentTimeMillis()
        }
    }
    return now
}

/**
 * The venue, and whether its terminal is online. While the server cannot be reached the queue
 * shown is the last one read and the terminal's state is not known: the line says so instead.
 */
@Composable
private fun QueueVenueLines(overview: ManagementOverview, serverUnreachable: Boolean, showName: Boolean) {
    if (showName) Text(overview.venueName, color = SecondaryText, fontSize = QueueTextSize.Control, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
    // The terminal being offline is said here once, in red, with what it means for the operations
    // sent from here (review 2026-12-22: no second, coloured card).
    val offline = serverUnreachable || !overview.terminalOnline
    // No dot (maintainer 2026-12-22: “这圆点是什么，不要滥用”): offline is said in red words.
    Row(Modifier.padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        val registrations = overview.machines.sumOf { it.registrationCount }
        val status = when {
            serverUnreachable -> "暂时无法连接服务端。"
            overview.terminalOnline -> "现场终端在线"
            else -> "现场终端离线"
        }
        val line = if (serverUnreachable) status else joinDetail(status, "${overview.machines.size} 台机台", "当前共 $registrations 份登记")
        Text(
            androidx.compose.ui.text.buildAnnotatedString {
                append(line)
                if (offline) addStyle(androidx.compose.ui.text.SpanStyle(color = Destructive), 0, status.length)
            },
            color = SecondaryText,
            fontSize = QueueTextSize.Caption,
            lineHeight = 18.sp
        )
    }
    if (!serverUnreachable && !overview.terminalOnline) {
        Text(
            "页面显示上次同步时的队列状态。现场终端恢复连接后才会处理在管理端提交的操作。",
            color = SecondaryText,
            fontSize = QueueTextSize.Caption,
            lineHeight = 17.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

/** Registration closed, outside business hours, terminal offline, test sync. */
@Composable
private fun QueueNotices(
    overview: ManagementOverview,
    nowMillis: Long,
    serverUnreachable: Boolean,
    onViewTest: (String) -> Unit
) {
    val hours = evaluateBusinessHours(overview.terminalSettings.businessHours, nowMillis, ZoneId.systemDefault())
    when {
        hours.closingGracePeriod -> NoticeBox(
            "今日营业时间已结束",
            "闭店收尾期间不再接收新登记。所有机台均无登记时，登记排队会自动关闭。如果闭店 20 分钟后仍有登记，剩余的登记会自动移除，登记排队随之关闭。",
            NoticeTone.WARNING
        )
        hours.outsideBusinessHours && overview.registrationOpen -> NoticeBox(
            "不在营业时间",
            "登记排队已在营业时间外手动开启。",
            NoticeTone.WARNING
        )
        hours.outsideBusinessHours -> NoticeBox(
            "不在营业时间",
            "登记排队已关闭。${managementRegistrationReopenPlace(overview)}",
            NoticeTone.WARNING
        )
        !overview.registrationOpen -> NoticeBox(
            "未使用登记排队",
            "登记排队已关闭。${managementRegistrationReopenPlace(overview)}",
            NoticeTone.WARNING
        )
    }
    // While the app looks at the test (查看测试数据, 1.4.0), the line over the page says so.
    overview.testSession?.takeIf { !it.viewing }?.let { session ->
        NoticeBox(null, session.notice, NoticeTone.WARNING)
        val sessionId = session.sessionId
        if (session.canView && sessionId != null) {
            Box(
                Modifier.padding(top = 4.dp).clip(RoundedCornerShape(10.dp)).clickable { onViewTest(sessionId) }
                    .padding(horizontal = 13.dp, vertical = 10.dp)
            ) {
                Text("查看测试数据", color = SystemBlue, fontSize = QueueTextSize.Body, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** The grey track with one cell a group, as the player app's. */
@Composable
private fun QueueGroupSwitcher(
    groups: List<MachineGroupConfiguration>,
    selectedId: String?,
    machines: List<ManagementMachine>,
    onSelect: (String) -> Unit
) {
    Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(DisabledBackground).padding(3.dp)) {
        groups.forEach { group ->
            val selected = group.id == selectedId
            val inGroup = machines.filter { it.groupId == group.id }
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                    .background(if (selected) CardBackground else Color.Transparent)
                    .clickable { onSelect(group.id) }.padding(vertical = 6.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(group.name, color = PrimaryText, fontSize = QueueTextSize.Control, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
                Text(
                    "${inGroup.size} 台机台·${inGroup.sumOf { it.registrationCount }} 份登记",
                    color = SecondaryText,
                    fontSize = QueueTextSize.Label,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 14.sp
                )
            }
        }
    }
}

@Composable
private fun QueueMachineCard(
    state: ManagementState,
    overview: ManagementOverview,
    machine: ManagementMachine,
    nowMillis: Long,
    onSheet: (ManagementQueueSheet) -> Unit
) {
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBackground).padding(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { onSheet(ManagementQueueSheet.Machine(machine.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(com.abcccc.maimaiqueue.phone.machineHeadingText(machine.name), color = PrimaryText, fontSize = QueueTextSize.SectionTitle, fontWeight = FontWeight.SemiBold, lineHeight = 26.sp)
                    Text("›", color = TertiaryText, fontSize = QueueTextSize.SectionTitle, modifier = Modifier.padding(start = 3.dp))
                }
                Text(managementMachineSummary(machine), color = SecondaryText, fontSize = QueueTextSize.Caption, lineHeight = 18.sp, modifier = Modifier.padding(top = 1.dp))
            }
            QueueRoundButton(overview, machine, onSheet)
        }
        // Said once, in the terminal's light orange container and words (machine summary and the
        // playing position say nothing more), with the reason the operator needs.
        if (!machine.operational) {
            Column(
                Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(WarningBackground)
                    .padding(11.dp)
            ) {
                Text("机台已停止使用", color = WarningText, fontSize = QueueTextSize.Caption, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "停止原因：${managementStopReasonLabel(machine.stopReason, machine.stopReasonDetail)}。" +
                        "玩家仍可退出排队或将登记转至其他机台。未签到的线上登记暂不能转至其他机台。",
                    color = WarningText,
                    fontSize = QueueTextSize.Caption,
                    lineHeight = 17.sp
                )
            }
        }
        PositionRow(
            label = managementPositionName(machine, null),
            sub = when {
                machine.playing.isEmpty() -> null
                !overview.terminalOnline -> "待更新"
                !machine.operational -> null
                else -> managementPlayingTime(machine, nowMillis)
            },
            playing = true,
            // Past the 20 minutes of a round, as the player app marks it.
            overtime = overview.terminalOnline && machine.operational && machine.playing.isNotEmpty() &&
                machine.playingStartedAtMillis?.let { nowMillis - it > 20 * 60_000L } == true,
            onClick = { onSheet(ManagementQueueSheet.Position(machine.id, null)) }
        ) {
            if (machine.playing.isEmpty()) {
                Text("暂无登记", color = TertiaryText, fontSize = QueueTextSize.Caption, modifier = Modifier.padding(8.dp))
            } else {
                val alone = machine.playing.size == 1
                machine.playing.forEach { registration ->
                    QueueTile(state, registration, alone, Modifier.weight(1f, fill = alone)) {
                        onSheet(ManagementQueueSheet.Registration(machine.id, registration.registrationId))
                    }
                }
            }
        }
        // The waiting order as the terminal's home screen shows it: with the grey previews of the
        // other machine of a pair, numbered with them, and the 共同游玩预览 of a position.
        managementShownPositions(overview, machine).forEach { position ->
            val ownIndex = position.ownIndex
            PositionRow(
                label = managementPositionName(machine, position.number),
                // As on the terminal's home, the wait is said in the position menu, not here
                // (maintainer 2026-12-22: “这个估时太挤了吧”).
                sub = null,
                playing = false,
                overtime = false,
                // A position that shows a preview of the other machine is not yet a position of
                // this machine (the terminal does not open it either).
                onClick = if (position.pairedPreviews.isEmpty() && ownIndex != null) {
                    { onSheet(ManagementQueueSheet.Position(machine.id, ownIndex)) }
                } else {
                    null
                }
            ) {
                val alone = position.registrations.size + position.pairedPreviews.size +
                    (if (position.commonPlayPreview != null) 1 else 0) == 1
                position.registrations.forEach { registration ->
                    QueueTile(
                        state,
                        registration,
                        alone,
                        Modifier.weight(1f, fill = alone),
                        arrangement = managementArrangementNotice(overview, machine, registration)
                    ) {
                        onSheet(ManagementQueueSheet.Registration(machine.id, registration.registrationId))
                    }
                }
                position.pairedPreviews.forEach { preview ->
                    QueuePreviewTile(preview.displayId, managementPairedPreviewLine(preview), alone, Modifier.weight(1f, fill = alone)) {
                        // The registration itself, at the other machine.
                        onSheet(ManagementQueueSheet.Registration(machine.pairedMachineId ?: machine.id, preview.registrationId))
                    }
                }
                position.commonPlayPreview?.let { preview ->
                    // As the terminal's: it only shows who is expected to play with them.
                    QueuePreviewTile(preview.displayId, "共同游玩预览", alone, Modifier.weight(1f, fill = alone)) {}
                }
            }
        }
    }
}

/** 结束本轮, or 进入游玩位置 while nobody plays and someone waits (soft blue, small). */
@Composable
private fun QueueRoundButton(overview: ManagementOverview, machine: ManagementMachine, onSheet: (ManagementQueueSheet) -> Unit) {
    val ending = machine.playing.isNotEmpty()
    if (!ending && machine.waiting.isEmpty()) return
    val title = if (ending) "结束本轮" else "进入游玩位置"
    val icon = if (ending) OperationIcon.END_ROUND else OperationIcon.ENTER_PLAYING
    // As the terminal's: 进入游玩位置 also needs a group that can enter (nextGroupKeys).
    val enabled = overview.capabilities.queueEditAll && machine.operational &&
        (ending || managementNextWaitingGroup(machine).isNotEmpty())
    val color = if (enabled) SystemBlue else TertiaryText
    Row(
        Modifier.padding(start = 8.dp).height(38.dp).clip(RoundedCornerShape(11.dp))
            .background(if (enabled) SoftBlue else DisabledBackground)
            .clickable(enabled = enabled) {
                if (ending) onSheet(ManagementQueueSheet.EndRound(machine.id)) else onSheet(ManagementQueueSheet.EnterPlaying(machine.id))
            }
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        // The mockup's .btn-s.small: 15 at the apps' 86 % (12.9), the icon 6 from it.
        OperationIconImage(icon, color, 16.dp)
        Spacer(Modifier.width(6.dp))
        Text(title, color = color, fontSize = QueueTextSize.Control, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun QueueTile(
    state: ManagementState,
    registration: ManagementRegistration,
    alone: Boolean,
    modifier: Modifier,
    /** 可能转至 B3, set in blue as the terminal and the player app set it. */
    arrangement: String? = null,
    onClick: () -> Unit
) {
    val (background, toneColor) = managementTileColors(registration)
    val overview = state.overview
    val names = remember(overview) { overview?.let(::managementRegistrationNames).orEmpty() }
    RegistrationTile(
        name = registration.displayId,
        smallLine = managementTileLine(registration, names, arrangement),
        background = background,
        smallColor = if (arrangement != null && toneColor == SecondaryText) SystemBlue else toneColor,
        own = false,
        preview = false,
        alone = alone,
        modifier = modifier,
        busy = state.isPending(registration.registrationId),
        onClick = onClick
    )
}

/** A grey block that is not a registration of this position: a preview (the player app's). */
@Composable
private fun QueuePreviewTile(name: String, smallLine: String, alone: Boolean, modifier: Modifier, onClick: () -> Unit) {
    RegistrationTile(
        name = name,
        smallLine = smallLine,
        background = DisabledBackground,
        smallColor = SecondaryText,
        own = false,
        preview = true,
        alone = alone,
        modifier = modifier,
        onClick = onClick
    )
}

// Shared by the sheets and pages of 排队登记 ----------------------------------------------------

/** 游玩位置 A, or 位置 A2 for the waiting position numbered [index] (from 1). */
internal fun managementPositionName(machine: ManagementMachine, index: Int?): String =
    if (index == null) "游玩位置 ${machine.id}" else "位置 ${machine.id}$index"

/**
 * [machine]'s own waiting position [index] named as the terminal's home screen numbers it, the
 * previews of the other machine of a pair counted (位置 B4 where the machine's own order has it third).
 */
internal fun managementPositionName(overview: ManagementOverview, machine: ManagementMachine, index: Int?): String {
    if (index == null) return managementPositionName(machine, null)
    val number = managementShownPositions(overview, machine).firstOrNull { it.ownIndex == index }?.number ?: index
    return managementPositionName(machine, number)
}

/** Where [registration] stands, named as the terminal's home screen names it (its shownPositionNames). */
internal fun managementRegistrationPositionName(
    overview: ManagementOverview,
    machine: ManagementMachine,
    registration: ManagementRegistration
): String {
    if (machine.playing.any { it.registrationId == registration.registrationId }) return managementPositionName(machine, null)
    val number = managementShownPositions(overview, machine)
        .firstOrNull { position -> position.registrations.any { it.registrationId == registration.registrationId } }?.number
        ?: machine.waitingPositions.firstOrNull { position ->
            position.registrations.any { it.registrationId == registration.registrationId }
        }?.index
    return managementPositionName(machine, number)
}

/**
 * The small line of a tile, in the player app's order (QueueSnapshot.registrationLabel); [names]
 * the nicknames of the venue's registrations by id, for 将越过“…”; [arrangement] 可能转至 B3, which
 * stands in place of the rest (managementArrangementNotice).
 */
internal fun managementTileLine(registration: ManagementRegistration, names: Map<String, String>, arrangement: String? = null): String = when {
    registration.pendingCheckIn -> "线上登记·待签到"
    registration.temporarilyAway -> "暂时离开"
    registration.skipsOneTurn -> "将轮空一次"
    registration.deferredOnce -> "将暂缓一次"
    arrangement != null -> arrangement
    else -> managementPassingTileText(registration, names) ?: managementPlainTileLine(registration)
}

/**
 * Who [registration] plays with, as the terminal's registration menu tags it: its fixed partner,
 * the registration playing beside it, the one sharing its waiting position, or the one expected
 * to play with it (共同游玩预览). As the terminal (registrationPlayArrangement), the waiting
 * position is the machine's own. Null without one.
 */
internal fun managementPartnerTag(overview: ManagementOverview, machine: ManagementMachine, registration: ManagementRegistration): String? {
    val id = registration.registrationId
    managementFixedPartner(registration, machine.playing + machine.waiting)?.let { return "与“${it.displayId}”共同游玩" }
    if (registration.position == "PLAYING") {
        return machine.playing.firstOrNull { it.registrationId != id }?.let { "正在与“${it.displayId}”共同游玩" }
    }
    val position = machine.waitingPositions.firstOrNull { candidate -> candidate.registrations.any { it.registrationId == id } }
        ?: return null
    position.registrations.firstOrNull { it.registrationId != id }?.let { return "将与“${it.displayId}”共同游玩" }
    // The registration expected to play with it may be playing now (it plays again after its round).
    val preview = managementCommonPlayPreviewId(position.commonPlayPreview)?.let { previewId ->
        (machine.playing + machine.waiting).firstOrNull { it.registrationId == previewId }
    }
    return preview?.let { "预计与“${it.displayId}”共同游玩" }
}

/**
 * The move a preview at the other machine announces, as the terminal's registration menu words
 * it: from a time on, at any moment once that time has passed, or held while a round runs long
 * (no time then). Null when nothing is announced.
 */
internal fun managementArrangementAnnouncement(announced: Boolean, notBeforeMillis: Long?, nowMillis: Long): PairedMachineArrangementAnnouncement? = when {
    !announced -> null
    notBeforeMillis == null -> PairedMachineArrangementAnnouncement.Held
    notBeforeMillis <= nowMillis -> PairedMachineArrangementAnnouncement.AnyMoment
    else -> PairedMachineArrangementAnnouncement.NotBefore(
        java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA).format(java.util.Date(notBeforeMillis))
    )
}

/**
 * The terminal's line in a registration's menu while the system may arrange it between the two
 * machines (pairedMachineArrangementStatusText): that it is allowed, then that it waits for a
 * round, the move a preview announces (in blue), or that a preview will show, then where it is
 * cancelled. Null when it is not allowed, for a 临时登记, or when the machine has no pair.
 */
internal fun managementPairedStatus(
    overview: ManagementOverview,
    machine: ManagementMachine,
    registration: ManagementRegistration,
    nowMillis: Long
): PairedMachineArrangementStatusText? {
    if (!registration.alsoQueuesAtPairedMachine || registration.registrationType == "TEMPORARY") return null
    val partnerId = machine.pairedMachineId ?: return null
    return pairedMachineArrangementStatusText(
        pairedMachineName = overview.machines.firstOrNull { it.id == partnerId }?.name ?: "机台 $partnerId",
        waitsForNextRound = registration.skipsPairedMachineThisRound,
        announcement = managementArrangementAnnouncement(
            managementArrangementAnnounced(registration),
            managementArrangementNotBefore(registration),
            nowMillis
        ),
        previewPosition = managementPairedPreviewPosition(overview, registration.registrationId)
    )
}

/** The rest of the order: an earlier no-show, then 固定组合, then the play preference. */
private fun managementPlainTileLine(registration: ManagementRegistration): String = when {
    registration.noShowCount > 0 -> "未到场 ${registration.noShowCount} 次"
    registration.fixedPair -> "固定组合"
    else -> managementPreferenceLabel(registration.preference)
}

/**
 * 将越过“小王”, or 将越过“小王”等 2 份登记, for a waiting registration that will pass others (the
 * player app's registrationPassingText and SoloPassCopy.tileText); null otherwise.
 */
internal fun managementPassingTileText(registration: ManagementRegistration, names: Map<String, String>): String? {
    if (registration.passingOver.isEmpty() || registration.position == "PLAYING") return null
    val first = names[registration.passingOver[0]]?.takeIf { it.isNotEmpty() } ?: return null
    val count = registration.passingOver.size
    return if (count > 1) "将越过“$first”等 $count 份登记" else "将越过“$first”"
}

/** The nicknames of every registration of the venue, by id. */
internal fun managementRegistrationNames(overview: ManagementOverview): Map<String, String> =
    overview.machines.flatMap { it.playing + it.waiting }.associate { it.registrationId to it.displayId }

/**
 * What letting others pass means for [registrationId] now, from the passes the server's queue
 * shows (the player app's SoloPassCopy.statesByRegistrationId): who passes it in the playing
 * position, who will pass it, or only that it is turned on.
 */
internal fun managementPassingState(overview: ManagementOverview, registrationId: String): SoloPassingState {
    var playing: SoloPassingState? = null
    var scheduled: SoloPassingState? = null
    overview.machines.forEach { machine ->
        val groups = listOf(true to machine.playing) + machine.waitingPositions.map { false to it.registrations }
        groups.forEach { (isPlaying, registrations) ->
            registrations.forEach { registration ->
                val front = registrations.firstOrNull { it !== registration } ?: return@forEach
                if (registrationId in registration.passingOver) {
                    if (isPlaying && playing == null) {
                        playing = SoloPassingState.Playing(front = front.displayId, passer = registration.displayId)
                    } else if (!isPlaying && scheduled == null) {
                        scheduled = SoloPassingState.Scheduled(front = front.displayId, passer = registration.displayId)
                    }
                }
            }
        }
    }
    return playing ?: scheduled ?: SoloPassingState.Enabled
}

/** Whether the registration is postponed in one of the three ways. */
internal fun managementPostponed(registration: ManagementRegistration): Boolean =
    registration.temporarilyAway || registration.skipsOneTurn || registration.deferredOnce

// The terminal's rules for who plays next, as far as the overview tells them -----------------------

/** Whether [registration] can enter a playing position now (the terminal's canEnterPlayingPosition). */
internal fun managementCanEnterPlaying(registration: ManagementRegistration): Boolean =
    !registration.pendingCheckIn && !managementPostponed(registration)

/**
 * Who enters the playing position of [machine] next, in waiting order; empty when nobody can.
 * The terminal's own group (RoundPlanner.nextWaitingGroup, or QueueEngine.nextWaitingGroup on a
 * pair of machines) where the server forwards it ([ManagementRegistration.nextGroup]), less the
 * pending online registrations it also marks, which cannot enter. From a server that does not
 * forward it: the first waiting position whose registrations can all enter (the terminal's
 * firstAvailableWaitingPositionIndex), which differs only where a pass the check before it
 * refuses is shown, or the other machine of a pair sends or takes a registration.
 */
internal fun managementNextWaitingGroup(machine: ManagementMachine): List<ManagementRegistration> {
    val waiting = machine.waiting
    if (waiting.any { it.nextGroup != null }) {
        return waiting.filter { it.nextGroup == true && managementCanEnterPlaying(it) }
    }
    return machine.waitingPositions.firstOrNull { position ->
        position.registrations.isNotEmpty() && position.registrations.all(::managementCanEnterPlaying)
    }?.registrations.orEmpty()
}

internal fun managementEnterPlayingText(machine: ManagementMachine): String {
    val entering = managementNextWaitingGroup(machine)
    if (entering.isEmpty()) return "当前没有可以进入游玩位置的登记。"
    val names = managementQuotedNames(entering)
    val position = managementPositionName(machine, null)
    val target = if (machine.name == "机台 ${machine.id}") position else " ${machine.name} 的$position"
    // With a paired machine the round may take a registration listed under the other machine,
    // which this machine's list does not show, so nobody is named.
    if (machine.pairedMachineId != null) return "下一轮的登记将进入$target。"
    return "${names}的登记将进入$target。"
}

/**
 * Whether [registration] of [machine] may be recorded as absent (the terminal's canMarkNoShow):
 * it can enter a playing position, and it plays now or is in the group that enters next.
 */
internal fun managementCanMarkNoShow(machine: ManagementMachine, registration: ManagementRegistration): Boolean {
    if (!managementCanEnterPlaying(registration)) return false
    if (machine.playing.any { it.registrationId == registration.registrationId }) return true
    return managementNextWaitingGroup(machine).any { it.registrationId == registration.registrationId }
}

/**
 * Why the 未到场 button on removing [registrations] of [machine] cannot be used, or empty when it
 * can (the terminal's noShowUnavailableReason, maintainer 2026-12-14): the machine is stopped, a
 * registration is postponed or still to check in, or it is not their turn yet.
 */
internal fun managementRemovalNoShowReason(machine: ManagementMachine, registrations: List<ManagementRegistration>): String =
    when {
        !machine.operational -> MANAGEMENT_QUEUE_MACHINE_STOPPED_REASON
        else -> managementNoShowUnavailableReason(registrations).ifEmpty {
            when {
                registrations.isNotEmpty() && registrations.all { managementCanMarkNoShow(machine, it) } -> ""
                registrations.size > 1 -> "现在还未轮到这个位置中的玩家游玩，不能记录为未到场。"
                else -> "现在还未轮到这名玩家游玩，不能记录为未到场。"
            }
        }
    }

/**
 * Why [registrations] cannot be recorded as absent because of their own state, in the
 * terminal's words (unavailableNoShowExplanation); empty when nothing stands in the way.
 */
internal fun managementNoShowUnavailableReason(registrations: List<ManagementRegistration>): String {
    val subject = if (registrations.size > 1) "这组登记" else "这份登记"
    val away = registrations.any { it.temporarilyAway }
    val deferred = registrations.any { it.deferredOnce }
    val skips = registrations.any { it.skipsOneTurn }
    return when {
        registrations.any { it.pendingCheckIn } -> "${if (registrations.size > 1) subject else "这份线上登记"}尚未完成现场签到，不会进入游玩位置，不能记录为未到场。"
        listOf(away, deferred, skips).count { it } > 1 ->
            "这组登记中有暂缓一次、轮空一次或暂时离开的登记，本次不会进入游玩位置，不能记录为未到场。"
        away -> "${subject}处于暂时离开状态，本次不会进入游玩位置，不能记录为未到场。"
        skips -> "${subject}将轮空一次，本次会移至队尾，不能记录为未到场。"
        deferred -> "${subject}将暂缓一次，本次机会会被跳过，不能记录为未到场。"
        else -> ""
    }
}

/**
 * Whether 推进至此位置 is offered for the waiting position [index] of [machine] holding
 * [registrations] (the terminal's canAdvanceToPlaying): a machine for two whose round has gone
 * past 20 minutes, a position after the first that is not the group entering next, and whose
 * registrations can all enter. (The terminal also asks that the position on screen is one of
 * the real ones; the overview shows only the positions on screen.)
 */
internal fun managementCanAdvanceTo(
    machine: ManagementMachine,
    index: Int?,
    registrations: List<ManagementRegistration>,
    nowMillis: Long
): Boolean {
    if (index == null || registrations.isEmpty() || machine.capacity != 2) return false
    val played = managementPlayedMinutes(machine, nowMillis) ?: return false
    val next = managementNextWaitingGroup(machine).map { it.registrationId }
    return played > 20 &&
        machine.waitingPositions.firstOrNull()?.index != index &&
        registrations.map { it.registrationId }.toSet() != next.toSet() &&
        registrations.all(::managementCanEnterPlaying)
}

/** A position found again by the registrations it held when its sheet opened. */
internal data class ManagementPinnedPosition(val index: Int?, val registrations: List<ManagementRegistration>)

/**
 * The position of [machine] that still holds exactly [pinned], in that order: the playing
 * position ([playing]) while its registrations are those, or the waiting position that holds
 * them (wherever it now stands). Null when none does: the sheet must not act on whoever is
 * there now.
 */
internal fun managementPinnedPosition(machine: ManagementMachine, playing: Boolean, pinned: List<String>): ManagementPinnedPosition? {
    if (playing) {
        return ManagementPinnedPosition(null, machine.playing).takeIf { machine.playing.map { it.registrationId } == pinned }
    }
    if (pinned.isEmpty()) return null
    return machine.waitingPositions.firstOrNull { position -> position.registrations.map { it.registrationId } == pinned }
        ?.let { ManagementPinnedPosition(it.index, it.registrations) }
}

/**
 * What a round sheet was opened on: who plays and who enters next. 结束本轮 and 进入游玩位置
 * act only while both are as they were (the terminal's RoundPlan.applyTo refuses an older plan).
 */
internal data class ManagementRoundPin(val playing: List<String>, val entering: List<String>)

internal fun managementRoundPin(machine: ManagementMachine): ManagementRoundPin = ManagementRoundPin(
    machine.playing.map { it.registrationId },
    managementNextWaitingGroup(machine).map { it.registrationId }
)

/** The tile's background and the colour of its small line: teal online, orange postponed. */
internal fun managementTileColors(registration: ManagementRegistration): Pair<Color, Color> = when {
    registration.pendingCheckIn -> OnlineRegistrationStatusBackground to OnlineRegistrationStatusColor
    managementPostponed(registration) -> AbsenceStatusBackground to AbsenceStatusColor
    // An earlier no-show: the player app's warning tone, red small line on the plain tile.
    registration.noShowCount > 0 -> Color.White.copy(alpha = .88f) to NoShowStatusColor
    else -> Color.White.copy(alpha = .88f) to SecondaryText
}

internal fun managementPreferenceLabel(preference: String): String = when (preference) {
    "SOLO" -> "单人游玩"
    "ASK_EVERY_TIME" -> "每次询问"
    else -> "允许他人加入"
}

/** Whole minutes of the current round, or null without a round. */
/**
 * The terminal's playing time: 刚刚开始 (also while the start is not known), or 已游玩 N 分钟;
 * null while nobody plays or the machine is stopped.
 */
internal fun managementPlayingTime(machine: ManagementMachine, nowMillis: Long): String? {
    if (machine.playing.isEmpty() || !machine.operational) return null
    val minutes = managementPlayedMinutes(machine, nowMillis)
    return if (minutes == null || minutes == 0L) "刚刚开始" else "已游玩 $minutes 分钟"
}

internal fun managementPlayedMinutes(machine: ManagementMachine, nowMillis: Long): Long? {
    if (machine.playing.isEmpty()) return null
    val started = machine.playingStartedAtMillis ?: return null
    return maxOf(0L, (nowMillis - started) / 60_000L)
}

/** N 个等待位置·M 份登记 or 当前空闲; a stopped machine says so in its notice, not here. */
internal fun managementMachineSummary(machine: ManagementMachine): String {
    val summary = "${machine.waitingPositions.count { it.registrations.isNotEmpty() }} 个等待位置·${machine.registrationCount} 份登记"
    return if (machine.registrationCount > 0) summary else "当前空闲"
}

internal fun managementStopReasonLabel(reason: String?, detail: String?): String = when (reason?.uppercase()) {
    null -> "原因未记录"
    "NOT_POWERED_ON" -> "机台未开机"
    "NETWORK_DISCONNECTED" -> "机台断网"
    "MAINTENANCE" -> "机台维护"
    "OTHER" -> detail?.trim()?.takeIf { it.isNotEmpty() } ?: "其他原因"
    else -> "原因未记录"
}

/** “小林”, or “Rin”和“Mika”. */
internal fun managementQuotedNames(registrations: List<ManagementRegistration>): String =
    registrations.joinToString("和") { "“${it.displayId}”" }

/** At most [limit] characters counted as code points, as the terminal counts them. */
internal fun managementLimitCodePoints(value: String, limit: Int): String {
    val count = value.codePointCount(0, value.length)
    if (count <= limit) return value
    return value.substring(0, value.offsetByCodePoints(0, limit))
}

// The two machines of a pair, as the terminal's home screen shows them ---------------------------

/** An entry of a machine's paired_waiting_positions: its own registration, or a preview of the other machine's. */
internal data class ManagementPairedEntry(val registrationId: String, val pairedPlacePreview: Boolean)

/**
 * A position of a machine's paired_waiting_positions (QueueCloudSync.buildPublicMachine): its waiting
 * order as the terminal shows it while registrations of the other machine of the pair are expected
 * to play here first. Those stay listed under their own machine and are only referred to here.
 */
internal data class ManagementPairedWaitingPosition(
    val entries: List<ManagementPairedEntry>,
    val estimatedWaitMinutes: Int?,
    val estimatedWaitUncertain: Boolean,
    /** The registration_id of its common_play_preview. */
    val commonPlayPreviewId: String? = null
)

/** A waiting position as the terminal's home screen shows it, numbered as it names it (位置 B3). */
internal data class ManagementShownPosition(
    val number: Int,
    /** The machine's own registrations in it. */
    val registrations: List<ManagementRegistration>,
    /** Registrations of the other machine of the pair expected to play here first (grey). */
    val pairedPreviews: List<ManagementRegistration>,
    /** The registration further back expected to play with this one (grey, 共同游玩预览). */
    val commonPlayPreview: ManagementRegistration?,
    val estimatedWaitMinutes: Int?,
    val estimatedWaitUncertain: Boolean,
    /** The machine's own waiting position of [registrations], which operations name; null for none. */
    val ownIndex: Int?
)

/*
 * The pair's waiting order (paired_waiting_positions) and a registration's announced move
 * (paired_arrangement_announced, paired_arrangement_not_before), as the overview forwards them
 * from the terminal's upload. A machine without the pair's order shows its own order.
 */
internal fun managementPairedWaitingPositions(machine: ManagementMachine): List<ManagementPairedWaitingPosition>? = machine.pairedWaitingPositions
internal fun managementArrangementAnnounced(registration: ManagementRegistration): Boolean = registration.pairedArrangementAnnounced
internal fun managementArrangementNotBefore(registration: ManagementRegistration): Long? = registration.pairedArrangementNotBeforeMillis

/**
 * The registration_id of a position's common_play_preview. The overview sends it as an object,
 * {registration_id, display_id}, which ManagementApi keeps as its text; an id alone is taken as it is.
 */
internal fun managementCommonPlayPreviewId(value: String?): String? {
    val text = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (!text.startsWith("{")) return text
    return runCatching { org.json.JSONObject(text).optString("registration_id") }.getOrNull()?.takeIf { it.isNotEmpty() }
}

/** [machine]'s waiting order as the terminal's home screen shows it (see the other overload). */
internal fun managementShownPositions(overview: ManagementOverview, machine: ManagementMachine): List<ManagementShownPosition> =
    managementShownPositions(
        machine,
        machine.pairedMachineId?.let { id -> overview.machines.firstOrNull { it.id == id } },
        managementPairedWaitingPositions(machine)
    )

/**
 * [machine]'s waiting order as the terminal's home screen shows it: its own positions, or, where the
 * terminal expects registrations of [partner] to play here first, [paired], numbered with their grey
 * previews (the player app's applyPairedWaitingPositions). Data that does not add up is not shown
 * half-way: the machine keeps its own order.
 */
internal fun managementShownPositions(
    machine: ManagementMachine,
    partner: ManagementMachine?,
    paired: List<ManagementPairedWaitingPosition>?
): List<ManagementShownPosition> {
    // The registration a position expects to play with may be playing now, as on the terminal
    // (it plays again after its round), so the playing positions are looked in too.
    val everyone = (machine.playing + machine.waiting + partner?.playing.orEmpty() + partner?.waiting.orEmpty())
        .associateBy { it.registrationId }
    val own = machine.waitingPositions.map { position ->
        ManagementShownPosition(
            number = position.index,
            registrations = position.registrations,
            pairedPreviews = emptyList(),
            commonPlayPreview = managementCommonPlayPreviewId(position.commonPlayPreview)?.let(everyone::get),
            estimatedWaitMinutes = position.estimatedWaitMinutes,
            estimatedWaitUncertain = position.estimatedWaitUncertain,
            ownIndex = position.index
        )
    }
    if (partner == null || partner.id != machine.pairedMachineId || paired.isNullOrEmpty()) return own
    val ownById = machine.waiting.associateBy { it.registrationId }
    val partnerById = partner.waiting.associateBy { it.registrationId }
    var ownCount = 0
    var previewCount = 0
    val shown = paired.mapIndexed { index, position ->
        val registrations = mutableListOf<ManagementRegistration>()
        val previews = mutableListOf<ManagementRegistration>()
        position.entries.forEach { entry ->
            if (entry.pairedPlacePreview) {
                val preview = partnerById[entry.registrationId] ?: return own
                // A registration that gave up its place for this round holds none at this machine.
                if (preview.skipsPairedMachineThisRound) return own
                previews += preview
            } else {
                registrations += ownById[entry.registrationId] ?: return own
            }
        }
        if (registrations.isEmpty() && previews.isEmpty()) return own
        ownCount += registrations.size
        previewCount += previews.size
        val ids = registrations.map { it.registrationId }.toSet()
        ManagementShownPosition(
            number = index + 1,
            registrations = registrations,
            pairedPreviews = previews,
            commonPlayPreview = position.commonPlayPreviewId?.let(everyone::get),
            estimatedWaitMinutes = position.estimatedWaitMinutes,
            estimatedWaitUncertain = position.estimatedWaitMinutes != null && position.estimatedWaitUncertain,
            ownIndex = machine.waitingPositions.firstOrNull { candidate ->
                ids.isNotEmpty() && candidate.registrations.map { it.registrationId }.toSet() == ids
            }?.index
        )
    }
    if (ownCount != ownById.size || previewCount == 0) return own
    return shown
}

/** Where the other machine of a pair shows [registrationId]'s preview, such as B3; null without one. */
internal fun managementPairedPreviewPosition(overview: ManagementOverview, registrationId: String): String? {
    overview.machines.forEach { machine ->
        managementShownPositions(overview, machine)
            .firstOrNull { position -> position.pairedPreviews.any { it.registrationId == registrationId } }
            ?.let { return "${machine.id}${it.number}" }
    }
    return null
}

/** 可能转至 B3 on the tile of [registration] (see the other overload), from the overview. */
internal fun managementArrangementNotice(overview: ManagementOverview, machine: ManagementMachine, registration: ManagementRegistration): String? =
    managementArrangementNotice(
        machine,
        registration,
        announced = managementArrangementAnnounced(registration),
        previewPosition = { managementPairedPreviewPosition(overview, registration.registrationId) }
    )

/**
 * 可能转至 B3 for a waiting [registration] of [machine] that a preview at the other machine of the
 * pair announces as possibly moved there ([announced]), naming the preview's position, otherwise
 * the machine (the terminal's registrationTileNotices); null for any other. It is not said of a
 * pending online registration or a postponed one, whose own state comes first.
 */
internal fun managementArrangementNotice(
    machine: ManagementMachine,
    registration: ManagementRegistration,
    announced: Boolean,
    previewPosition: () -> String?
): String? {
    val partnerId = machine.pairedMachineId ?: return null
    if (!announced || !registration.alsoQueuesAtPairedMachine || registration.skipsPairedMachineThisRound) return null
    if (registration.pendingCheckIn || managementPostponed(registration)) return null
    if (machine.waiting.none { it.registrationId == registration.registrationId }) return null
    return pairedMachineArrangementTileNotice(previewPosition() ?: "机台 $partnerId")
}

/** The small line of a grey preview of the other machine: 暂停安排 while its count is held, else its play preference. */
internal fun managementPairedPreviewLine(
    preview: ManagementRegistration,
    announced: Boolean = managementArrangementAnnounced(preview),
    notBeforeMillis: Long? = managementArrangementNotBefore(preview)
): String = when {
    announced && notBeforeMillis == null -> PAIRED_PREVIEW_PAUSED_TILE_STATE
    preview.fixedPair -> "固定组合"
    else -> managementPreferenceLabel(preview.preference)
}

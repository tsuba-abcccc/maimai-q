package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import com.abcccc.maimaiqueue.QueueTextSize
import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import com.abcccc.maimaiqueue.SoftAction
import com.abcccc.maimaiqueue.ActionColor
import com.abcccc.maimaiqueue.MenuAction
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.AbsenceStatusBackground
import com.abcccc.maimaiqueue.AbsenceStatusColor
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.Destructive
import com.abcccc.maimaiqueue.DisabledBackground
import com.abcccc.maimaiqueue.NoShowStatusColor
import com.abcccc.maimaiqueue.OnlineRegistrationStatusBackground
import com.abcccc.maimaiqueue.OnlineRegistrationStatusColor
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.TertiaryText
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.WarningText
import com.abcccc.maimaiqueue.player.AccountRegistration
import com.abcccc.maimaiqueue.player.MachineGroup
import com.abcccc.maimaiqueue.player.QueueActionMode
import com.abcccc.maimaiqueue.player.QueueActions
import com.abcccc.maimaiqueue.player.QueueMachine
import com.abcccc.maimaiqueue.player.PlayerQueueAccess
import com.abcccc.maimaiqueue.player.QueuePageState
import com.abcccc.maimaiqueue.player.QueueRegistration
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.player.RegistrationLocation
import com.abcccc.maimaiqueue.player.RegistrationPlace
import com.abcccc.maimaiqueue.player.SelfState
import com.abcccc.maimaiqueue.player.WaitEstimateCopy
import com.abcccc.maimaiqueue.player.app.data.VenueScreenData
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.TabRow

// 排队状态 (design 2.2 and 4.1–4.2, mockup Q1–Q1-g). Every word comes from the website's queue page
// through QueueSnapshot (queueSnapshot.js) or QueueActions (queueActionAvailability.js).

/** What the tab shows, worked out from one reading (off the main thread in the caller). */
class QueueView(
    val data: VenueScreenData,
    val nowMillis: Long,
    val signedIn: Boolean,
    val venueName: String,
    /** 新登记预计等待 of each machine, from the snapshot (new_registration_estimated_wait_minutes). */
    val newRegistrationWaits: Map<String, Int?>,
    /**
     * The registrations are those of a profile kept on this phone without an account (1.4.0):
     * shown as a sign-in's, without the operations ([signedIn] is true then too).
     */
    val profileKept: Boolean = false
) {
    val snapshot = data.snapshot
    /**
     * The venue's name as the terminal's last upload gives it, as the website's heading reads it
     * from each snapshot; the name saved when the venue was added only until one is uploaded.
     */
    val headingVenueName: String = snapshot?.fields?.venue?.name?.takeIf(String::isNotEmpty) ?: venueName
    val state: QueuePageState? = snapshot?.let { QueueSnapshot.pageState(it, nowMillis, loading = false, loadError = data.loadError) }
    val machines: List<QueueMachine> = snapshot?.machines.orEmpty()
    val locations: List<RegistrationLocation> = QueueSnapshot.registrationLocations(machines)
    val namesById: Map<String, String> = QueueSnapshot.registrationNamesById(machines)
    private val ownIds = data.accountQueue?.registrations?.map { it.registrationId }.orEmpty()
    /** The player's own registrations, for the blue outline of their name tiles in a log. */
    val ownRegistrationIds: Set<String> = ownIds.toSet()
    val resolution = QueueSnapshot.accountSelfResolution(locations, ownIds)
    val ownRegistration: AccountRegistration? = data.accountQueue?.registrations?.singleOrNull()
    val selfState: SelfState? = state?.let {
        SelfState(
            location = resolution.location,
            identity = null,
            markedSelf = null,
            terminalOnline = it.terminalOnline,
            snapshotStale = it.snapshotStale,
            ambiguous = resolution.ambiguous,
            accountSessionActive = true,
            queueId = snapshot?.fields?.queueId,
            lastEvent = null,
            partnerText = QueueSnapshot.selfPartnerText(resolution.location),
            onlineCheckIn = it.onlineCheckIn,
            profileKept = profileKept
        )
    }

    /**
     * 玩家操作现场队列 (1.4.0): what the account's queue says of these operations; null where none
     * is offered (signed out, a kept profile, not queueing, switched off, an older terminal) or the
     * snapshot has no revision to send them against. Signed out or expired, the account's queue
     * read before still says what it said, until the next reading: not taken from it then.
     */
    val playerQueueAccess: PlayerQueueAccess? =
        if (!signedIn || data.sessionExpired || profileKept || data.queueRevision == null) null
        else data.accountQueue?.queue?.playerQueueActions

    /** The terminal is online by the snapshot and by the account's queue. */
    val operationsTerminalOnline: Boolean =
        state?.terminalOnline == true && (data.accountQueue?.queue?.terminalOnline ?: true)
}

@Composable
fun QueueStatusTab(
    view: QueueView,
    onSignIn: () -> Unit,
    onVenue: () -> Unit,
    onOwnAction: (QueueActionMode) -> Unit,
    onExplain: (String, String, OperationIcon) -> Unit,
    onOpenOwn: () -> Unit,
    onRegistration: (QueueMachine, QueueRegistration) -> Unit,
    onMachine: (QueueMachine) -> Unit,
    /** 加入排队 in the venue's card: the ways of joining. */
    onJoin: () -> Unit = {},
    /** Q3: a position of [QueueMachine]; null is its playing position. */
    onPosition: (QueueMachine, Int?) -> Unit = { _, _ -> },
    selectedGroupId: String?,
    onSelectGroup: (String) -> Unit,
    /** 扫码签到 of a registration waiting for check-in (Q1-b): the camera. */
    onScanCheckIn: () -> Unit = {},
    /** 绑定玩家账户 of a kept profile's card (A2, A3): A5. */
    onKeptBinding: () -> Unit = {},
    /** 登录 of A7 and of a kept profile that ended otherwise. */
    onKeptEnded: () -> Unit = {},
    /** 结束本轮 on 我的排队 while the player's registration plays (P1); null where not offered. */
    /** 结束本轮 in place of a machine's 新登记预计等待 (1.4.1); null shows the estimate. */
    machineRound: (QueueMachine) -> MachineRound? = { null },
    /**
     * While a command on the player's own registration runs (also after 在后台等待): the website's
     * progress line, under 我的排队's buttons, which wait for it; empty otherwise (OwnActions.runNotice).
     */
    ownRunNotice: String = ""
) {
    val state = view.state
    val snapshot = view.snapshot
    VenueCard(view, onVenue, onJoin)
    if (snapshot == null) {
        when {
            // The phone's own connection failed: not the terminal's absence.
            view.data.loadError -> StatusNoticeCard(staleNoticeTitle(true), staleNoticeText("", stale = false, loadError = true), WarningText)
            else -> FormCard { ListRow(title = if (view.data.loading) "正在连接现场终端" else "现场终端暂未接入") }
        }
        return
    }
    if (LocalTesting.current) {
        TestNoticeBox()
    }
    if (state != null && (state.snapshotStale || view.data.loadError)) {
        StatusNoticeCard(
            staleNoticeTitle(view.data.loadError),
            staleNoticeText(
                capturedTimeText(snapshot.fields.capturedAt, state.snapshotStale, view.nowMillis),
                state.snapshotStale,
                view.data.loadError
            ),
            titleColor = WarningText,
        )
    }
    if (state != null && (state.outsideBusinessHours || !state.registrationOpen)) {
        // As the website: the notice sits above the queue, which stays visible (outside business
        // hours the terminal may have opened registration again, or be finishing the queue). Only
        // a queue that takes no registrations and has none shows the notice alone (mockup Q1-f).
        if (!state.registrationOpen && QueueSnapshot.totalRegistrationCount(view.machines) == 0) {
            ClosedQueueNotice(state)
            return
        }
        StatusNoticeCard(
            closedQueueTitle(state),
            closedQueueText(state),
            titleColor = WarningText,
        )
    }
    MyQueueCard(view, onSignIn, onOwnAction, onExplain, onOpenOwn, onScanCheckIn, onKeptBinding, onKeptEnded, ownRunNotice)
    // 我的排队 has a heading, so what is under it has one too (maintainer 2026-12-27: “注意层级！！我的
    // 排队既然作为层级标题了，那下方的排队状态也应该有标题”).
    FormTitle("机台排队")
    val groups = snapshot.layout.groups
    val activeGroup = groups.firstOrNull { it.id == selectedGroupId } ?: groups.firstOrNull { group ->
        view.resolution.location?.machine?.groupId == group.id
    } ?: groups.firstOrNull { it.id == snapshot.layout.defaultGroupId } ?: groups.firstOrNull()
    if (groups.size > 1) GroupSwitcher(groups, activeGroup?.id, view, onSelectGroup)
    view.machines.filter { groups.size <= 1 || it.groupId == activeGroup?.id }.forEach { machine ->
        MachineCard(view, machine, onRegistration, onMachine, onPosition, machineRound(machine))
    }
    Spacer(Modifier.height(16.dp))
}

/**
 * The first thing on 排队状态: the venue (its name opens 当前机厅) and, in the same card, 加入排队, the
 * page's own operation. The button is 40 high and 12 from the card's three edges; it is a soft
 * button, since the one filled button of the page is 扫码 on the bar. Greyed where nobody can join
 * now, it still opens the ways of joining, which say why.
 */
@Composable
private fun VenueCard(view: QueueView, onVenue: () -> Unit, onJoin: () -> Unit) {
    val queue = view.state
    val joinable = queue != null && queue.terminalOnline && queue.registrationOpen
    FormCard(Modifier.padding(top = 8.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Large text on a narrow phone: the button goes under the venue, across the card.
            val stacked = maxWidth < 300.dp * LocalDensity.current.fontScale
            val venue: @Composable (Modifier) -> Unit = { modifier ->
                Column(
                    modifier.clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "当前机厅", onClick = onVenue)
                        .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
                ) {
                    VenueName(view.headingVenueName.ifEmpty { "当前机厅" })
                    if (view.snapshot != null) {
                        Text(
                            "${view.machines.size} 台机台·当前共 ${QueueSnapshot.totalRegistrationCount(view.machines)} 份登记",
                            color = SecondaryText, style = playerTextStyles.body2, modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
            if (stacked) {
                Column {
                    venue(Modifier.fillMaxWidth())
                    JoinButton(joinable, Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), minHeight = 48.dp, onClick = onJoin)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    venue(Modifier.weight(1f))
                    JoinButton(joinable, Modifier.padding(end = 12.dp), onClick = onJoin)
                }
            }
        }
    }
}

/** The venue's name in full, however long, with the › right after its last character. */
@Composable
private fun VenueName(name: String) {
    var tail by remember { mutableStateOf(IntOffset.Zero) }
    Box {
        Text(
            name, color = PrimaryText, style = playerTextStyles.headline1, modifier = Modifier.padding(end = 12.dp),
            onTextLayout = { layout ->
                val last = layout.lineCount - 1
                tail = IntOffset(layout.getLineRight(last).roundToInt(), ((layout.getLineTop(last) + layout.getLineBottom(last)) / 2f).roundToInt())
            },
        )
        Chevron(Modifier.offset { IntOffset(tail.x + 6.dp.roundToPx(), tail.y - 10.dp.roundToPx()) })
    }
}

@Composable
private fun JoinButton(enabled: Boolean, modifier: Modifier, minHeight: Dp = 40.dp, onClick: () -> Unit) {
    SoftButton("加入排队", OperationIcon.JOIN_QUEUE, if (enabled) ActionColor else com.abcccc.maimaiqueue.DisabledText, modifier, minHeight, onClick = onClick)
}

/**
 * The button inside a card: 40 high, a soft ground in the colour of its words, corner 12
 * (docs/mobile-ui-guide.md, 按钮). Compose widens what can be pressed to 48 by itself.
 */
@Composable
internal fun SoftButton(
    text: String,
    icon: OperationIcon?,
    color: Color,
    modifier: Modifier = Modifier,
    minHeight: Dp = 40.dp,
    /** What it lies on is not a card's white: the ground to draw instead of the soft one. */
    ground: Color? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier.heightIn(min = minHeight).clip(RoundedCornerShape(ControlCorner))
            .background(
                ground ?: when (color) {
                    com.abcccc.maimaiqueue.DisabledText -> DisabledBackground
                    Destructive -> com.abcccc.maimaiqueue.SoftRed
                    else -> SoftAction
                }
            )
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        IconLabel(text, icon, color, playerTextStyles.button)
    }
}

/** 扫码签到 on the bar: signed in, with an online registration waiting for check-in at a machine in use (the website's rule). */
internal fun scanIsForCheckIn(view: QueueView): Boolean {
    val location = view.resolution.location ?: return false
    return view.signedIn && !view.profileKept && !view.data.sessionExpired &&
        location.registration.onlineRegistrationPendingCheckIn &&
        view.selfState?.terminalOnline == true && location.machine.operational
}

/** The time under 游玩位置 on a phone: “6 分钟”, without 已游玩, which the position's name says (maintainer 2026-12-27). */
internal fun playingTimeShort(status: String): String = status.removePrefix("已游玩").trim()

/** The title of the notice over an out-of-date queue (QueueStatusPanel.vue): the phone's connection first. */
fun staleNoticeTitle(loadError: Boolean): String = if (loadError) "连接已中断" else "队列数据已过期"

/** Losing the connection does not make the last snapshot stale immediately. */
fun staleNoticeText(capturedTime: String, stale: Boolean, loadError: Boolean): String = buildString {
    if (capturedTime.isNotEmpty()) {
        append("队列状态更新于")
        if (capturedTime.first().isDigit()) append(' ')
        append(capturedTime)
        append('，')
    }
    if (stale) append("暂不显示预计等待时间。")
    if (loadError) append("恢复连接后会自动刷新。")
}

/** The last update time, with the day for stale snapshots; never seconds (2026-12-22, as the terminal). */
fun capturedTimeText(capturedAt: Long?, stale: Boolean, nowMillis: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
    val at = QueueSnapshot.parseDate(capturedAt)?.let { java.time.Instant.ofEpochMilli(it).atZone(zone) } ?: return ""
    if (!stale) return "%02d:%02d".format(java.util.Locale.ROOT, at.hour, at.minute)
    val today = java.time.Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val day = when (java.time.temporal.ChronoUnit.DAYS.between(at.toLocalDate(), today)) {
        0L -> "今天"
        1L -> "昨天"
        2L -> "前天"
        else -> {
            val monthDay = "${at.monthValue} 月 ${at.dayOfMonth} 日"
            if (at.year == today.year) monthDay else "${at.year} 年 $monthDay"
        }
    }
    return "$day ${"%02d:%02d".format(java.util.Locale.ROOT, at.hour, at.minute)}"
}

/** The title of the banner while an operation on other players waits for the terminal (the website's playerQueueRunBanner). */
const val PLAYER_QUEUE_RUN_TITLE = "等待现场终端处理"
private const val PLAYER_QUEUE_RUN_BANNER_ID = -1L

/**
 * While an operation on other players waits for the terminal, also after 在后台等待: a blue banner
 * in place of the others, without 关闭, as on the website; null otherwise.
 */
fun playerQueueRunBanner(running: Boolean, confirming: Boolean): ResultBanner? =
    if (!running) {
        null
    } else {
        ResultBanner(
            BannerKind.RUNNING,
            PLAYER_QUEUE_RUN_TITLE,
            if (confirming) com.abcccc.maimaiqueue.player.CommandDelivery.CONFIRMING_OPERATION_NOTICE else com.abcccc.maimaiqueue.player.PlayerQueueCopy.SUBMITTED_NOTICE,
            id = PLAYER_QUEUE_RUN_BANNER_ID
        )
    }

/** The notices in a machine's playing position (QueueMachineCard.vue): the last day's 闭店收尾, or 30 minutes before closing. */
const val CLOSING_GRACE_MACHINE_TITLE = "今日营业时间已结束"
const val CLOSING_GRACE_MACHINE_TEXT = "所有机台均无登记时，登记排队会自动关闭。如果闭店 20 分钟后仍有登记，剩余的登记会自动移除，登记排队随之关闭。"
const val CLOSING_SOON_MACHINE_TITLE = "将在 30 分钟内闭店"
const val CLOSING_SOON_MACHINE_TEXT = "请确认是否能在闭店前轮到游玩。"

/**
 * 新登记预计等待 of a machine, or "" where the website shows none: an out-of-date queue, the
 * terminal offline, a stopped or unsynced machine, 闭店收尾, or no estimate (machineNewWaitText).
 */
fun machineNewWaitText(state: QueuePageState?, machine: QueueMachine, minutes: Int?): String {
    if (state == null || state.snapshotStale || !state.terminalOnline || !machine.operational || !machine.synced) return ""
    if (state.closingGrace || minutes == null) return ""
    return WaitEstimateCopy.newRegistrationWaitText(minutes)
}

/**
 * The right side of a playing position's heading, as the website's queuePlayingStatus and the
 * terminal write it: 刚刚开始 or 已游玩 N 分钟; empty with nobody playing.
 */
fun playingStatus(machine: QueueMachine, terminalOnline: Boolean, nowMillis: Long): String {
    val status = QueueSnapshot.playingLabel(machine, terminalOnline, nowMillis).substringAfter("·", "")
    return if (status == "刚刚") "刚刚开始" else status
}

/** The website's notice (.queue-natural-notice): its title… */
private fun closedQueueTitle(state: QueuePageState): String = if (state.outsideBusinessHours) "不在营业时间" else "未使用登记排队"

/** …and its sentence. */
private fun closedQueueText(state: QueuePageState): String = when {
    !state.outsideBusinessHours -> "请按照现场顺序排队。"
    state.closingGrace -> "今日营业时间已结束，不再接收新登记。"
    state.registrationOpen -> "登记排队已在营业时间外手动开启。"
    else -> "登记排队已关闭，可在现场终端或管理端开启。"
}

/** Q1-f: the notice alone, for a queue that takes no registrations and has none. */
@Composable
private fun ClosedQueueNotice(state: QueuePageState) {
    FormCard(Modifier.padding(top = 16.dp)) {
        ListRow(title = closedQueueTitle(state), summary = closedQueueText(state), titleColor = WarningText)
    }
}

/** A native card with a title and its sentence, used for the queue's notices. */
@Composable
internal fun StatusNoticeCard(title: String, text: String, titleColor: Color) {
    FormCard {
        ListRow(title = title, summary = text.ifEmpty { null }, titleColor = titleColor)
    }
}

/**
 * One's own online registration waiting for check-in: the same card as any state of one's own
 * registration (nickname, state in its colour, position), then what happens when the turn comes,
 * 签到规则 and 退出排队. 扫码签到 is the button of the bottom bar, not repeated here: a page has one
 * filled button. A kept profile has 绑定玩家账户 instead, which checks in as well.
 */
@Composable
internal fun PendingCheckInCard(
    name: String,
    position: String,
    facts: CheckInPresentation,
    onOpen: () -> Unit,
    onCheckIn: () -> Unit,
    onLeave: (() -> Unit)?,
    leaveEnabled: Boolean,
) {
    val showRules = remember { mutableStateOf(false) }
    CardShell {
        OwnCardHead(name, facts.heading, OnlineRegistrationStatusColor, position, onOpen)
        Text(facts.notice, color = PrimaryText, style = playerTextStyles.body1, modifier = Modifier.padding(horizontal = 16.dp))
        // A link of little weight: blue words, pressed over 48.
        Text(
            "签到规则", color = ActionColor, style = playerTextStyles.body1, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(8.dp))
                .clickable(role = androidx.compose.ui.semantics.Role.Button) { showRules.value = true }
                .padding(horizontal = 8.dp, vertical = 12.dp),
        )
        if (onLeave == null) {
            BarButton(BIND_ACCOUNT, onCheckIn, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp))
        } else {
            QueueQuietButton(
                "退出排队", OperationIcon.LEAVE_QUEUE, if (leaveEnabled) Destructive else com.abcccc.maimaiqueue.DisabledText,
                Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), onClick = onLeave,
            )
        }
        if (showRules.value) ReadOnlySheet("签到规则", facts.rules) { showRules.value = false }
    }
}

/**
 * The top of one's own card: the nickname (15, as the venue's and a machine's name), the state in
 * its colour (15) and where the registration is (12); the › where the card opens the registration.
 */
@Composable
private fun OwnCardHead(name: String, status: String, statusColor: Color, facts: String?, onOpen: (() -> Unit)?) {
    ListRow(
        onClick = onOpen,
        insideMargin = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
        arrow = onOpen != null,
        // What follows are the registration's own operations, not another row.
        divider = false,
    ) {
        Text(name, color = PrimaryText, fontSize = QueueTextSize.Control, fontWeight = FontWeight.SemiBold, lineHeight = playerTextStyles.body1.lineHeight)
        Text(status, color = statusColor, fontSize = QueueTextSize.Control, fontWeight = FontWeight.SemiBold, lineHeight = playerTextStyles.body1.lineHeight, modifier = Modifier.padding(top = 2.dp))
        if (!facts.isNullOrEmpty()) {
            Text(facts, color = SecondaryText, fontSize = QueueTextSize.Caption, lineHeight = playerTextStyles.body1.lineHeight, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** 我的排队 (design 4.1): what the website's card says, and the available actions. */
@Composable
private fun MyQueueCard(
    view: QueueView,
    onSignIn: () -> Unit,
    onOwnAction: (QueueActionMode) -> Unit,
    onExplain: (String, String, OperationIcon) -> Unit,
    onOpenOwn: () -> Unit,
    onScanCheckIn: () -> Unit,
    onKeptBinding: () -> Unit,
    onKeptEnded: () -> Unit,
    ownRunNotice: String
) {
    val keptEnded = view.data.keptEnded
    FormTitle("我的排队")
    if (!view.signedIn && keptEnded != null) {
        KeptProfileEndedCard(keptEnded, onKeptEnded)
        return
    }
    if (!view.signedIn || view.data.sessionExpired) {
        FormCard {
            ListRow(
                title = "登录玩家账户",
                summary = if (view.data.sessionExpired) "登录已失效，请重新登录。" else "登录后显示你的登记。",
                arrow = true,
                onClick = onSignIn,
            )
        }
        return
    }
    val self = view.selfState ?: return
    val location = view.resolution.location
    val registration = location?.registration
    if (registration?.onlineRegistrationPendingCheckIn == true && self.terminalOnline && location.machine.operational) {
        val deadline = view.ownRegistration?.let { com.abcccc.maimaiqueue.player.Reminders.checkInDeadline(it) }
        val why = if (view.profileKept) "" else ownRunNotice.ifEmpty { ownActionUnavailableReason(view, QueueActionMode.LEAVE) }
        PendingCheckInCard(
            name = registration.displayId,
            position = location.label,
            facts = checkInPresentation(
                self.onlineCheckIn, registration, operational = true, kept = view.profileKept, deadline = deadline,
            ),
            onOpen = onOpenOwn,
            onCheckIn = if (view.profileKept) onKeptBinding else onScanCheckIn,
            onLeave = if (view.profileKept) null else ({
                if (why.isEmpty()) onOwnAction(QueueActionMode.LEAVE) else onExplain("退出排队", why, OperationIcon.LEAVE_QUEUE)
            }),
            leaveEnabled = why.isEmpty(),
        )
        return
    }
    val title = QueueSnapshot.selfStatusTitle(self)
    val tone = QueueSnapshot.selfTone(self)
    // The card is the same white card in every state; the state is said by its words, in their
    // colour, and not by a tinted or outlined card.
    val statusColor = when {
        location == null || !self.terminalOnline -> PrimaryText
        registration?.onlineRegistrationPendingCheckIn == true -> OnlineRegistrationStatusColor
        tone == "warning" || tone == "danger" -> AbsenceStatusColor
        else -> SystemBlue
    }
    val facts = when {
        location == null || !self.terminalOnline -> QueueSnapshot.selfStatusDetail(self)
        location.kind == RegistrationPlace.PLAYING -> self.partnerText
        registration?.onlineRegistrationPendingCheckIn == true -> location.label
        else -> "${location.label}·${QueueSnapshot.preferenceLabel(location.registration)}"
    }
    CardShell {
        OwnCardHead(
            registration?.displayId ?: view.data.account?.profile?.nickname ?: view.data.keptProfile?.profile?.nickname.orEmpty(),
            title, statusColor, facts, if (location != null) onOpenOwn else null,
        )
        if (registration?.onlineRegistrationPendingCheckIn == true && self.terminalOnline) {
            Text(
                emphasize(QueueSnapshot.selfStatusDetail(self).orEmpty(), QueueSnapshot.selfStatusHighlight(self)),
                color = PrimaryText,
                style = playerTextStyles.body1,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            // A3 (1.4.0): a kept profile binds on the terminal first, and the binding checks in;
            // nothing else can be done here without an account.
            if (view.profileKept) {
                BarButton(
                    BIND_ACCOUNT,
                    onClick = onKeptBinding,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                )
            } else {
                val why = ownRunNotice.ifEmpty { ownActionUnavailableReason(view, QueueActionMode.LEAVE) }
                QueueQuietButton(
                    "退出排队",
                    OperationIcon.LEAVE_QUEUE,
                    if (why.isEmpty()) Destructive else com.abcccc.maimaiqueue.DisabledText,
                    Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                ) {
                    if (why.isEmpty()) onOwnAction(QueueActionMode.LEAVE) else onExplain("退出排队", why, OperationIcon.LEAVE_QUEUE)
                }
            }
        } else if (location != null && view.profileKept) {
            // A2 (1.4.0): instead of the actions, what binding gives and the way to it.
            ListRow(title = BIND_ACCOUNT, summary = KEPT_CARD_FOOT, arrow = true, onClick = onKeptBinding)
        } else if (location != null) {
            OwnQueueActions(view, onOwnAction, onExplain, ownRunNotice)
        }
    }
}

/**
 * A7 (1.4.0): the profile this phone kept was bound to an account elsewhere, or can no longer be
 * used (its QQ changed, it was removed, the management app forgot it …); the server says which.
 */
@Composable
private fun KeptProfileEndedCard(ended: com.abcccc.maimaiqueue.player.app.data.KeptProfileEnd, onSignIn: () -> Unit) {
    val (title, text) = keptEndedCard(ended)
    FormCard {
        ListRow(title = title, summary = text.takeIf { it.isNotEmpty() }, arrow = true, onClick = onSignIn)
    }
}

/** The kept profile's sentences (plan 第八章). */
const val BIND_ACCOUNT = "绑定玩家账户"
const val KEPT_CARD_FOOT = "绑定玩家账户后，可以在这里更改游玩偏好、转至其他机台、延后游玩或退出排队。"
const val KEPT_BOUND_TITLE = "这份玩家资料已绑定玩家账户"
const val KEPT_BOUND_TEXT = "请使用 QQ 号和密码登录。此设备不再记住这份玩家资料。"
// The other ends, as on the website (keptEndedCard in keptProfile.js): the profile changed its QQ
// or is gone, or it was forgotten (by the management app, another keeping, the time limit).
const val KEPT_ENDED_TITLE = "此设备不再记住这份玩家资料"
const val KEPT_UNUSABLE_TITLE = "此设备记住的玩家资料已不可用"
const val KEPT_UNUSABLE_TEXT = "请重新输入 QQ 号。"

/** A7's title and text for [ended]. */
fun keptEndedCard(ended: com.abcccc.maimaiqueue.player.app.data.KeptProfileEnd): Pair<String, String> = when {
    ended.bound -> KEPT_BOUND_TITLE to KEPT_BOUND_TEXT
    ended.reason == "QQ_CHANGED" || ended.reason == "GONE" -> KEPT_UNUSABLE_TITLE to KEPT_UNUSABLE_TEXT
    else -> KEPT_ENDED_TITLE to ""
}

/** Why [mode] cannot be used on the player's registration now, or "" when it can (the actions, the notification's button). */
fun ownActionUnavailableReason(view: QueueView, mode: QueueActionMode): String {
    val state = view.state ?: return ""
    val context = view.data.accountQueue?.queue
    val terminalOnline = state.terminalOnline && (context?.terminalOnline ?: true)
    return if (view.resolution.ambiguous) {
        "此玩家账户关联了多份登记，请在现场终端核对你的登记。"
    } else {
        QueueActions.unavailableReason(
            terminalOnline,
            context?.remoteActions ?: false,
            view.ownRegistration,
            mode,
            view.snapshot?.fields?.capabilities?.queueOperations
        )
    }
}

/** The actions of 我的排队 (design 2.3), as the registration menu's. */
@Composable
private fun OwnQueueActions(
    view: QueueView,
    onOwnAction: (QueueActionMode) -> Unit,
    onExplain: (String, String, OperationIcon) -> Unit,
    runNotice: String
) {
    val registration = view.ownRegistration
    val location = view.resolution.location ?: return
    view.state ?: return
    val context = view.data.accountQueue?.queue
    // 更改游玩偏好 only where there is something to change: two players, or a paired machine (the website's ownOperations).
    val preferenceOffered = registration == null || preferenceEntryOffered(registration, context?.machines)
    val playing = location.kind == RegistrationPlace.PLAYING
    val pending = location.registration.onlineRegistrationPendingCheckIn
    val otherMachines = context?.machines.orEmpty().filter { it.id != registration?.machineId }
    // The same rule gives the ongoing notification its second button (design 4.4).
    val third = QueueActions.postponeEntry(
        location.registration.deferredOnce,
        location.registration.skipsOneTurn,
        location.registration.temporarilyAway
    ).let { (mode, label) -> Triple(mode, label, OperationIcon.POSTPONE) }
    val actions = buildList<Triple<QueueActionMode, String, OperationIcon>> {
        if (!pending && preferenceOffered) add(Triple(QueueActionMode.PREFERENCE, "更改游玩偏好", OperationIcon.CHANGE_PREFERENCE))
        // A venue of one machine has nowhere to transfer to, now or later: not offered, as in the management app.
        if (!pending && !playing && view.machines.size > 1) add(Triple(QueueActionMode.TRANSFER, OWN_TRANSFER_LABEL, OperationIcon.TRANSFER))
        if (!pending && !playing) add(third)
        add(Triple(QueueActionMode.LEAVE, "退出排队", OperationIcon.LEAVE_QUEUE))
    }
    val items = actions.map { (mode, label, icon) ->
        val why = runNotice.ifEmpty {
            ownActionUnavailableReason(view, mode).ifEmpty {
                if (mode == QueueActionMode.TRANSFER) QueueActions.transferEntryUnavailableReason(registration, otherMachines) else ""
            }
        }
        MenuAction(
            title = label,
            icon = icon,
            description = why,
            destructive = mode == QueueActionMode.LEAVE,
            enabled = why.isEmpty(),
            onClick = {
                if (why.isNotEmpty()) onExplain(label, why, icon) else onOwnAction(mode)
            },
        )
    }
    if (items.size <= 2) {
        QueueOperations(items, showLabels = false, Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp))
    } else {
        QueueOperations(items, showLabels = false, Modifier.padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 12.dp))
    }
    // The website's progress line under the buttons while the command runs.
    if (runNotice.isNotEmpty()) {
        Text(
            runNotice,
            color = SecondaryText,
            fontSize = QueueTextSize.Caption,
            lineHeight = playerTextStyles.body1.lineHeight,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
        )
    }
}

/**
 * The operations of a registration, by how many there are: one is a button across; two are two
 * buttons side by side, each with its name (there is room for it, and a name says more than an
 * icon); three and more are round buttons in one row.
 */
@Composable
internal fun QueueOperations(items: List<MenuAction>, showLabels: Boolean, modifier: Modifier = Modifier) {
    when (items.size) {
        0 -> Unit
        1 -> SingleQueueAction(items.single(), modifier)
        2 -> BoxWithConstraints(modifier.fillMaxWidth()) {
            // Too narrow for two names side by side (a small screen, large text): one under the other.
            if (maxWidth < 300.dp * LocalDensity.current.fontScale) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { items.forEach { SingleQueueAction(it) } }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items.forEach { SingleQueueAction(it, Modifier.weight(1f)) } }
            }
        }
        else -> QueueActionCircles(items, showLabels, modifier)
    }
}

/**
 * The operations of one's own registration as round buttons, in one row that they share equally
 * (three in thirds, four in quarters), so the row always reaches from one side of the card to the
 * other. The queue's card shows the icons alone; the registration's sheet writes each operation's
 * name under its button (maintainer 2026-12-27: “按钮仍然改成横排”).
 */
@Composable
internal fun QueueActionCircles(items: List<MenuAction>, showLabels: Boolean, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = maxWidth / items.size.coerceIn(3, 4)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.chunked(4).forEach { actions ->
                // The names are of different lengths: the buttons stay on one line, the names start under them.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Top) {
                    actions.forEach { action -> ActionCircle(action, showLabels, Modifier.width(width)) }
                }
            }
        }
    }
}

@Composable
private fun ActionCircle(action: MenuAction, showLabel: Boolean, modifier: Modifier) {
    val ink = when {
        !action.enabled -> com.abcccc.maimaiqueue.DisabledText
        action.destructive -> Destructive
        else -> ActionColor
    }
    val background = when {
        !action.enabled -> DisabledBackground
        action.destructive -> com.abcccc.maimaiqueue.SoftRed
        else -> SoftAction
    }
    val context = LocalContext.current
    // An unavailable action still explains why when tapped.
    Column(
        modifier.clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClickLabel = action.title,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = action.onClick,
                onLongClick = if (showLabel) action.onLongClick else ({
                    android.widget.Toast.makeText(context, action.title, android.widget.Toast.LENGTH_SHORT).show()
                }),
            )
            .then(if (showLabel) Modifier.padding(vertical = 4.dp) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
            Icon(requireNotNull(action.icon).imageVector, contentDescription = if (showLabel) null else action.title,
                tint = ink, modifier = Modifier.size(22.dp))
        }
        // A name too long for its quarter of the row goes on two lines; it is never made smaller.
        if (showLabel) Text(action.title, color = ink, maxLines = 2,
            // Two lines of about the same length, not one character left alone on the second.
            style = playerTextStyles.subtitle.copy(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading),
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp))
    }
}

@Composable
internal fun SingleQueueAction(action: MenuAction, modifier: Modifier = Modifier) {
    val color = when {
        !action.enabled -> com.abcccc.maimaiqueue.DisabledText
        action.destructive -> Destructive
        else -> ActionColor
    }
    QueueQuietButton(action.title, requireNotNull(action.icon), color, modifier, onClick = action.onClick)
}

/** The one operation of a card, across it: [SoftButton], 12 from the card's three edges. */
@Composable
internal fun QueueQuietButton(
    text: String,
    icon: OperationIcon?,
    color: Color,
    modifier: Modifier = Modifier,
    ground: Color? = null,
    onClick: () -> Unit,
) {
    SoftButton(text, icon, color, modifier.fillMaxWidth(), ground = ground, onClick = onClick)
}

/** The card of 我的排队: white, without an outline, in every state. */
@Composable
private fun CardShell(content: @Composable ColumnScope.() -> Unit) {
    FormCard(content = content)
}

/** The machine groups (design 4.2), as a native Miuix [TabRow]. */
@Composable
private fun GroupSwitcher(groups: List<MachineGroup>, selectedId: String?, view: QueueView, onSelect: (String) -> Unit) {
    val selectedIndex = groups.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    Column(Modifier.padding(top = 8.dp)) {
        TabRow(
            tabs = groups.map { it.name },
            selectedTabIndex = selectedIndex,
            onTabSelected = { index -> groups.getOrNull(index)?.let { onSelect(it.id) } },
            modifier = Modifier.fillMaxWidth(),
        )
        groups.getOrNull(selectedIndex)?.let { group ->
            val machines = view.machines.filter { it.groupId == group.id }
            FormHelp("${machines.size} 台机台·${QueueSnapshot.totalRegistrationCount(machines)} 份登记")
        }
    }
}

/** A machine's notices (stopped, 闭店收尾, closing soon): amber words over their explanation, on the card's own text line. */
@Composable
private fun MachineNotice(title: String, text: String) {
    ListRow(
        title = title, summary = text, titleColor = WarningText, divider = false,
        insideMargin = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp),
    )
}

/** A joined position and the queue show the same heading. Only the queue opens machine details. */
@Composable
private fun MachineHeading(machine: QueueMachine, wait: String, round: MachineRound?, onClick: (() -> Unit)?) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 280.dp * LocalDensity.current.fontScale
        val summary = QueueSnapshot.machineSummary(machine)
        val estimate = wait.takeIf { it.isNotBlank() }
        // Beside 结束本轮 or 进入游玩位置 the wait goes under the name: the button does not take its place.
        val stacked = estimate != null && (compact || round != null)
        val info = if (stacked) "$summary\n${WaitEstimateCopy.NEW_REGISTRATION_WAIT_LABEL}\u2002$estimate" else summary
        val action: @Composable RowScope.() -> Unit = {
            if (round != null) MachineRoundButtonView(round)
            else if (estimate != null && !stacked) WaitEstimate(estimate)
        }
        // Large text on a narrow phone: the button goes under the machine, across the card, as
        // 加入排队 under the venue.
        val under = round != null && maxWidth < 300.dp * LocalDensity.current.fontScale
        val beside = !under && (round != null || (estimate != null && !stacked))
        // The machine's name is the first line of its card (15, as the venue's and one's own
        // nickname), what it holds under it; the card opens the machine's details.
        Column {
            ListRow(
                title = machine.name, summary = info, endActions = if (beside) action else null,
                arrow = onClick != null, divider = false, onClick = onClick,
            )
            if (under) {
                MachineRoundButtonView(round, Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp))
            }
        }
    }
}

@Composable
internal fun WaitEstimate(wait: String) {
    Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 6.dp)) {
        Text(WaitEstimateCopy.NEW_REGISTRATION_WAIT_LABEL, color = SecondaryText, fontSize = QueueTextSize.Caption)
        Text(wait, color = PrimaryText, fontSize = QueueTextSize.Control, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MachineCard(
    view: QueueView,
    machine: QueueMachine,
    onRegistration: (QueueMachine, QueueRegistration) -> Unit,
    onMachine: (QueueMachine) -> Unit,
    onPosition: (QueueMachine, Int?) -> Unit = { _, _ -> },
    round: MachineRound? = null
) {
    val state = view.state
    val online = state?.terminalOnline == true
    val wait = machineNewWaitText(state, machine, view.newRegistrationWaits[machine.id])
    val notice = when {
        !machine.operational -> "机台已停止使用" to buildString {
            append(QueueSnapshot.stopReasonLabel(machine.stopReason, machine.stopReasonDetail)).append("。")
            append("玩家仍可退出排队或将登记转至其他机台。未签到的线上登记暂不能转至其他机台。")
            append("待签到计时暂停，恢复正常使用后会从头开始。")
            if (state?.closingGrace == true) append("\n${CLOSING_GRACE_MACHINE_TITLE}。$CLOSING_GRACE_MACHINE_TEXT")
        }
        state != null -> when {
            state.closingGrace -> CLOSING_GRACE_MACHINE_TITLE to CLOSING_GRACE_MACHINE_TEXT
            QueueSnapshot.closingSoon(state.businessHours, state.terminalOnline) -> CLOSING_SOON_MACHINE_TITLE to CLOSING_SOON_MACHINE_TEXT
            else -> null
        }
        else -> null
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .clip(RoundedCornerShape(CardCorner)).background(CardBackground)
    ) {
        MachineHeading(machine, wait, round) { onMachine(machine) }
        if (notice != null) MachineNotice(notice.first, notice.second)
        // One distance inside the card: 8 from its edge to a position, between positions, from a
        // position's edge to a registration and between registrations (maintainer 2026-12-27:
        // “登记和位置也应该保持一样的间距”). Every position is a box of its own.
        Column(Modifier.padding(horizontal = 8.dp).padding(bottom = 8.dp)) {
            PlayerPositionRow(
                label = "游玩位置 ${machine.id}",
                sub = playingTimeShort(playingStatus(machine, online, view.nowMillis)).ifEmpty { null },
                playing = true,
                overtime = QueueSnapshot.playingOvertime(machine, online, view.nowMillis),
                onClick = { onPosition(machine, null) },
                top = 0.dp,
                shape = RoundedCornerShape(12.dp),
            ) { tileModifier ->
                if (machine.playing.isEmpty()) {
                    Text("暂无登记", color = TertiaryText, fontSize = QueueTextSize.Caption, modifier = Modifier.padding(8.dp))
                } else {
                                        machine.playing.forEach { registration ->
                        RegistrationBlock(view, machine, registration, preview = false, modifier = tileModifier) {
                            onRegistration(machine, registration)
                        }
                    }
                }
            }
            machine.waitingPositions.forEachIndexed { index, position ->
                PlayerPositionRow(
                    // The name alone: that the two are a fixed pair is under each of their names.
                    label = QueueSnapshot.positionLabel(machine, position, index).substringBefore("·"),
                    sub = null,
                    playing = false,
                    overtime = false,
                    onClick = { onPosition(machine, index) },
                    top = 8.dp,
                    shape = RoundedCornerShape(12.dp),
                ) { tileModifier ->
                                        position.registrations.forEach { registration ->
                        RegistrationBlock(view, machine, registration, preview = false, modifier = tileModifier) {
                            onRegistration(machine, registration)
                        }
                    }
                    position.pairedPreviews.orEmpty().forEach { preview ->
                        RegistrationBlock(view, machine, preview, preview = true, modifier = tileModifier) {
                            onRegistration(machine, preview)
                        }
                    }
                }
            }
        }
    }
}

/**
 * J3 已加入排队: the machine of the player's registration with only the position it is in
 * (mockup J3); nothing until the terminal's next sync shows the registration.
 */
@Composable
fun JoinedPositionCard(view: QueueView) {
    val location = view.resolution.location ?: return
    val machine = location.machine
    val online = view.state?.terminalOnline == true
    val wait = machineNewWaitText(view.state, machine, view.newRegistrationWaits[machine.id])
    Column(
        Modifier.fillMaxWidth().padding(vertical = 16.dp)
            .clip(RoundedCornerShape(CardCorner)).background(CardBackground)
    ) {
        MachineHeading(machine, wait, null, null)
        val playing = location.kind == com.abcccc.maimaiqueue.player.RegistrationPlace.PLAYING
        val index = machine.waitingPositions.indexOfFirst { position ->
            position.registrations.any { it.registrationId == location.registration.registrationId }
        }
        PlayerPositionRow(
            label = if (playing || index < 0) location.label else QueueSnapshot.positionLabel(machine, machine.waitingPositions[index], index),
            sub = null,
            playing = playing,
            overtime = false,
            top = 0.dp,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.padding(horizontal = 8.dp).padding(bottom = 8.dp),
        ) { tileModifier ->
                        location.registrations.forEach { registration ->
                RegistrationBlock(view, machine, registration, preview = false, modifier = tileModifier) { }
            }
        }
    }
}

/** Mobile labels can wrap without cutting off long nicknames or registration states. */
@Composable
internal fun RegistrationBlock(
    view: QueueView,
    machine: QueueMachine,
    registration: QueueRegistration,
    preview: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val own = !preview && view.resolution.location?.registration?.registrationId?.let { it == registration.registrationId } == true
    val tone = QueueSnapshot.registrationTone(registration)
    val smallLine = if (preview) {
        QueueSnapshot.pairedPreviewTileState(registration)
    } else {
        QueueSnapshot.registrationLabel(registration, machine, view.machines, view.namesById)
    }
    val announced = !preview && QueueSnapshot.registrationIsAnnounced(registration, machine)
    val background = when {
        preview -> DisabledBackground
        own -> CardBackground
        tone == "online" -> OnlineRegistrationStatusBackground
        tone == "absence" -> AbsenceStatusBackground
        else -> CardBackground.copy(alpha = .88f)
    }
    val smallColor = when {
        tone == "online" && !preview -> OnlineRegistrationStatusColor
        tone == "absence" && !preview -> AbsenceStatusColor
        tone == "warning" && !preview -> NoShowStatusColor
        announced -> SystemBlue
        else -> SecondaryText
    }
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.clip(shape).background(background)
            .then(if (own) Modifier.border(2.dp, SystemBlue, shape) else Modifier)
            .then(if (preview) Modifier.alpha(.85f) else Modifier)
            // The characters, not their lines, are equally far from the left, top and bottom edge.
            .clickable(onClick = onClick).padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 5.dp)
    ) {
        Text(registration.displayId, color = PrimaryText, fontSize = QueueTextSize.Body, fontWeight = FontWeight.Medium, lineHeight = 19.sp,
            modifier = Modifier.evenLines(QueueTextSize.Body))
        Text(smallLine, color = smallColor, fontSize = QueueTextSize.Caption, lineHeight = 16.sp,
            fontWeight = if (smallColor == SecondaryText) FontWeight.Normal else FontWeight.Medium,
            modifier = Modifier.padding(top = 1.dp).evenLines(QueueTextSize.Caption))
    }
}

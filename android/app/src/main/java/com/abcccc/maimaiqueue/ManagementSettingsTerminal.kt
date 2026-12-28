package com.abcccc.maimaiqueue

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.BarButton
import com.abcccc.maimaiqueue.phone.FieldHelp
import com.abcccc.maimaiqueue.phone.FullPage
import com.abcccc.maimaiqueue.phone.InputField
import com.abcccc.maimaiqueue.phone.RowChevron
import com.abcccc.maimaiqueue.phone.RowDivider
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SectionLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

// 设置 › 现场终端 (docs/plans/management-additions-2026-12.md, 三 甲组; mockup frames C1–C3): the
// terminal's status with 让现场终端检查更新, the venue's and the terminal's names, and the terminal's
// 界面大小 (the levels of its 应用详情). Every change is a command the terminal carries out.

private const val UPDATE_CHECK_KEY = "terminal-update-check"
private const val NAMES_KEY = "terminal-names"
private const val SIZE_KEY = "terminal-size"

/** The orange of an offline terminal and of its offline time (.stat .d.o, .bars i.off). */

/** The size level as the terminal's 应用详情 names it: 100%, 104% … */
internal fun managementSizeLevelLabel(level: Int?): String =
    level?.let { TERMINAL_SIZE_LEVELS.getOrNull(it) }?.let { "${(it * 100).roundToInt()}%" }.orEmpty()

/** What the banners of these pages name: the terminal, or the venue where it has no name. */
private fun ManagementOverview.terminalSubject(): String =
    terminalStatus?.terminalName ?: terminalName ?: venueName

/** C1: the group 现场终端 at the top of 设置; shown where the server reports the terminal's status. */
@Composable
internal fun ManagementTerminalSettingsGroup(state: ManagementState, overview: ManagementOverview) {
    val status = overview.terminalStatus
    // A terminal that does not report its status has not been updated yet: on a server with the
    // additions the group still shows, grey, and a tap says why (约定：置灰并说明).
    if (status == null && !overview.capabilities.commandQueue) return
    SectionLabel("现场终端")
    RowGroup {
        if (status != null) {
            ManagementStatusDetailRow(
                "终端状态",
                joinDetail(if (status.online) "在线" else "离线", status.batteryPercent?.let { "电量 $it%" }.orEmpty()),
                valueColor = if (status.online) null else Destructive
            ) { state.open(ManagementPage.Settings("terminalStatus")) }
        } else {
            ManagementStatusDetailRow(
                "终端状态",
                if (overview.terminalOnline) "在线" else "离线",
                valueColor = if (overview.terminalOnline) null else Destructive,
                enabled = false
            ) { state.fail(MANAGEMENT_TERMINAL_NOT_UPDATED, "暂不能查看终端状态") }
        }
        RowDivider()
        // A terminal that does not carry these out yet: grey, and a tap says why.
        val namesReason = managementAdditionReason(overview.capabilities.venueNamesEdit)
        ManagementStatusDetailRow("机厅与终端名称", status?.venueName ?: overview.venueName, enabled = namesReason == null) {
            if (namesReason == null) state.open(ManagementPage.Settings("terminalNames"))
            else state.fail(namesReason, "暂不能修改机厅与终端名称")
        }
        RowDivider()
        val sizeReason = managementAdditionReason(overview.capabilities.terminalSizeEdit)
        ManagementStatusDetailRow("界面大小", managementSizeLevelLabel(status?.sizeLevel), enabled = sizeReason == null) {
            if (sizeReason == null) state.open(ManagementPage.Settings("terminalSize"))
            else state.fail(sizeReason, "暂不能修改界面大小")
        }
    }
}

/**
 * A row of a group as DetailRow; an offline terminal's value in red, with no dot (maintainer
 * 2026-12-22: “这圆点是什么，不要滥用”). Grey where it cannot be used ([enabled] false), still
 * tappable so that it can say why.
 */
@Composable
internal fun ManagementStatusDetailRow(label: String, value: String, valueColor: Color? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = if (enabled) PrimaryText else TertiaryText, fontSize = QueueTextSize.Control)
        Box(Modifier.weight(1f).padding(start = 10.dp), contentAlignment = Alignment.CenterEnd) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (value.isNotEmpty()) {
                    Text(value, color = if (enabled) valueColor ?: SecondaryText else TertiaryText, fontSize = QueueTextSize.Control, textAlign = TextAlign.End)
                }
            }
        }
        RowChevron(18.dp)
    }
}

/**
 * A blue action row (SettingsActionRow) that stays tappable while grey, so that a tap can say
 * why it cannot be used; [busy] (its operation is being sent) makes a tap do nothing.
 */
@Composable
internal fun ManagementExplainingActionRow(text: String, enabled: Boolean, busy: Boolean, danger: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = !busy, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text,
            color = when {
                !enabled || busy -> TertiaryText
                danger -> Destructive
                else -> SystemBlue
            },
            fontSize = QueueTextSize.Control
        )
    }
}

/** A row of the status page: its name and the value in the text colour (.dr .v.dark). */
@Composable
private fun ManagementStatusValueRow(label: String, value: String, valueColor: Color? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = PrimaryText, fontSize = QueueTextSize.Control)
        Spacer(Modifier.width(10.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(value, color = valueColor ?: PrimaryText, fontSize = QueueTextSize.Control, textAlign = TextAlign.End)
        }
    }
}

// 终端状态 (C2) ---------------------------------------------------------------------------------------

@Composable
internal fun ManagementTerminalStatusPage(state: ManagementState, overview: ManagementOverview) {
    val status = overview.terminalStatus
    FullPage(
        title = "终端状态",
        subtitle = "现场终端离线时，这里显示其最后一次报告的内容。",
        onBack = { state.back() }
    ) {
        if (status == null) return@FullPage
        RowGroup(top = 14.dp) {
            ManagementStatusValueRow(
                "连接",
                if (status.online) "在线" else "离线",
                valueColor = if (status.online) null else Destructive
            )
            status.lastSuccessfulSyncAtMillis?.let {
                RowDivider()
                ManagementStatusValueRow("最近一次成功同步", managementStatusTime(it))
            }
            status.batteryPercent?.let { percent ->
                RowDivider()
                ManagementStatusValueRow("电量", joinDetail("$percent%", if (status.charging == true) "正在充电" else ""))
            }
            status.appVersion?.let { version ->
                RowDivider()
                ManagementStatusValueRow("终端版本", version + (status.appBuild?.let { "（构建 $it）" } ?: ""))
            }
            if (status.deviceModel != null || status.androidVersion != null) {
                RowDivider()
                ManagementStatusValueRow("设备", joinDetail(status.deviceModel.orEmpty(), status.androidVersion?.let { "安卓 $it" }.orEmpty()))
            }
        }
        // The terminal's own words for a failed sync (queueCloudSyncLabel).
        status.lastSyncError?.let { FieldHelp("同步失败，等待重试：$it", error = true) }

        SectionLabel("今天的连接")
        RowGroup {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                Text(
                    "离线 ${status.todayOfflineCount} 次，共 ${status.todayOfflineMinutes} 分钟",
                    color = PrimaryText,
                    fontSize = QueueTextSize.Control,
                    lineHeight = 21.sp
                )
                val now = System.currentTimeMillis()
                val (start, end) = managementConnectionWindow(overview.terminalSettings.businessHours, now)
                val slots = managementConnectionSlots(start, end, status.todayOffline, now)
                Row(
                    Modifier.padding(top = 6.dp).fillMaxWidth().height(26.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    slots.forEach { slot ->
                        Box(
                            Modifier.weight(1f).fillMaxHeight(if (slot == ManagementConnectionSlot.OFFLINE) .4f else 1f)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    when (slot) {
                                        ManagementConnectionSlot.ONLINE -> OnlineRegistrationStatusColor
                                        ManagementConnectionSlot.OFFLINE -> Destructive
                                        ManagementConnectionSlot.LATER -> DisabledBackground
                                    }
                                )
                        )
                    }
                }
                Row(Modifier.padding(top = 3.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    managementConnectionAxis(start, end).forEach {
                        Text(it, color = TertiaryText, fontSize = QueueTextSize.Label, lineHeight = 14.sp)
                    }
                }
            }
        }

        SectionLabel("操作")
        RowGroup {
            val updateReason = managementAdditionReason(overview.capabilities.terminalUpdateCheck)
            ManagementExplainingActionRow(
                "让现场终端检查更新",
                enabled = updateReason == null,
                busy = state.isPending(UPDATE_CHECK_KEY)
            ) {
                if (updateReason != null) {
                    state.fail(updateReason, "暂不能让现场终端检查更新")
                } else {
                    state.track(
                        ManagementOperationLabel("让现场终端检查更新", overview.terminalSubject(), "现场终端已检查更新。"),
                        setOf(UPDATE_CHECK_KEY),
                        successFromTerminal = true
                    ) { api -> api.requestTerminalUpdateCheck() }
                }
            }
        }
        FieldHelp("现场终端将检查新版本，结果显示在现场终端的“机厅与系统”中；安装更新需要在现场点按确认。")
    }
}

/** Today's time alone (22:46:10); another day's with its date. */
private fun managementStatusTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val time = Instant.ofEpochMilli(millis).atZone(zone)
    val clock = "%02d:%02d:%02d".format(time.hour, time.minute, time.second)
    return if (time.toLocalDate() == LocalDate.now(zone)) clock else "${time.monthValue} 月 ${time.dayOfMonth} 日 $clock"
}

internal enum class ManagementConnectionSlot { ONLINE, OFFLINE, LATER }

/**
 * The span the bars of 今天的连接 cover: today's business hours where they open and close on the
 * same day, else the whole day (the server counts offline time by the natural day).
 */
internal fun managementConnectionWindow(
    hours: BusinessHoursSettings,
    nowMillis: Long,
    zone: ZoneId = ZoneId.systemDefault()
): Pair<Long, Long> {
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val midnight = today.atStartOfDay(zone).toInstant().toEpochMilli()
    val day = hours.normalized().hoursFor(today.dayOfWeek)
    return if (hours.enabled && day.closingMinutes > day.openingMinutes) {
        (midnight + day.openingMinutes * 60_000L) to (midnight + day.closingMinutes * 60_000L)
    } else {
        midnight to today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    }
}

/** [count] equal parts of [start]..[end]: offline where an offline period touches it, later where it has not begun. */
internal fun managementConnectionSlots(
    start: Long,
    end: Long,
    offline: List<ManagementOfflinePeriod>,
    nowMillis: Long,
    count: Int = 24
): List<ManagementConnectionSlot> {
    if (end <= start || count <= 0) return emptyList()
    val width = (end - start).toDouble() / count
    return (0 until count).map { index ->
        val from = start + (width * index).toLong()
        val until = minOf(start + (width * (index + 1)).toLong(), nowMillis)
        when {
            from >= nowMillis -> ManagementConnectionSlot.LATER
            offline.any { period -> period.fromMillis < until && (period.untilMillis ?: nowMillis) > from } ->
                ManagementConnectionSlot.OFFLINE
            else -> ManagementConnectionSlot.ONLINE
        }
    }
}

/** The three times under the bars: the start, the middle and the end (24:00 for midnight). */
internal fun managementConnectionAxis(start: Long, end: Long, zone: ZoneId = ZoneId.systemDefault()): List<String> {
    fun label(millis: Long, isEnd: Boolean): String {
        val clock = managementClock(millis, zone)
        return if (isEnd && clock == "00:00") "24:00" else clock
    }
    return listOf(label(start, false), label(start + (end - start) / 2, false), label(end, true))
}

// 机厅与终端名称 (C3) ----------------------------------------------------------------------------------

@Composable
internal fun ManagementTerminalNamesPage(state: ManagementState, overview: ManagementOverview) {
    // An unnamed venue starts empty, with 未命名机厅 only as the placeholder, so it is not saved as a name.
    val savedVenue = overview.terminalStatus?.venueName ?: overview.venueName.takeIf { overview.venueNamed }.orEmpty()
    val savedTerminal = overview.terminalStatus?.terminalName ?: overview.terminalName.orEmpty()
    var venue by remember { mutableStateOf(savedVenue) }
    var terminal by remember { mutableStateOf(savedTerminal) }
    val pending = state.isPending(NAMES_KEY)
    val close = rememberPageCloser(state)
    // Only the name that changed is checked and sent (功能审查后的调整, 2026-12-14).
    val change = managementNamesChange(savedVenue, venue, savedTerminal, terminal)
    val supported = overview.capabilities.venueNamesEdit
    FullPage(
        title = "机厅与终端名称",
        onBack = { state.back() },
        bottom = {
            BarButton(
                "保存",
                enabled = supported && !pending && change.sendable,
                onClick = {
                    if (!change.sendable) return@BarButton
                    state.track(
                        ManagementOperationLabel(
                            "保存机厅与终端名称",
                            change.venueName ?: change.terminalName.orEmpty(),
                            "机厅与终端名称已修改。"
                        ),
                        setOf(NAMES_KEY),
                        onDone = close
                    ) { api -> api.updateVenueNames(venueName = change.venueName, terminalName = change.terminalName) }
                }
            )
        }
    ) {
        SectionLabel("机厅名称")
        InputField(
            value = venue,
            onValueChange = { venue = managementLimitCodePoints(it.filterNot(Char::isISOControl), MAX_VENUE_NAME_CHARACTERS) },
            placeholder = "未命名机厅",
            error = change.venueProblem != null
        )
        change.venueProblem?.let { FieldHelp(it, error = true) }
        SectionLabel("终端名称")
        InputField(
            value = terminal,
            // The terminal's own limit (24): the server refuses longer names, which would stop every sync.
            onValueChange = { terminal = managementLimitCodePoints(it.filterNot(Char::isISOControl), MAX_TERMINAL_NAME_CHARACTERS) },
            placeholder = "",
            error = change.terminalProblem != null
        )
        FieldHelp(change.terminalProblem ?: "终端名称仅在管理端和终端状态中显示，用于区分设备。", error = change.terminalProblem != null)
    }
}

// 界面大小 ------------------------------------------------------------------------------------------------

@Composable
internal fun ManagementTerminalSizePage(state: ManagementState, overview: ManagementOverview) {
    val levels = managementSizeLevels(overview.terminalStatus)
    val saved = overview.terminalStatus?.sizeLevel?.takeIf { it in levels }
    var level by remember { mutableStateOf(saved) }
    val pending = state.isPending(SIZE_KEY)
    val close = rememberPageCloser(state)
    FullPage(
        title = "界面大小",
        onBack = { state.back() },
        bottom = {
            BarButton("保存", enabled = overview.capabilities.terminalSizeEdit && !pending && level != null && level != saved, onClick = {
                val chosen = level ?: return@BarButton
                state.track(
                    ManagementOperationLabel("保存界面大小", overview.terminalSubject(), "界面大小已修改。"),
                    setOf(SIZE_KEY),
                    onDone = close
                ) { api -> api.setTerminalSize(chosen) }
            })
        }
    ) {
        // The selector of the terminal's 应用详情 (AppDetailSizeSelector): one cell a level.
        Row(
            Modifier.padding(top = 16.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp))
                .background(DisabledBackground).padding(3.dp)
        ) {
            levels.forEach { index ->
                val selected = index == level
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                        .background(if (selected) CardBackground else Color.Transparent)
                        .clickable(enabled = !selected && !pending) { level = index },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        managementSizeLevelLabel(index),
                        color = if (selected) PrimaryText else SecondaryText,
                        fontSize = QueueTextSize.Body,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

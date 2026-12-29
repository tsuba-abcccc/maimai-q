package com.abcccc.maimaiqueue

import androidx.compose.foundation.background
import com.abcccc.maimaiqueue.phone.SheetTopLine
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.AppSheet
import com.abcccc.maimaiqueue.phone.LogDayHeading
import com.abcccc.maimaiqueue.phone.LogFilterChip
import com.abcccc.maimaiqueue.phone.LogListRow
import com.abcccc.maimaiqueue.phone.LogOutcomeLine
import com.abcccc.maimaiqueue.phone.LogRowContent
import com.abcccc.maimaiqueue.phone.LogTile
import com.abcccc.maimaiqueue.phone.LogTileKind
import com.abcccc.maimaiqueue.phone.PageGutter
import com.abcccc.maimaiqueue.phone.RadioRow
import com.abcccc.maimaiqueue.phone.RowDivider
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SheetTextButton
import com.abcccc.maimaiqueue.phone.SheetTitle
import com.abcccc.maimaiqueue.phone.TabPageHeader
import com.abcccc.maimaiqueue.phone.TextLink
import kotlinx.coroutines.launch

// 操作日志 of the management app (docs/plans/management-redesign-2026-12.md, 三 操作日志; mockup
// m_logs), as the player app's: the 30 title, what the log holds, the source filter that opens a
// sheet, the entries, 查看更早的操作日志 and pull to refresh. The server filters by source and
// pages by cursor (ManagementApi.fetchLogs), 50 at a time, as the old page did.

private class ManagementLogsList(initialDate: String?) {
    var logs by mutableStateOf<List<ManagementLogEntry>>(emptyList())
    var nextCursor by mutableStateOf<Long?>(null)
    var loading by mutableStateOf(false)
    var loadingMore by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var source by mutableStateOf(LOG_FILTER_ALL)
    /** 机台 (a machine's internal id) and 类别 (an [AuditLogGroup]) of log categories 一, 1.4.0; the server filters. */
    var machine by mutableStateOf(LOG_FILTER_ALL)
    var group by mutableStateOf(LOG_FILTER_ALL)
    /**
     * The day whose log is read (C7; YYYY-MM-DD, all of that day's queues), today at first
     * (功能审查后的调整, 2026-12-14); null with a server without the additions, which lists the
     * current queue.
     */
    var date by mutableStateOf(initialDate)
    /** The newest page is to be read again once the reading under way ends. */
    var refreshWanted = false
    /** The terminal's newest entry and the queue's revision the list was last read for. */
    var readFor: Pair<String?, Long>? = null

    /** What the list is read for: a read that ends under other filters is of an old list. */
    fun filters(): List<String?> = listOf(source, machine, group, date)

    /** Chooses another filter: the list is read again from the newest. */
    fun refilter(change: ManagementLogsList.() -> Unit, reload: () -> Unit) {
        val before = filters()
        change()
        if (filters() != before) {
            logs = emptyList()
            nextCursor = null
            failed = false
            reload()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ManagementLogsTab(state: ManagementState) {
    val overview = state.overview
    val queueId = overview?.queueId
    // A server with the additions lists a day (all of its queues); an older one the current queue.
    val dayLogs = overview?.capabilities?.commandQueue == true
    val list = remember(queueId, dayLogs) { ManagementLogsList(if (dayLogs) managementToday() else null) }
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    // A preview nobody waits for any more is taken back (功能审查后的调整).
    val rollback = remember(queueId) { ManagementRollbackFlow(abandon = state::cancelQuietly) }
    // Leaving the tab closes the sheets, and takes back a preview still being read.
    DisposableEffect(rollback) { onDispose { rollback.close() } }

    // Set below (readNewestAgain), used by load: the two call each other.
    lateinit var refreshNewest: () -> Unit

    fun load(reset: Boolean, onDone: () -> Unit = {}) {
        val id = queueId
        if (id == null || list.loading || list.loadingMore) {
            onDone()
            return
        }
        if (reset) list.loading = true else list.loadingMore = true
        val filters = list.filters()
        val source = list.source
        val machine = list.machine
        val group = list.group
        val date = list.date
        scope.launch {
            runCatching {
                state.api().fetchLogs(
                    queueId = id,
                    before = if (reset) null else list.nextCursor,
                    limit = 50,
                    operationSource = source,
                    machine = machine,
                    group = group,
                    date = date
                )
            }.onSuccess { page ->
                // A filter changed meanwhile reads again; this answer is of the old one.
                if (filters == list.filters()) {
                    // By cursor: a day's log can hold the same event twice (the server's rows).
                    list.logs = if (reset) page.logs.distinctBy { it.cursor } else managementAppendedLogs(list.logs, page.logs)
                    list.nextCursor = page.nextCursor
                    list.failed = false
                }
            }.onFailure { throwable ->
                // Leaving the tab cancels the read: nothing went wrong.
                if (throwable is kotlinx.coroutines.CancellationException) throw throwable
                if (reset && list.logs.isEmpty()) list.failed = true
                else state.fail(
                    throwable.message?.takeIf { it.isNotBlank() } ?: "暂时无法读取操作日志，请稍后重试。",
                    MANAGEMENT_NOT_DONE_TITLE
                )
            }
            list.loading = false
            list.loadingMore = false
            if (filters != list.filters()) load(reset = true) else if (list.refreshWanted) refreshNewest()
            onDone()
        }
    }

    /**
     * Reads the newest page again and puts it above what the list holds (the older pages the
     * reader went back to stay), so that the counts of R2 come from the list as it now is.
     */
    fun readNewestAgain() {
        list.refreshWanted = false
        val id = queueId ?: return
        if (list.loading || list.loadingMore) {
            list.refreshWanted = true
            return
        }
        if (list.logs.isEmpty()) {
            load(reset = true)
            return
        }
        list.loading = true
        val filters = list.filters()
        val source = list.source
        val machine = list.machine
        val group = list.group
        val date = list.date
        scope.launch {
            runCatching {
                state.api().fetchLogs(
                    queueId = id,
                    before = null,
                    limit = 50,
                    operationSource = source,
                    machine = machine,
                    group = group,
                    date = date
                )
            }.onSuccess { page ->
                if (filters == list.filters()) {
                    val merged = managementRefreshedLogs(list.logs, list.nextCursor, page)
                    list.logs = merged.logs
                    list.nextCursor = merged.nextCursor
                }
            }.onFailure { throwable ->
                // The list stays as it was; the next change reads it again.
                if (throwable is kotlinx.coroutines.CancellationException) throw throwable
            }
            list.loading = false
            if (filters != list.filters()) load(reset = true) else if (list.refreshWanted) readNewestAgain()
        }
    }
    refreshNewest = ::readNewestAgain

    LaunchedEffect(queueId, dayLogs) { load(reset = true) }
    // 机台 by the machine's internal id (log categories 六), so that a filter keeps its machine
    // when the venue reorders or renames them; one the venue no longer has goes back to 全部.
    val machineOptions = overview?.machines.orEmpty().map { LogFilterOption(it.stableId ?: it.id, it.name) }
    LaunchedEffect(machineOptions) {
        if (overview != null && list.machine != LOG_FILTER_ALL && machineOptions.none { it.value == list.machine }) {
            list.refilter({ this.machine = LOG_FILTER_ALL }) { load(reset = true) }
        }
    }
    // The queue changed or the terminal logged something new (its newest entry for 回溯): read
    // the newest entries again, so that 撤回此后的 N 项操作 and 无需回溯 are not of an old list.
    val latestEventId = overview?.rollback?.latestEventId
    val queueRevision = overview?.queueRevision ?: 0L
    LaunchedEffect(queueId, dayLogs, latestEventId, queueRevision) {
        val now = latestEventId to queueRevision
        val before = list.readFor
        list.readFor = now
        if (before != null && before != now) refreshNewest()
    }

    // The day headings (今天, 昨天) are worked out when the list is read.
    val now = remember(list.logs) { System.currentTimeMillis() }
    Box(Modifier.fillMaxSize().background(PageBackground).statusBarsPadding()) {
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                refreshing = true
                if (state.configured) state.refresh()
                load(reset = true) { refreshing = false }
            },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = PageGutter)) {
                item(key = "header") {
                    Column(Modifier.fillMaxWidth()) {
                        TabPageHeader("操作日志", OperationIcon.LOG)
                        VenuePickerLink(state)
                        // The server's queue log (read_queue_logs) plus, from this version, the
                        // terminal's own records (contract 八: settings, profile changes, system
                        // records, kept from public pages and stripped of contacts), so no longer
                        // the same scope as the public log (2026-12-14).
                        // R1 of management-rollback: a sentence only where entries can be rolled back.
                        val rollbackOffered = overview?.rollback?.availableSinceMillis != null
                        if (rollbackOffered) {
                            Text(
                                "点按本次开启登记排队之后的一项操作，可以将排队状态回溯到这项操作刚完成时。",
                                color = SecondaryText,
                                fontSize = QueueTextSize.Caption,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(top = 1.dp)
                            )
                        }
                        // C7's day, then 机台, 类别 and 来源 (log categories 一); a second row when one is not enough.
                        FlowRow(
                            Modifier.padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val shownDate = list.date
                            if (shownDate != null) {
                                ManagementLogDateFilter(shownDate, managementLogDays(overview?.logDates.orEmpty())) { chosen ->
                                    if (chosen != list.date) rollback.close()
                                    list.refilter({ this.date = chosen }) { load(reset = true) }
                                }
                            }
                            LogFilterChip(
                                "机台",
                                machineOptions,
                                list.machine
                            ) { chosen -> list.refilter({ this.machine = chosen }) { load(reset = true) } }
                            LogFilterChip(
                                "类别",
                                AuditLogGroup.offered(withPlayerProfiles = true).map { LogFilterOption(it.name, it.label, it.description) },
                                list.group
                            ) { chosen -> list.refilter({ this.group = chosen }) { load(reset = true) } }
                            LogFilterChip("来源", LOG_SOURCE_FILTER_OPTIONS, list.source) { chosen ->
                                list.refilter({ this.source = chosen }) { load(reset = true) }
                            }
                        }
                    }
                }
                val filtering = list.source != LOG_FILTER_ALL || list.machine != LOG_FILTER_ALL || list.group != LOG_FILTER_ALL
                when {
                    queueId == null || (list.loading && list.logs.isEmpty()) -> item(key = "loading") {
                        ManagementLogsEmpty(null, "正在读取操作日志")
                    }
                    list.failed && list.logs.isEmpty() -> item(key = "failed") {
                        Column {
                            ManagementLogsEmpty(null, "暂时无法读取操作日志，请稍后重试。")
                            TextLink("重新读取") { load(reset = true) }
                        }
                    }
                    list.logs.isEmpty() -> item(key = "empty") {
                        ManagementLogsEmpty(
                            if (filtering) "这个筛选范围内没有操作日志" else "还没有可显示的操作日志",
                            "现场终端同步后发生的队列变动会显示在这里。".takeUnless { filtering }
                        )
                    }
                    else -> {
                        // The list counts what came after an entry only where it starts at the newest.
                        val newestFirst = !filtering && (list.date == null || list.date == managementToday())
                        // M1 (log visualisation): rows of the visual log by day, the entries an
                        // operation caused under it; every row opens (decision 5), and those the
                        // queue can be rolled back to open with 回溯排队状态 as before (R2).
                        val logs = list.logs
                        val days = managementLogRows(logs).groupBy { auditLogDayLabel(it.entry.occurredAtMillis, now, MANAGEMENT_VENUE_ZONE) }.toList()
                        days.forEach { (day, dayRows) ->
                            item(key = "day $day") {
                                Column {
                                    LogDayHeading(day)
                                    Spacer(Modifier.height(8.dp))
                                }
                            }
                            itemsIndexed(dayRows, key = { _, row -> managementLogKey(row.entry) }) { index, row ->
                                val entry = row.entry
                                Column(Modifier.fillMaxWidth().managementLogListSlice(index == 0, index == dayRows.lastIndex)) {
                                    LogListRow(managementLogRowContent(row), divider = index > 0) {
                                        val rollbackable = overview != null && managementLogEntryRollbackable(
                                            entry,
                                            overview.rollback,
                                            overview.queueId,
                                            listIsCurrentQueue = list.date == null
                                        )
                                        rollback.open(
                                            entry,
                                            if (rollbackable) {
                                                managementOperationsAfter(
                                                    logs,
                                                    logs.indexOf(entry),
                                                    complete = newestFirst,
                                                    latestEventId = state.overview?.rollback?.latestEventId
                                                )
                                            } else {
                                                null
                                            },
                                            rollbackable = rollbackable
                                        )
                                    }
                                }
                            }
                        }
                        if (list.nextCursor != null) {
                            item(key = "more") {
                                Box(Modifier.padding(top = 8.dp)) {
                                    TextLink(if (list.loadingMore) "正在读取" else "查看更早的操作日志") {
                                        if (!list.loadingMore) load(reset = false)
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "end") { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
    ManagementRollbackSheets(state, rollback, scope, onApplied = { refreshNewest() })
}

/**
 * The day (C7): 今天, or another day the server keeps the log of; drawn as the mockup's chip that
 * is on (light blue, outlined), and a tap opens the days in a sheet.
 */
@Composable
private fun ManagementLogDateFilter(selected: String, days: List<String>, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(SoftBlue)
            .border(1.dp, ManagementOutlineBlue, RoundedCornerShape(18.dp))
            .clickable { open = true }.padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            managementLogDateLabel(selected),
            color = SystemBlue,
            fontSize = QueueTextSize.Caption,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.width(2.dp))
        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = SystemBlue, modifier = Modifier.size(18.dp))
    }
    if (open) {
        val choices = (days + selected).distinct().sortedDescending()
        AppSheet(onDismiss = { open = false }) {
            SheetTitle("日期")
            SheetTopLine()
            RowGroup {
                choices.forEachIndexed { index, day ->
                    if (index > 0) RowDivider(48.dp)
                    RadioRow(day == selected, managementLogDateLabel(day), null) {
                        onSelect(day)
                        open = false
                    }
                }
            }
            SheetTextButton("取消") { open = false }
        }
    }
}

/** A row of the list: an entry and those it caused, shown under it (plan 二.4). */
internal data class ManagementLogRow(val entry: ManagementLogEntry, val outcomes: List<ManagementLogEntry>)

/** The rows of [logs] (newest first): an entry whose cause is listed goes under it. */
internal fun managementLogRows(logs: List<ManagementLogEntry>): List<ManagementLogRow> {
    val ids = logs.mapNotNullTo(HashSet()) { it.eventId.takeIf(String::isNotBlank) }
    fun isOutcome(entry: ManagementLogEntry) =
        entry.parentEventId != null && entry.parentEventId != entry.eventId && entry.parentEventId in ids
    val outcomes = logs.filter(::isOutcome).groupBy { it.parentEventId }
    return logs.filterNot(::isOutcome).map { ManagementLogRow(it, outcomes[it.eventId].orEmpty()) }
}

internal fun managementLogIcon(entry: ManagementLogEntry): OperationIcon? = auditLogIcon(entry.operation, entry.title)

private fun ManagementLogEntry.logTiles(): List<LogTile> =
    subjects.map { LogTile(it.names, LogTileKind.of(it.outcome)) }

/** The machine of an entry; 机厅 for the venue's own. */
internal fun managementLogMachine(entry: ManagementLogEntry): String? =
    entry.machineName ?: entry.machineId?.let { "机台 $it" }

/** M1: as the player app's row, without 与我有关 (the management app has no registrations of its own). */
internal fun managementLogRowContent(row: ManagementLogRow): LogRowContent = LogRowContent(
    clock = if (row.entry.occurredAtMillis > 0L) auditLogClockText(row.entry.occurredAtMillis, MANAGEMENT_VENUE_ZONE) else "",
    icon = managementLogIcon(row.entry),
    title = row.entry.title,
    tiles = row.entry.logTiles(),
    sentence = row.entry.detail,
    outcomes = row.outcomes.map { LogOutcomeLine(it.title, it.logTiles()) },
    meta = "${managementLogMachine(row.entry) ?: "机厅"}　${logSourceRowWord(row.entry.operationSource)}"
)

/**
 * What an opened entry shows below its sentence: LAYOUT (read from the server), OLD (an entry of a
 * terminal before 1.4.0 kept no positions; one on a machine only, as auditLogKeptNoPositions) or
 * NONE, as logEntryDetailKind of the website.
 */
internal fun managementLogDetailKind(entry: ManagementLogEntry): String = when {
    entry.hasLayout || entry.parentEventId != null -> "LAYOUT"
    entry.kind == null && entry.machineId != null && entry.registrationIds.isNotEmpty() && entry.subjects.isEmpty() -> "OLD"
    else -> "NONE"
}

@Composable
private fun ManagementLogsEmpty(title: String?, text: String?) {
    Column(Modifier.fillMaxWidth().padding(vertical = 60.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (title != null) Text(title, color = PrimaryText, fontSize = QueueTextSize.Body, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (text != null) Text(text, color = SecondaryText, fontSize = QueueTextSize.Label, lineHeight = 16.5.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
    }
}

/** One entry's part of the white log card (.log, no border) in a lazy list. */
private fun Modifier.managementLogListSlice(first: Boolean, last: Boolean): Modifier = drawBehind {
    val radius = 16.dp.toPx()
    val top = if (first) 0f else -radius * 2
    val bottom = if (last) size.height else size.height + radius * 2
    clipRect(0f, 0f, size.width, size.height) {
        drawRoundRect(CardBackground, topLeft = Offset(0f, top), size = Size(size.width, bottom - top), cornerRadius = CornerRadius(radius))
    }
}

internal fun managementLogSourceWord(value: String): String = logSourceWord(value)

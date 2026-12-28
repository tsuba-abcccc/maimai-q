package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.QueueTextSize
import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import com.abcccc.maimaiqueue.player.LogSubject
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.AuditLogGroup
import com.abcccc.maimaiqueue.LOG_SOURCE_FILTER_OPTIONS
import com.abcccc.maimaiqueue.LogFilterOption
import com.abcccc.maimaiqueue.logSourceMatches
import com.abcccc.maimaiqueue.player.LogEvent
import com.abcccc.maimaiqueue.player.LogLayout
import com.abcccc.maimaiqueue.player.LogRow
import com.abcccc.maimaiqueue.player.PlayerApi
import com.abcccc.maimaiqueue.player.QueueMachine
import com.abcccc.maimaiqueue.player.QueueSnapshot
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 操作日志 (design 2.6, mockup L1): the website's log, its two groups of filters and its sentences
// (QueueStatusPanel.vue, the logs section). Read when the tab opens, on explicit retry/pagination and,
// while the list stands at its top, with every new reading of the queue: further down the list being
// read does not move (maintainer 2026-12-27). Since 1.4.0 the rows are the visual log's (P1), grouped by
// day, and a row opens (P2, P3): docs/plans/log-visualisation-2026-12.md.

class LogsState {
    var logs by mutableStateOf<List<LogEvent>>(emptyList())
    var nextCursor by mutableStateOf<Long?>(null)
    var loading by mutableStateOf(false)
    var loadingMore by mutableStateOf(false)
    var error by mutableStateOf(false)
    var queueId by mutableStateOf<String?>(null)
    /** What failed was the reading of older entries: 重新读取 asks for those again, not for the newest. */
    var olderFailed by mutableStateOf(false)
    // 机台, 类别 and 来源 (docs/plans/log-categories-titles-2026-12.md 一, 1.4.0): one choice at a
    // time; an empty set is 全部.
    var machineFilter by mutableStateOf<Set<String>>(emptySet())
    var groupFilter by mutableStateOf<Set<String>>(emptySet())
    var sourceFilter by mutableStateOf<Set<String>>(emptySet())
    /** The entry opened (P2), over the list. */
    var opened by mutableStateOf<OpenedLogEntry?>(null)
    private var api: PlayerApi? = null

    /** The list stands at its first entry: only then do new ones come in by themselves. */
    var atTop by mutableStateOf(true)

    /**
     * loadCurrentLogs of the website: [reset] reads the newest page, otherwise the one before.
     * [background]: the newest page again while the list is read, the older pages kept; a failure
     * leaves everything as it is (排队状态 says that the connection is lost).
     */
    suspend fun load(api: PlayerApi, currentQueueId: String?, reset: Boolean, background: Boolean = false) {
        if (currentQueueId == null || loading || loadingMore) return
        this.api = api
        if (reset) loading = true else loadingMore = true
        if (!background) error = false
        try {
            val payload = withContext(Dispatchers.IO) {
                api.readQueueLogs(currentQueueId, 50, if (reset) null else nextCursor)
            }
            val page = payload.optJSONArray("logs")?.let { array ->
                (0 until array.length()).mapNotNull { array.optJSONObject(it) }.map(QueueSnapshot::normalizeLogEvent)
            }.orEmpty()
            val cursor = QueueSnapshot.toNonNegativeInteger(payload.opt("next_cursor"))
            when {
                queueId != currentQueueId || (reset && !background) -> { logs = page; nextCursor = cursor }
                reset -> refreshedLogPages(logs, nextCursor, page, cursor).let { (all, next) -> logs = all; nextCursor = next }
                else -> { logs = logs + page.filter { event -> logs.none { it.eventId == event.eventId } }; nextCursor = cursor }
            }
            queueId = currentQueueId
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (!background) {
                error = true
                olderFailed = !reset
            }
        } finally {
            loading = false
            loadingMore = false
        }
    }

    fun open(event: LogEvent) {
        opened = OpenedLogEntry(event, api, queueId)
    }

    /** 机台 lists only that machine's entries; those of the venue (no machine) are under 全部 alone. */
    fun filtered(machines: List<QueueMachine>): List<LogEvent> {
        val byMachine = if (machineFilter.isEmpty()) logs else logs.filter { event ->
            machineFilter.any { filter ->
                if (event.machineStableId != null) {
                    event.machineStableId == filter
                } else {
                    !event.machineId.isNullOrEmpty() &&
                        event.machineId == machines.firstOrNull { (it.stableId ?: it.id) == filter }?.id
                }
            }
        }
        return byMachine.filter { event ->
            (groupFilter.isEmpty() || event.operationGroup in groupFilter) &&
                (sourceFilter.isEmpty() || sourceFilter.any { logSourceMatches(event.operationSource, it) })
        }
    }
}

/**
 * The newest page read again, over the pages already on screen (refreshLogPages of the website):
 * the older ones stay with their cursor while the two still meet; otherwise the new page alone.
 */
internal fun refreshedLogPages(logs: List<LogEvent>, nextCursor: Long?, page: List<LogEvent>, pageCursor: Long?): Pair<List<LogEvent>, Long?> {
    if (pageCursor == null || logs.size <= page.size) return page to pageCursor
    val boundary = page.lastOrNull()?.eventId?.let { last -> logs.indexOfFirst { it.eventId == last } } ?: -1
    if (boundary < 0) return page to pageCursor
    val seen = page.map { it.eventId }.toSet()
    return page + logs.drop(boundary + 1).filter { it.eventId !in seen } to nextCursor
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LogsTab(state: LogsState, machines: List<QueueMachine>, ownRegistrationIds: Set<String>, onRetry: () -> Unit, onMore: () -> Unit) {
    TestNoticeBox()
    // A machine the venue no longer has takes its filter back to 全部 (not an empty list under a
    // choice that is no longer offered).
    val machineValues = machines.map { it.stableId ?: it.id }
    LaunchedEffect(machineValues) {
        val kept = state.machineFilter.intersect(machineValues.toSet())
        if (kept != state.machineFilter) state.machineFilter = kept
    }
    // One row of three filters; a tap opens its choices, each with what it holds (U54, log categories 一).
    // A long choice (类别：延后游玩和未到场) moves the next filter to a second row.
    androidx.compose.foundation.layout.FlowRow(
        Modifier.padding(top = 12.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LogFilterChip(
            "机台",
            machines.map { LogFilterOption(it.stableId ?: it.id, "机台 ${it.id}") },
            state.machineFilter
        ) { state.machineFilter = it }
        LogFilterChip(
            "类别",
            AuditLogGroup.offered(withPlayerProfiles = false).map { LogFilterOption(it.name, it.label, it.description) },
            state.groupFilter
        ) { state.groupFilter = it }
        LogFilterChip("来源", LOG_SOURCE_FILTER_OPTIONS, state.sourceFilter) { state.sourceFilter = it }
    }
    val shown = state.filtered(machines)
    // A day's heading keeps the list off the filters; a card that stands in its place has none.
    if (shown.isEmpty()) Spacer(Modifier.height(8.dp))
    when {
        state.loading && state.logs.isEmpty() -> StateCard("正在读取操作日志")
        state.error && state.logs.isEmpty() -> StateCard("暂时无法读取操作日志，请稍后重试。", failed = true, onRetry = onRetry)
        shown.isEmpty() -> {
            // Older pages may still hold entries of this filter: the link to them stays.
            val more = state.nextCursor != null
            StateCard(
                if (state.logs.isNotEmpty()) "这个筛选范围内没有操作日志" else "还没有可显示的操作日志",
                when {
                    state.logs.isEmpty() -> "现场终端同步后发生的队列变动会显示在这里。"
                    more -> "已读取的操作日志中没有符合筛选的记录，可以继续查看更早的操作日志。"
                    // Everything has been read: the title says it all.
                    else -> null
                }
            )
            LogListEnd(state, onRetry, onMore)
        }
        else -> {
            val now = remember(state.logs) { System.currentTimeMillis() }
            QueueSnapshot.groupLogRowsByDay(QueueSnapshot.nestLogEvents(shown), now).forEach { (day, rows) ->
                FormTitle(day)
                FormCard {
                    rows.forEach { row ->
                        MiuixLogListRow(logRowContent(row, machines, ownRegistrationIds)) { state.open(row.event) }
                    }
                }
            }
            LogListEnd(state, onRetry, onMore)
        }
    }
    Spacer(Modifier.height(16.dp))
    state.opened?.let { entry ->
        val scope = rememberCoroutineScope()
        val log = remember(entry) { RegistrationLogState() }
        var target by remember(entry) { mutableStateOf<LogTarget?>(null) }
        val current = target
        val back: (() -> Unit)? = if (current == null) null else ({
            if (log.opened != null) log.opened = null else target = null
        })
        AppSheet(
            onDismiss = { state.opened = null },
            onBack = back,
            pageKey = log.opened ?: current ?: entry,
            backKey = if (log.opened != null) current else if (current != null) entry else null,
        ) {
            if (current == null) {
                LogEntryContent(entry, machines) {
                    target = it
                    scope.launch { entry.readRegistration(log, it.id, reset = true) }
                }
            } else {
                RegistrationLogContent(
                    log, current.name, machines, ownRegistrationIds,
                    onRetry = { scope.launch { entry.readRegistration(log, current.id, reset = true) } },
                    onMore = { scope.launch { entry.readRegistration(log, current.id, reset = false) } },
                )
            }
        }
    }
}

/** Under the list: the way to older entries or, after a reading that failed, that it did and the way to try it again. */
@Composable
private fun LogListEnd(state: LogsState, onRetry: () -> Unit, onMore: () -> Unit) {
    if (state.error) {
        FormHelp("暂时无法读取操作日志，请稍后重试。", error = true)
        TextLink("重新读取", onClick = if (state.olderFailed) onMore else onRetry)
    } else if (state.nextCursor != null) {
        TextLink(if (state.loadingMore) "正在读取" else "查看更早的操作日志", onClick = onMore)
    }
}

/**
 * The icon of an entry's operation, when it has one (plan 二.3). An entry written before 1.4.0
 * kept no operation (or one without an icon): its title says which it was, as on the terminal (AuditLogVisuals.kt
 * auditLogIcon; maintainer 2026-12-22: “注意登记日志的icon”).
 */
internal fun logEntryIcon(event: LogEvent): OperationIcon? =
    (QueueSnapshot.logOperationIcon(event.operation) ?: QueueSnapshot.logOperationIcon(logTitleOperation(event.title)))
        ?.let { name -> OperationIcon.entries.firstOrNull { it.name == name } }

/** The operation an old entry's title names (the terminal's AUDIT_LOG_TITLE_OPERATIONS and the like). */
internal fun logTitleOperation(title: String): String? {
    // Entries before 1.4.0 began with the machine: “左侧·机台 A：结束本轮”.
    val bare = title.substringAfter('：').trim()
    LOG_TITLE_OPERATIONS[bare]?.let { return it }
    return when {
        bare in LOG_POSTPONE_TITLES -> "POSTPONE"
        bare.startsWith("转至 ") || bare.startsWith("自动转至 ") || bare.startsWith("回到 ") || bare.startsWith("可能自动转至 ") -> "TRANSFER"
        bare.startsWith("记录未到场") -> "NO_SHOW"
        else -> null
    }
}

private val LOG_POSTPONE_TITLES = setOf(
    "暂缓一次", "轮空一次", "暂时离开", "取消暂缓一次", "取消轮空一次", "取消暂时离开", "自动轮空一次", "自动解除暂缓一次", "更改延后游玩"
)

private val LOG_TITLE_OPERATIONS = mapOf(
    "结束本轮" to "END_ROUND",
    "仅结束本轮" to "END_ROUND",
    "进入游玩位置" to "ENTER_PLAYING",
    "签到" to "CHECK_IN",
    "转至其他机台" to "TRANSFER",
    "更改游玩偏好" to "CHANGE_PREFERENCE",
    "更改两台机台之间的安排" to "CHANGE_PREFERENCE",
    "组成固定组合" to "FORM_PAIR",
    "更改固定组合" to "FORM_PAIR",
    "解除固定组合" to "DISSOLVE_PAIR",
    "退出排队" to "LEAVE_QUEUE",
    "移除登记" to "REMOVE_REGISTRATION",
    "移除本轮登记" to "REMOVE_REGISTRATION",
    "自动移除登记" to "REMOVE_REGISTRATION",
    "撤回至等待顺序" to "RETURN_TO_WAITING",
    "补入至游玩位置" to "MOVE_INTO_PLAYING",
    "推进至指定等待位置" to "ADVANCE_TO_POSITION",
    "加入排队" to "REGISTRATION_ADDED",
    "批量创建临时登记" to "REGISTRATION_ADDED",
    "线上加入排队" to "ONLINE_REGISTRATION_ADDED"
)

/** The machine of a row: 机厅 for an entry of the venue (the filter's word). */
private fun logRowMachine(machines: List<QueueMachine>, event: LogEvent): String =
    if (event.machineId.isNullOrEmpty()) "机厅" else QueueSnapshot.logMachineLabel(machines, event)

/**
 * A row of the visual log (P1): the player's own registrations outlined in blue, and 与我有关 on
 * the row unless [tag] is off (a registration's own log, P4).
 */
internal fun logRowContent(row: LogRow, machines: List<QueueMachine>, own: Set<String>, tag: Boolean = true): LogRowContent {
    val event = row.event
    fun tiles(entry: LogEvent) = entry.subjects.map { subject ->
        LogTile(subject.names, LogTileKind.of(subject.outcome), mine = subject.registrationIds.any(own::contains))
    }
    return LogRowContent(
        clock = QueueSnapshot.logClockText(event.occurredAt),
        icon = logEntryIcon(event),
        title = event.title,
        tiles = tiles(event),
        sentence = event.detail,
        outcomes = row.outcomes.map { LogOutcomeLine(it.title, tiles(it)) },
        meta = listOf(logRowMachine(machines, event), QueueSnapshot.operationSourceRowLabel(event.operationSource)).joinToString("　"),
        mine = tag && (listOf(event) + row.outcomes).any { entry -> entry.registrationIds.any(own::contains) }
    )
}

/** An entry opened (P2): its row's entry and the queue right after it, read from the server. */
class OpenedLogEntry(val event: LogEvent, private val api: PlayerApi?, private val queueId: String?) {
    val kind = QueueSnapshot.logEntryDetailKind(event)
    var layout by mutableStateOf<LogLayout?>(null)
        private set
    var loading by mutableStateOf(kind == "LAYOUT")
        private set
    var error by mutableStateOf(false)
        private set

    suspend fun readRegistration(log: RegistrationLogState, id: String, reset: Boolean) {
        if (api != null) log.load(api, queueId, id, reset)
    }

    suspend fun load() {
        if (layout != null) return
        val id = event.eventId
        if (kind != "LAYOUT" || api == null || id == null) {
            loading = false
            return
        }
        loading = true
        error = false
        try {
            val payload = withContext(Dispatchers.IO) { api.readQueueLog(queueId, id) }
            layout = QueueSnapshot.normalizeLogLayout(payload.optJSONObject("log")?.opt("layout"))
        } catch (_: Exception) {
            error = true
        } finally {
            loading = false
        }
    }
}

/** The machines of 这项操作刚完成时 as the shared diagram draws them. */
internal fun LogLayout.diagram(): List<LogDiagramMachine> = machines.map { machine ->
    LogDiagramMachine(
        machine.name,
        machine.positions.map { position ->
            LogDiagramPosition(
                position.label,
                position.previous,
                position.playing,
                position.departed,
                position.tiles.map { LogDiagramTile(it.name, it.state, LogDiagramTone.of(it.tone), it.involved) }
            )
        }
    )
}

internal data class LogTarget(val id: String, val name: String)

// The sentence has no annotated ranges. Link structured names separately, never guess from quotes.
internal fun registrationLinks(subjects: List<LogSubject>, ids: List<String>, layout: LogLayout?): List<LogTarget> {
    if (layout == null) return emptyList()
    val tiles = layout.machines.flatMap { it.positions }.flatMap { it.tiles }
    val byName = tiles.groupBy { it.name }
    val names = subjects.flatMap { it.names }
    return names.distinct().mapNotNull { name ->
        if (name.isBlank()) return@mapNotNull null
        val tile = byName[name]?.singleOrNull() ?: return@mapNotNull null
        val id = tile.registrationId
        val subject = subjects.singleOrNull { name in it.names } ?: return@mapNotNull null
        if (tile.involved && id.isNotBlank() && id in ids && id in subject.registrationIds &&
            tiles.count { it.registrationId == id } == 1
        ) LogTarget(id, name) else null
    }
}

@Composable
private fun RegistrationLinks(targets: List<LogTarget>, onOpen: (LogTarget) -> Unit) {
    if (targets.isEmpty()) return
    FormTitle("登记日志")
    FormCard {
        targets.forEach { target -> ListRow(title = target.name, arrow = true, onClick = { onOpen(target) }) }
    }
}

/**
 * One entry (P2, P3): the title with its operation's icon, time, machine and source, the whole sentence,
 * then 这项操作刚完成时 (or, for an entry of an older terminal, why there is none).
 */
@Composable
internal fun LogEntryContent(
    entry: OpenedLogEntry,
    machines: List<QueueMachine>,
    onRegistration: ((LogTarget) -> Unit)? = null,
) {
    val event = entry.event
    LaunchedEffect(entry) { entry.load() }
    val now = remember(entry) { System.currentTimeMillis() }
    SheetTitle(event.title, logEntryIcon(event))
    LogEntryFacts(
        time = QueueSnapshot.logEntryTimeText(event.occurredAt, now),
        machine = event.machineName?.takeIf { it.isNotBlank() } ?: logRowMachine(machines, event),
        source = QueueSnapshot.operationSourceLabel(event.operationSource),
        modifier = Modifier.padding(horizontal = TitleInset).padding(top = 12.dp),
    )
    if (event.detail.isNotEmpty()) {
        Text(event.detail, style = playerTextStyles.body1, color = PrimaryText, modifier = Modifier.padding(horizontal = TitleInset).padding(top = 8.dp))
    }
    if (onRegistration != null) {
        val targets = remember(event, entry.layout) { registrationLinks(event.subjects, event.registrationIds, entry.layout) }
        RegistrationLinks(targets, onRegistration)
    }
    when (entry.kind) {
        "LAYOUT" -> {
            val layout = entry.layout
            when {
                entry.loading -> {
                    FormTitle("这项操作刚完成时")
                    StateCard("正在读取")
                }
                entry.error -> {
                    FormTitle("这项操作刚完成时")
                    StateCard("暂时无法读取这项操作刚完成时的排队情况。请稍后重新打开这一项。", failed = true)
                }
                layout != null -> {
                    FormTitle("这项操作刚完成时")
                    // A machine is a card here as on 排队状态, its positions on it.
                    layout.diagram().forEach { machine ->
                        FormCard(Modifier.padding(bottom = 4.dp)) {
                            LogDiagramMachineView(machine, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
                        }
                    }
                }
            }
        }
        "OLD" -> PageNote("这项操作由更早版本的现场终端记录，没有保存当时的位置。")
    }
    Spacer(Modifier.height(6.dp))
}

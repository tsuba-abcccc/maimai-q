package com.abcccc.maimaiqueue

import android.app.TimePickerDialog
import com.abcccc.maimaiqueue.phone.SheetTopLine
import com.abcccc.maimaiqueue.phone.SheetActions
import android.content.DialogInterface
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.AppSheet
import com.abcccc.maimaiqueue.phone.AppSwitch
import com.abcccc.maimaiqueue.phone.BarButton
import com.abcccc.maimaiqueue.phone.DetailRow
import com.abcccc.maimaiqueue.phone.FieldHelp
import com.abcccc.maimaiqueue.phone.FullPage
import com.abcccc.maimaiqueue.phone.InputField
import com.abcccc.maimaiqueue.phone.NoticeBox
import com.abcccc.maimaiqueue.phone.NoticeTone
import com.abcccc.maimaiqueue.phone.PageGutter
import com.abcccc.maimaiqueue.phone.PageNote
import com.abcccc.maimaiqueue.phone.RowChevron
import com.abcccc.maimaiqueue.phone.RowDivider
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SectionLabel
import com.abcccc.maimaiqueue.phone.SheetPrimary
import com.abcccc.maimaiqueue.phone.SheetText
import com.abcccc.maimaiqueue.phone.SheetTextButton
import com.abcccc.maimaiqueue.phone.SheetTitle
import com.abcccc.maimaiqueue.phone.SwitchRow
import com.abcccc.maimaiqueue.phone.TabPageHeader
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 设置 of the management app, with the old 权限 tab merged in (docs/plans/management-redesign-2026-12.md,
// 三 “设置” and “第一次连接”; mockup m_settings, m_machine_edit, m_connect): a grouped list like the
// player app's 玩家资料; every row but the two switches opens a full page that saves only its own
// part (decision 4). The machine pages are in ManagementSettingsMachines.kt.

/** The pending-operation key of a settings save (one at a time: each carries the settings revision). */
internal const val SETTINGS_PENDING_KEY = "settings"
private const val REGISTRATION_KEY = "registration-open"
private const val POLICY_KEY = "terminal-policy"

/** Sentences of the old settings page, kept. */
private const val UNSUPPORTED_TAKEOVER = "当前终端版本不支持管理端接管。"
private const val NOT_TAKEN_OVER = "请先在“由管理端接管的设置”中点按“绑定并接管”。"

internal fun ManagementOverview.takeoverReason(capability: Boolean, needsSettings: Boolean = false): String? = when {
    !terminalPolicy.supported || (needsSettings && !terminalSettings.supported) -> "当前现场终端不支持这项操作。"
    !capability -> "当前管理身份没有执行这项操作的权限。"
    !terminalPolicy.managementAppBound -> "请先在“由管理端接管的设置”中点按“绑定并接管”。"
    !terminalOnline -> "现场终端暂时离线。"
    else -> null
}

/** What the token and the terminal let this app change. */
internal class ManagementSettingsAccess(overview: ManagementOverview) {
    private val supported = overview.terminalSettings.supported
    private val bound = overview.terminalPolicy.managementAppBound
    val capabilities = overview.capabilities

    /** Settings the terminal executes need a terminal that supports takeover and has been taken over. */
    fun can(capability: Boolean): Boolean = supported && bound && capability

    /** Why nothing can be changed, shown at the top of the pages; null when it can. */
    val lockReason: String? = when {
        !supported -> UNSUPPORTED_TAKEOVER
        !bound -> NOT_TAKEN_OVER
        else -> null
    }
}

/**
 * Sends updateTerminalSettings built from the current overview with only [change] applied, so a
 * page sends nothing but its own part (decision 4).
 */
internal fun ManagementState.submitSettingsPart(
    label: ManagementOperationLabel,
    reason: String,
    keys: Set<String> = emptySet(),
    onDone: (() -> Unit)? = null,
    /** The overview the page's draft was taken from (rememberSettingsBase); its revisions are sent. */
    basedOn: ManagementOverview? = null,
    change: (ManagementSettingsDraft) -> ManagementSettingsDraft
) {
    val current = overview ?: return
    val settings = current.terminalSettings
    val expected = basedOn ?: current
    val draft = change(
        ManagementSettingsDraft(
            showCommonPlayPreview = settings.showCommonPlayPreview,
            businessHours = settings.businessHours,
            machineGroups = settings.machineGroups,
            defaultMachineGroupId = settings.defaultMachineGroupId,
            machines = current.machines,
            pairedMachineQueue = settings.pairedMachineQueue
        )
    ).normalizedForSending()
    track(label, keys + SETTINGS_PENDING_KEY, onDone) { api ->
        api.updateTerminalSettings(
            // The revisions the page's draft was read at: when the terminal changed the settings
            // since, the terminal refuses the save instead of the draft undoing that change.
            expectedQueueId = expected.queueId,
            expectedSettingsRevision = expected.terminalSettings.revision,
            expectedPolicyRevision = expected.terminalPolicy.revision,
            expectedMachineConfigurationRevision = expected.machineConfigurationRevision,
            expectedRegistrationOpen = expected.registrationOpen,
            showCommonPlayPreview = draft.showCommonPlayPreview,
            businessHours = draft.businessHours,
            machineGroups = draft.machineGroups,
            defaultMachineGroupId = draft.defaultMachineGroupId,
            machines = draft.machines,
            reason = reason,
            pairedMachineQueue = draft.pairedMachineQueue
        )
    }
}

private fun ManagementOverview.settingsBaseKey(): List<Any?> = listOf(
    queueId,
    terminalSettings.revision,
    machineConfigurationRevision,
    terminalPolicy.revision,
    registrationOpen
)

/**
 * The overview a settings page's draft was taken from (2026-12-13 review). While the staff have
 * not changed the draft ([edited] is false against the base), newer settings replace it through
 * [rebase]; once they have, the base stays, and its revisions go with the save, so the terminal
 * refuses it if it changed those settings meanwhile instead of the save silently undoing them.
 */
@Composable
internal fun rememberSettingsBase(
    overview: ManagementOverview,
    edited: (ManagementOverview) -> Boolean,
    rebase: (ManagementOverview) -> Unit
): ManagementOverview {
    var base by remember { mutableStateOf(overview) }
    val currentEdited by rememberUpdatedState(edited)
    val currentRebase by rememberUpdatedState(rebase)
    val stale = overview.settingsBaseKey() != base.settingsBaseKey()
    val isEdited = edited(base)
    LaunchedEffect(stale, isEdited, overview.settingsBaseKey()) {
        if (stale && !currentEdited(base)) {
            base = overview
            currentRebase(overview)
        }
    }
    return base
}

/** The old page's normalizedDraft: names filled in, machines in existing groups, pairs still possible. */
private fun ManagementSettingsDraft.normalizedForSending(): ManagementSettingsDraft {
    val groups = machineGroups.mapIndexed { index, group ->
        group.copy(name = normalizeMachineGroupName(group.name, index))
    }.distinctBy { it.id }.ifEmpty {
        listOf(MachineGroupConfiguration(DEFAULT_MACHINE_GROUP_ID, DEFAULT_MACHINE_GROUP_NAME))
    }
    val groupIds = groups.mapTo(linkedSetOf()) { it.id }
    val fallbackGroup = defaultMachineGroupId.takeIf(groupIds::contains) ?: groups.first().id
    val normalizedMachines = machines.map { machine ->
        val remark = machine.configuration.remark.trim().ifBlank { "机台 ${machine.id}" }
        machine.copy(
            name = "$remark·机台 ${machine.id}",
            groupId = machine.groupId.takeIf(groupIds::contains) ?: fallbackGroup,
            capacity = machine.configuration.capacity,
            configuration = machine.configuration.copy(remark = remark)
        )
    }
    // A group without machines cannot be shown first (the terminal's rule).
    val usedGroups = normalizedMachines.mapTo(mutableSetOf()) { it.groupId }
    val defaultGroup = fallbackGroup.takeIf { it in usedGroups }
        ?: groups.firstOrNull { it.id in usedGroups }?.id
        ?: fallbackGroup
    // As the terminal: a group without machines is dropped on saving (also after the last
    // machine of a group is deleted); the server refuses empty groups.
    val keptGroups = groups.filter { it.id in usedGroups }.ifEmpty { groups.take(1) }
    return copy(
        businessHours = businessHours.normalized(),
        machineGroups = keptGroups,
        defaultMachineGroupId = defaultGroup,
        machines = normalizedMachines,
        pairedMachineQueue = pairedMachineQueue?.let { it.copy(pairs = validMachinePairs(it.pairs, normalizedMachines)) }
    )
}

/** Closes the page it was called on once the terminal has done it, unless another page is shown by then. */
@Composable
internal fun rememberPageCloser(state: ManagementState): () -> Unit {
    val page = state.pages.lastOrNull()
    return { if (state.pages.lastOrNull() == page) state.back() }
}

// ---------------------------------------------------------------------------------------------
// The tab
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ManagementSettingsTab(state: ManagementState) {
    var refreshing by remember { mutableStateOf(false) }
    val versions = rememberVersionList(state)
    val overview = state.overview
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
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = PageGutter)
                .padding(bottom = 24.dp)
        ) {
            TabPageHeader("设置")
            VenuePickerLink(state)
            if (state.directory != null && state.testSessionId == null) {
                SectionLabel("机厅")
                RowGroup {
                    DetailRow("机厅管理", "") { state.open(ManagementPage.Venues) }
                }
                if (state.unsynced) PageNote("现场终端尚未同步。首次同步后可在这里调整设置。")
            }
            if (overview == null) {
                if (state.loading) {
                    Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = SystemBlue)
                    }
                }
                // Without data only the connection can be looked at.
                SectionLabel("管理端")
                RowGroup {
                    DetailRow("连接", if (state.unsynced) "已连接" else "未连接") { state.open(ManagementPage.Connect) }
                }
                return@Column
            }
            ManagementTerminalSettingsGroup(state, overview)
            ManagedQueueSettings(state, overview, takeover = false)

            SectionLabel("管理端")
            RowGroup {
                val policy = overview.terminalPolicy
                DetailRow(
                    "由管理端接管的设置",
                    when {
                        !policy.supported -> ""
                        policy.managementAppBound -> "已接管"
                        else -> "未接管"
                    }
                ) { state.open(ManagementPage.Settings("policy")) }
                RowDivider()
                DetailRow("管理权限", "") { state.open(ManagementPage.Settings("capabilities")) }
                RowDivider()
                DetailRow("连接", "已连接") { state.open(ManagementPage.Connect) }
            }

            SectionLabel("版本信息")
            RowGroup {
                DetailRow("各端版本", versionsSummary(versions?.getOrNull())) { state.open(ManagementPage.Settings("versions")) }
            }
        }
    }
}

@Composable
private fun ManagedQueueSettings(state: ManagementState, overview: ManagementOverview, takeover: Boolean) {
    var confirmingClose by remember { mutableStateOf(false) }
    var registrationTarget by remember { mutableStateOf<Boolean?>(null) }
    var previewTarget by remember { mutableStateOf<Boolean?>(null) }
    val access = ManagementSettingsAccess(overview)
    val capabilities = access.capabilities
    val settings = overview.terminalSettings
    access.lockReason?.let { NoticeBox(null, it, NoticeTone.WARNING) }

    SectionLabel("登记排队")
    RowGroup {
        val registrationPending = state.isPending(REGISTRATION_KEY)
        val registrationOpen = registrationTarget.takeIf { registrationPending } ?: overview.registrationOpen
        SwitchRow(
            "开启登记排队",
            if (registrationOpen) {
                "关闭登记排队时，所有机台的登记都将移除。"
            } else {
                "登记排队已关闭，开启后将开始新的空队列。"
            },
            registrationOpen,
            enabled = access.can(capabilities.registrationControl) && !registrationPending
        ) { open ->
            if (open) {
                registrationTarget = true
                state.sendRegistrationOpen(true)
            } else {
                confirmingClose = true
            }
        }
        RowDivider()
        DetailRow("营业时间", businessHoursSummary(settings.businessHours)) {
            state.open(ManagementPage.Settings("businessHours"))
        }
        RowDivider()
        // 玩家操作现场队列 (1.4.0, M1): kept by the server itself, so neither takeover nor the
        // token's terminal permissions concern it. Hidden where the server does not offer it.
        if (!takeover) overview.playerQueueActions?.let { queueActions ->
            DetailRow(
                PLAYER_QUEUE_ACTIONS_TITLE,
                managementPlayerQueueActionsSummary(queueActions.enabled, queueActions.validity)
            ) { state.open(ManagementPage.Settings(PLAYER_QUEUE_ACTIONS_SECTION)) }
            RowDivider()
        }
        val settingsPending = state.isPending(SETTINGS_PENDING_KEY)
        val previewShown = previewTarget.takeIf { settingsPending } ?: settings.showCommonPlayPreview
        SettingsPlainSwitchRow(
            "显示共同游玩预览",
            previewShown,
            enabled = access.can(capabilities.commonPlayPreviewEdit) && !settingsPending
        ) { shown ->
            previewTarget = shown
            state.submitSettingsPart(
                ManagementOperationLabel(
                    if (shown) "开启共同游玩预览" else "关闭共同游玩预览",
                    overview.venueName,
                    if (shown) "共同游玩预览已开启。" else "共同游玩预览已关闭。"
                ),
                reason = if (shown) "管理端开启共同游玩预览" else "管理端关闭共同游玩预览"
            ) { it.copy(showCommonPlayPreview = shown) }
        }
    }

    SectionLabel("机台")
    RowGroup {
        DetailRow("机台", machinesSummary(overview.machines)) { state.open(ManagementPage.Settings("machines")) }
        RowDivider()
        DetailRow("机台分组", "${settings.machineGroups.size.coerceAtLeast(1)} 个分组") {
            state.open(ManagementPage.Settings("groups"))
        }
        // Hidden where the terminal does not report the setting.
        settings.pairedMachineQueue?.let { paired ->
            RowDivider()
            DetailRow("一对机台", pairsSummary(paired, overview.machines)) { state.open(ManagementPage.Settings("pairs")) }
        }
    }

    if (confirmingClose) {
        AppSheet(onDismiss = { confirmingClose = false }) {
            SheetTitle("关闭登记排队？")
            val hasRegistrations = overview.machines.any { it.registrationCount > 0 }
            SheetText(
                if (hasRegistrations) "现场终端将移除所有机台的登记。之后开启登记排队时，将开始新的空队列。此操作需要现场终端在线。"
                else "当前没有登记。之后开启登记排队时，将开始新的空队列。此操作需要现场终端在线。"
            )
            SheetActions(
                confirmText = if (hasRegistrations) "清空并关闭登记排队" else "关闭登记排队",
                onConfirm = {
                confirmingClose = false
                registrationTarget = false
                state.sendRegistrationOpen(false)
            },
                onCancel = { confirmingClose = false },
                danger = true
            )
        }
    }
}

private fun ManagementState.sendRegistrationOpen(open: Boolean) {
    val current = overview ?: return
    track(
        ManagementOperationLabel(
            if (open) "开启登记排队" else "关闭登记排队",
            current.venueName,
            if (open) "登记排队已开启，并开始新的空队列。" else "登记排队已关闭，所有机台的登记已移除。"
        ),
        setOf(REGISTRATION_KEY)
    ) { api ->
        api.updateRegistrationAvailability(
            expectedQueueId = current.queueId,
            expectedQueueRevision = current.queueRevision,
            expectedPolicyRevision = current.terminalPolicy.revision,
            expectedMachineConfigurationRevision = current.machineConfigurationRevision,
            expectedRegistrationOpen = current.registrationOpen,
            registrationOpen = open,
            expectedRegistrationIds = current.machines.flatMap { machine ->
                machine.playing.map { it.registrationId } + machine.waiting.map { it.registrationId }
            },
            confirmClearQueue = !open,
            reason = if (open) "管理端开启登记排队" else "管理端关闭登记排队"
        )
    }
}

private fun businessHoursSummary(hours: BusinessHoursSettings): String = when {
    !hours.enabled -> "已关闭"
    hours.useWeeklySchedule -> "按星期分别设置"
    else -> "每天 ${formatBusinessTime(hours.defaultHours.openingMinutes)} 至 ${formatBusinessTime(hours.defaultHours.closingMinutes)}"
}

private fun machinesSummary(machines: List<ManagementMachine>): String {
    val stopped = machines.count { !it.operational }
    return if (stopped == 0) "${machines.size} 台，均正常使用" else "${machines.size} 台，$stopped 台已停止使用"
}

private fun pairsSummary(settings: PairedMachineQueueConfiguration, machines: List<ManagementMachine>): String {
    if (!settings.enabled) return "已关闭"
    val pairs = validMachinePairs(settings.pairs, machines)
    val byStableId = machines.mapNotNull { machine -> machine.stableId?.let { it to machine } }.toMap()
    return when (pairs.size) {
        0 -> "已开启"
        1 -> "已开启·机台 ${byStableId[pairs[0].first]?.id} 与机台 ${byStableId[pairs[0].second]?.id}"
        else -> "已开启·${pairs.size} 对"
    }
}

private fun versionsSummary(list: VersionList?): String = when {
    list == null || list.rows.isEmpty() -> ""
    list.rows.all { it.tone == VersionTone.GOOD } -> "均为最新"
    list.rows.any { it.tone == VersionTone.ATTENTION } -> "有新版本"
    else -> ""
}

/** /api/versions as the version list; null while reading. */
@Composable
private fun rememberVersionList(state: ManagementState, attempt: Int = 0): Result<VersionList>? {
    val result by produceState<Result<VersionList>?>(null, state.endpoint, state.token, attempt) {
        value = null
        if (!state.configured) return@produceState
        val api = state.api()
        value = runCatching {
            withContext(Dispatchers.IO) { parseVersionList(api.versions(), ::managementSettingsTime) }
        }
    }
    return result
}

/** The app's own time format (the old top bar's 刷新时间). */
private fun managementSettingsTime(millis: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(millis))

// ---------------------------------------------------------------------------------------------
// Pieces shared by the settings pages
// ---------------------------------------------------------------------------------------------

/** A switch row without an explanation (.dr.sub of the mockup's 共同游玩预览). */
@Composable
internal fun SettingsPlainSwitchRow(title: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = if (enabled) PrimaryText else TertiaryText, fontSize = QueueTextSize.Control, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        AppSwitch(checked, enabled)
    }
}

/** A row that does something rather than open a page (添加机台, 删除机台), grey when it cannot. */
@Composable
internal fun SettingsActionRow(text: String, enabled: Boolean = true, danger: Boolean = false, centred: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = if (centred) Alignment.Center else Alignment.CenterStart
    ) {
        Text(
            text,
            color = when {
                !enabled -> TertiaryText
                danger -> Destructive
                else -> SystemBlue
            },
            fontSize = QueueTextSize.Control
        )
    }
}

/** A label and its value on one row, nothing to tap. */
@Composable
internal fun SettingsKeyValueRow(label: String, value: String, valueColor: Color = PrimaryText) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = SecondaryText, fontSize = QueueTextSize.Body, lineHeight = 19.sp)
        Spacer(Modifier.width(12.dp))
        Text(value, color = valueColor, fontSize = QueueTextSize.Body, lineHeight = 19.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

/** Why a page can be looked at but not saved: the terminal, or the token's permission. */
@Composable
internal fun SettingsLockNotice(access: ManagementSettingsAccess, capability: Boolean) {
    val reason = access.lockReason ?: if (!capability) "当前管理身份没有修改这项设置的权限。" else null
    reason?.let { NoticeBox(null, it, NoticeTone.WARNING) }
}

// ---------------------------------------------------------------------------------------------
// The pages
// ---------------------------------------------------------------------------------------------

/**
 * A full page of 设置 ([ManagementPage.Settings]): [section] is businessHours, machines (with
 * [itemId] a machine's letter, or [NEW_MACHINE_ITEM]), groups, pairs, policy, capabilities or versions.
 */
@Composable
internal fun ManagementSettingsSectionPage(state: ManagementState, section: String, itemId: String?) {
    val overview = state.overview
    if (overview == null && section != "versions") {
        FullPage(title = "", onBack = { state.back() }) {
            Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) {
                if (state.loading) CircularProgressIndicator(color = SystemBlue) else PageNote("暂时无法连接服务端。", centred = true)
            }
        }
        return
    }
    when (section) {
        "businessHours" -> BusinessHoursPage(state, overview!!)
        "machines" -> if (itemId == null) ManagementMachinesPage(state, overview!!) else ManagementMachinePage(state, overview!!, itemId)
        "groups" -> ManagementGroupsPage(state, overview!!)
        "pairs" -> ManagementPairsPage(state, overview!!)
        "policy" -> PolicyPage(state, overview!!, rules = itemId == "rules")
        "capabilities" -> CapabilitiesPage(state, overview!!)
        "versions" -> VersionsPage(state)
        "terminalStatus" -> ManagementTerminalStatusPage(state, overview!!)
        "terminalNames" -> ManagementTerminalNamesPage(state, overview!!)
        "terminalSize" -> ManagementTerminalSizePage(state, overview!!)
        PLAYER_QUEUE_ACTIONS_SECTION -> ManagementPlayerQueueActionsPage(state)
        PLAYER_QUEUE_ACTIONS_BLOCKED_SECTION -> ManagementPlayerQueueActionsBlockedPage(state)
        else -> FullPage(title = "", onBack = { state.back() }) {}
    }
}

// 营业时间 ------------------------------------------------------------------------------------

@Composable
private fun BusinessHoursPage(state: ManagementState, overview: ManagementOverview) {
    val access = ManagementSettingsAccess(overview)
    val editable = access.can(access.capabilities.businessHoursEdit)
    val pending = state.isPending(SETTINGS_PENDING_KEY)
    var hours by remember { mutableStateOf(overview.terminalSettings.businessHours) }
    val base = rememberSettingsBase(
        overview,
        edited = { it.terminalSettings.businessHours.normalized() != hours.normalized() },
        rebase = { hours = it.terminalSettings.businessHours }
    )
    val saved = base.terminalSettings.businessHours
    val close = rememberPageCloser(state)
    val context = LocalContext.current
    fun pick(minutes: Int, onPicked: (Int) -> Unit) {
        if (!editable) return
        val normalized = minutes.coerceIn(0, MINUTES_PER_DAY - 1)
        // The system's picker, as the terminal's showBusinessTimePicker (the project has no picker
        // of its own). Its buttons follow the phone's language and the theme's teal accent; they
        // are given the app's words and blue here (2026-12-13 end-to-end run).
        TimePickerDialog(
            context,
            R.style.Theme_MaimaiQueue_TimePicker,
            { _, hour, minute -> onPicked(hour * 60 + minute) },
            normalized / 60,
            normalized % 60,
            true
        ).apply {
            show()
            getButton(DialogInterface.BUTTON_POSITIVE)?.apply {
                text = "确定"
                setTextColor(SystemBlue.toArgb())
            }
            getButton(DialogInterface.BUTTON_NEGATIVE)?.apply {
                text = "取消"
                setTextColor(SystemBlue.toArgb())
            }
        }
    }
    FullPage(
        title = "营业时间",
        onBack = { state.back() },
        bottom = {
            BarButton("保存", enabled = editable && !pending && hours.normalized() != saved.normalized(), onClick = {
                state.submitSettingsPart(
                    ManagementOperationLabel("保存营业时间", overview.venueName, "营业时间已更新。"),
                    reason = "管理端更新营业时间",
                    onDone = close,
                    basedOn = base
                ) { it.copy(businessHours = hours) }
            })
        }
    ) {
        SettingsLockNotice(access, access.capabilities.businessHoursEdit)
        RowGroup(top = 14.dp) {
            SwitchRow(
                "设置营业时间",
                if (hours.enabled) {
                    "闭店后停止接收新登记。所有机台均无登记时，登记排队会自动关闭。如果闭店 20 分钟后仍有登记，剩余的登记会自动移除，登记排队随之关闭。开店时不会自动开启登记排队。"
                } else {
                    "不开启时，登记排队不会受到营业时间影响。"
                },
                hours.enabled,
                enabled = editable
            ) { hours = hours.copy(enabled = it) }
        }
        if (!hours.enabled) return@FullPage
        SectionLabel("默认营业时间")
        RowGroup {
            DetailRow("开店", formatBusinessTime(hours.defaultHours.openingMinutes)) {
                pick(hours.defaultHours.openingMinutes) { hours = hours.copy(defaultHours = hours.defaultHours.copy(openingMinutes = it)) }
            }
            RowDivider()
            DetailRow("闭店", formatBusinessTime(hours.defaultHours.closingMinutes)) {
                pick(hours.defaultHours.closingMinutes) { hours = hours.copy(defaultHours = hours.defaultHours.copy(closingMinutes = it)) }
            }
        }
        FieldHelp("闭店时间早于开店时间时，按次日闭店计算；两者相同时按全天营业计算。")
        RowGroup(top = 14.dp) {
            SwitchRow("按星期分别设置", null, hours.useWeeklySchedule, enabled = editable) {
                hours = hours.copy(useWeeklySchedule = it)
            }
        }
        if (hours.useWeeklySchedule) {
            RowGroup {
                DayOfWeek.entries.forEachIndexed { index, day ->
                    if (index > 0) RowDivider()
                    val dayHours = hours.hoursFor(day)
                    fun update(changed: DailyBusinessHours) {
                        hours = hours.copy(weeklyHours = hours.weeklyHours + (day to changed))
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 14.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(weekdayName(day), color = PrimaryText, fontSize = QueueTextSize.Control, modifier = Modifier.weight(1f))
                        TimeChip("开店 ${formatBusinessTime(dayHours.openingMinutes)}", editable) {
                            pick(dayHours.openingMinutes) { update(dayHours.copy(openingMinutes = it)) }
                        }
                        TimeChip("闭店 ${formatBusinessTime(dayHours.closingMinutes)}", editable) {
                            pick(dayHours.closingMinutes) { update(dayHours.copy(closingMinutes = it)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeChip(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) SystemBlue else TertiaryText, fontSize = QueueTextSize.Control)
    }
}

private fun weekdayName(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> "周一"
    DayOfWeek.TUESDAY -> "周二"
    DayOfWeek.WEDNESDAY -> "周三"
    DayOfWeek.THURSDAY -> "周四"
    DayOfWeek.FRIDAY -> "周五"
    DayOfWeek.SATURDAY -> "周六"
    DayOfWeek.SUNDAY -> "周日"
}

// 由管理端接管的设置 -----------------------------------------------------------------------------

@Composable
private fun PolicyPage(state: ManagementState, overview: ManagementOverview, rules: Boolean) {
    var draft by remember { mutableStateOf(overview.terminalPolicy) }
    val base = rememberSettingsBase(
        overview,
        edited = { from ->
            val saved = from.terminalPolicy
            draft.copy(revision = saved.revision, managementAppBound = saved.managementAppBound) != saved
        },
        rebase = { draft = it.terminalPolicy }
    )
    val policy = base.terminalPolicy
    val editable = overview.capabilities.terminalPolicyEdit && policy.supported && overview.terminalOnline
    val pending = state.isPending(POLICY_KEY)
    val changed = draft.copy(revision = policy.revision, managementAppBound = policy.managementAppBound) != policy
    val close = rememberPageCloser(state)
    fun submit(bound: Boolean) {
        val current = state.overview ?: return
        if (!editable || pending || !current.terminalOnline || !current.capabilities.terminalPolicyEdit) return
        if (rules && !current.terminalPolicy.managementAppBound) return
        val sent = if (bound) draft else policy
        state.track(
            ManagementOperationLabel(
                if (!bound) "解除接管" else if (policy.managementAppBound) "保存" else "绑定并接管",
                current.venueName,
                if (!bound) "管理端已解除对这些设置的接管。" else if (policy.managementAppBound) "设置已保存。" else "管理端已接管这些设置。"
            ),
            setOf(POLICY_KEY),
            close
        ) { api ->
            api.updateTerminalPolicy(
                // The revision the draft was read at (see rememberSettingsBase).
                expectedQueueId = base.queueId,
                expectedPolicyRevision = base.terminalPolicy.revision,
                managementAppBound = bound,
                allowOnlineRegistration = sent.allowOnlineRegistration,
                allowDeferOneRound = sent.allowDeferOneRound,
                allowTemporaryLeave = sent.allowTemporaryLeave,
                oneBotSyncEnabled = sent.oneBotSyncEnabled,
                reason = if (bound) "管理端接管设置" else "管理端解除对设置的接管"
            )
        }
    }
    val showGroups = policy.managementAppBound && !rules
    FullPage(
        title = if (rules) "排队规则与 QQ Bot 联动" else "由管理端接管的设置",
        subtitle = if (!policy.supported || rules) null else if (showGroups) "已接管" else "尚未接管",
        onBack = { state.back() },
        bottom = if (!policy.supported) null else ({
            if (showGroups) {
                BarButton("解除接管", secondary = true, enabled = editable && !pending, onClick = { submit(false) })
            } else {
                BarButton(
                    if (rules) "保存" else "绑定并接管",
                    enabled = editable && !pending && (!rules || (policy.managementAppBound && changed)),
                    onClick = { submit(true) }
                )
            }
        })
    ) {
        if (!policy.supported) {
            NoticeBox(null, UNSUPPORTED_TAKEOVER, NoticeTone.WARNING)
            PageNote("请先将现场终端更新到支持管理端接管的版本。")
            return@FullPage
        }
        if (showGroups) {
            RowGroup(top = 14.dp) {
                DetailRow("排队规则与 QQ Bot 联动", "") { state.open(ManagementPage.Settings("policy", "rules")) }
            }
            ManagedQueueSettings(state, overview, takeover = true)
            return@FullPage
        }
        if (rules && !policy.managementAppBound) {
            NoticeBox(null, NOT_TAKEN_OVER, NoticeTone.WARNING)
            return@FullPage
        }
        if (!overview.capabilities.terminalPolicyEdit) NoticeBox(null, "当前管理身份没有修改这项设置的权限。", NoticeTone.WARNING)
        else if (!overview.terminalOnline) NoticeBox(null, "现场终端暂时离线。", NoticeTone.WARNING)
        RowGroup(top = 14.dp) {
            SwitchRow(
                "允许线上登记",
                if (draft.allowOnlineRegistration) {
                    "允许玩家在移动设备上创建线上登记，到场后须完成签到。"
                } else {
                    "玩家仍可在移动设备上查看队列和管理已有登记，但不能创建线上登记。"
                },
                draft.allowOnlineRegistration,
                enabled = editable && !pending
            ) { draft = draft.copy(allowOnlineRegistration = it) }
            RowDivider()
            SwitchRow("允许暂缓一次", "开启后，玩家可以跳过一次游玩机会，并保留当前等待顺序。", draft.allowDeferOneRound, enabled = editable && !pending) {
                draft = draft.copy(allowDeferOneRound = it)
            }
            RowDivider()
            SwitchRow(
                "允许暂时离开",
                "开启后，玩家可以暂时离开现场。暂时离开期间，每次轮到时登记会移至队尾，直到玩家手动取消。累计轮空 3 次后，再次轮到时仍为暂时离开，登记会自动移除。",
                draft.allowTemporaryLeave,
                enabled = editable && !pending
            ) { draft = draft.copy(allowTemporaryLeave = it) }
            RowDivider()
            SwitchRow(
                "QQ Bot 联动",
                if (draft.oneBotSyncEnabled) {
                    "允许 QQ Bot 读取队列、修改玩家资料，并发送与玩家有关的通知。"
                } else {
                    "QQ Bot 无法读取队列或修改资料，也不会补发关闭期间产生的通知。"
                },
                draft.oneBotSyncEnabled,
                enabled = editable && !pending
            ) { draft = draft.copy(oneBotSyncEnabled = it) }
        }
        if (!rules) PageNote("接管后，以上设置、登记排队、营业时间、共同游玩预览和机台设置只能在管理端修改。")
    }
}

// 管理权限 ----------------------------------------------------------------------------------------

@Composable
private fun CapabilitiesPage(state: ManagementState, overview: ManagementOverview) {
    val capabilities = overview.capabilities
    fun permission(allowed: Boolean) = if (allowed) "允许" else "不可用"
    fun controlled(allowed: Boolean, needsSettings: Boolean = true) = when {
        !allowed || !overview.terminalPolicy.supported || (needsSettings && !overview.terminalSettings.supported) -> "不可用"
        !overview.terminalPolicy.managementAppBound -> "需接管"
        else -> "允许"
    }
    FullPage(title = "管理权限", onBack = { state.back() }) {
        if (overview.terminalPolicy.supported) {
            RowGroup(top = 14.dp) {
                DetailRow("由管理端接管的设置", if (overview.terminalPolicy.managementAppBound) "已接管" else "未接管") {
                    state.open(ManagementPage.Settings("policy"))
                }
            }
        }
        CapabilityGroup("排队操作", listOf(
            "查看完整队列" to permission(capabilities.queueReadAll),
            "编辑所有登记" to permission(capabilities.queueEditAll),
            "调整等待顺序" to permission(capabilities.queueReorder),
            "批量创建临时登记" to permission(capabilities.batchTemporaryRegistrations),
            "单人游玩允许后方的登记越过" to permission(capabilities.allowsPassingEdit),
            "固定组合允许后方的登记越过" to permission(capabilities.fixedPairPassingEdit)
        ))
        CapabilityGroup("登记排队", listOf(
            "开启或关闭登记排队" to controlled(capabilities.registrationControl),
            "修改营业时间" to controlled(capabilities.businessHoursEdit),
            "修改共同游玩预览" to controlled(capabilities.commonPlayPreviewEdit)
        ))
        CapabilityGroup("机台", listOf(
            "停止或恢复使用机台" to controlled(capabilities.machineStatusEdit),
            "修改机台和机台分组" to controlled(capabilities.machineConfigurationEdit),
            "修改一对机台" to controlled(capabilities.pairedMachineQueueEdit)
        ))
        CapabilityGroup("玩家资料", listOf(
            "查看私有玩家资料" to permission(capabilities.profileReadPrivate),
            "创建玩家资料" to permission(capabilities.profileCreate),
            "编辑所有玩家资料" to permission(capabilities.profileEditAll),
            "修改 QQ 号" to permission(capabilities.profileQqEdit),
            "删除玩家资料" to controlled(capabilities.profileDelete, false)
        ))
        CapabilityGroup("账户与登录", listOf(
            "修改玩家密码" to permission(capabilities.profileResetPassword),
            "在所有设备上退出登录" to permission(capabilities.playerAccountSignOut),
            "解除玩家账户绑定" to permission(capabilities.playerAccountUnbind)
        ))
        CapabilityGroup("现场终端", listOf(
            "修改由管理端接管的设置" to permission(capabilities.terminalPolicyEdit),
            "修改机厅与终端名称" to permission(capabilities.venueNamesEdit),
            "修改界面大小" to permission(capabilities.terminalSizeEdit),
            "让现场终端检查更新" to permission(capabilities.terminalUpdateCheck),
            "查看等待执行的操作" to permission(capabilities.commandQueue)
        ))
        CapabilityGroup("操作日志", listOf(
            "查看操作日志" to permission(capabilities.auditRead),
            "回溯排队状态" to permission(capabilities.queueRollback)
        ))
    }
}

@Composable
private fun CapabilityGroup(title: String, entries: List<Pair<String, String>>) {
    SectionLabel(title)
    RowGroup {
        entries.forEachIndexed { index, (label, status) ->
            if (index > 0) RowDivider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, color = PrimaryText, fontSize = QueueTextSize.Control, modifier = Modifier.weight(1f))
                Text(
                    status,
                    color = if (status == "允许") OnlineRegistrationStatusColor else TertiaryText,
                    fontSize = QueueTextSize.Control
                )
            }
        }
    }
}

// 各端版本 ----------------------------------------------------------------------------------------

@Composable
private fun VersionsPage(state: ManagementState) {
    var attempt by remember { mutableStateOf(0) }
    var expanded by remember { mutableStateOf<String?>(null) }
    val result = rememberVersionList(state, attempt)
    FullPage(title = "各端版本", onBack = { state.back() }) {
        val list = result?.getOrNull()
        when {
            result == null -> PageNote("正在读取版本信息", centred = true, top = 18.dp)
            list == null -> {
                PageNote("暂时无法读取版本信息，请稍后重试。", centred = true, top = 18.dp)
                SettingsActionRow("重新获取", centred = true) { attempt += 1 }
            }
            else -> {
                PageNote(list.caption)
                RowGroup {
                    list.rows.forEachIndexed { index, row ->
                        if (index > 0) RowDivider()
                        val open = expanded == row.key
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { expanded = if (open) null else row.key }
                                .padding(start = 14.dp, end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(row.name, color = PrimaryText, fontSize = QueueTextSize.Control, modifier = Modifier.weight(1f))
                            Text(
                                row.summary(),
                                color = if (row.tone == VersionTone.ATTENTION) WarningText else SecondaryText,
                                fontSize = QueueTextSize.Body,
                                textAlign = TextAlign.End,
                                modifier = Modifier.padding(start = 10.dp)
                            )
                            Spacer(Modifier.size(4.dp))
                            RowChevron(18.dp)
                        }
                        if (open) {
                            // The management row also says which app is installed here, as the player app does.
                            if (row.key == "management") {
                                SettingsKeyValueRow("这台手机", "${BuildConfig.VERSION_NAME}（构建 ${BuildConfig.VERSION_CODE}）")
                            }
                            row.lines.forEach { line -> SettingsKeyValueRow(line.label, line.value) }
                            row.notice?.let {
                                Text(
                                    it,
                                    color = SecondaryText,
                                    fontSize = QueueTextSize.Label,
                                    lineHeight = 16.5.sp,
                                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// 连接服务端 --------------------------------------------------------------------------------------

/**
 * 连接服务端 (mockup m_connect): the first page before anything is connected ([firstTime], no
 * 返回), or the page of 设置 → 连接. The address is completed when saved, not while typing.
 */
@Composable
internal fun ManagementConnectPage(state: ManagementState, firstTime: Boolean) {
    var endpoint by remember { mutableStateOf(state.endpoint) }
    var token by remember { mutableStateOf(state.token) }
    val corrected = correctServerAddressInput(endpoint).trimEnd('/')
    val title = "连接服务端"
    val subtitle = "输入机厅实例服务端的地址和管理令牌。"
    FullPage(
        // The first page draws its title itself, lower and centred.
        title = if (firstTime) "" else title,
        subtitle = if (firstTime) null else subtitle,
        onBack = if (firstTime) null else ({ state.back() }),
        bottom = {
            BarButton("保存并连接", enabled = endpoint.isNotBlank() && token.isNotBlank(), onClick = {
                state.saveConnection(endpoint, token)
                if (!firstTime) state.back()
            })
        }
    ) {
        if (firstTime) {
            Spacer(Modifier.height(60.dp))
            Text(
                title,
                color = PrimaryText,
                fontSize = QueueTextSize.PageTitle,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 38.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                subtitle,
                color = SecondaryText,
                fontSize = QueueTextSize.Body,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp).fillMaxWidth()
            )
        }
        SectionLabel("服务端地址")
        InputField(
            value = endpoint,
            onValueChange = { endpoint = it },
            placeholder = "https://",
            keyboardType = KeyboardType.Uri,
            autoFocus = firstTime && endpoint.isBlank()
        )
        if (endpoint.isNotBlank() && corrected != endpoint.trim()) {
            FieldHelp("点按“保存并连接”后自动补全为 $corrected。")
        }
        SectionLabel("管理令牌")
        InputField(
            value = token,
            onValueChange = { token = it },
            placeholder = "输入管理令牌",
            password = true,
            showsPasswordOnRequest = true
        )
    }
}

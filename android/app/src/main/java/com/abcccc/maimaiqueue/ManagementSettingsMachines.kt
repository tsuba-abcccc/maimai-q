package com.abcccc.maimaiqueue

import androidx.compose.foundation.background
import com.abcccc.maimaiqueue.phone.SheetTopLine
import com.abcccc.maimaiqueue.phone.SheetActions
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.AppSheet
import com.abcccc.maimaiqueue.phone.BarButton
import com.abcccc.maimaiqueue.phone.DetailRow
import com.abcccc.maimaiqueue.phone.FieldHelp
import com.abcccc.maimaiqueue.phone.FullPage
import com.abcccc.maimaiqueue.phone.Hairline
import com.abcccc.maimaiqueue.phone.InputField
import com.abcccc.maimaiqueue.phone.NoticeBox
import com.abcccc.maimaiqueue.phone.NoticeTone
import com.abcccc.maimaiqueue.phone.PageNote
import com.abcccc.maimaiqueue.phone.RadioRow
import com.abcccc.maimaiqueue.phone.RowDivider
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SectionLabel
import com.abcccc.maimaiqueue.phone.SheetNotice
import com.abcccc.maimaiqueue.phone.SheetPrimary
import com.abcccc.maimaiqueue.phone.SheetText
import com.abcccc.maimaiqueue.phone.SheetTextButton
import com.abcccc.maimaiqueue.phone.SheetTitle
import com.abcccc.maimaiqueue.phone.SwitchRow
import com.abcccc.maimaiqueue.phone.TickRow

// 设置 → 机台, 机台分组, 一对机台 of the management app (docs/plans/management-redesign-2026-12.md;
// the machine page is mockup m_machine_edit). Each page saves only its own part through
// submitSettingsPart (ManagementSettingsTab.kt); stopping and resuming a machine is its own command.

/** The itemId of the machine page that adds a machine. */
internal const val NEW_MACHINE_ITEM = "new"

/** Kept from the old settings page and the terminal. */
private const val CLOSE_REGISTRATION_FIRST =
    "关闭登记排队后才能添加、删除机台、修改游玩容量或计划游玩时间。分组、备注与机台详情仍可直接更新。"

private fun machineLetterName(machine: ManagementMachine) = "机台 ${machine.id}"

// 机台 ----------------------------------------------------------------------------------------------

@Composable
internal fun ManagementMachinesPage(state: ManagementState, overview: ManagementOverview) {
    val access = ManagementSettingsAccess(overview)
    val editable = access.can(access.capabilities.machineConfigurationEdit)
    val machines = overview.machines
    FullPage(
        title = "机台",
        subtitle = "机台编号始终从 A 开始连续排列，最多支持到 J。",
        onBack = { state.back() }
    ) {
        SettingsLockNotice(access, access.capabilities.machineConfigurationEdit)
        if (overview.registrationOpen) NoticeBox(null, CLOSE_REGISTRATION_FIRST, NoticeTone.WARNING)
        RowGroup(top = 14.dp) {
            machines.forEach { machine ->
                DetailRow(
                    machine.name,
                    if (machine.operational) "${machine.configuration.capacity} 人" else "已停止使用"
                ) { state.open(ManagementPage.Settings("machines", machine.id)) }
                RowDivider()
            }
            SettingsActionRow(
                "添加机台",
                enabled = editable && !overview.registrationOpen && machines.size < MachineId.entries.size &&
                    !state.isPending(SETTINGS_PENDING_KEY)
            ) { state.open(ManagementPage.Settings("machines", NEW_MACHINE_ITEM)) }
        }
    }
}

@Composable
internal fun ManagementMachinePage(state: ManagementState, overview: ManagementOverview, itemId: String) {
    val adding = itemId == NEW_MACHINE_ITEM
    // The machine as the page opened it: a new one is made once, with the next letter.
    val original = remember(itemId) {
        if (adding) newManagementMachine(overview) else overview.machines.firstOrNull { it.id == itemId }
    }
    if (original == null || (!adding && overview.machines.none {
            it.id == original.id && it.stableId == original.stableId
        })) {
        FullPage(title = "", onBack = { state.back() }) { PageNote("这台机台已不在当前配置中。", centred = true, top = 80.dp) }
        return
    }
    val live = overview.machines.firstOrNull { it.id == original.id }.takeUnless { adding }
    val access = ManagementSettingsAccess(overview)
    val editable = access.can(access.capabilities.machineConfigurationEdit)
    val behaviourEditable = editable && !overview.registrationOpen
    val pending = state.isPending(SETTINGS_PENDING_KEY)
    var configuration by remember(itemId) { mutableStateOf(original.configuration) }
    fun savedIn(from: ManagementOverview) =
        if (adding) null else from.machines.firstOrNull { it.id == original.id }?.configuration
    val base = rememberSettingsBase(
        overview,
        edited = { from -> adding || configuration.copy(remark = configuration.remark.trim()) != savedIn(from) },
        rebase = { latest -> savedIn(latest)?.let { configuration = it } }
    )
    var sheet by remember { mutableStateOf<MachineSheet?>(null) }
    val close = rememberPageCloser(state)
    val name = machineLetterName(original)
    val changed = adding ||
        configuration.copy(remark = configuration.remark.trim()) != (savedIn(base) ?: original.configuration)

    FullPage(
        title = if (adding) "添加机台" else name,
        subtitle = "关闭登记排队后才能修改游玩容量和计划游玩时间。".takeIf { overview.registrationOpen },
        onBack = { state.back() },
        bottom = {
            BarButton(
                "保存",
                enabled = editable && !pending && changed && configuration.remark.isNotBlank() &&
                    (!adding || !overview.registrationOpen),
                onClick = {
                    val saved = configuration.copy(remark = configuration.remark.trim())
                    state.submitSettingsPart(
                        ManagementOperationLabel(
                            if (adding) "添加机台" else "修改机台",
                            name,
                            if (adding) "已添加${name}。" else "${name}的设置已更新。"
                        ),
                        reason = if (adding) "管理端添加机台" else "管理端修改机台",
                        keys = setOf(original.id),
                        onDone = close,
                        basedOn = base
                    ) { draft ->
                        val machines = if (draft.machines.any { it.id == original.id }) {
                            draft.machines.map { if (it.id == original.id) it.copy(configuration = saved) else it }
                        } else {
                            draft.machines + original.copy(
                                groupId = draft.defaultMachineGroupId,
                                configuration = saved
                            )
                        }
                        draft.copy(machines = machines)
                    }
                }
            )
        }
    ) {
        SettingsLockNotice(access, access.capabilities.machineConfigurationEdit)
        SectionLabel("机台备注")
        InputField(
            value = configuration.remark,
            onValueChange = { configuration = configuration.copy(remark = limitMachineRemarkLength(it)) },
            placeholder = name,
            enabled = editable,
            error = configuration.remark.isBlank()
        )
        SectionLabel("游玩容量")
        CapacityCells(configuration.capacity, enabled = behaviourEditable) { capacity ->
            configuration = configuration.copy(capacity = capacity)
        }
        if (configuration.capacity == 1) {
            FieldHelp("这台机台仅能容纳一人游玩，登记会统一使用“单人游玩”。玩家资料中的默认游玩偏好不会改变。")
        }
        // A pair needs the same capacity on both machines; saving a different one ends the pair.
        brokenPairPartner(overview, original, configuration.capacity)?.let { partner ->
            FieldHelp("保存后将取消${name}与${machineLetterName(partner)}这一对机台：两台机台的游玩容量不同，不能设为一对机台。", error = true)
        }

        SectionLabel("游戏")
        RowGroup {
            DetailRow("游戏类型", gameTypeValue(configuration)) { if (editable) sheet = MachineSheet.GAME_TYPE }
            if (configuration.gameType.supportsServerConfiguration) {
                RowDivider()
                DetailRow("游戏服务器", serverValue(configuration)) { if (editable) sheet = MachineSheet.SERVER }
            }
            RowDivider()
            DetailRow("游戏版本", managementGameVersionValue(configuration)) { if (editable) sheet = MachineSheet.VERSION }
        }

        SectionLabel("计划游玩时间")
        RowGroup {
            MinutesRow("单人游玩", configuration.soloRoundMinutes, behaviourEditable) {
                configuration = configuration.copy(soloRoundMinutes = it)
            }
            if (configuration.capacity == 2) {
                RowDivider()
                MinutesRow("两人共同游玩", configuration.sharedRoundMinutes, behaviourEditable) {
                    configuration = configuration.copy(sharedRoundMinutes = it)
                }
            }
        }

        if (live != null) {
            val statusEditable = access.can(access.capabilities.machineStatusEdit) && !state.isPending(live.id)
            SectionLabel("使用状态")
            RowGroup {
                if (live.operational) {
                    SettingsActionRow("停止使用", enabled = statusEditable, danger = true) { sheet = MachineSheet.STOP }
                } else {
                    SettingsKeyValueRow("停止原因", stopReasonText(live.stopReason, live.stopReasonDetail), MachineStoppedColor)
                    RowDivider()
                    SettingsActionRow("恢复正常使用", enabled = statusEditable) { sheet = MachineSheet.RESUME }
                }
            }
            if (overview.machines.size > 1) {
                val deleteReason = when {
                    overview.registrationOpen -> CLOSE_REGISTRATION_FIRST
                    live.registrationCount > 0 -> "请先移除这台机台的登记。"
                    !live.operational -> "请先恢复正常使用这台机台，再删除。"
                    else -> null
                }
                RowGroup(top = 18.dp) {
                    SettingsActionRow("删除机台", enabled = editable && !pending && deleteReason == null, danger = true, centred = true) {
                        sheet = MachineSheet.DELETE
                    }
                }
                if (editable && deleteReason != null) FieldHelp(deleteReason)
            }
        }
    }

    when (sheet) {
        MachineSheet.GAME_TYPE -> AppSheet(onDismiss = { sheet = null }) {
            SheetTitle("游戏类型")
            SheetTopLine()
            RowGroup(top = 14.dp) {
                MachineGameType.entries.forEachIndexed { index, type ->
                    if (index > 0) RowDivider(48.dp)
                    RadioRow(configuration.gameType == type, machineGameTypeLabel(type), null) {
                        // As the terminal: a game type without servers clears the server.
                        configuration = configuration.copy(
                            gameType = type,
                            server = configuration.server.takeIf { type.supportsServerConfiguration }
                                ?: MachineServer.HIDDEN,
                            customServer = configuration.customServer.takeIf {
                                type.supportsServerConfiguration
                            }.orEmpty()
                        )
                    }
                }
            }
            if (configuration.gameType == MachineGameType.OTHER) {
                SectionLabel("自定义游戏类型")
                InputField(
                    value = configuration.customGameType,
                    onValueChange = { configuration = configuration.copy(customGameType = limitSettingsCodePoints(it, MAX_MACHINE_TYPE_CHARACTERS)) },
                    placeholder = "其他"
                )
            }
            Spacer(Modifier.height(8.dp))
            SheetTextButton("关闭") { sheet = null }
        }
        MachineSheet.SERVER -> AppSheet(onDismiss = { sheet = null }) {
            SheetTitle("游戏服务器")
            SheetTopLine()
            RowGroup(top = 14.dp) {
                MachineServer.entries.forEachIndexed { index, server ->
                    if (index > 0) RowDivider(48.dp)
                    RadioRow(configuration.server == server, machineServerLabel(server), null) {
                        configuration = configuration.copy(server = server)
                    }
                }
            }
            if (configuration.server == MachineServer.OTHER) {
                SectionLabel("自定义游戏服务器")
                InputField(
                    value = configuration.customServer,
                    onValueChange = { configuration = configuration.copy(customServer = limitSettingsCodePoints(it, MAX_MACHINE_SERVER_CHARACTERS)) },
                    placeholder = "其他"
                )
            }
            Spacer(Modifier.height(8.dp))
            SheetTextButton("关闭") { sheet = null }
        }
        MachineSheet.VERSION -> AppSheet(onDismiss = { sheet = null }) {
            SheetTitle("游戏版本")
            SheetTopLine()
            InputField(
                value = configuration.gameVersion,
                onValueChange = {
                    val version = limitSettingsCodePoints(it, MAX_GAME_VERSION_CHARACTERS)
                    configuration = configuration.copy(gameVersion = version, showGameVersion = configuration.showGameVersion && version.isNotBlank())
                },
                placeholder = "未填写"
            )
            RowGroup(top = 14.dp) {
                SwitchRow(
                    "在机台详情中显示游戏版本",
                    if (configuration.gameVersion.isBlank()) "填写游戏版本后可以开启显示。" else "关闭后，仍保留填写的版本，不会向玩家显示。",
                    configuration.showGameVersion,
                    enabled = configuration.gameVersion.isNotBlank()
                ) { configuration = configuration.copy(showGameVersion = it) }
            }
            Spacer(Modifier.height(8.dp))
            SheetTextButton("关闭") { sheet = null }
        }
        MachineSheet.STOP -> if (live != null) StopMachineSheet(state, live) { sheet = null }
        MachineSheet.RESUME -> if (live != null) AppSheet(onDismiss = { sheet = null }) {
            SheetTitle("恢复正常使用 ${live.name}？")
            SheetText("恢复后，现场终端会保留这台机台的排队登记。该机台的游玩计时和待签到计时会从头开始。")
            SheetActions(
                confirmText = "确认",
                onConfirm = {
                sheet = null
                state.sendMachineStatus(live, operational = true, reason = null, detail = null)
            },
                onCancel = { sheet = null }
            )
        }
        MachineSheet.DELETE -> if (live != null && overview.machines.size > 1 && editable &&
            !overview.registrationOpen && live.operational && live.registrationCount == 0 && !pending
        ) AppSheet(onDismiss = { sheet = null }) {
            SheetTitle("删除 ${live.name}？")
            SheetText(buildString {
                if (overview.machines.any { it.id > live.id }) {
                    append("后续机台的编号将依次前移，机台详情、分组和运行状态保持不变。")
                } else {
                    append("这台机台将从当前配置中移除。")
                }
                if (overview.terminalSettings.pairedMachineQueue?.pairs?.any {
                        it.first == live.stableId || it.second == live.stableId
                    } == true) append("这台机台的配对将解除。")
            })
            SheetActions(
                confirmText = "删除机台",
                onConfirm = {
                    sheet = null
                    state.submitSettingsPart(
                        ManagementOperationLabel("删除机台", name, "已删除${name}。"),
                        reason = "管理端删除机台",
                        keys = setOf(live.id),
                        onDone = close,
                        basedOn = overview
                    ) { draft -> draft.copy(machines = overview.machines.withoutMachine(live)) }
                },
                onCancel = { sheet = null },
                danger = true
            )
        }
        null -> Unit
    }
}

private enum class MachineSheet { GAME_TYPE, SERVER, VERSION, STOP, RESUME, DELETE }

/** The old page's 添加机台: the next letter, its default configuration, a new stable id. */
private fun newManagementMachine(overview: ManagementOverview): ManagementMachine? {
    val next = MachineId.entries.getOrNull(overview.machines.size) ?: return null
    val configuration = DEFAULT_MACHINE_CONFIGURATIONS.getValue(next)
    val settings = overview.terminalSettings
    return ManagementMachine(
        id = next.name,
        name = "${configuration.remark}·机台 ${next.name}",
        stableId = newMachineInternalId(),
        groupId = settings.defaultMachineGroupId.takeIf { id -> settings.machineGroups.any { it.id == id } }
            ?: settings.machineGroups.firstOrNull()?.id
            ?: DEFAULT_MACHINE_GROUP_ID,
        capacity = configuration.capacity,
        operational = true,
        stopReason = null,
        stopReasonDetail = null,
        configuration = configuration,
        registrationCount = 0,
        playingStartedAtMillis = null,
        playing = emptyList(),
        waitingPositions = emptyList()
    )
}

/** The machine this one is paired with, when [capacity] would end the pair. */
private fun brokenPairPartner(overview: ManagementOverview, machine: ManagementMachine, capacity: Int): ManagementMachine? {
    val paired = overview.terminalSettings.pairedMachineQueue ?: return null
    val stableId = machine.stableId ?: return null
    val pair = validMachinePairs(paired.pairs, overview.machines).firstOrNull { stableId == it.first || stableId == it.second } ?: return null
    val partnerId = if (pair.first == stableId) pair.second else pair.first
    val partner = overview.machines.firstOrNull { it.stableId == partnerId } ?: return null
    return partner.takeIf { it.configuration.capacity != capacity }
}

private fun gameTypeValue(configuration: MachineConfiguration): String =
    if (configuration.gameType == MachineGameType.OTHER) {
        configuration.customGameType.trim().ifEmpty { machineGameTypeLabel(MachineGameType.OTHER) }
    } else {
        machineGameTypeLabel(configuration.gameType)
    }

private fun serverValue(configuration: MachineConfiguration): String =
    if (configuration.server == MachineServer.OTHER) {
        configuration.customServer.trim().ifEmpty { machineServerLabel(MachineServer.OTHER) }
    } else {
        machineServerLabel(configuration.server)
    }

/**
 * The row 游戏版本. The terminal uploads a version only while it is shown (game_version is null
 * otherwise, QueueCloudSync), so with 显示 off a version the terminal keeps cannot be told from
 * none: the row says 不显示, the terminal's word for it (its settings comparison writes
 * “PRiSM（不显示）”), rather than 未填写. A version typed on this page is named with it.
 */
internal fun managementGameVersionValue(configuration: MachineConfiguration): String {
    val version = configuration.gameVersion.trim()
    return when {
        configuration.showGameVersion -> version.ifEmpty { "未填写" }
        version.isEmpty() -> "不显示"
        else -> "$version·不显示"
    }
}

private fun limitSettingsCodePoints(value: String, maximum: Int): String {
    if (value.codePointCount(0, value.length) <= maximum) return value
    return value.substring(0, value.offsetByCodePoints(0, maximum))
}

/** 游玩容量 as the mockup's segmented cells: the chosen one blue on light blue, with a tick. */
@Composable
private fun CapacityCells(selected: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.padding(top = 10.dp).fillMaxWidth().height(56.dp).clip(shape).background(CardBackground)
            .border(1.dp, Separator, shape)
            .then(if (enabled) Modifier else Modifier.alpha(.55f))
    ) {
        listOf(1, 2).forEachIndexed { index, capacity ->
            if (index > 0) Box(Modifier.padding(vertical = 12.dp).width(1.dp).fillMaxHeight().background(Hairline))
            val on = capacity == selected
            Row(
                Modifier.weight(1f).fillMaxHeight().background(if (on) SoftBlue else CardBackground)
                    .clickable(enabled = enabled && !on) { onSelect(capacity) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (on) {
                    Icon(TickIcon, contentDescription = null, tint = SystemBlue, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    "$capacity 人",
                    color = if (on) SystemBlue else PrimaryText,
                    fontSize = QueueTextSize.Control,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

/** A planned round on one row: the name, then − N 分钟 +. */
@Composable
private fun MinutesRow(label: String, minutes: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = PrimaryText, fontSize = QueueTextSize.Control, modifier = Modifier.weight(1f))
        StepButton("−", enabled && minutes > MIN_PLANNED_ROUND_MINUTES) { onChange(minutes - 1) }
        Text(
            "$minutes 分钟",
            color = if (enabled) PrimaryText else TertiaryText,
            fontSize = QueueTextSize.Control,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        StepButton("+", enabled && minutes < MAX_PLANNED_ROUND_MINUTES) { onChange(minutes + 1) }
    }
}

@Composable
private fun StepButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(30.dp).clip(CircleShape).border(1.dp, if (enabled) Separator else Hairline, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(text, color = if (enabled) SystemBlue else TertiaryText, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        }
    }
}

private val STOP_REASONS = listOf(
    "NOT_POWERED_ON" to "机台未开机",
    "NETWORK_DISCONNECTED" to "机台断网",
    "MAINTENANCE" to "机台维护",
    "OTHER" to "其他原因"
)

private fun stopReasonText(reason: String?, detail: String?): String = when (reason) {
    null -> "原因未记录"
    "OTHER" -> detail?.takeIf { it.isNotBlank() } ?: "其他原因"
    else -> STOP_REASONS.firstOrNull { it.first == reason }?.second ?: reason
}

@Composable
private fun StopMachineSheet(state: ManagementState, machine: ManagementMachine, onDismiss: () -> Unit) {
    AppSheet(onDismiss = onDismiss) {
        ManagementStopMachineForm(machine, onCancel = onDismiss) { reason, detail ->
            onDismiss()
            state.sendMachineStatus(machine, operational = false, reason = reason, detail = detail)
        }
    }
}

private fun ManagementState.sendMachineStatus(machine: ManagementMachine, operational: Boolean, reason: String?, detail: String?) {
    val current = overview ?: return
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

// 机台分组 ------------------------------------------------------------------------------------------

@Composable
internal fun ManagementGroupsPage(state: ManagementState, overview: ManagementOverview) {
    val access = ManagementSettingsAccess(overview)
    val editable = access.can(access.capabilities.machineConfigurationEdit)
    val pending = state.isPending(SETTINGS_PENDING_KEY)
    fun groupsIn(from: ManagementOverview) = from.terminalSettings.machineGroups
        .ifEmpty { listOf(MachineGroupConfiguration(DEFAULT_MACHINE_GROUP_ID, DEFAULT_MACHINE_GROUP_NAME)) }
    var groups by remember { mutableStateOf(groupsIn(overview)) }
    var defaultGroupId by remember { mutableStateOf(overview.terminalSettings.defaultMachineGroupId) }
    var assignment by remember { mutableStateOf(overview.machines.associate { it.id to it.groupId }) }
    val base = rememberSettingsBase(
        overview,
        edited = { from ->
            groups != groupsIn(from) || defaultGroupId != from.terminalSettings.defaultMachineGroupId ||
                from.machines.any { (assignment[it.id] ?: it.groupId) != it.groupId }
        },
        rebase = { latest ->
            groups = groupsIn(latest)
            defaultGroupId = latest.terminalSettings.defaultMachineGroupId
            assignment = latest.machines.associate { it.id to it.groupId }
        }
    )
    val settings = base.terminalSettings
    val machines = base.machines
    var choosingFor by remember { mutableStateOf<ManagementMachine?>(null) }
    val close = rememberPageCloser(state)
    fun groupOf(machine: ManagementMachine) = assignment[machine.id] ?: machine.groupId
    val usedGroups = machines.mapTo(mutableSetOf(), ::groupOf)
    val changed = groups != settings.machineGroups || defaultGroupId != settings.defaultMachineGroupId ||
        machines.any { groupOf(it) != it.groupId }

    FullPage(
        title = "机台分组",
        subtitle = "分组只改变首页的分页显示，不改变各机台的独立队列。每台机台属于一个分组；只有一个分组时，首页不显示分组栏。",
        onBack = { state.back() },
        bottom = {
            BarButton("保存", enabled = editable && !pending && changed && groups.all { it.name.isNotBlank() }, onClick = {
                val sentGroups = groups
                val sentDefault = defaultGroupId
                val sentAssignment = assignment
                state.submitSettingsPart(
                    ManagementOperationLabel("保存机台分组", overview.venueName, "机台分组已更新。"),
                    reason = "管理端更新机台分组",
                    onDone = close,
                    basedOn = base
                ) { draft ->
                    draft.copy(
                        machineGroups = sentGroups,
                        defaultMachineGroupId = sentDefault,
                        machines = draft.machines.map { machine -> machine.copy(groupId = sentAssignment[machine.id] ?: machine.groupId) }
                    )
                }
            })
        }
    ) {
        SettingsLockNotice(access, access.capabilities.machineConfigurationEdit)
        groups.forEachIndexed { index, group ->
            val deletable = groups.size > 1 && group.id !in usedGroups
            SectionLabel(
                "分组 ${index + 1}",
                action = if (editable && deletable) "删除" else null,
                onAction = {
                    groups = groups.filterNot { it.id == group.id }
                    if (defaultGroupId == group.id) defaultGroupId = groups.first().id
                }
            )
            InputField(
                value = group.name,
                onValueChange = { value ->
                    groups = groups.map { if (it.id == group.id) it.copy(name = limitMachineGroupNameLength(value)) else it }
                },
                placeholder = "分组 ${index + 1}",
                enabled = editable,
                error = group.name.isBlank()
            )
            if (group.id !in usedGroups) FieldHelp("这个分组还没有机台。")
        }
        RowGroup(top = 14.dp) {
            SettingsActionRow("创建分组", enabled = editable && groups.size < machines.size.coerceAtLeast(1)) {
                groups = groups + MachineGroupConfiguration(newMachineInternalId(), "分组 ${groups.size + 1}")
            }
        }
        if (editable && groups.size >= machines.size.coerceAtLeast(1)) FieldHelp("分组数量不能超过机台数量。")
        // With one group every machine is in it and it is the one shown first.
        if (groups.size > 1) {
            SectionLabel("机台所属的分组")
            RowGroup {
                machines.forEachIndexed { index, machine ->
                    if (index > 0) RowDivider()
                    DetailRow(machine.name, groups.firstOrNull { it.id == groupOf(machine) }?.name.orEmpty()) {
                        if (editable) choosingFor = machine
                    }
                }
            }
            pairsAcrossGroups(overview, ::groupOf).forEach { (first, second) ->
                NoticeBox(
                    null,
                    "机台 ${first.id} 和机台 ${second.id} 是一对机台，但分在不同分组。玩家在一个分组的页面上看不到另一机台的队列，建议放在同一分组。",
                    NoticeTone.ABSENCE
                )
            }
            val shownFirst = groups.filter { it.id in usedGroups }
            if (shownFirst.size > 1) {
                SectionLabel("默认显示的分组")
                RowGroup {
                    shownFirst.forEachIndexed { index, group ->
                        if (index > 0) RowDivider(48.dp)
                        RadioRow(defaultGroupId == group.id, group.name.ifBlank { "分组 ${groups.indexOf(group) + 1}" }, null, enabled = editable) {
                            defaultGroupId = group.id
                        }
                    }
                }
                FieldHelp("应用启动或 30 秒无操作后，首页回到默认显示的分组。")
            }
        }
    }

    choosingFor?.let { machine ->
        AppSheet(onDismiss = { choosingFor = null }) {
            SheetTitle(machine.name)
            SheetTopLine()
            RowGroup(top = 14.dp) {
                groups.forEachIndexed { index, group ->
                    if (index > 0) RowDivider(48.dp)
                    RadioRow(groupOf(machine) == group.id, group.name.ifBlank { "分组 ${index + 1}" }, null) {
                        assignment = assignment + (machine.id to group.id)
                        choosingFor = null
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            SheetTextButton("取消") { choosingFor = null }
        }
    }
}

private fun pairsAcrossGroups(
    overview: ManagementOverview,
    groupOf: (ManagementMachine) -> String
): List<Pair<ManagementMachine, ManagementMachine>> {
    val paired = overview.terminalSettings.pairedMachineQueue?.takeIf { it.enabled } ?: return emptyList()
    val byStableId = overview.machines.mapNotNull { machine -> machine.stableId?.let { it to machine } }.toMap()
    return validMachinePairs(paired.pairs, overview.machines).mapNotNull { (first, second) ->
        val a = byStableId[first] ?: return@mapNotNull null
        val b = byStableId[second] ?: return@mapNotNull null
        (a to b).takeIf { groupOf(a) != groupOf(b) }
    }
}

// 一对机台 ------------------------------------------------------------------------------------------

@Composable
internal fun ManagementPairsPage(state: ManagementState, overview: ManagementOverview) {
    val saved = overview.terminalSettings.pairedMachineQueue
    if (saved == null) {
        // The terminal does not report the setting (the row is hidden then).
        FullPage(title = "一对机台", onBack = { state.back() }) { NoticeBox(null, "当前终端版本不支持这项设置。", NoticeTone.WARNING) }
        return
    }
    val access = ManagementSettingsAccess(overview)
    val editable = access.can(access.capabilities.pairedMachineQueueEdit)
    val pending = state.isPending(SETTINGS_PENDING_KEY)
    fun validSavedIn(from: ManagementOverview) = from.terminalSettings.pairedMachineQueue
        ?.let { it.copy(pairs = validMachinePairs(it.pairs, from.machines)) }
    var draft by remember { mutableStateOf(validSavedIn(overview) ?: saved) }
    val base = rememberSettingsBase(
        overview,
        edited = { from -> draft != validSavedIn(from) },
        rebase = { latest -> validSavedIn(latest)?.let { draft = it } }
    )
    val machines = base.machines
    val validSaved = validSavedIn(base) ?: saved
    var adding by remember { mutableStateOf(false) }
    val close = rememberPageCloser(state)
    val byStableId = machines.mapNotNull { machine -> machine.stableId?.let { it to machine } }.toMap()
    val paired = draft.pairs.flatMapTo(mutableSetOf()) { listOf(it.first, it.second) }
    val available = machines.filter { it.stableId != null && it.stableId !in paired }

    FullPage(
        title = "一对机台",
        onBack = { state.back() },
        bottom = {
            BarButton("保存", enabled = editable && !pending && draft != validSaved, onClick = {
                val sent = draft
                state.submitSettingsPart(
                    ManagementOperationLabel("保存一对机台", overview.venueName, "一对机台的设置已更新。"),
                    reason = "管理端更新一对机台",
                    onDone = close,
                    basedOn = base
                ) { it.copy(pairedMachineQueue = sent) }
            })
        }
    ) {
        SettingsLockNotice(access, access.capabilities.pairedMachineQueueEdit)
        RowGroup(top = 14.dp) {
            SwitchRow(
                "允许系统在一对机台之间安排登记",
                "开启后，玩家可以允许系统在一对机台之间安排自己的登记。",
                draft.enabled,
                enabled = editable
            ) { draft = draft.copy(enabled = it) }
        }
        RowGroup(top = 14.dp) {
            if (draft.pairs.isEmpty()) {
                SettingsKeyValueRow("尚未添加一对机台。", "")
                RowDivider()
            }
            draft.pairs.forEach { pair ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${byStableId[pair.first]?.name.orEmpty()} 与 ${byStableId[pair.second]?.name.orEmpty()}",
                        color = PrimaryText,
                        fontSize = QueueTextSize.Control,
                        modifier = Modifier.weight(1f)
                    )
                    if (editable) {
                        Box(
                            Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
                                .clickable { draft = draft.copy(pairs = draft.pairs - pair) }.padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("移除", color = SystemBlue, fontSize = QueueTextSize.Control) }
                    }
                }
                RowDivider()
            }
            SettingsActionRow("添加一对机台", enabled = editable && available.size >= 2) { adding = true }
        }
        if (editable && available.size < 2) FieldHelp("当前没有两台尚未设为一对的机台。")
    }

    if (adding) {
        AddPairSheet(available, onDismiss = { adding = false }) { first, second ->
            adding = false
            // Adding a pair is the reason to have the setting on.
            draft = draft.copy(enabled = true, pairs = draft.pairs + (first to second))
        }
    }
}

@Composable
private fun AddPairSheet(machines: List<ManagementMachine>, onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    // Chosen by stable ID: a refresh brings new machine objects (with new queues) every 30 seconds.
    var selectedIds by remember { mutableStateOf(emptyList<String>()) }
    val selected = selectedIds.mapNotNull { id -> machines.firstOrNull { it.stableId == id } }
    // A different game type or server needs a second, explicit confirmation.
    var confirmingDifference by remember { mutableStateOf(false) }
    val capacitiesDiffer = selected.size == 2 && selected[0].configuration.capacity != selected[1].configuration.capacity
    val kindsDiffer = selected.size == 2 &&
        pairedMachineKindLabel(selected[0].configuration) != pairedMachineKindLabel(selected[1].configuration)
    fun add() {
        val first = selected.getOrNull(0)?.stableId
        val second = selected.getOrNull(1)?.stableId
        if (first != null && second != null) onAdd(first, second)
    }
    AppSheet(onDismiss = onDismiss) {
        if (confirmingDifference && selected.size == 2) {
            SheetTitle("将 ${selected[0].name} 与 ${selected[1].name} 设为一对机台？")
            SheetText(
                "两台机台的游戏类型或游戏服务器不同：${selected[0].name} 为 ${pairedMachineKindLabel(selected[0].configuration)}，" +
                    "${selected[1].name} 为 ${pairedMachineKindLabel(selected[1].configuration)}。确认后，登记可能自动转至另一机台。" +
                    "请仅在玩家可以在两台机台游玩时继续。"
            )
            SheetActions(
                confirmText = "仍然添加",
                onConfirm = ::add,
                onCancel = onDismiss
            )
            return@AppSheet
        }
        SheetTitle("添加一对机台")
        SheetText("选择两台游玩容量相同的机台。一台机台只能属于一对。")
        SheetTopLine()
        RowGroup(top = 14.dp) {
            machines.forEachIndexed { index, machine ->
                if (index > 0) RowDivider(48.dp)
                val id = machine.stableId ?: return@forEachIndexed
                val on = id in selectedIds
                TickRow(
                    on,
                    machine.name,
                    "${pairedMachineKindLabel(machine.configuration)}·${machine.configuration.capacity} 人",
                    named = true
                ) {
                    selectedIds = when {
                        on -> selectedIds - id
                        selectedIds.size < 2 -> selectedIds + id
                        else -> listOf(selectedIds[1], id)
                    }
                }
            }
        }
        if (capacitiesDiffer) SheetNotice("两台机台的游玩容量不同，不能设为一对机台。", danger = true)
        SheetActions(
            confirmText = "添加",
            onConfirm = {
            if (kindsDiffer) confirmingDifference = true else add()
        },
            onCancel = onDismiss,
            enabled = selected.size == 2 && selected[0].stableId != selected[1].stableId && !capacitiesDiffer
        )
    }
}

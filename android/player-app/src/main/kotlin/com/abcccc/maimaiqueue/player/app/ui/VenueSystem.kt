package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.player.ComponentVersion
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.player.ServerVersions
import com.abcccc.maimaiqueue.player.VersionComponent
import com.abcccc.maimaiqueue.player.app.BuildConfig
import com.abcccc.maimaiqueue.player.app.data.VenueScreenData
import com.abcccc.maimaiqueue.player.app.storage.SavedVenue
import com.abcccc.maimaiqueue.player.app.storage.matchesDirectoryEntry
import com.abcccc.maimaiqueue.player.app.storage.sharesSessionWithAnother
import com.abcccc.maimaiqueue.player.app.storage.SecureTokens
import com.abcccc.maimaiqueue.player.app.storage.venueAfterRemoval

// 机厅与系统 (design Q6, mockup Q6), drawn with Miuix's own sections and rows: the current venue
// as the website's dialog lists it, the saved venues (switching, adding), and 版本信息 with the
// website's labels and lines (QueueStatusPanel.vue, clientVersionRows), plus the app's own
// version on the 移动端 row.

/** What the page has read. */
class VenueSystemState {
    // null means there is no verified directory. Keep saved venues usable offline.
    var available by mutableStateOf<List<SavedVenue>?>(null)
    var versions by mutableStateOf<ServerVersions?>(null)
    var loading by mutableStateOf(false)
    var error by mutableStateOf(false)
    /** The version component whose lines are shown in the bottom sheet. */
    var selectedVersion by mutableStateOf<String?>(null)
}

/** The website's VERSION_STATUS_LABELS. */
private fun versionStatusLabel(status: String): String = when (status) {
    "LATEST" -> "已是最新版本"
    "UPDATE_AVAILABLE" -> "有新版本"
    "PROJECT_UPDATE" -> "项目已发布新版本"
    "AHEAD" -> "高于公开版本"
    "UNAVAILABLE" -> "暂时不可用"
    else -> "暂时无法确认"
}

/** The website's versionText: “1.1.0（构建 3）”. */
private fun versionText(version: ComponentVersion?): String? {
    val text = version?.version?.trim()?.takeIf(String::isNotEmpty) ?: return null
    return version.build?.takeIf { it > 0 }?.let { "$text（构建 $it）" } ?: text
}

/**
 * The row's value, as the terminal's 各端版本: the current version, followed by its status where
 * that is not 已是最新版本; the status alone for a part that is not available.
 */
private fun versionSummary(component: VersionComponent): String {
    val status = versionStatusLabel(component.status)
    if (!component.available) return status
    val current = versionText(component.current) ?: if (component.key == "terminal") "尚未上报" else "未知"
    return if (component.status == "LATEST") current else "$current·$status"
}

@Composable
fun VenueSystemScreen(
    state: VenueSystemState,
    data: VenueScreenData,
    venues: List<SavedVenue>,
    current: SavedVenue?,
    onBack: () -> Unit,
    onSwitch: (SavedVenue) -> Unit,
    loginKind: (SavedVenue) -> String?,
    onRemove: (SavedVenue) -> Unit,
    onAdd: () -> Unit,
    onRetry: () -> Unit
) {
    val directory = state.available
    val others = directory.orEmpty().filter { entry -> venues.none { it.matchesDirectoryEntry(entry) } }
    var removing by remember(current, venues) { mutableStateOf(false) }
    FullPage(title = "当前机厅", onBack = onBack) {
        val snapshot = data.snapshot
        val fields = snapshot?.fields
        FormTitle("机厅信息")
        FormCard {
            val venueName = fields?.venue?.name?.takeIf(String::isNotEmpty)
                ?: current?.name?.takeIf(String::isNotEmpty) ?: "未命名机厅"
            val venueCode = fields?.venue?.code?.takeIf(String::isNotEmpty)
                ?: current?.code?.takeIf(String::isNotEmpty) ?: "尚未分配"
            val venueCity = fields?.venue?.city?.takeIf(String::isNotEmpty)
                ?: current?.city?.takeIf(String::isNotEmpty)
            val venueDescription = fields?.venue?.description?.takeIf(String::isNotEmpty)
                ?: current?.description?.takeIf(String::isNotEmpty)
            FormInfoRow("机厅名称", venueName)
            venueCity?.let { FormInfoRow("城市", it) }
            venueDescription?.let { FormInfoRow("机厅简介", it) }
            FormInfoRow("机厅 ID", venueCode)
            FormInfoRow("现场终端名称", data.terminalName ?: "尚未上报")
            val pageState = snapshot?.let { QueueSnapshot.pageState(it, System.currentTimeMillis(), loading = false, loadError = data.loadError) }
            FormInfoRow(
                "终端状态",
                QueueSnapshot.terminalStatusLabel(snapshot != null, pageState?.snapshotStale == true, fields?.terminalReportsOffline == true)
            )
        }
        FormTitle("已保存的机厅")
        FormCard {
            venues.forEach { venue ->
                val active = directory?.find(venue::matchesDirectoryEntry)
                if (directory != null && venue.origin == current?.origin && active == null) {
                    ListRow(title = venue.label, summary = venue.summary, value = "暂时不可用", greyed = true)
                } else {
                    VenueChoiceRow(active ?: venue, here = venue.queueKey == current?.queueKey, onSwitch = onSwitch)
                }
            }
            ListRow(title = "添加机厅", arrow = true, onClick = onAdd)
            if (venues.isNotEmpty()) ListRow(title = "移除机厅", arrow = true, onClick = { removing = true })
        }
        if (others.isNotEmpty()) {
            FormTitle("其他机厅")
            FormCard {
                others.forEach { venue -> VenueChoiceRow(venue, here = false, onSwitch = onSwitch) }
            }
        }
        if (removing) {
            RemoveVenueSheet(venues, current, loginKind, onDismiss = { removing = false }) { venue ->
                removing = false
                onRemove(venue)
            }
        }
        FormTitle("版本信息")
        val versions = state.versions
        val components = versions?.components.orEmpty().filter { it.name.isNotEmpty() }
        when {
            // A heading has its card under it, while reading and after a failure too.
            state.loading && versions == null -> StateCard("正在读取版本信息")
            versions == null -> StateCard("暂时无法读取版本信息，请稍后重试。", failed = true, onRetry = onRetry)
            else -> {
                FormCard {
                    components.forEach { component ->
                        VersionComponentRow(
                            component = component,
                            onClick = { state.selectedVersion = component.key },
                        )
                    }
                }
                // A note about the card stands under it.
                if (state.error) FormHelp("更新失败，以上为上次读取的结果。", error = true)
            }
        }
        // One part's versions, in the app's own sheet: its name as the title, the rows in one card
        // (one group needs no heading), what there is to say about them under the card.
        components.firstOrNull { it.key == state.selectedVersion }?.let { component ->
            AppSheet(onDismiss = { state.selectedVersion = null }) {
                SheetTitle(component.name)
                SheetTopLine()
                FormCard { versionLines(component).forEach { (label, value) -> FormInfoRow(label, value) } }
                component.notice?.let { FormHelp(it) }
            }
        }
    }
}

/** The website's lines of a version component; 移动端 also says which app is installed here. */
private fun versionLines(component: VersionComponent): List<Pair<String, String>> = buildList {
    if (component.key == "mobile") add("这台手机" to "${BuildConfig.VERSION_NAME}（构建 ${BuildConfig.VERSION_CODE}）")
    if (component.available) {
        val currentText = versionText(component.current)
        add("当前版本" to (currentText ?: if (component.key == "terminal") "尚未上报" else "未知"))
        val offered = if (component.key == "terminal") versionText(component.offered) else null
        if (offered != null && offered != currentText) add("可安装版本" to offered)
        versionText(component.published)?.let { add("项目最新版本" to it) }
    }
}

private val SavedVenue.host get() = origin.substringAfter("://")
private val SavedVenue.label get() = name.ifEmpty { if (key != null) "未命名机厅" else host }
private val SavedVenue.summary get() = code.takeIf(String::isNotEmpty)?.let { "机厅 ID $it" }
    ?: host.takeIf { name.isNotEmpty() }

/** Keep the destructive action separate from the rows that switch immediately. */
@Composable
private fun RemoveVenueSheet(
    venues: List<SavedVenue>,
    current: SavedVenue?,
    loginKind: (SavedVenue) -> String?,
    onDismiss: () -> Unit,
    onRemove: (SavedVenue) -> Unit
) {
    var selected by remember(venues) { mutableStateOf(venues.singleOrNull()) }
    AppSheet(onDismiss = onDismiss) {
        SheetTitle("移除机厅")
        val target = selected
        if (venues.size > 1) {
            SheetText("请选择要从这台手机移除的机厅。")
            SheetTopLine()
            FormCard {
                venues.forEach { venue ->
                    ChoiceRow(
                        selected = venue == target,
                        title = venue.label,
                        summary = listOfNotNull(
                            "当前机厅".takeIf { venue.queueKey == current?.queueKey },
                            venue.summary
                        ).joinToString("·").ifEmpty { null },
                        onClick = { selected = venue },
                    )
                }
            }
        } else if (target != null) {
            SheetText("从这台手机移除“${target.label}”？")
        }
        if (target != null) {
            val session = when (if (target.sharesSessionWithAnother(venues)) null else loginKind(target)) {
                SecureTokens.ACCOUNT -> "这台手机将退出该机厅的玩家账户，停止接收该机厅的排队通知。"
                SecureTokens.MEMORY -> "这台手机将不再记住该机厅的玩家资料，停止接收该机厅的排队通知。"
                else -> ""
            }
            val next = venueAfterRemoval(venues, current, target)
            val switch = if (target.queueKey == current?.queueKey && next != null) "移除后将切换到“${next.label}”。" else ""
            SheetText("${session}玩家资料和登记不受影响。", follows = true)
            if (switch.isNotEmpty()) SheetText(switch, follows = true)
        }
        SheetActions(
            confirmText = "移除", onConfirm = { target?.let(onRemove) }, onCancel = onDismiss,
            danger = true, enabled = target != null, disabledReason = "请先选择机厅。",
        )
    }
}

/** A saved venue: the current one has a tick and cannot be clicked, the others switch to it. */
@Composable
internal fun VenueChoiceRow(venue: SavedVenue, here: Boolean, onSwitch: (SavedVenue) -> Unit) {
    // The saved venues are a choice of one: the current one is blue with the tick, as any chosen
    // row; pressing another switches to it.
    ChoiceRow(
        selected = here,
        title = venue.label,
        summary = venue.summary,
        onClick = { if (!here) onSwitch(venue) },
    )
}

/** One part of 版本信息: its name, the version summary, and the arrow opening its bottom sheet. */
@Composable
private fun VersionComponentRow(component: VersionComponent, onClick: () -> Unit) {
    ListRow(title = component.name, value = versionSummary(component), arrow = true, onClick = onClick)
}

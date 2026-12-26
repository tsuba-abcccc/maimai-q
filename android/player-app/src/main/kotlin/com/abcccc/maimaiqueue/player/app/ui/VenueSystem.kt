package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.player.ComponentVersion
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.player.ServerVersions
import com.abcccc.maimaiqueue.player.VersionComponent
import com.abcccc.maimaiqueue.player.app.BuildConfig
import com.abcccc.maimaiqueue.player.app.data.VenueScreenData
import com.abcccc.maimaiqueue.player.app.storage.SavedVenue
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

// 机厅与系统 (design Q6, mockup Q6), drawn with Miuix's own sections and rows: the current venue
// as the website's dialog lists it, the saved venues (switching, adding), and 版本信息 with the
// website's labels and lines (QueueStatusPanel.vue, clientVersionRows), plus the app's own
// version on the 移动端 row.

/** What the page has read. */
class VenueSystemState {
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
    onAdd: () -> Unit,
    onRetry: () -> Unit
) {
    FullPage(title = "当前机厅", onBack = onBack) {
        val snapshot = data.snapshot
        val fields = snapshot?.fields
        FormTitle("当前机厅")
        FormCard {
            FormInfoRow("机厅名称", fields?.venue?.name?.takeIf(String::isNotEmpty) ?: current?.name?.takeIf(String::isNotEmpty) ?: "尚未提供")
            FormInfoRow("机厅 ID", fields?.venue?.code?.takeIf(String::isNotEmpty) ?: "尚未分配")
            FormInfoRow("现场终端", data.terminalName ?: "尚未上报")
            val pageState = snapshot?.let { QueueSnapshot.pageState(it, System.currentTimeMillis(), loading = false, loadError = data.loadError) }
            FormInfoRow(
                "终端状态",
                QueueSnapshot.terminalStatusLabel(snapshot != null, pageState?.snapshotStale == true, fields?.terminalReportsOffline == true)
            )
        }
        FormTitle("已保存的机厅")
        FormCard {
            venues.forEach { venue ->
                SavedVenueRow(venue, here = venue.origin == current?.origin, onSwitch = onSwitch)
            }
            ArrowPreference(
                title = "添加机厅",
                titleColor = BasicComponentDefaults.titleColor(color = MiuixTheme.colorScheme.primary),
                onClick = onAdd,
            )
        }
        FormTitle("版本信息")
        val versions = state.versions
        val components = versions?.components.orEmpty().filter { it.name.isNotEmpty() }
        when {
            state.loading && versions == null -> FormHelp("正在读取版本信息")
            versions == null -> {
                FormHelp("暂时无法读取版本信息，请稍后重试。")
                TextButton(
                    text = "重新读取",
                    onClick = onRetry,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.padding(horizontal = 4.dp).padding(top = 4.dp),
                )
            }
            else -> {
                if (state.error) FormHelp("更新失败，以下为上次读取的结果。")
                FormCard {
                    components.forEach { component ->
                        VersionComponentRow(
                            component = component,
                            onClick = { state.selectedVersion = component.key },
                        )
                    }
                }
            }
        }
        val selected = components.firstOrNull { it.key == state.selectedVersion }
        var shown by remember { mutableStateOf<VersionComponent?>(null) }
        LaunchedEffect(selected) { if (selected != null) shown = selected }
        // While closing, the last opened component stays until the sheet has gone.
        val sheetComponent = selected ?: shown
        OverlayBottomSheet(
            show = selected != null,
            title = sheetComponent?.name ?: "版本信息",
            onDismissRequest = { state.selectedVersion = null },
        ) {
            sheetComponent?.let { component ->
                // Miuix's list in a bottom sheet: a SmallTitle and a Card of native rows, with the
                // navigation bar's safe area kept clear below it.
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    item {
                        SmallTitle(
                            text = "版本信息",
                            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        )
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            insideMargin = PaddingValues(0.dp),
                        ) {
                            versionLines(component).forEach { (label, value) -> FormInfoRow(label, value) }
                        }
                        component.notice?.let { notice ->
                            Text(
                                notice,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
                            )
                        }
                    }
                }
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

/** A saved venue: the current one has a tick and cannot be clicked, the others switch to it. */
@Composable
private fun SavedVenueRow(venue: SavedVenue, here: Boolean, onSwitch: (SavedVenue) -> Unit) {
    val host = venue.origin.substringAfter("://")
    BasicComponent(
        title = venue.name.ifEmpty { host },
        summary = host.takeIf { venue.name.isNotEmpty() },
        endActions = {
            if (here) {
                Icon(
                    com.abcccc.maimaiqueue.TickIcon,
                    contentDescription = "当前机厅",
                    tint = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        onClick = if (here) null else ({ onSwitch(venue) }),
    )
}

/** One part of 版本信息: its name, the version summary, and the arrow opening its bottom sheet. */
@Composable
private fun VersionComponentRow(component: VersionComponent, onClick: () -> Unit) {
    BasicComponent(
        title = component.name,
        endActions = {
            Text(
                versionSummary(component),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantActions,
            )
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                modifier = Modifier.padding(start = 4.dp).size(20.dp),
            )
        },
        onClick = onClick,
    )
}

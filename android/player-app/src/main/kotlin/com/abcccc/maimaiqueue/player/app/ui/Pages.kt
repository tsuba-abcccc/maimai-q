package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.phone.*

import top.yukonga.miuix.kmp.basic.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import com.abcccc.maimaiqueue.player.TestNotice

/** On the tabs, while a test is shown. */
@Composable
fun TestNoticeBox() {
    if (LocalTesting.current) NoticeBox(TestNotice.TITLE, TestNotice.TEXT, NoticeTone.WARNING)
}

enum class AppTab(val label: String) {
    QUEUE("排队状态"),
    SCAN("扫码"),
    LOGS("操作日志"),
    PROFILE("玩家资料")
}

@Composable
fun AppTabBar(selected: AppTab, onSelect: (AppTab) -> Unit) {
    if (LocalAppearance.current.floating) {
        CompositionLocalProvider(LocalDensity provides LocalChromeDensity.current) {
            PlayerGlassTabs(selected, onSelect)
        }
    } else {
        NavigationBar {
            AppTab.entries.forEach { tab ->
                NavigationBarItem(selected == tab, { onSelect(tab) }, tabIcon(tab), tab.label)
            }
        }
    }
}

internal fun tabIcon(tab: AppTab): ImageVector = when (tab) {
    AppTab.QUEUE -> AppIcons.QueueTab
    AppTab.SCAN -> AppIcons.ScanTab
    AppTab.LOGS -> com.abcccc.maimaiqueue.OperationIcon.LOG.imageVector
    AppTab.PROFILE -> AppIcons.ProfileTab
}

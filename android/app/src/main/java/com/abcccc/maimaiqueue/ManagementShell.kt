package com.abcccc.maimaiqueue

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.key
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.Alignment
import com.abcccc.maimaiqueue.phone.FloatingResultBanner
import com.abcccc.maimaiqueue.phone.LocalTestLine
import com.abcccc.maimaiqueue.phone.PhoneIcons
import com.abcccc.maimaiqueue.phone.PhoneTab
import com.abcccc.maimaiqueue.phone.PhoneTabBar
import kotlinx.coroutines.delay

/** The player app's text size on a phone (PHONE_TEXT_SCALE there), so both draw the same pages. */
private const val MANAGEMENT_TEXT_SCALE = 0.86f

/** The four tabs (docs/plans/management-redesign-2026-12.md, decision 1 and 2). */
private val MANAGEMENT_TABS = listOf(
    PhoneTab("排队状态", PhoneIcons.QueueTab),
    PhoneTab("玩家资料库", OperationIcon.PROFILE_LIBRARY.imageVector),
    PhoneTab("操作日志", OperationIcon.LOG.imageVector),
    PhoneTab("设置", PhoneIcons.SettingsTab)
)

/**
 * The management app (管理端) drawn as the player app: four tabs, full pages over them, and the
 * connect page until a server address and token are saved.
 */
@Composable
internal fun ManagementApp() {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale * MANAGEMENT_TEXT_SCALE),
        LocalTestLine provides ""
    ) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val state = remember {
            ManagementState(
                context.getSharedPreferences(MANAGEMENT_PREFERENCES, Context.MODE_PRIVATE),
                scope,
                BuildConfig.MANAGEMENT_API_URL,
                BuildConfig.MANAGEMENT_API_TOKEN
            )
        }
        if (!state.configured) {
            ManagementConnectPage(state, firstTime = true)
            return@CompositionLocalProvider
        }
        LaunchedEffect(state.endpoint, state.token) {
            if (state.overview == null) state.refresh()
            while (true) {
                delay(30_000L)
                if (state.directory != null && !state.listing && state.testSessionId == null) state.reloadDirectory()
                if (!state.loading && (state.venueId != null || state.legacy)) state.refresh()
            }
        }
        val page = state.pages.lastOrNull()
        // A tab keeps its saved state (search text, scroll position) while a page covers it.
        val tabStates = key(state.lookedAt) { rememberSaveableStateHolder() }
        BackHandler(enabled = page != null) { state.back() }
        Box(Modifier.fillMaxSize()) {
        // 查看测试数据 (1.4.0): a line over every tab and page. It keeps clear of the status bar,
        // which the tabs and pages under it then need not (the padding is taken up here).
        val testing = state.testSessionId != null
        Column(Modifier.fillMaxSize().then(if (testing) Modifier.background(WarningBackground).statusBarsPadding() else Modifier)) {
        if (testing) ManagementTestViewLine(state)
        Box(Modifier.weight(1f)) {
        // Everything a tab or page remembers belongs to the data it was read from.
        key(state.lookedAt) {
        if (page != null) {
            key(page) { ManagementPageView(state, page) }
        } else if (state.venueId == null && !state.legacy) {
            ManagementVenueList(state, choosing = state.directory?.active?.isNotEmpty() == true, root = true)
        } else {
            Column(Modifier.fillMaxSize().background(PageBackground)) {
                // The queue, profile and log tabs keep clear of the status bar themselves.
                Box(Modifier.weight(1f).then(if (state.selectedTab == 3) Modifier.statusBarsPadding() else Modifier)) {
                    tabStates.SaveableStateProvider("tab-${state.selectedTab}-${state.testSessionId.orEmpty()}") {
                        if (state.unsynced && state.selectedTab != 3) {
                            ManagementUnsynced(state)
                        } else when (state.selectedTab) {
                            0 -> ManagementQueueTab(state)
                            1 -> ManagementProfilesTab(state)
                            2 -> ManagementLogsTab(state)
                            else -> ManagementSettingsTab(state)
                        }
                    }
                }
                PhoneTabBar(MANAGEMENT_TABS, state.selectedTab) { state.selectedTab = it }
            }
        }
        }
        }
        }
        ManagementFloatingBanner(state, Modifier.align(Alignment.TopCenter).statusBarsPadding())
        }
    }
}

@Composable
private fun ManagementPageView(state: ManagementState, page: ManagementPage) {
    when (page) {
        ManagementPage.Choose -> ManagementVenueList(state, choosing = true)
        ManagementPage.Venues -> ManagementVenueList(state, choosing = false)
        ManagementPage.Instance -> ManagementVenueEditor(state, instance = true)
        is ManagementPage.EditVenue -> ManagementVenueEditor(state, venue = page.venue)
        is ManagementPage.Venue -> ManagementVenueDetails(state, page.id)
        is ManagementPage.Usage -> ManagementVenueUsage(state, page.id, page.name)
        is ManagementPage.Profile -> ManagementProfilePage(state, page.profileId)
        is ManagementPage.ProfileField -> ManagementProfileFieldPage(state, page.profileId, page.field)
        is ManagementPage.Settings -> ManagementSettingsSectionPage(state, page.section, page.itemId)
        is ManagementPage.Reorder -> ManagementReorderPage(state, page.machineId)
        ManagementPage.CreateRegistration -> ManagementCreateRegistrationPage(state)
        ManagementPage.Connect -> ManagementConnectPage(state, firstTime = false)
        ManagementPage.Commands -> ManagementCommandsPage(state)
        ManagementPage.CreateProfile -> ManagementCreateProfilePage(state)
        ManagementPage.BatchCreate -> ManagementBatchCreatePage(state)
    }
}

/** 正在查看测试数据，操作不会保留。 with 返回正式数据 beside it (查看测试数据, 1.4.0). */
@Composable
private fun ManagementTestViewLine(state: ManagementState) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).background(WarningBackground).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            MANAGEMENT_TEST_VIEW_LINE,
            color = WarningText,
            fontSize = QueueTextSize.Caption,
            fontWeight = FontWeight.Medium,
            lineHeight = 18.sp,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp)
        )
        Text(
            MANAGEMENT_TEST_VIEW_LEAVE,
            color = SystemBlue,
            fontSize = QueueTextSize.Caption,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { state.leaveTest() }
                .padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}

/**
 * The result banner of the management app, over the top of every tab and page (U80): a blue
 * banner stays while its operation is still followed (the app keeps following it and replaces the
 * banner with the result).
 */
@Composable
private fun ManagementFloatingBanner(state: ManagementState, modifier: Modifier) {
    // Kept while an operation is followed, except the note after 30 seconds: a terminal that is
    // offline can leave it for minutes over the page's title, so it closes as the others do
    // (design 1.5, 10 秒后消失) and the result still comes as a banner of its own.
    FloatingResultBanner(state.banner, keepWhileRunning = state.banner?.title != MANAGEMENT_STILL_WAITING, onClose = { state.banner = null }, modifier = modifier)
}

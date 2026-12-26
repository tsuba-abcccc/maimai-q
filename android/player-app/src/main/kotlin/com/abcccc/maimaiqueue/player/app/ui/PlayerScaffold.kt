package com.abcccc.maimaiqueue.player.app.ui

import android.os.Build
import kotlinx.coroutines.launch
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import top.yukonga.miuix.kmp.basic.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.abcccc.maimaiqueue.*
import com.abcccc.maimaiqueue.phone.*
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.basic.Text

internal val LocalChromeDensity =
    staticCompositionLocalOf<Density> { error("Missing display density") }

internal interface BarMaterial {
    val capture: Modifier

    @Composable fun Draw(underlap: Boolean, bar: @Composable () -> Unit)
}

private object SolidBar : BarMaterial {
    override val capture = Modifier

    @Composable
    override fun Draw(underlap: Boolean, bar: @Composable () -> Unit) {
        Box(Modifier.background(PageBackground)) { bar() }
    }
}

@Composable
internal fun PlayerScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    titleIcon: OperationIcon? = null,
    onRefresh: (suspend () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val behavior = MiuixScrollBehavior(rememberTopAppBarState())
    val scroll = rememberScrollState()
    val showBar = title.isNotEmpty() || onBack != null
    val material =
        if (Build.VERSION.SDK_INT >= 33 && showBar && LocalAppearance.current.blur)
            rememberBarMaterial()
        else SolidBar
    val underlap by
        remember(scroll, behavior) {
            derivedStateOf { scroll.canScrollBackward || behavior.state.overscrollOffset < -1f }
        }
    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        containerColor = PageBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (showBar)
                CompositionLocalProvider(LocalDensity provides LocalChromeDensity.current) {
                    material.Draw(underlap) {
                        val iconSize = with(LocalDensity.current) { MiuixTheme.textStyles.title1.fontSize.toDp() }
                        TopAppBar(
                            titlePadding = if (titleIcon == null) TopAppBarDefaults.TitlePadding
                                else TopAppBarDefaults.TitlePadding + iconSize * 1.42f,
                            navigationIconPadding = if (titleIcon == null) TopAppBarDefaults.NavigationIconPadding
                                else TopAppBarDefaults.TitlePadding,
                            title = title,
                            largeTitle = title,
                            expandable = title.isNotEmpty(),
                            color = Color.Transparent,
                            scrollBehavior = behavior,
                            defaultWindowInsetsPadding = true,
                            actions = actions,
                            navigationIcon = {
                                if (titleIcon != null) {
                                    // Miuix exposes only a String for largeTitle. Follow its measured
                                    // expansion and fade the icon with the title in the first third.
                                    val state = behavior.state
                                    Box {
                                        OperationIconImage(titleIcon, PrimaryText, iconSize, Modifier.graphicsLayer {
                                            alpha = (1f - state.collapsedFraction * 3f).coerceIn(0f, 1f)
                                            val lineHeight = (-state.heightOffsetLimit).coerceIn(0f, size.height * 3f)
                                            translationY = (TopAppBarDefaults.CollapsedHeight.toPx() + lineHeight) / 2 + state.heightOffset
                                        })
                                        OperationIconImage(titleIcon, PrimaryText, 22.dp, Modifier.align(Alignment.CenterStart).graphicsLayer {
                                            alpha = (state.collapsedFraction * 3f - 1f).coerceIn(0f, 1f)
                                        })
                                    }
                                } else if (onBack != null)
                                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowBack,
                                            "返回",
                                            tint = PrimaryText,
                                        )
                                    }
                            },
                        )
                    }
                }
        },
        bottomBar = {
            if (footer != null)
                Column(
                    Modifier.fillMaxWidth()
                        .background(PageBackground)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    content = footer,
                )
        },
    ) { padding ->
        // Miuix offsets the refresh header into the list's transparent top padding.
        // Paint the background behind both so the list cannot cover the indicator.
        val surface = Modifier.fillMaxSize().then(material.capture).background(PageBackground)
        val page: @Composable (Modifier) -> Unit = { modifier ->
            Column(
                modifier
                    .verticalScroll(scroll)
                    .padding(padding)
                    .then(
                        if (footer == null && LocalBarSpace.current == 0.dp)
                            Modifier.navigationBarsPadding()
                        else Modifier
                    )
                    .padding(horizontal = 12.dp)
                    .padding(bottom = LocalBarSpace.current + 20.dp),
                content = content,
            )
        }
        if (onRefresh != null) {
            val scope = rememberCoroutineScope()
            var refreshing by remember { mutableStateOf(false) }
            // PullToRefresh forwards nested scroll to the app bar itself.
            PullToRefresh(
                isRefreshing = refreshing,
                onRefresh = {
                    if (!refreshing) {
                        refreshing = true
                        scope.launch {
                            try {
                                onRefresh()
                            } finally {
                                refreshing = false
                            }
                        }
                    }
                },
                modifier = surface,
                contentPadding = padding,
                topAppBarScrollBehavior = behavior,
                refreshTexts = listOf("下拉刷新", "松开刷新", "正在刷新…", "刷新完成"),
            ) {
                page(Modifier.fillMaxSize())
            }
        } else {
            page(
                if (showBar) surface.nestedScroll(behavior.nestedScrollConnection)
                else surface.statusBarsPadding()
            )
        }
    }
}

@Composable
internal fun FullPage(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)?,
    icon: OperationIcon? = null,
    stepLabel: String? = null,
    titleCentred: Boolean = false,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    PlayerScaffold(
        title,
        onBack,
        actions = {
            if (icon != null)
                Icon(
                    icon.imageVector,
                    null,
                    tint = SystemBlue,
                    modifier = Modifier.padding(end = 12.dp),
                )
        },
        footer = bottom,
    ) {
        if (stepLabel != null) Text(stepLabel, color = TertiaryText, fontSize = 13.sp)
        if (subtitle != null)
            Text(
                subtitle,
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                color = SecondaryText,
                fontSize = 15.sp,
                textAlign = if (titleCentred) TextAlign.Center else TextAlign.Start,
            )
        if (bottom != null && title.isNotEmpty() && LocalTesting.current)
            NoticeBox(null, LocalTestLine.current, NoticeTone.WARNING)
        content()
    }
}

@Composable
internal fun PlayerTabContent(
    tab: AppTab,
    view: QueueView,
    onJoin: () -> Unit,
    onQueueRefresh: (suspend () -> Unit)? = null,
    content: @Composable (AppTab) -> Unit,
) {
    AnimatedContent(
        tab,
        transitionSpec = {
            // The root-page transition of maimaid: the whole page slides across, 360 ms,
            // FastOutSlowInEasing, with no fade (maimaid MaimaidApp's root AnimatedContent).
            val animationSpec = tween<IntOffset>(durationMillis = 360, easing = FastOutSlowInEasing)
            if (targetState.ordinal > initialState.ordinal) {
                slideInHorizontally(animationSpec) { it } togetherWith
                    slideOutHorizontally(animationSpec) { -it }
            } else {
                slideInHorizontally(animationSpec) { -it } togetherWith
                    slideOutHorizontally(animationSpec) { it }
            }
        },
        label = "Player tabs",
    ) { page ->
        if (page == AppTab.SCAN) {
            // 扫码 is a root tab like the others, as maimaid's Scanner: no top bar of its own.
            content(page)
        } else {
            PlayerScaffold(
                page.label,
                onRefresh = if (page == AppTab.QUEUE) onQueueRefresh else null,
                titleIcon = if (page == AppTab.LOGS) OperationIcon.LOG else null,
                actions = {
                    if (page == AppTab.QUEUE) {
                        val queue = view.state
                        HeaderButton(
                            "加入排队",
                            enabled = queue != null && queue.terminalOnline && queue.registrationOpen,
                            icon = OperationIcon.JOIN_QUEUE.imageVector,
                            secondary = view.resolution.location != null,
                            onClick = onJoin,
                        )
                    }
                },
            ) {
                content(page)
            }
        }
    }
}

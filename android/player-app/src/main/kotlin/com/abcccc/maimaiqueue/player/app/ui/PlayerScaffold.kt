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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.abcccc.maimaiqueue.*
import com.abcccc.maimaiqueue.phone.*
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.basic.Text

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
    /** Told whether the page stands at its top, each time that changes. */
    onAtTop: ((Boolean) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val behavior = MiuixScrollBehavior(rememberTopAppBarState())
    val scroll = rememberScrollState()
    if (onAtTop != null) {
        val tell by androidx.compose.runtime.rememberUpdatedState(onAtTop)
        androidx.compose.runtime.LaunchedEffect(scroll) {
            androidx.compose.runtime.snapshotFlow { scroll.value == 0 }.collect { tell(it) }
        }
    }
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
                material.Draw(underlap) {
                    val expandable = title.isNotEmpty()
                    Box {
                        // Miuix's bar takes words only. It keeps the bar's height, its scrolling and
                        // the title a screen reader hears; what is seen is drawn over it (PageTitle).
                        TopAppBar(
                            titlePadding = PageTitleEdge,
                            navigationIconPadding = 4.dp,
                            title = title,
                            largeTitle = title,
                            titleColor = Color.Transparent,
                            largeTitleColor = Color.Transparent,
                            expandable = expandable,
                            color = Color.Transparent,
                            scrollBehavior = behavior,
                            defaultWindowInsetsPadding = true,
                            actions = actions,
                            navigationIcon = {
                                if (onBack != null)
                                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowBack,
                                            "返回",
                                            tint = PrimaryText,
                                        )
                                    }
                            },
                        )
                        if (title.isNotEmpty())
                            PageTitle(title, titleIcon, expandable, hasBack = onBack != null) { behavior.state.collapsedFraction }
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
                    .padding(horizontal = ControlEdge)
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
                modifier = if (showBar) surface else surface.statusBarsPadding(),
                contentPadding = padding,
                // Without a bar there is nothing to collapse: the behaviour would take every
                // upward scroll for a bar that never ends, and the page would not move.
                topAppBarScrollBehavior = if (showBar) behavior else null,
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

/** Under a page's large title, to the bar's lower edge. */
private val LargeTitleBottom = 6.dp

/** Beside a collapsed title: the back arrow's room, kept on both sides so the title stays in the middle. */
private val CollapsedTitleSide = 56.dp

/**
 * A page's title, drawn over Miuix's bar. The icon of the page's operation stands before its name
 * in both states (it is part of the title, not a button of the bar): expanded, its drawing starts
 * on the title line, 20 from the edge; collapsed, icon and name are centred together.
 * A name too long for its line is drawn smaller, not cut.
 */
@Composable
private fun BoxScope.PageTitle(title: String, icon: OperationIcon?, expandable: Boolean, hasBack: Boolean, collapsed: () -> Float) {
    if (expandable)
        TitleLine(
            title, icon, QueueTextSize.PageTitle, FontWeight.Normal,
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .padding(start = PageTitleEdge, end = PageTitleEdge, bottom = LargeTitleBottom)
                .graphicsLayer { alpha = (1f - collapsed() * 3f).coerceIn(0f, 1f) },
            Alignment.CenterStart,
        )
    TitleLine(
        title, icon, QueueTextSize.DialogTitle, FontWeight.Medium,
        Modifier.align(Alignment.TopCenter).statusBarsPadding().fillMaxWidth().height(TopAppBarDefaults.CollapsedHeight)
            .padding(horizontal = if (hasBack) CollapsedTitleSide else PageTitleEdge)
            // The characters are drawn a little under the middle of their line: raised so that
            // what is seen shares the back arrow's centre line.
            .offset(y = (-1.5).dp)
            .graphicsLayer { alpha = if (expandable) (collapsed() * 3f - 1f).coerceIn(0f, 1f) else 1f },
        Alignment.Center,
    )
}

@Composable
private fun TitleLine(title: String, icon: OperationIcon?, size: TextUnit, weight: FontWeight, modifier: Modifier, alignment: Alignment) {
    // Seen only: a screen reader hears the bar's own title.
    BoxWithConstraints(modifier.clearAndSetSemantics {}, contentAlignment = alignment) {
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val needed = remember(title, icon, size, weight, density) {
            with(density) {
                measurer.measure(title, TextStyle(fontSize = size, fontWeight = weight), maxLines = 1).size.width.toDp() +
                    if (icon != null) size.toDp() + TitleIconGap else 0.dp
            }
        }
        val fitted = size * (maxWidth / needed).coerceIn(0.5f, 1f)
        if (icon != null)
            OperationDialogTitle(title, icon, fontSize = fitted, lineHeight = fitted * 1.25f, gap = TitleIconGap, fontWeight = weight, singleLine = true)
        else
            com.abcccc.maimaiqueue.Text(
                title, color = PrimaryText, fontSize = fitted, fontWeight = weight, lineHeight = fitted * 1.25f,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
    }
}

@Composable
internal fun FullPage(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)?,
    icon: OperationIcon? = null,
    titleCentred: Boolean = false,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    PlayerScaffold(
        title,
        onBack,
        titleIcon = icon,
        footer = bottom,
    ) {
        // Text outside a card stands on the title's line, 20 from the edge, in the app's own Text
        // (the interpunct's spacing). The sentence under a page's title is a sheet's: 14, grey.
        if (subtitle != null)
            com.abcccc.maimaiqueue.Text(
                subtitle,
                color = SecondaryText,
                style = playerTextStyles.body1,
                textAlign = if (titleCentred) TextAlign.Center else TextAlign.Start,
                modifier = Modifier.fillMaxWidth().padding(horizontal = TitleInset).padding(top = 2.dp, bottom = 6.dp),
            )
        if (bottom != null && title.isNotEmpty() && LocalTesting.current)
            SheetNotice(LocalTestLine.current)
        content()
    }
}

@Composable
internal fun PlayerTabContent(
    tab: AppTab,
    view: QueueView,
    onJoin: () -> Unit,
    onQueueRefresh: (suspend () -> Unit)? = null,
    onLogsRefresh: (suspend () -> Unit)? = null,
    onLogsAtTop: (Boolean) -> Unit = {},
    content: @Composable (AppTab) -> Unit,
) {
    val slide = Effect.SLIDE in LocalAppearance.current
    AnimatedContent(
        tab,
        transitionSpec = {
            // The root-page transition of maimaid: the whole page slides across, 360 ms,
            // FastOutSlowInEasing, with no fade (maimaid MaimaidApp's root AnimatedContent).
            val animationSpec = tween<IntOffset>(durationMillis = 360, easing = FastOutSlowInEasing)
            if (!slide) {
                fadeIn(tween(140)) togetherWith fadeOut(tween(110))
            } else if (targetState.ordinal > initialState.ordinal) {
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
            // 扫码 is a full page with its own 返回.
            content(page)
        } else {
            // 排队状态 has no large title: the venue's card is first, with 加入排队 in it (maintainer
            // 2026-12-27: “去掉排队状态页的大标题，以机厅卡片为首，同一行显示加入排队按钮”).
            // Signed in or out, 玩家资料 is another page: it starts at its top, with its large title.
            androidx.compose.runtime.key(if (page == AppTab.PROFILE) view.signedIn else null) { PlayerScaffold(
                if (page == AppTab.QUEUE) "" else page.label,
                onRefresh = when (page) {
                    AppTab.QUEUE -> onQueueRefresh
                    AppTab.LOGS -> onLogsRefresh
                    else -> null
                },
                titleIcon = when (page) {
                    AppTab.LOGS -> OperationIcon.LOG
                    AppTab.PROFILE -> OperationIcon.PLAYER_PROFILE
                    else -> null
                },
                onAtTop = onLogsAtTop.takeIf { page == AppTab.LOGS },
            ) {
                content(page)
            } }
        }
    }
}

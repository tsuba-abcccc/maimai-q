package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import com.abcccc.maimaiqueue.Separator
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.DialogSheetTop
import com.abcccc.maimaiqueue.LocalDialogSheetTop
import com.abcccc.maimaiqueue.LocalDialogListOutline
import com.abcccc.maimaiqueue.LocalDialogListRadius
import com.abcccc.maimaiqueue.LocalDialogSidePadding
import com.abcccc.maimaiqueue.LocalDialogTextInset
import com.abcccc.maimaiqueue.overSideMargins
import com.abcccc.maimaiqueue.OperationDialogTitle
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.PageBackground
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.night
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

// The player app's bottom sheets (docs/mobile-ui-guide.md, 十一), drawn by the app itself: Miuix's
// sheet has a close button's place, tells nothing of a swipe it refuses, and cannot lie on another.
//
// - No ×. A swipe down, a tap above the sheet and the system's back all leave ONE level, and ask
//   first when something on the sheet was chosen or typed (UnsavedSheetChanges). 取消 and 返回 are
//   pressed on purpose and never ask.
// - A sheet that follows another lies on top of it. The previous one keeps its own height,
//   dimmed and 8 dp narrower on each side (maintainer 2026-12-27: “底部弹出面板也可以嵌套。向下滑就是
//   返回上一面板。弹出二级面板应该有压暗和面板堆叠或背景缩小效果”).
// - The title stays at the top and the buttons at the bottom; what is between them scrolls.
// - Two lines on each side, as on a page: controls 16 from the edge, the title and its sentence 20.

/** The outer line of a page or sheet: where cards, fields and buttons start. */
internal val ControlEdge = 16.dp

/** A title, its icon and the sentence under it start this far inside [ControlEdge] (the cards' round corners). */
internal val TitleInset = 4.dp

/** Where the title of a page or a sheet starts. */
internal val PageTitleEdge = ControlEdge + TitleInset

/** From the drawn edge of a title's icon to the title (rows and buttons: 8). */
internal val TitleIconGap = 12.dp

/** The corner of a card, on a page and in a sheet. */
internal val CardCorner = 14.dp

/** A control inside a card or beside one: buttons, fields, name blocks. */
internal val ControlCorner = 12.dp

/** From what a sheet shows to its buttons. */
internal val SheetFooterGap = 20.dp

private val SheetCorner = 26.dp
private val SheetMaxWidth = 640.dp
private val SheetPeek = 10.dp
private val SheetPeekNarrow = 8.dp

/** The margin of a sheet's content: its controls start here. */
internal val SheetSideMargin = ControlEdge

/**
 * Content drawn across the whole width of a sheet, over its margins: the menu's tinted top and the
 * grey band, which pad themselves (LocalDialogSidePadding) to where a title starts.
 */
@Composable
internal fun SheetFullWidth(content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalDialogSidePadding provides ControlEdge + TitleInset) {
        Column(Modifier.overSideMargins(ControlEdge), content = content)
    }
}

/** Runs an action after this sheet has slid away (no-op outside a sheet). */
internal val LocalSheetDismissThen = compositionLocalOf<((() -> Unit) -> Unit)?> { null }

/**
 * The [AppSheet] pageKey of the sheet this content is drawn on. A sheet under another one is drawn
 * with the content it was last given, so a content that shows one of several pages chooses by this,
 * not by what is the current page.
 */
internal val LocalSheetPageKey = compositionLocalOf<Any?> { null }

/** 返回 of the sheet this content is on; null on a sheet with no step before it. */
internal val LocalSheetBack = compositionLocalOf<(() -> Unit)?> { null }

/** What to ask before a sheet with unsaved changes is swiped away. */
internal class DiscardQuestion(val title: String, val text: String, val discard: String, val keep: String) {
    companion object {
        /** Something was chosen on the sheet. */
        val Choice = DiscardQuestion("放弃这次操作？", "关闭后，已选择的内容不会保留。", "放弃操作", "继续选择")

        /** A page with changes is left ([what]: 玩家资料), in the terminal's words. */
        fun page(what: String) =
            DiscardQuestion("放弃未保存的修改？", "返回后，这次对${what}所做的修改不会保存。", "放弃修改", "继续编辑")

        /** Something was typed; [what] names it, as 昵称. */
        fun typed(what: String) =
            DiscardQuestion("放弃未保存的修改？", "关闭后，这次对${what}所做的修改不会保存。", "放弃修改", "继续编辑")
    }
}

/** What a sheet's content tells the sheet around it. */
internal class SheetPage {
    var title by mutableStateOf<String?>(null)
    var icon by mutableStateOf<OperationIcon?>(null)
    var footer by mutableStateOf<(@Composable ColumnScope.() -> Unit)?>(null)
    var unsaved by mutableStateOf<DiscardQuestion?>(null)

    /** Which call set [footer] and [unsaved]: one that leaves clears only what is still its own. */
    var footerOwner: Any? = null
    var unsavedOwner: Any? = null
}

internal val LocalSheetPage = compositionLocalOf<SheetPage?> { null }

/**
 * Says whether the sheet this is on holds something chosen or typed that leaving would lose: a swipe
 * down, a tap above the sheet and the system's back then ask [question] first (maintainer 2026-12-27:
 * “改过就询问。没动过可以扫掉；选过或填过，向下扫时弹窗询问”). What the sheet opened with is no change.
 */
@Composable
internal fun UnsavedSheetChanges(changed: Boolean, question: DiscardQuestion = DiscardQuestion.Choice) {
    val page = LocalSheetPage.current ?: return
    val owner = remember { Any() }
    val value = question.takeIf { changed }
    page.unsavedOwner = owner
    if (page.unsaved !== value) page.unsaved = value
    DisposableEffect(page) { onDispose { if (page.unsavedOwner === owner) page.unsaved = null } }
}

/** The buttons of a sheet, kept at its bottom while the rest scrolls. */
@Composable
internal fun SheetFooter(content: @Composable ColumnScope.() -> Unit) {
    val page = LocalSheetPage.current
    if (page == null) {
        Column(Modifier.fillMaxWidth(), content = content)
        return
    }
    val owner = remember { Any() }
    page.footerOwner = owner
    page.footer = content
    DisposableEffect(page) { onDispose { if (page.footerOwner === owner) page.footer = null } }
}

private class SheetLayer(val key: Any) {
    var content by mutableStateOf<@Composable ColumnScope.() -> Unit>({})
    var onBack by mutableStateOf<(() -> Unit)?>(null)
    var backKey: Any? = null
    val page = SheetPage()
    val scroll = ScrollState(0)
    var height by mutableIntStateOf(0)
}

private class SheetStack(private val scope: CoroutineScope) {
    private val layers = mutableMapOf<Any, SheetLayer>()
    private var target: SheetLayer? = null
    private var poppingTo: SheetLayer? = null
    private var leftByUs = false
    private var job: Job? = null

    var top by mutableStateOf<SheetLayer?>(null)
    var under by mutableStateOf<SheetLayer?>(null)

    /** 0: the top layer is in place; 1: it has slid off, onto the layer under it. */
    var topHidden by mutableFloatStateOf(0f)

    /** 0: the sheet is in place; 1: all of it is below the screen. */
    var allHidden by mutableFloatStateOf(1f)
    var asking by mutableStateOf(false)
    var transition by mutableIntStateOf(0)
    var dismissible = true
    var onDismiss: () -> Unit = {}

    fun layer(key: Any) = layers.getOrPut(key) { SheetLayer(key) }

    private fun underOf(layer: SheetLayer): SheetLayer? =
        if (layer.onBack == null) null else layer.backKey?.takeIf { it != layer.key }?.let(layers::get)

    /** The page AppSheet was last called with: decides what lies on what, and what moves. */
    fun show(layer: SheetLayer) {
        val from = target
        if (from === layer) {
            // The same page: only what lies under it may have changed.
            if (poppingTo == null && top === layer) underOf(layer).let { if (under !== it) under = it }
            return
        }
        poppingTo?.let { finishPop(it) }
        target = layer
        if (from == null) {
            top = layer
            under = underOf(layer)
            return
        }
        val pop = leftByUs || (from.onBack != null && from.backKey != null && from.backKey == layer.key)
        val push = !pop && layer.onBack != null && layer.backKey == from.key
        leftByUs = false
        when {
            pop -> {
                under = layer
                poppingTo = layer
                transition++
            }
            push -> {
                under = from
                top = layer
                topHidden = 1f
                transition++
            }
            else -> {
                top = layer
                under = underOf(layer)
                topHidden = 0f
            }
        }
        asking = false
        // Keep only what a 返回 can still reach.
        val keep = generateSequence(layer) { it.backKey?.let(layers::get) }.take(6).map { it.key }.toSet() + from.key
        layers.keys.retainAll(keep)
    }

    private fun finishPop(to: SheetLayer) {
        poppingTo = null
        top = to
        under = underOf(to)
        topHidden = 0f
    }

    /** Called when [transition] changes: lets the new top layer rise, or the old one slide off. */
    suspend fun runTransition() {
        val to = poppingTo
        if (to != null) {
            slide(top = true, to = 1f)
            if (poppingTo === to) finishPop(to)
        } else {
            slide(top = true, to = 0f)
        }
    }

    private suspend fun slide(top: Boolean, to: Float, velocity: Float = 0f) {
        val from = if (top) topHidden else allHidden
        animate(from, to, velocity, spring(Spring.DampingRatioNoBouncy, 380f)) { value, _ ->
            if (top) topHidden = value else allHidden = value
        }
    }

    suspend fun enter() = slide(top = false, to = 0f)

    private val nested get() = top?.onBack != null || under != null

    /** A finger moves the top layer by [pixels]; returns what it took. */
    fun drag(pixels: Float): Float {
        val height = (top?.height ?: 0).takeIf { it > 0 } ?: return 0f
        job?.cancel()
        val now = if (nested) topHidden else allHidden
        val next = (now + pixels / height).coerceIn(0f, 1f)
        if (nested) topHidden = next else allHidden = next
        return (next - now) * height
    }

    val dragged get() = (if (nested) topHidden else allHidden) > 0f

    /** The finger is lifted, moving down at [velocity] pixels a second. */
    fun release(velocity: Float, thresholds: Pair<Float, Float>) {
        val height = top?.height ?: 0
        val moved = (if (nested) topHidden else allHidden) * height
        if (poppingTo == null && (moved > thresholds.first || velocity > thresholds.second)) requestLeave(velocity)
        else settle()
    }

    private fun settle() {
        if (poppingTo != null) return
        val top = nested
        job?.cancel()
        job = scope.launch { slide(top, 0f) }
    }

    /** A swipe down, a tap above the sheet or the system's back. */
    fun requestLeave(velocity: Float = 0f) {
        val top = top ?: return
        when {
            asking -> asking = false
            !dismissible -> settle()
            top.page.unsaved != null -> {
                settle()
                asking = true
            }
            else -> leave(velocity)
        }
    }

    /** One level back, without asking: 返回, or what [requestLeave] came to. */
    fun leave(velocity: Float = 0f) {
        asking = false
        val back = top?.onBack
        if (back == null) {
            hideThen(velocity) { onDismiss() }
            return
        }
        val before = target
        leftByUs = true
        back()
        // 返回 that leads out of this sheet (to another one, or nowhere) changes no page here.
        job?.cancel()
        job = scope.launch {
            repeat(3) { withFrameNanos { } }
            if (target === before) {
                leftByUs = false
                slide(nested, 0f)
            }
        }
    }

    /** Slides the whole sheet away, then runs [action]; a sheet that is still there afterwards comes back. */
    fun hideThen(velocity: Float = 0f, action: () -> Unit) {
        job?.cancel()
        job = scope.launch {
            val height = (top?.height ?: 0).coerceAtLeast(1)
            slide(top = false, to = 1f, velocity = velocity / height)
            action()
            repeat(2) { withFrameNanos { } }
            topHidden = 0f
            enter()
        }
    }
}

/**
 * A bottom sheet over a page. [pageKey] names what it shows; a page with [onBack] has a step before
 * it, and where [backKey] is that step's own [pageKey], the two are drawn as two sheets, one on the
 * other, and move as such. [dismissible] false: the sheet cannot be left (a command is on its way).
 */
@Composable
internal inline fun AppSheet(
    noinline onDismiss: () -> Unit,
    dismissible: Boolean = true,
    noinline onBack: (() -> Unit)? = null,
    pageKey: Any = Unit,
    backKey: Any? = null,
    crossinline content: @Composable ColumnScope.() -> Unit,
) {
    // Compose updates a lambda at the same call site in place. Give each page its own
    // lambda BEFORE handing it to the persistent host, or the outgoing layer draws the
    // incoming page as well. Only the body is keyed: the dialog and its stack stay alive.
    val body = key(pageKey) {
        val draw: @Composable ColumnScope.() -> Unit = { content() }
        draw
    }
    SheetHost(onDismiss, dismissible, onBack, pageKey, backKey, body)
}

@Composable
internal fun SheetHost(
    onDismiss: () -> Unit,
    dismissible: Boolean,
    onBack: (() -> Unit)?,
    pageKey: Any,
    backKey: Any?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val stack = remember { SheetStack(scope) }
    stack.dismissible = dismissible
    stack.onDismiss = onDismiss
    val layer = stack.layer(pageKey)
    layer.content = content
    layer.onBack = onBack
    layer.backKey = backKey
    stack.show(layer)

    LaunchedEffect(stack) { stack.enter() }
    LaunchedEffect(stack.transition) { if (stack.transition > 0) stack.runTransition() }

    Dialog(
        onDismissRequest = { stack.requestLeave() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        val view = LocalView.current
        val light = MiuixTheme.colorScheme.surface.luminance() > 0.5f
        DisposableEffect(view, light) {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                // The sheet draws its own dimming and reaches behind both system bars.
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                window.setDimAmount(0f)
                window.setWindowAnimations(0)
                window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                @Suppress("DEPRECATION")
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                window.isNavigationBarContrastEnforced = false
                @Suppress("DEPRECATION")
                window.isStatusBarContrastEnforced = false
                @Suppress("DEPRECATION")
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightNavigationBars = light
                    isAppearanceLightStatusBars = light
                }
                window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            }
            onDispose { }
        }
        SheetWindow(stack)
    }
}

@Composable
private fun SheetWindow(stack: SheetStack) {
    val density = LocalDensity.current
    val top = stack.top ?: return
    val under = stack.under
    val dimming = MiuixTheme.colorScheme.windowDimming
    // In the dark the page is black and so would the sheet be: it is drawn a little lighter, and
    // the cards in it lighter again.
    val ground = if (night) lerp(PageBackground, CardBackground, .8f) else PageBackground
    val thresholds = with(density) { 96.dp.toPx() to 900.dp.toPx() }
    val leaveLabel = if (top.onBack != null) "返回" else "关闭"
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - stack.allHidden }.background(dimming))
        BoxWithConstraints(
            Modifier.fillMaxSize().statusBarsPadding().imePadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val tallest = maxHeight * .9f
            val peek = with(density) { SheetPeek.toPx() }
            val narrow = with(density) { SheetPeekNarrow.toPx() * 2 }
            // What is above the sheet, and the strip of the sheet under it: a tap there leaves one level.
            Box(
                Modifier.zIndex(1f).fillMaxSize()
                    .semantics { contentDescription = leaveLabel; role = Role.Button }
                    .clickable(remember { MutableInteractionSource() }, indication = null) { stack.requestLeave() }
            )
            val connection = remember(stack) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                        if (source == NestedScrollSource.UserInput && available.y < 0 && stack.dragged) Offset(0f, stack.drag(available.y))
                        else Offset.Zero

                    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                        if (source == NestedScrollSource.UserInput && available.y > 0) Offset(0f, stack.drag(available.y))
                        else Offset.Zero

                    override suspend fun onPreFling(available: Velocity): Velocity =
                        if (stack.dragged) {
                            stack.release(available.y, thresholds)
                            available
                        } else Velocity.Zero
                }
            }
            val dragState = rememberDraggableState { stack.drag(it) }
            // One list, keyed: a sheet keeps what it holds when it goes from the top to under the next.
            listOfNotNull(under, top).forEach { layer ->
                key(layer.key) {
                    val isTop = layer === top
                    val place = if (isTop) {
                        Modifier.zIndex(2f)
                            .graphicsLayer { translationY = (stack.topHidden + stack.allHidden).coerceAtMost(1f) * size.height }
                            .nestedScroll(connection)
                            .draggable(dragState, Orientation.Vertical, onDragStopped = { stack.release(it, thresholds) })
                    } else {
                        Modifier.zIndex(0f).graphicsLayer {
                            val shown = 1f - stack.topHidden
                            transformOrigin = TransformOrigin(.5f, 0f)
                            val scale = 1f - shown * narrow / size.width.coerceAtLeast(1f)
                            scaleX = scale
                            scaleY = scale
                            // Keep this sheet at its natural height. The next sheet may cover it
                            // completely. Its first measurement and any later changes must not
                            // move the sheet behind it.
                            translationY = stack.allHidden * size.height - shown * (1f - stack.allHidden) * peek
                        }.clearAndSetSemantics { }
                    }
                    SheetSurface(stack, layer, isTop, ground, tallest, place)
                }
            }
        }
        AnimatedVisibility(stack.asking, enter = fadeIn(tween(120)), exit = fadeOut(tween(90))) {
            val question = remember { top.page.unsaved ?: DiscardQuestion.Choice }
            DiscardDialog(question, dimming, onDiscard = { stack.leave() }, onKeep = { stack.asking = false })
        }
    }
}

@Composable
private fun SheetSurface(
    stack: SheetStack,
    layer: SheetLayer,
    isTop: Boolean,
    ground: Color,
    tallest: Dp,
    modifier: Modifier,
) {
    val page = layer.page
    val sheetTop = remember { DialogSheetTop() }
    val back: (() -> Unit)? = if (layer.onBack != null) ({ stack.leave() }) else null
    val shape = RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner)
    val edge = if (night) Color.White.copy(alpha = .16f) else Color.Transparent
    val dim = if (night) .3f else .16f
    Box(
        modifier.widthIn(max = SheetMaxWidth).fillMaxWidth()
            .heightIn(max = tallest)
            .onSizeChanged { layer.height = it.height }
            .clip(shape)
            .background(ground)
            .drawWithContent {
                drawContent()
                if (!isTop) drawRect(Color.Black.copy(alpha = dim * (1f - stack.topHidden)))
                // In the dark two sheets, and a sheet and the page, are told apart by this line.
                clipRect(bottom = SheetCorner.toPx()) {
                    drawOutline(shape.createOutline(size, layoutDirection, this), edge, style = Stroke(1.5.dp.toPx()))
                }
            }
            .swallowPresses()
    ) {
        CompositionLocalProvider(
            LocalSheetPage provides page,
            LocalSheetPageKey provides layer.key,
            LocalSheetBack provides back,
            LocalSheetDismissThen provides { action -> if (isTop) stack.hideThen(action = action) else action() },
            LocalDialogSheetTop provides sheetTop,
            LocalDialogTextInset provides TitleInset,
            LocalDialogListOutline provides false,
            LocalDialogListRadius provides CardCorner,
        ) {
            Layout(
                content = {
                    // First, because it says what the title and the buttons are.
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(layer.scroll).padding(horizontal = ControlEdge),
                    ) {
                        val body = layer.content
                        body()
                    }
                    SheetHeader(page, sheetTop.tone, handle = { if (!stack.dismissible) 0f else if (isTop) 1f else stack.topHidden }, line = { layer.scroll.value > 0 })
                    Column(
                        Modifier.fillMaxWidth()
                            .drawBehind { if (layer.scroll.canScrollForward) drawRect(Separator, size = Size(size.width, 1.dp.toPx())) }
                            .padding(horizontal = ControlEdge).navigationBarsPadding().padding(bottom = 20.dp),
                    ) {
                        val footer = page.footer
                        if (footer != null) footer()
                        else if (back != null) {
                            SheetButton("返回", SheetButtonKind.SECONDARY, Modifier.fillMaxWidth().padding(top = SheetFooterGap), onClick = back)
                        }
                    }
                },
            ) { measurables, constraints ->
                val loose = constraints.copy(minHeight = 0)
                val header = measurables[1].measure(loose)
                val footer = measurables[2].measure(loose)
                val room = if (constraints.hasBoundedHeight) (constraints.maxHeight - header.height - footer.height).coerceAtLeast(0) else constraints.maxHeight
                val body = measurables[0].measure(loose.copy(maxHeight = room))
                layout(constraints.maxWidth, header.height + body.height + footer.height) {
                    body.place(0, header.height)
                    header.place(0, 0)
                    footer.place(0, header.height + body.height)
                }
            }
        }
    }
}

/**
 * Keeps a press on empty ground from reaching what is behind it. Not a clickable that does nothing:
 * a screen reader would read that as a button without a name and take the whole ground as one item.
 */
internal fun Modifier.swallowPresses(): Modifier =
    pointerInput(Unit) { detectTapGestures { } }

/** The handle that says the sheet can be swiped away, and the title that stays in place under it. */
@Composable
private fun SheetHeader(page: SheetPage, tone: Color?, handle: () -> Float, line: () -> Boolean) {
    val title = page.title
    Column(
        Modifier.fillMaxWidth().background(tone ?: Color.Transparent)
            .drawBehind { if (line()) drawRect(Separator, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }
            .then(if (title != null) Modifier.semantics { paneTitle = title } else Modifier),
    ) {
        Box(Modifier.fillMaxWidth().height(34.dp)) {
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 10.dp).graphicsLayer { alpha = handle() }
                    .size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp))
                    .background(PrimaryText.copy(alpha = .2f)),
            )
        }
        if (title == null) return@Column
        val modifier = Modifier.fillMaxWidth().padding(horizontal = ControlEdge + TitleInset)
        val icon = page.icon
        if (icon != null) OperationDialogTitle(title, icon, modifier, gap = TitleIconGap)
        else Text(title, style = playerTextStyles.title3, color = PrimaryText, modifier = modifier)
    }
}

/** 放弃这次操作？ over a sheet that a swipe would have closed with something chosen on it. */
@Composable
internal fun DiscardDialog(question: DiscardQuestion, dimming: Color, onDiscard: () -> Unit, onKeep: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(dimming)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onKeep),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(horizontal = 32.dp).widthIn(max = 360.dp).fillMaxWidth()
                .clip(RoundedCornerShape(20.dp)).background(CardBackground)
                .swallowPresses()
                .semantics { paneTitle = question.title }
                .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 16.dp),
        ) {
            Text(question.title, style = playerTextStyles.title4, color = PrimaryText, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(question.text, style = playerTextStyles.body1, color = SecondaryText, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            Row(Modifier.fillMaxWidth().padding(top = 18.dp)) {
                SheetButton(question.discard, SheetButtonKind.QUIET, Modifier.weight(1f), onClick = onDiscard)
                Spacer(Modifier.width(10.dp))
                SheetButton(question.keep, SheetButtonKind.PRIMARY, Modifier.weight(1f), onClick = onKeep)
            }
        }
    }
}

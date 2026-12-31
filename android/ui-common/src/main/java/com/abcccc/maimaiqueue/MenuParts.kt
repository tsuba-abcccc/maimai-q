package com.abcccc.maimaiqueue

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp

/*
 * Shared by the terminal, the management app and the player app (moved from the app module for
 * step 2 of docs/plans/ui-review-implementation-2026-12.md).
 *
 * Parts of the redesigned personal and position menus (docs/reviews/personal-menu-independent-
 * 2026-12-21, index.html and position-menu.html): the lines of the information, the log rows,
 * and the grey band of what other players present do.
 */

/** The dashed line under a nickname that can be tapped to change it (every app's menu). */
fun Modifier.dashedUnderline(): Modifier = drawBehind {
    val y = size.height - 1.dp.toPx()
    drawLine(
        color = Color(0x663C3C43),
        start = Offset(0f, y),
        end = Offset(size.width, y),
        strokeWidth = 1.5.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
    )
}

/** The most important line of the information, 17 sp semibold; its parts share the line, spaced. */
@Composable
fun MenuHeadline(parts: List<Pair<String, Color>>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        parts.forEach { (text, color) ->
            Text(text, color = color, fontSize = QueueTextSize.CardTitle, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** A line under the headline: the play partner or the preference, a wait under a status. */
@Composable
fun MenuSecondLine(text: String) {
    Text(
        text,
        color = SecondaryText,
        fontSize = QueueTextSize.Body,
        lineHeight = 20.sp,
        modifier = Modifier.padding(top = 2.dp)
    )
}

/** A note of the information, 12 sp. */
@Composable
fun MenuNote(text: AnnotatedString, color: Color = SecondaryText) {
    Text(text, color = color, fontSize = QueueTextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp))
}

@Composable
fun MenuNote(text: String, color: Color = SecondaryText) = MenuNote(AnnotatedString(text), color)

// ---------- the log rows ----------

/**
 * The column of a log row's time (22:47 at the label size), as wide as the digits and no wider, so
 * that the operation's icon stands midway between the time and the title.
 */
val LogClockWidth = 29.sp

/** How a log entry counts for the few rows of a registration's menu (README, 时间这一行做成日志). */
enum class MenuLogKind { JOIN, END, IMPORTANT, HIDDEN }

private val MENU_LOG_JOIN_TITLES = setOf("加入排队", "线上加入排队", "批量创建临时登记")
private val MENU_LOG_IMPORTANT_TITLES = setOf(
    "签到", "自动轮空一次", "调整等待顺序", "撤回至等待顺序", "补入至游玩位置", "推进至指定等待位置",
    "组成固定组合", "解除固定组合", "更改固定组合", "认领登记"
)

/**
 * Always shown: how the registration came (加入排队 and its kinds) and the latest 结束本轮. Shown
 * when there is room, newest first: what changed its place, its way of playing or where it goes.
 * Hidden: what the menu already says (states, preference, nickname), timers and counters.
 */
fun menuLogKind(shown: String): MenuLogKind {
    return when {
        shown in MENU_LOG_JOIN_TITLES -> MenuLogKind.JOIN
        shown == "结束本轮" || shown == "仅结束本轮" -> MenuLogKind.END
        shown in MENU_LOG_IMPORTANT_TITLES || shown.startsWith("记录未到场") ||
            shown.startsWith("转至") || shown.startsWith("自动转至") || shown.startsWith("回到") ->
            MenuLogKind.IMPORTANT
        else -> MenuLogKind.HIDDEN
    }
}

/**
 * One entry of a registration's log as a menu row shows it, in whichever app: the title as shown
 * (current words, without the machine), the clock time, the operation's icon, and when it happened
 * (null where unknown: no “N 分钟前”).
 */
data class MenuLogItem(
    val title: String,
    val clock: String,
    val icon: OperationIcon?,
    val timestampMillis: Long?
)

/** One row of a menu's log: the entry, and whether other entries lie between it and the row above. */
data class MenuLogRow(val item: MenuLogItem, val gapAbove: Boolean)

/**
 * At most four rows, newest first, 加入排队 always last; a row with hidden entries between it and
 * the one above gets a dashed line (maintainer's idea for the time line, kept for the rows). [lines]
 * is the registration's whole log, newest first.
 */
fun menuLogRows(lines: List<MenuLogItem>, maxRows: Int = 4): List<MenuLogRow> {
    val kinds = lines.map { menuLogKind(it.title) }
    val join = kinds.indices.lastOrNull { kinds[it] == MenuLogKind.JOIN }
    val end = kinds.indices.firstOrNull { kinds[it] == MenuLogKind.END }
    val room = maxRows - listOfNotNull(join, end).size
    val others = kinds.indices.filter { kinds[it] == MenuLogKind.IMPORTANT }.take(room.coerceAtLeast(0))
    // With none of those kinds (the join entry dropped by the 1000-entry limit, say), the newest
    // entry stands in, so that the whole log can still be reached from the menu.
    val chosen = (listOfNotNull(join, end) + others).sorted()
        .ifEmpty { if (lines.isEmpty()) emptyList() else listOf(0) }
    return chosen.mapIndexed { n, index ->
        MenuLogRow(lines[index], gapAbove = n > 0 && index - chosen[n - 1] > 1)
    }
}

/**
 * The log rows of a registration's menu: the operation's icon, the title, when it happened (one
 * time only, [menuLogTime]) and ›. Tapping any row opens the whole log.
 * Without rows (still being read, or it could not be read) one row 查看日志 stands in: the log's
 * page has the way to try again.
 */
@Composable
fun MenuLogBox(rows: List<MenuLogRow>, nowMillis: Long, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(ControlRadius)
    Column(Modifier.padding(top = QueueSpacing.M).fillMaxWidth().clip(shape).border(1.dp, Separator, shape)) {
        if (rows.isEmpty()) {
            Row(
                Modifier.fillMaxWidth()
                    .clickable(onClick = onOpen)
                    .heightIn(min = 40.dp)
                    .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(QueueSpacing.S)
            ) {
                OperationIconImage(OperationIcon.LOG, PrimaryText, 18.dp)
                Text(
                    "查看日志",
                    color = PrimaryText,
                    fontSize = QueueTextSize.Control,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = TertiaryText.copy(alpha = .6f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        rows.forEachIndexed { index, row ->
            val item = row.item
            Box(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(onClick = onOpen)
                        .heightIn(min = 40.dp)
                        .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(QueueSpacing.M)
                ) {
                    Box(Modifier.width(20.dp), contentAlignment = Alignment.Center) {
                        item.icon?.let { OperationIconImage(it, PrimaryText, 18.dp) }
                    }
                    Text(
                        item.title,
                        color = PrimaryText,
                        fontSize = QueueTextSize.Control,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        menuLogTime(item, nowMillis),
                        color = TertiaryText,
                        fontSize = QueueTextSize.Label,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = TertiaryText.copy(alpha = .6f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                if (index > 0) {
                    // The line starts at the title; dashed over hidden entries.
                    Canvas(Modifier.fillMaxWidth().height(1.5.dp).padding(start = 14.dp + 20.dp + QueueSpacing.M)) {
                        if (row.gapAbove) {
                            drawLine(
                                color = Color(0xFFC7C7CC),
                                start = Offset(0f, size.height / 2),
                                end = Offset(size.width, size.height / 2),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                            )
                        } else {
                            drawLine(
                                color = DialogZoneLine,
                                start = Offset(0f, 0f),
                                end = Offset(size.width, 0f),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * When an entry of the menu's log happened, one time only (maintainer 2026-12-27: “时间和几分钟前不再
 * 堆叠显示，只显示一个”): how long ago within half an hour, the clock time for an older one.
 */
fun menuLogTime(item: MenuLogItem, nowMillis: Long): String =
    item.timestampMillis?.let { menuLogAgo(it, nowMillis) } ?: item.clock

/** How long ago, written only within half an hour. */
fun menuLogAgo(timestampMillis: Long, nowMillis: Long): String? {
    val difference = (nowMillis - timestampMillis).coerceAtLeast(0L)
    return when {
        difference < 60_000L -> "刚刚"
        difference <= 30 * 60_000L -> "${difference / 60_000L} 分钟前"
        else -> null
    }
}

// ---------- the grey band of the menus ----------

/**
 * One cell of a menu's band: a “……时” condition, a sentence, a button, and maybe a small text button.
 * Without a [button] the cell only says where the operation is done, and its title is grey
 * (maintainer 2026-12-22: “保留灰色标题，点开之后里面没有按钮，显示只能去终端操作”).
 */
data class MenuBandCell(
    val title: String,
    val description: String,
    val button: BandButton?,
    /** A lesser choice under the button, such as 移除登记 under 未到场, centred, in small red text. */
    val textAction: BandButton? = null,
    /** The icon before the folded title: the button's, or that of the operation a cell without one names. */
    val icon: OperationIcon? = button?.icon,
    /** A line between the primary button and [additionalButtons], for a second way to continue. */
    val additionalDescription: String? = null,
    /** Standard buttons shown after [additionalDescription], in their declared order. */
    val additionalButtons: List<BandButton> = emptyList()
) {
    val titleColor: Color get() = if (button == null) SecondaryText else PrimaryText
}

/**
 * The grey band across a menu for what the other players present do: rows of one or two cells,
 * each with its button stretched under the text. Lines above and below it, between rows and
 * between the cells of a row.
 */
@Composable
fun MenuBand(
    rows: List<List<MenuBandCell>>,
    top: androidx.compose.ui.unit.Dp = 20.dp,
    /**
     * Every cell folds to its title (maintainer 2026-12-22: “把每一个灰色下沉的标题作为一项缩起来，
     * 有几项就缩几项”), on the phones and, to try, on the terminal (“先改了看看吧”), where the cells
     * then stand one under another, never side by side (“就不能一行分左右两栏了，都得竖向并列”).
     * Folded, the titles are one rounded grey list inside the margins; opening one grows the list
     * into the band across the menu in one movement (“展开以后……用连贯的动画变形为整体的灰色下沉”).
     * One cell is open at a time.
     */
    foldable: Boolean = false,
    /**
     * The title of the open cell, kept by the sheet so that it stays open when the operator comes
     * back from one of its operations; null keeps it here.
     */
    openState: androidx.compose.runtime.MutableState<String?>? = null,
    /** Straight under a tinted top: the open band grows up to it, with no white strip between two colours. */
    joinsTop: Boolean = false
) {
    if (rows.isEmpty()) return
    val side = LocalDialogSidePadding.current
    if (foldable) {
        FoldingMenuBand(rows.flatten(), top, side, openState, joinsTop)
        return
    }
    Column(Modifier.padding(top = top).fillMaxWidth().background(PageBackground)) {
        HorizontalDivider(color = MenuBandLine, thickness = 1.dp)
        rows.forEachIndexed { rowIndex, cells ->
            if (rowIndex > 0) HorizontalDivider(color = MenuBandLine, thickness = 1.dp)
            MenuBandRow(cells, side)
        }
        HorizontalDivider(color = MenuBandLine, thickness = 1.dp)
    }
}

/**
 * Set while a part of a dialog grows by itself, such as the folded band: the dialog around it then
 * takes the new height at once in every frame. With its own animation it started again at each
 * frame and only grew after the band had stopped (maintainer 2026-12-23: “希望登记菜单控件伸长和
 * 情形控件同时展开，而不是像现在先后展开”).
 */
class DialogSizeFollow {
    var following by androidx.compose.runtime.mutableStateOf(false)
}

val LocalDialogSizeFollow = androidx.compose.runtime.staticCompositionLocalOf<DialogSizeFollow?> { null }

@Composable
private fun FoldingMenuBand(
    cells: List<MenuBandCell>,
    top: androidx.compose.ui.unit.Dp,
    side: androidx.compose.ui.unit.Dp,
    openState: androidx.compose.runtime.MutableState<String?>?,
    joinsTop: Boolean
) {
    val ownState = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var open by (openState ?: ownState)
    // A cell that is no longer offered is no longer open.
    val openTitle = open?.takeIf { title -> cells.any { it.title == title } }
    // One transition moves everything, so that all of it starts and stops together. Its values are
    // read while measuring and drawing only: a frame does not compose the band again.
    val transition = androidx.compose.animation.core.updateTransition(openTitle, label = "menuBand")
    val progress by transition.animateFloat({ androidx.compose.animation.core.tween(MenuBandMillis) }, label = "menuBandWidth") {
        if (it != null) 1f else 0f
    }
    val follow = LocalDialogSizeFollow.current
    val moving = transition.isRunning || transition.currentState != transition.targetState
    androidx.compose.runtime.SideEffect { follow?.following = moving }
    androidx.compose.runtime.DisposableEffect(follow) { onDispose { follow?.following = false } }
    // The titles keep the list's own margin while folded and the sheet's when open.
    val start = { MenuBandListPadding + (side - MenuBandListPadding) * progress }
    Column(
        Modifier.movingPadding(
            start = { side * (1f - progress) },
            end = { side * (1f - progress) },
            top = { if (joinsTop) top * (1f - progress) else top }
        ).fillMaxWidth().graphicsLayer {
            shape = RoundedCornerShape(CardRadius * (1f - progress))
            clip = true
        }.background(PageBackground).drawWithContent {
            drawContent()
            // The band's edges, once it runs across; the top it joins ends in a line of its own.
            val line = MenuBandLine.copy(alpha = MenuBandLine.alpha * progress)
            val thick = 1.dp.toPx()
            if (!joinsTop) drawRect(line, size = Size(size.width, thick))
            drawRect(line, topLeft = Offset(0f, size.height - thick), size = Size(size.width, thick))
        }
    ) {
        cells.forEachIndexed { index, cell ->
            if (index > 0) HorizontalDivider(color = MenuBandLine, thickness = 1.dp)
            val isOpen = cell.title == openTitle
            val opened by transition.animateFloat({ androidx.compose.animation.core.tween(MenuBandMillis) }, label = "menuBandCell") {
                if (it == cell.title) 1f else 0f
            }
            val interactions = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val pressed = remember { androidx.compose.animation.core.Animatable(0f) }
            androidx.compose.runtime.LaunchedEffect(interactions) {
                interactions.interactions.collect {
                    if (it is androidx.compose.foundation.interaction.PressInteraction.Press) {
                        pressed.animateTo(1f, androidx.compose.animation.core.tween(50))
                    } else {
                        pressed.animateTo(0f, androidx.compose.animation.core.tween(180))
                    }
                }
            }
            // Pressed, the whole item darkens evenly, from line to line. The usual ring growing from
            // the finger was cut off by the title row, which gets lower while the item opens
            // (maintainer 2026-12-23: “黑色点击效果的范围不太正确”).
            Column(Modifier.fillMaxWidth().drawBehind { drawRect(Color.Black, alpha = .07f * pressed.value) }) {
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(interactionSource = interactions, indication = null) { open = if (isOpen) null else cell.title }
                        .movingPadding(start = start, end = { start() - 4.dp }, top = { 16.dp }, bottom = { 16.dp - 12.dp * opened }),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // The icon of the operation inside, plain in the title's colour as on a dialog's
                    // title: folded, the title alone would not show what the cell does (maintainer
                    // 2026-12-22: “加了却能更直观看到里面的操作是什么”).
                    cell.icon?.let {
                        OperationIconImage(it, cell.titleColor, 18.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        cell.title,
                        color = cell.titleColor,
                        fontSize = QueueTextSize.Body,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (isOpen) "收起" else "展开",
                        tint = SecondaryText,
                        modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = 180f * opened }
                    )
                }
                // Uncovered from its first line down, as on the website: the sentence stays in place.
                transition.AnimatedVisibility(
                    visible = { it == cell.title },
                    enter = androidx.compose.animation.expandVertically(
                        androidx.compose.animation.core.tween(MenuBandMillis), expandFrom = Alignment.Top
                    ) + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(MenuBandMillis)),
                    exit = androidx.compose.animation.shrinkVertically(
                        androidx.compose.animation.core.tween(MenuBandMillis), shrinkTowards = Alignment.Top
                    ) + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(MenuBandMillis * 2 / 3))
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(
                            start = side,
                            end = side,
                            bottom = if (cell.textAction != null) 10.dp else 18.dp
                        )
                    ) {
                        Text(cell.description, color = SecondaryText, fontSize = QueueTextSize.Caption, lineHeight = 17.sp)
                        cell.button?.let {
                            Spacer(Modifier.height(12.dp))
                            MenuBandButton(it, Modifier.fillMaxWidth())
                        }
                        cell.additionalDescription?.let {
                            Text(
                                it,
                                color = SecondaryText,
                                fontSize = QueueTextSize.Caption,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(top = 12.dp)
                            )
                        }
                        cell.additionalButtons.forEach {
                            Spacer(Modifier.height(12.dp))
                            MenuBandButton(it, Modifier.fillMaxWidth())
                        }
                        cell.textAction?.let { MenuBandTextAction(it) }
                    }
                }
            }
        }
    }
}

/** Padding that changes in every frame of an animation: read while measuring, so nothing is composed again. */
private fun Modifier.movingPadding(
    start: () -> androidx.compose.ui.unit.Dp,
    end: () -> androidx.compose.ui.unit.Dp,
    top: () -> androidx.compose.ui.unit.Dp,
    bottom: () -> androidx.compose.ui.unit.Dp = { 0.dp }
): Modifier = layout { measurable, constraints ->
    val left = start().roundToPx()
    val above = top().roundToPx()
    val across = left + end().roundToPx()
    val down = above + bottom().roundToPx()
    val placeable = measurable.measure(constraints.offset(-across, -down))
    layout(constraints.constrainWidth(placeable.width + across), constraints.constrainHeight(placeable.height + down)) {
        placeable.placeRelative(left, above)
    }
}

@Composable
private fun MenuBandRow(cells: List<MenuBandCell>, side: androidx.compose.ui.unit.Dp) {
    val withTextAction = cells.any { it.textAction != null }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        cells.forEachIndexed { index, cell ->
            if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(MenuBandLine))
            Column(
                Modifier.weight(1f).fillMaxHeight().padding(
                    start = if (index == 0) side else 16.dp,
                    end = if (index == cells.lastIndex) side else 16.dp,
                    top = 16.dp,
                    bottom = if (withTextAction) 10.dp else 18.dp
                )
            ) {
                Text(cell.title, color = cell.titleColor, fontSize = QueueTextSize.Body, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(cell.description, color = SecondaryText, fontSize = QueueTextSize.Caption, lineHeight = 17.sp)
                cell.button?.let {
                    Spacer(Modifier.height(12.dp))
                    Spacer(Modifier.weight(1f))
                    MenuBandButton(it, Modifier.fillMaxWidth())
                }
                cell.additionalDescription?.let {
                    Text(
                        it,
                        color = SecondaryText,
                        fontSize = QueueTextSize.Caption,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
                cell.additionalButtons.forEach {
                    Spacer(Modifier.height(12.dp))
                    MenuBandButton(it, Modifier.fillMaxWidth())
                }
                when {
                    cell.textAction != null -> MenuBandTextAction(cell.textAction)
                    // The cells of a row keep their buttons on one line.
                    withTextAction -> Spacer(Modifier.height(46.dp))
                }
            }
        }
    }
}

/** The folded band: the margin of its titles inside the rounded list, and how long it takes to open. */
private val MenuBandListPadding = 16.dp
private const val MenuBandMillis = 220

private val MenuBandLine = Color(0xFFE1E1E6)

@Composable
private fun MenuBandButton(button: BandButton, modifier: Modifier) {
    when (button.kind) {
        BandButtonKind.PRIMARY -> PrimaryButton(button.text, button.onClick, modifier, icon = button.icon)
        BandButtonKind.DANGER -> DangerSecondaryButton(button.text, button.onClick, modifier, icon = button.icon)
        BandButtonKind.BLUE -> SecondaryButton(button.text, button.onClick, modifier)
        BandButtonKind.DISABLED -> {
            val context = LocalContext.current
            Box(
                modifier.height(52.dp).clip(RoundedCornerShape(ControlRadius))
                    .background(DisabledBackground)
                    .clickable {
                        button.onDisabledClick?.invoke() ?: showDisabledActionReason(context, button.text, button.disabledReason)
                    },
                contentAlignment = Alignment.Center
            ) {
                ButtonIconAndText(button.text, button.icon, TertiaryText, QueueTextSize.Control)
            }
        }
    }
}

@Composable
private fun MenuBandTextAction(button: BandButton) {
    val context = LocalContext.current
    val enabled = button.kind != BandButtonKind.DISABLED
    val color = if (enabled) Destructive else TertiaryText
    Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(ControlRadius))
                .clickable {
                    when {
                        enabled -> button.onClick()
                        button.onDisabledClick != null -> button.onDisabledClick.invoke()
                        else -> showDisabledActionReason(context, button.text, button.disabledReason)
                    }
                }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            button.icon?.let {
                OperationIconImage(it, color, 15.dp)
                Spacer(Modifier.width(5.dp))
            }
            Text(button.text, color = color, fontSize = QueueTextSize.Caption, fontWeight = FontWeight.Medium)
        }
    }
}


package com.abcccc.maimaiqueue

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.layout
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Shared by the terminal, the management app and the player app (one look, maintainer 2026-12-22:
 * “整个终端的UI样式不要多变，保持一个样子”; moved from the app module for step 2 of
 * docs/plans/ui-review-implementation-2026-12.md).
 *
 * The parts of the redesigned dialogs (docs/plans/terminal-ui-implementation-2026-12.md, mockups in
 * docs/reviews/personal-menu-independent-2026-12-21/). A dialog is: the top area with the title and
 * one sentence, tinted where the registration's card is tinted, over a line across the whole
 * dialog; then the body: a single choice, small noun headings, what will happen as a result list,
 * and 取消 beside one confirming button whose icon and colour follow the choice; the operations of
 * other people in a grey band across the bottom. Everything is left-aligned; no pills or cards.
 */

/** The line under a dialog's top area, across the whole dialog. */
val DialogZoneLine = Color(0xFFE5E5EA)

/** The tints of a top area, as the registration's card on the home screen is tinted. */
val DialogToneRed = NoShowStatusBackground
val DialogToneTeal = OnlineRegistrationStatusBackground
val DialogToneAmber = AbsenceStatusBackground

/** The strip with the handle at the top of a phone's sheet, coloured as the [DialogTopArea] under it. */
class DialogSheetTop {
    var tone by mutableStateOf<Color?>(null)
}

/** Set by a phone's sheet (AppSheet); null in the terminal's dialogs, which have no handle. */
val LocalDialogSheetTop = compositionLocalOf<DialogSheetTop?> { null }

/**
 * The left and right margin of the parts that pad themselves (top area, body, bands): 24 in the
 * terminal's dialogs; a phone sheet provides its own narrower margin.
 */
val LocalDialogSidePadding = compositionLocalOf { 24.dp }

/** The padding of a dialog drawn with these parts: none, the parts pad themselves. */
val SheetDialogPadding = PaddingValues(0.dp)

/** The top area: title and one sentence; [tone] tints it. A line follows it. */
@Composable
fun DialogTopArea(
    tone: Color? = null,
    /** A dialog that is only a title and a few sentences has no line under its top. */
    line: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val side = LocalDialogSidePadding.current
    // A phone sheet's handle stands above, with its own space, and takes the tint too.
    val sheet = LocalDialogSheetTop.current
    if (sheet != null) {
        DisposableEffect(tone) {
            sheet.tone = tone
            onDispose { sheet.tone = null }
        }
    }
    Column(
        Modifier.fillMaxWidth()
            .then(if (tone != null) Modifier.background(tone) else Modifier)
            .padding(start = side, end = side, top = if (sheet != null) 0.dp else 22.dp, bottom = 20.dp),
        content = content
    )
    // Under a tinted top the line is the colour's edge and runs edge to edge; under a white top it
    // stops at the margins (maintainer 2026-12-22: “第一个分割线还是改成不通首尾吧”).
    if (line) {
        HorizontalDivider(
            Modifier.then(if (tone == null) Modifier.padding(horizontal = side) else Modifier),
            color = DialogZoneLine,
            thickness = 1.dp
        )
    }
}

/** A dialog's title, with the operation's icon left of it where the operation has one. */
@Composable
fun DialogTitle(title: String, icon: OperationIcon? = null, side: String? = null) {
    if (icon != null && side == null) {
        OperationDialogTitle(title, icon)
    } else {
        // A grey label beside the title says where it applies, such as 左侧·机台 A.
        Row(Modifier.heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            icon?.let {
                // The same size and room as OperationDialogTitle gives it.
                val em = with(LocalDensity.current) { QueueTextSize.DialogTitle.toDp() }
                OperationIconImage(it, PrimaryText, em * TITLE_ICON_SIZE_EM, Modifier.titleIconInk(it, em * TITLE_ICON_SIZE_EM, em * TITLE_ICON_INSET_EM))
                Spacer(Modifier.width(em * TITLE_ICON_GAP_EM))
            }
            Text(
                title,
                color = PrimaryText,
                fontSize = QueueTextSize.DialogTitle,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 28.sp,
                modifier = Modifier.weight(1f, fill = false)
            )
            side?.let {
                Spacer(Modifier.width(12.dp))
                Text(it, color = SecondaryText, fontSize = QueueTextSize.Control, lineHeight = 20.sp, maxLines = 1)
            }
        }
    }
}

/** The sentence under the title. */
@Composable
fun DialogLead(
    text: String,
    color: Color = SecondaryText,
    fontWeight: FontWeight = FontWeight.Normal
) {
    Spacer(Modifier.height(6.dp))
    Text(text, color = color, fontSize = QueueTextSize.Body, lineHeight = 20.sp, fontWeight = fontWeight)
}

/** A reminder in the top area, such as the closing grace period's. */
@Composable
fun DialogWarning(text: String) {
    Spacer(Modifier.height(QueueSpacing.M))
    Text(
        text,
        color = WarningText,
        fontSize = QueueTextSize.Caption,
        lineHeight = 19.sp,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(ControlRadius))
            .background(WarningBackground)
            .padding(horizontal = QueueSpacing.L, vertical = 11.dp)
    )
}

/** Everything under the top area, padded as the dialog was before. */
@Composable
fun DialogBody(
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 22.dp,
    top: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier.fillMaxWidth().padding(
            start = LocalDialogSidePadding.current,
            end = LocalDialogSidePadding.current,
            top = top,
            bottom = bottomPadding
        ),
        content = content
    )
}

/**
 * How far a heading or a note starts inside the edge of the lists: nothing in the terminal's
 * dialogs; a phone's sheet starts its text 4 inside the edge of its cards, whose round corners
 * would otherwise leave the text looking outside them (docs/mobile-ui-guide.md).
 */
val LocalDialogTextInset = compositionLocalOf { 0.dp }

/**
 * Whether the lists are outlined: the terminal's are; a phone's sheet tells its cards from the
 * ground by their colour alone, as its pages do.
 */
val LocalDialogListOutline = compositionLocalOf { true }

/** The corner of the lists: the terminal's card radius; a phone's sheet gives its own cards'. */
val LocalDialogListRadius = compositionLocalOf { CardRadius }

/**
 * A small noun heading over a list (12, semibold, grey). [first]: the first thing under the top
 * area or in a column, so no space above it.
 */
@Composable
fun DialogHeading(text: String, first: Boolean = false) {
    if (!first) Spacer(Modifier.height(18.dp))
    Text(
        text,
        color = SecondaryText,
        fontSize = QueueTextSize.Caption,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = LocalDialogTextInset.current)
    )
    Spacer(Modifier.height(QueueSpacing.S))
}

/** A note under a list or a button (12, grey). */
@Composable
fun DialogNote(text: String, color: Color = SecondaryText, top: Dp = 6.dp) {
    Spacer(Modifier.height(top))
    Text(
        text, color = color, fontSize = QueueTextSize.Caption, lineHeight = 17.sp,
        modifier = Modifier.padding(horizontal = LocalDialogTextInset.current)
    )
}

/** The rounded list every list of these dialogs sits in. */
@Composable
fun DialogListBox(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(LocalDialogListRadius.current)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(CardBackground)
            .then(if (LocalDialogListOutline.current) Modifier.border(1.dp, Separator.copy(alpha = .8f), shape) else Modifier),
        content = content
    )
}

/** The line between two rows of a [DialogListBox]. */
@Composable
fun DialogListDivider() {
    HorizontalDivider(color = DialogZoneLine, thickness = 1.dp)
}

/** One option of a single choice. */
data class DialogChoice(
    val key: String,
    val title: String,
    val description: String? = null,
    /** Grey and not choosable; [disabledReason] says why when it is tapped. */
    val enabled: Boolean = true,
    val disabledReason: String? = null,
    /** Choosing it opens something more (the player library): a › at the end. */
    val opensMore: Boolean = false
)

/** A single choice: radio rows, each a name and at most one sentence. */
@Composable
fun DialogChoiceList(
    choices: List<DialogChoice>,
    selected: String?,
    onSelect: (DialogChoice) -> Unit
) {
    val context = LocalContext.current
    DialogListBox {
        choices.forEachIndexed { index, choice ->
            if (index > 0) DialogListDivider()
            val on = choice.key == selected
            Row(
                Modifier.fillMaxWidth()
                    .heightIn(min = MinTouchTarget)
                    .background(if (on) SelectedRowBackground else CardBackground)
                    .clickable {
                        if (choice.enabled) onSelect(choice)
                        else showDisabledActionReason(context, choice.title, choice.disabledReason)
                    }
                    .padding(start = RowMarkStart, end = QueueSpacing.L, top = QueueSpacing.M, bottom = QueueSpacing.M),
                horizontalArrangement = Arrangement.spacedBy(RowMarkGap),
                verticalAlignment = if (choice.description == null) Alignment.CenterVertically else Alignment.Top
            ) {
                DialogRadio(on, choice.enabled, Modifier.padding(top = if (choice.description == null) 0.dp else 1.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        choice.title,
                        color = if (choice.enabled) PrimaryText else TertiaryText,
                        fontSize = QueueTextSize.Control,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Medium
                    )
                    choice.description?.let {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            it,
                            color = if (choice.enabled) SecondaryText else TertiaryText,
                            fontSize = QueueTextSize.Caption,
                            lineHeight = 17.sp
                        )
                    }
                }
                if (choice.opensMore) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = FaintMarkColor,
                        modifier = Modifier.size(20.dp).align(Alignment.CenterVertically)
                    )
                }
            }
        }
    }
}

/** The radio of a [DialogChoiceList]: a grey ring, or a thick blue ring when chosen. */
@Composable
fun DialogRadio(selected: Boolean, enabled: Boolean = true, modifier: Modifier = Modifier) {
    Box(
        modifier.size(20.dp).clip(CircleShape)
            .background(if (enabled) CardBackground else DisabledBackground)
            .border(if (selected) 6.dp else 2.dp, if (selected) SystemBlue else FaintMarkColor, CircleShape)
    )
}

/** A line under a result row's nickname, in its colour (grey unless the outcome needs one). */
data class ResultOutcome(val text: String, val color: Color = SecondaryText)

/** The small button at the end of a result row, such as 扫码签到 of an online registration. */
data class ResultRowAction(
    val text: String,
    val icon: OperationIcon,
    val onClick: () -> Unit
)

/** A home position card drawn inside a result row: its label and the nicknames only (乙). */
data class ResultPositionCard(val label: String, val nicknames: List<String>)

/**
 * One row of what will happen. A registration's nickname heads its row with its outcomes under
 * it, one a line; a change of a place (not of a registration) is [place], a plain sentence, so
 * that it never reads as a nickname.
 */
data class ResultRow(
    val icon: OperationIcon? = null,
    val iconColor: Color = PrimaryText,
    val name: String? = null,
    val outcomes: List<ResultOutcome> = emptyList(),
    val place: String? = null,
    val action: ResultRowAction? = null,
    val card: ResultPositionCard? = null
)

/**
 * What will happen, as a list: one row for each registration or place. When any row has an icon,
 * every row keeps the icon's column, so nicknames line up; a list without icons has no such column
 * (mockup: 调整等待顺序).
 */
@Composable
fun DialogResultList(rows: List<ResultRow>) {
    val iconColumn = rows.any { it.icon != null }
    DialogListBox {
        rows.forEachIndexed { index, row ->
            if (index > 0) DialogListDivider()
            Column(
                Modifier.fillMaxWidth().heightIn(min = 45.dp).padding(
                    start = if (iconColumn) RowMarkStart else QueueSpacing.L,
                    end = QueueSpacing.L,
                    top = QueueSpacing.M,
                    bottom = QueueSpacing.M
                )
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(RowMarkGap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (iconColumn) {
                        Box(
                            Modifier.width(20.dp).align(Alignment.Top).padding(top = 1.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            row.icon?.let { OperationIconImage(it, row.iconColor, 18.dp) }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        if (row.place != null) {
                            Text(row.place, color = PrimaryText, fontSize = QueueTextSize.Body, lineHeight = 20.sp)
                        } else {
                            row.name?.let {
                                Text(
                                    it,
                                    color = PrimaryText,
                                    fontSize = QueueTextSize.Control,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            row.outcomes.forEachIndexed { outcomeIndex, outcome ->
                                Spacer(Modifier.height(if (outcomeIndex == 0) 1.dp else 2.dp))
                                Text(
                                    outcome.text,
                                    color = outcome.color,
                                    fontSize = QueueTextSize.Caption,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }
                    row.action?.let { ResultRowButton(it) }
                }
                row.card?.let { card ->
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        ResultCard(card)
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultRowButton(action: ResultRowAction) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.height(40.dp).clip(shape)
            .background(OnlineRegistrationStatusBackground)
            .border(1.dp, OnlineRegistrationStatusColor.copy(alpha = .24f), shape)
            .clickable(onClick = action.onClick)
            .padding(horizontal = QueueSpacing.M),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OperationIconImage(action.icon, OnlineRegistrationStatusColor, 15.dp)
        Spacer(Modifier.width(5.dp))
        Text(
            action.text,
            color = OnlineRegistrationStatusColor,
            fontSize = QueueTextSize.Caption,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

/** The next group as the home screen draws its position, with the nicknames only. */
@Composable
private fun ResultCard(card: ResultPositionCard) {
    val shape = RoundedCornerShape(CardRadius)
    Column(
        Modifier.width(300.dp).clip(shape).background(PositionBackground)
            .border(1.dp, Color(0xFFE1E1E6), shape)
            .padding(10.dp)
    ) {
        Text(
            card.label,
            color = SecondaryText,
            fontSize = QueueTextSize.Label,
            modifier = Modifier.padding(start = 2.dp)
        )
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            card.nicknames.forEach { nickname ->
                val tileShape = RoundedCornerShape(ControlRadius)
                Text(
                    nickname,
                    color = PrimaryText,
                    fontSize = QueueTextSize.Body,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).clip(tileShape).background(CardBackground)
                        .border(1.dp, Color(0xFFEBEBEF), tileShape)
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                )
            }
        }
    }
}

/** How a dialog's confirming button looks: blue, red (removing something), or grey (not yet). */
/** SECONDARY: a white button with blue text, for a way on that is not the dialog's answer (查看这份登记). */
enum class ConfirmKind { PRIMARY, DESTRUCTIVE, DISABLED, SECONDARY }

/**
 * 取消 beside the confirming button, the same height, 12 apart. The button says 确认 with the
 * operation's icon (maintainer, 21 December), or the name of what it does where that differs from
 * the title. [top]: 14 after a note, 18 otherwise.
 */
@Composable
fun DialogActions(
    confirmText: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    kind: ConfirmKind = ConfirmKind.PRIMARY,
    icon: OperationIcon? = null,
    disabledReason: String? = null,
    cancelText: String = "取消",
    top: Dp = 18.dp
) {
    Spacer(Modifier.height(top))
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(QueueSpacing.M)
    ) {
        SecondaryButton(cancelText, onCancel, Modifier.weight(1f).fillMaxHeight())
        when (kind) {
            ConfirmKind.DESTRUCTIVE -> DestructiveButton(confirmText, onConfirm, Modifier.weight(1f), icon = icon)
            ConfirmKind.PRIMARY -> PrimaryButton(confirmText, onConfirm, Modifier.weight(1f), icon = icon)
            ConfirmKind.DISABLED -> PrimaryButton(
                confirmText,
                onConfirm,
                Modifier.weight(1f),
                enabled = false,
                disabledReason = disabledReason,
                icon = icon
            )
            ConfirmKind.SECONDARY -> SecondaryButton(confirmText, onConfirm, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/** A lone button that fills the row, such as 关闭 or 我知道了. */
@Composable
fun DialogSingleAction(
    text: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    top: Dp = 18.dp
) {
    Spacer(Modifier.height(top))
    if (primary) PrimaryButton(text, onClick, Modifier.fillMaxWidth())
    else SecondaryButton(text, onClick, Modifier.fillMaxWidth())
}

/** Two columns of a wide dialog (880): what to choose left, what will happen and the buttons right. */
@Composable
fun DialogColumns(
    left: @Composable ColumnScope.() -> Unit,
    right: @Composable ColumnScope.() -> Unit,
    /** Both columns as tall as the taller one, so a Spacer(weight) puts the buttons at the bottom. */
    matchHeights: Boolean = false
) {
    Row(
        Modifier.fillMaxWidth().then(if (matchHeights) Modifier.height(IntrinsicSize.Min) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        val column = if (matchHeights) Modifier.fillMaxHeight() else Modifier
        Column(Modifier.weight(1f).then(column), content = left)
        Column(Modifier.weight(1f).then(column), content = right)
    }
}

/** A button inside the grey band: white with red text by default, blue, or grey. */
enum class BandButtonKind { PRIMARY, DANGER, BLUE, DISABLED }

data class BandButton(
    val text: String,
    val onClick: () -> Unit,
    val icon: OperationIcon? = null,
    val kind: BandButtonKind = BandButtonKind.DANGER,
    val disabledReason: String? = null,
    /**
     * What a tap on the grey button does instead of saying [disabledReason], such as the phone's
     * 在现场扫码后可以操作 opening the scan.
     */
    val onDisabledClick: (() -> Unit)? = null
)

/** One cell of the grey band: a “……时” condition, one sentence, and its buttons. */
data class BandCell(val title: String, val description: String, val buttons: List<BandButton>)

/**
 * The grey band across the bottom of a dialog for what other people do. One cell with one button
 * puts the button beside the text; otherwise the buttons sit side by side under the text, and two
 * cells sit side by side split by a line.
 */
@Composable
fun DialogBand(cells: List<BandCell>) {
    val side = LocalDialogSidePadding.current
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = BandLine, thickness = 1.dp)
        val single = cells.singleOrNull()
        if (single != null && single.buttons.size == 1) {
            Row(
                Modifier.fillMaxWidth().background(PageBackground)
                    .padding(horizontal = side, vertical = QueueSpacing.L),
                horizontalArrangement = Arrangement.spacedBy(QueueSpacing.L),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) { BandText(single) }
                BandCellButton(single.buttons.single(), Modifier.width(220.dp))
            }
        } else {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(PageBackground)) {
                cells.forEachIndexed { index, cell ->
                    if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(BandLine))
                    Column(
                        Modifier.weight(1f).fillMaxHeight().padding(
                            start = if (index == 0) side else QueueSpacing.L,
                            end = if (index == cells.lastIndex) side else QueueSpacing.L,
                            top = QueueSpacing.L,
                            bottom = 18.dp
                        )
                    ) {
                        BandText(cell)
                        Spacer(Modifier.height(QueueSpacing.M))
                        Spacer(Modifier.weight(1f))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(QueueSpacing.M)) {
                            cell.buttons.forEach { BandCellButton(it, Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

/** The line above the grey band and between its cells. */
private val BandLine = Color(0xFFE1E1E6)

@Composable
private fun BandText(cell: BandCell) {
    Text(cell.title, color = PrimaryText, fontSize = QueueTextSize.Body, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(QueueSpacing.XS))
    Text(cell.description, color = SecondaryText, fontSize = QueueTextSize.Caption, lineHeight = 17.sp)
}

@Composable
private fun BandCellButton(button: BandButton, modifier: Modifier) {
    when (button.kind) {
        BandButtonKind.PRIMARY -> PrimaryButton(button.text, button.onClick, modifier, icon = button.icon)
        BandButtonKind.DANGER -> DangerSecondaryButton(button.text, button.onClick, modifier, icon = button.icon)
        BandButtonKind.BLUE -> SecondaryButton(button.text, button.onClick, modifier)
        BandButtonKind.DISABLED -> {
            // Grey, with its icon; tapping says why it cannot be used.
            val context = LocalContext.current
            Box(
                modifier.height(52.dp).clip(RoundedCornerShape(ControlRadius))
                    .background(DisabledBackground)
                    .clickable { showDisabledActionReason(context, button.text, button.disabledReason) },
                contentAlignment = Alignment.Center
            ) {
                ButtonIconAndText(button.text, button.icon, TertiaryText, QueueTextSize.Control)
            }
        }
    }
}

/**
 * Content of a dialog's body drawn across the whole dialog, over the body's margins ([side] each):
 * the grey band of the menus (情形), which pads itself by the same margin.
 */
fun Modifier.overSideMargins(side: Dp): Modifier = layout { measurable, constraints ->
    val extra = side.roundToPx() * 2
    val widened = if (constraints.hasBoundedWidth) {
        constraints.copy(minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra)
    } else {
        constraints
    }
    val placeable = measurable.measure(widened)
    layout((placeable.width - extra).coerceIn(constraints.minWidth, constraints.maxWidth), placeable.height) {
        placeable.place(-extra / 2, 0)
    }
}

/**
 * One 情形 (a “……时” title, folded, with its sentence and button inside) in a dialog's body, such as
 * the way to record a no-show under the reminder of 移除这份登记: the same control as in the menus,
 * not a grey box of its own (maintainer 2026-12-22: “应该是把灰框改成情形控件”).
 */
@Composable
fun DialogSituation(title: String, text: String, button: BandButton) {
    Column(Modifier.overSideMargins(LocalDialogSidePadding.current)) {
        MenuBand(listOf(listOf(MenuBandCell(title, text, button))), top = 12.dp, foldable = true)
    }
}

// ---------- facts, prose and codes (mockups confirmations.html, info-dialogs.html) ----------

/** One row of [DialogFacts]: the name in grey, the value left-aligned in its own column. */
data class DialogFact(
    val name: String,
    val value: String,
    val color: Color = PrimaryText,
    /** A line of small text under the value. */
    val detail: String? = null,
    /** A small button at the row's end, such as 检查更新. */
    val action: Pair<String, () -> Unit>? = null,
    /** Makes the whole row open something; it then ends in ›. */
    val onClick: (() -> Unit)? = null,
    /** Drawn under the value, such as the preview's progress bar. */
    val below: (@Composable () -> Unit)? = null
)

/** Facts as a list: names in their own column, every value left-aligned (all information left-aligned). */
@Composable
fun DialogFacts(facts: List<DialogFact>, nameWidth: Dp = 112.dp, modifier: Modifier = Modifier) {
    if (facts.isEmpty()) return
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.fillMaxWidth().clip(shape).border(1.dp, Color(0xCCD2D2D7), shape)) {
        facts.forEachIndexed { index, fact ->
            if (index > 0) HorizontalDivider(color = DialogZoneLine, thickness = 1.dp)
            Row(
                Modifier.fillMaxWidth()
                    .then(fact.onClick?.let { Modifier.clickable(onClick = it) } ?: Modifier)
                    .heightIn(min = 45.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    fact.name,
                    color = SecondaryText,
                    fontSize = QueueTextSize.Caption,
                    lineHeight = 20.sp,
                    modifier = Modifier.width(nameWidth).align(Alignment.Top)
                )
                Column(Modifier.weight(1f)) {
                    Text(fact.value, color = fact.color, fontSize = QueueTextSize.Body, lineHeight = 20.sp)
                    fact.detail?.let {
                        Text(it, color = SecondaryText, fontSize = QueueTextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    fact.below?.invoke()
                }
                fact.action?.let { (text, onClick) ->
                    Box(
                        Modifier.height(36.dp).clip(RoundedCornerShape(10.dp))
                            .border(1.dp, SystemBlue.copy(alpha = .3f), RoundedCornerShape(10.dp))
                            .clickable(onClick = onClick)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text, color = SystemBlue, fontSize = QueueTextSize.Caption, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (fact.onClick != null) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = TertiaryText.copy(alpha = .6f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/** Body text: paragraphs, 14 sp, 12 apart; a paragraph may be a plain list with its lead-in sentence. */
@Composable
fun DialogProse(
    paragraphs: List<String>,
    top: Dp = 16.dp,
    bullets: List<String> = emptyList(),
    color: Color = PrimaryText
) {
    Column(Modifier.padding(top = top).fillMaxWidth()) {
        paragraphs.forEachIndexed { index, text ->
            if (index > 0) Spacer(Modifier.height(12.dp))
            Text(text, color = color, fontSize = QueueTextSize.Body, lineHeight = 22.sp)
        }
        bullets.forEachIndexed { index, item ->
            Row(Modifier.padding(top = if (index == 0) 4.dp else 4.dp)) {
                Box(Modifier.padding(start = 2.dp, top = 9.dp).size(4.dp).clip(CircleShape).background(SecondaryText))
                Spacer(Modifier.width(8.dp))
                Text(item, color = PrimaryText, fontSize = QueueTextSize.Body, lineHeight = 22.sp)
            }
        }
    }
}

/** A code on the left, what to know about it on the right; the right column's last part sits at its foot. */
@Composable
fun DialogQrLayout(
    qr: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        qr()
        Column(Modifier.weight(1f).fillMaxHeight(), content = content)
    }
}

/** A sentence with a spinner before it, for a dialog that waits. */
@Composable
fun DialogWaitLine(text: String) {
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.CircularProgressIndicator(
            Modifier.size(20.dp),
            color = SystemBlue,
            trackColor = SystemBlue.copy(alpha = .18f),
            strokeWidth = 3.dp
        )
        Spacer(Modifier.width(10.dp))
        Text(text, color = SecondaryText, fontSize = QueueTextSize.Body, lineHeight = 20.sp)
    }
}

/** A single choice of short names, two to a row (mockup confirmations.html, 报告机台停止使用). */
@Composable
fun DialogChoiceGrid(
    choices: List<DialogChoice>,
    selected: String?,
    onSelect: (DialogChoice) -> Unit
) {
    DialogListBox {
        choices.chunked(2).forEachIndexed { rowIndex, row ->
            if (rowIndex > 0) DialogListDivider()
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                row.forEachIndexed { index, choice ->
                    if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(DialogZoneLine))
                    val on = choice.key == selected
                    Row(
                        Modifier.weight(1f).fillMaxHeight()
                            .heightIn(min = MinTouchTarget)
                            .background(if (on) SelectedRowBackground else CardBackground)
                            .clickable { onSelect(choice) }
                            .padding(horizontal = QueueSpacing.L, vertical = QueueSpacing.M),
                        horizontalArrangement = Arrangement.spacedBy(QueueSpacing.L),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DialogRadio(on)
                        Text(choice.title, color = PrimaryText, fontSize = QueueTextSize.Control, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** A field with its name above and one line of help under it (mockup: 原因说明（选填）, 昵称). */
@Composable
fun DialogTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String? = null,
    hint: String? = null,
    isError: Boolean = false,
    top: Dp = 14.dp
) {
    Column(Modifier.padding(top = top).fillMaxWidth()) {
        Text(label, color = SecondaryText, fontSize = QueueTextSize.Caption, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        androidx.compose.material3.OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder?.let { { Text(it, color = TertiaryText) } },
            singleLine = true,
            isError = isError,
            shape = RoundedCornerShape(ControlRadius),
            colors = playerProfileTextFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        hint?.let {
            Text(
                it,
                color = if (isError) Destructive else SecondaryText,
                fontSize = QueueTextSize.Caption,
                lineHeight = 17.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

/** A statement the operator ticks before 确认 (mockup .tick.cons): a white box with a tick box. */
@Composable
fun DialogConsent(checked: Boolean, text: String, onToggle: () -> Unit, top: Dp = 14.dp) {
    val shape = RoundedCornerShape(CardRadius)
    Row(
        Modifier.padding(top = top).fillMaxWidth().clip(shape).background(CardBackground)
            .border(1.dp, Separator.copy(alpha = .8f), shape)
            .clickable(onClick = onToggle)
            .padding(start = RowMarkStart, end = QueueSpacing.L, top = QueueSpacing.M, bottom = QueueSpacing.M),
        // The sentence starts where the text of a choice list above it does.
        horizontalArrangement = Arrangement.spacedBy(RowMarkGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TickBox(checked)
        Text(text, color = PrimaryText, fontSize = QueueTextSize.Body, lineHeight = 20.sp)
    }
}

/** A row that opens something: a name, one sentence and ›; grey with the reason when not available. */
@Composable
fun DialogNavItem(
    title: String,
    /** The line under the title; empty for a row that shows its title alone (⋮ 更多). */
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    disabledReason: String? = null,
    /** Drawn before the title in the title's colour, such as 操作日志's icon. */
    icon: OperationIcon? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null
) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .then(
                if (below == null) {
                    Modifier.clickable {
                        if (enabled) onClick() else showDisabledActionReason(context, title, disabledReason)
                    }
                } else {
                    Modifier
                }
            )
            .padding(horizontal = QueueSpacing.L, vertical = QueueSpacing.M),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                icon?.let {
                    OperationIconImage(it, if (enabled) PrimaryText else TertiaryText, 18.dp)
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    title,
                    color = if (enabled) PrimaryText else TertiaryText,
                    fontSize = QueueTextSize.Control,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (description.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    description,
                    color = if (enabled) SecondaryText else TertiaryText,
                    fontSize = QueueTextSize.Caption,
                    lineHeight = 17.sp
                )
            }
            below?.invoke(this)
        }
        if (below == null && enabled) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = FaintMarkColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * A machine name in running text kept on one line: 左侧·机台 A never breaks as 左侧·机 over 台 A
 * (word joiners and no-break spaces, as operationCircleLabel does for button names).
 */
fun keepTogether(text: String): String = text.replace(' ', '\u00A0').toList().joinToString("\u2060")

/** The colours of a text field in the terminal, the management app and the player app. */
@Composable
fun playerProfileTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = PrimaryText,
    unfocusedTextColor = PrimaryText,
    focusedBorderColor = SystemBlue,
    unfocusedBorderColor = InputBorder,
    focusedLabelColor = SystemBlue,
    unfocusedLabelColor = SecondaryText,
    focusedPlaceholderColor = SecondaryText,
    unfocusedPlaceholderColor = SecondaryText,
    focusedSupportingTextColor = SecondaryText,
    unfocusedSupportingTextColor = SecondaryText,
    focusedContainerColor = CardBackground,
    unfocusedContainerColor = CardBackground,
    cursorColor = SystemBlue
)

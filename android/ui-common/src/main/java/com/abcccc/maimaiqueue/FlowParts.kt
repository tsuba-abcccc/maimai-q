package com.abcccc.maimaiqueue

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.first

// The parts of a step page and of a detail view the terminal and the player app share: list rows,
// badges, the buttons of a step, detail rows, note cards, tick rows, pills and the stepper button.
// Moved from QueueTerminalUi.kt unchanged (plan step 3); only `private` became public. The
// two-pane step page itself stays with the terminal: the phone shows one column.

/**
 * One choice in a [FlowListGroup]: an optional leading mark, a title with one line of
 * explanation, and an optional trailing mark. The hairline above starts under the text.
 */
@Composable
fun FlowListRow(
    title: String,
    /** Null where the title says it all. */
    description: String?,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    /** Start of the hairline above this row; null for the first row of a group. */
    dividerInset: Dp? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    disabledReason: String? = null,
    /** What the explanation of a grey row is about; the title unless that reads badly. */
    disabledActionTitle: String = title,
    titleBadge: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** A nested tick box follows inside the same row, 10 dp below its text block. */
    continuesBelow: Boolean = false,
    /** The explanation's colour when it states a status, such as a stopped machine's amber. */
    descriptionColor: Color? = null
) {
    val context = LocalContext.current
    // The same row as a dialog's choice list (DialogChoiceList, the one of 延后游玩): maintainer,
    // 2026-12-22, “请把他们统一。我喜欢延后游玩里那个样式的”.
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = MinTouchTarget)
                .background(if (selected) SelectedRowBackground else Color.Transparent)
                .clickable {
                    if (enabled) onClick() else showDisabledActionReason(context, disabledActionTitle, disabledReason)
                }
                .padding(
                    start = if (leading != null) RowMarkStart else QueueSpacing.L,
                    end = QueueSpacing.L,
                    top = QueueSpacing.M,
                    bottom = if (continuesBelow) 10.dp else QueueSpacing.M
                ),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(RowMarkGap)
        ) {
            leading?.let { mark ->
                Box(Modifier.padding(top = 1.dp)) { mark() }
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        color = if (enabled) PrimaryText else TertiaryText,
                        fontSize = QueueTextSize.Control,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Medium
                    )
                    titleBadge?.let { badge ->
                        Spacer(Modifier.width(QueueSpacing.S))
                        FlowBadge(badge)
                    }
                }
                if (description != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        description,
                        color = descriptionColor ?: if (enabled) SecondaryText else TertiaryText,
                        fontSize = QueueTextSize.Caption,
                        lineHeight = 17.sp
                    )
                }
            }
            trailing?.let { end -> Box(Modifier.align(Alignment.CenterVertically)) { end() } }
        }
        if (dividerInset != null) {
            // Across the whole row, as between the rows of a dialog's choice list.
            HorizontalDivider(Modifier.align(Alignment.TopStart), color = Color(0xFFE5E5EA), thickness = 1.dp)
        }
    }
}

/**
 * An operation's icon in front of a row: plain, in the title's colour, in the column of the radio
 * dots. Never on a tinted tile (maintainer 2026-12-22: “改成黑色和文字一个颜色去掉低衬”).
 */
@Composable
fun FlowRowIcon(icon: OperationIcon, enabled: Boolean = true) {
    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
        OperationIconImage(icon, if (enabled) PrimaryText else TertiaryText, 20.dp)
    }
}

@Composable
fun FlowBadge(text: String) {
    Text(
        text,
        color = SystemBlue,
        fontSize = QueueTextSize.Label,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 15.sp,
        modifier = Modifier.clip(RoundedCornerShape(100.dp)).background(SoftBlue)
            .padding(horizontal = QueueSpacing.S, vertical = 2.dp)
    )
}

@Composable
fun FlowGreyBadge(text: String) {
    Text(
        text,
        color = SecondaryText,
        fontSize = QueueTextSize.Label,
        fontWeight = FontWeight.Medium,
        lineHeight = 15.sp,
        modifier = Modifier.clip(RoundedCornerShape(100.dp)).background(NeutralBadgeBackground)
            .padding(horizontal = QueueSpacing.S, vertical = 3.dp)
    )
}

/** The main button of a step page: as wide as its words, not the whole column. */
@Composable
fun FlowPrimaryButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    disabledReason: String? = null,
    /** The operation's icon, when the step ends in a key operation (组成固定组合). */
    icon: OperationIcon? = null
) {
    val context = LocalContext.current
    Box(
        Modifier.height(48.dp).clip(RoundedCornerShape(12.dp))
            .background(if (enabled) SystemBlue else DisabledBackground)
            .clickable { if (enabled) onClick() else showDisabledActionReason(context, text, disabledReason) }
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        ButtonIconAndText(text, icon, if (enabled) Color.White else TertiaryText, QueueTextSize.Control)
    }
}

/** The second button of a step page, to the left of the main one. */
@Composable
fun FlowSecondaryButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    disabledReason: String? = null
) {
    val context = LocalContext.current
    Box(
        Modifier.height(48.dp).clip(RoundedCornerShape(12.dp))
            .background(if (enabled) SoftBlue else DisabledBackground)
            .clickable { if (enabled) onClick() else showDisabledActionReason(context, text, disabledReason) }
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (enabled) SystemBlue else TertiaryText,
            fontSize = QueueTextSize.Control,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** A label and its value in a [FlowListGroup], read-only. */
@Composable
fun FlowDetailRow(
    label: String,
    value: String,
    first: Boolean = false,
    valueColor: Color = PrimaryText
) {
    FlowDetailRow(label, first) {
        Text(value, color = valueColor, fontSize = QueueTextSize.Control, lineHeight = 21.sp)
    }
}

@Composable
fun FlowDetailRow(label: String, first: Boolean = false, value: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .padding(horizontal = QueueSpacing.L, vertical = QueueSpacing.M),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // One line height for label and value, so Latin and CJK text sit on the same centre line.
            Text(
                label,
                color = SecondaryText,
                fontSize = QueueTextSize.Caption,
                lineHeight = 21.sp,
                modifier = Modifier.width(128.dp)
            )
            Box(Modifier.weight(1f)) { value() }
        }
        if (!first) {
            HorizontalDivider(
                Modifier.align(Alignment.TopStart).padding(start = FlowTextDividerInset),
                color = Separator.copy(alpha = .6f)
            )
        }
    }
}

/** A short explanation on a white card, such as what a flow will and will not change. */
@Composable
fun FlowNoteCard(title: String, text: String) {
    val shape = RoundedCornerShape(CardRadius)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(CardBackground).border(1.dp, Separator, shape)
            .padding(horizontal = QueueSpacing.L, vertical = 14.dp)
    ) {
        Text(title, color = PrimaryText, fontSize = QueueTextSize.Control, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(QueueSpacing.XS))
        Text(text, color = SecondaryText, fontSize = QueueTextSize.Caption, lineHeight = 17.sp)
    }
}

@Composable
fun StepperButton(increase: Boolean, onClick: () -> Unit, enabled: Boolean) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
            .background(if (enabled) SoftBlue else DisabledBackground)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (increase) Icons.Default.Add else MinusIcon,
            contentDescription = if (increase) "增加" else "减少",
            tint = if (enabled) SystemBlue else TertiaryText,
            modifier = Modifier.size(22.dp)
        )
    }
}

/**
 * The tick box of a step page, under a choice list: the tick box and the sentence start where the
 * list's radio and text do (FlowListRow).
 */
@Composable
fun FlowCheckRow(checked: Boolean, text: String, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PageBackground)
            .clickable(onClick = onToggle).padding(start = RowMarkStart, end = QueueSpacing.L, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TickBox(checked)
        Spacer(Modifier.width(RowMarkGap))
        Text(text, color = PrimaryText, fontSize = QueueTextSize.Body, lineHeight = 20.sp)
    }
}

/**
 * A tag that carries its own action in blue (临时登记 · 认领, 玩家资料 · 编辑). The whole tag is the
 * tappable area, at least 48 high (docs/ui-guide.md), while it looks no bigger than other tags.
 */
@Composable
fun ActionPill(
    label: String,
    action: String,
    enabled: Boolean = true,
    disabledReason: String? = null,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Box(
        Modifier.heightIn(min = MinTouchTarget)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (enabled) onClick() else showDisabledActionReason(context, action, disabledReason)
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier.clip(RoundedCornerShape(100.dp))
                .background(PageBackground)
                .padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = SecondaryText, fontSize = QueueTextSize.Label)
            Spacer(Modifier.width(6.dp))
            Box(Modifier.width(1.dp).height(10.dp).background(Separator))
            Spacer(Modifier.width(6.dp))
            Text(
                action,
                color = if (enabled) SystemBlue else TertiaryText,
                fontSize = QueueTextSize.Label,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun DetailPill(
    text: String,
    color: Color = SecondaryText,
    backgroundColor: Color = PageBackground
) {
    Text(
        text,
        color = color,
        fontSize = QueueTextSize.Label,
        modifier = Modifier.clip(RoundedCornerShape(100.dp)).background(backgroundColor)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    )
}

/** A heading such as 其他方式 that separates a second group of choices. */
@Composable
fun FlowSectionLabel(
    text: String,
    /** A few words after the heading, such as 按推荐排序. */
    caption: String? = null,
    top: Dp = QueueSpacing.L
) {
    // The one heading of a page's sections (maintainer, 2026-12-22: one look): a noun, 12 grey,
    // and a line to the edge (review item 10).
    Row(Modifier.fillMaxWidth().padding(top = top), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = SecondaryText, fontSize = QueueTextSize.Caption, fontWeight = FontWeight.SemiBold)
        if (caption != null) {
            Spacer(Modifier.width(QueueSpacing.S))
            Text(caption, color = TertiaryText, fontSize = QueueTextSize.Caption)
        }
        Spacer(Modifier.width(10.dp))
        HorizontalDivider(Modifier.weight(1f), color = Separator.copy(alpha = .72f))
    }
}

/**
 * Why the main button of a step's buttons is grey, to its left: orange, as on the join pages
 * (docs/ui-guide.md: a grey control says why).
 */
@Composable
fun RowScope.FlowBlockedReason(text: String) {
    Text(
        text,
        color = WarningText,
        fontSize = QueueTextSize.Body,
        lineHeight = 20.sp,
        modifier = Modifier.weight(1f)
    )
    Spacer(Modifier.width(QueueSpacing.L))
}

/** An explanation under a step's content: grey, or orange when it warns, or red when it blocks. */
@Composable
fun FlowNote(text: String, color: Color = SecondaryText) {
    Text(
        text,
        color = color,
        fontSize = QueueTextSize.Caption,
        lineHeight = 17.sp,
        modifier = Modifier.fillMaxWidth().padding(top = QueueSpacing.M)
    )
}

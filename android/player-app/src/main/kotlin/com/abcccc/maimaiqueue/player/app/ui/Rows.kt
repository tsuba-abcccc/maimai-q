package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.DisabledText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.FaintMarkColor
import com.abcccc.maimaiqueue.OperationIconPath
import com.abcccc.maimaiqueue.strokeIcon
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.Separator
import com.abcccc.maimaiqueue.ActionColor
import com.abcccc.maimaiqueue.playerColors
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.TickIcon
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Switch

// The rows of every list of the app (docs/mobile-ui-guide.md, 列表行). They are the app's own and not
// the component library's, because a row's words must go through the app's own Text: it gives the
// separator “·” its room (0.86 em with the room on its two sides) and the space between Chinese
// and Latin characters, which a library row, taking a plain string, cannot.

/** A row's text is 16 from the card's sides; its first and last line are 12 from the row's edges. */
internal val RowInsideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp)

/** A row is never lower than this, so that a row of one line is still easy to press. */
internal val RowMinHeight = 52.dp

/**
 * What a screen reader says of something grey that can still be pressed to hear why. Not
 * “disabled”: a screen reader does not press what is disabled, and the reason would stay unheard.
 */
internal const val NOT_AVAILABLE = "不可用"

/** From a picture before a row's words (an avatar) to the words. An icon has [RowIconGap]. */
internal val RowPictureGap = 12.dp

/** From the icon before a row's words to the words (a title has 12). */
internal val RowIconGap = 8.dp

/**
 * The hairline between the rows of a card, from edge to edge of the card (docs/mobile-ui-guide.md,
 * 间距、圆角和分隔). Every row draws it under itself; the card ([FormCard]) covers the one under
 * its last row, so a row need not know whether another follows.
 */
internal fun Modifier.rowDivider(on: Boolean = true, dashed: Boolean = false): Modifier = if (!on) this else composed {
    val line = Separator
    drawBehind {
        val width = 1f
        val y = size.height - width / 2
        val dash = if (dashed) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())) else null
        drawLine(line, Offset(0f, y), Offset(size.width, y), width, pathEffect = dash)
    }
}

/**
 * The one › of the app: a row or a card that opens something. Grey, since it is a sign and not a
 * button of its own. Its box is cut to the drawing, so the drawing ends on the text line as a tick
 * does, whatever blank the icon carries inside its own box.
 */
@Composable
internal fun Chevron(modifier: Modifier = Modifier, tint: Color = FaintMarkColor) {
    Box(modifier.size(width = 6.dp, height = 20.dp), contentAlignment = Alignment.Center) {
        Icon(ChevronIcon, contentDescription = null, tint = tint, modifier = Modifier.requiredSize(20.dp))
    }
}

/** The mark of a row that opens in place: the same ›, turned down, and up once the row is open. */
@Composable
internal fun FoldMark(open: Boolean) {
    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 270f else 90f, label = "fold")
    // Turned, the drawing is 10 across: its box is as wide, so that it ends on the text line.
    Box(Modifier.size(width = 10.dp, height = 20.dp), contentAlignment = Alignment.Center) {
        Icon(ChevronIcon, contentDescription = null, tint = FaintMarkColor, modifier = Modifier.requiredSize(20.dp).graphicsLayer { rotationZ = turn })
    }
}

/** Drawn from 9.3 to 14.7 of its 24 box, the weight of the app's own icons. */
private val ChevronIcon by lazy { strokeIcon("Chevron", OperationIconPath("M9.3 6.6 14.7 12l-5.4 5.4")) }

/** The one tick of a chosen row, at the row's end. A row that is not chosen has no mark. */
@Composable
internal fun RowTick(modifier: Modifier = Modifier, tint: Color = ActionColor) {
    // The tick is drawn from 4.5 to 19.5 of its 24 box: cut to the drawing as [Chevron] is.
    Box(modifier.size(width = 13.dp, height = 20.dp), contentAlignment = Alignment.Center) {
        Icon(TickIcon, contentDescription = null, tint = tint, modifier = Modifier.requiredSize(20.dp))
    }
}

/** The most a row's name, or its value, takes when both stand on one line: not quite half the screen. */
@Composable
private fun rowShare(): Dp = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * .44f).dp

/**
 * A value ends on the line by what is seen: a closing mark of full width (“1.6.0（构建 20）”) has an
 * empty right half, which “halt” takes away where the phone's font can.
 */
private fun endAligned(value: String): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
    append(value)
    if (value.lastOrNull()?.let { it in "）”’》」』】。，" } == true) {
        addStyle(androidx.compose.ui.text.SpanStyle(fontFeatureSettings = "halt"), value.length - 1, value.length)
    }
}

/** The whole row toggles. Long privacy conditions use the width below the switch. */
@Composable
internal fun PrivacySwitchRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListRow(
        title = title,
        modifier = Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange),
        endActions = { Switch(checked = checked, onCheckedChange = null, enabled = true) },
        bottomAction = {
            Text(description, color = SecondaryText, style = playerTextStyles.body2, modifier = Modifier.padding(top = 4.dp))
        }
    )
}

/** The value a row shows at its end: what is set now. */
@Composable
internal fun RowValue(value: String, color: Color = SecondaryText, maxWidth: Dp = rowShare()) {
    Text(
        endAligned(value), color = color, style = playerTextStyles.body1, textAlign = TextAlign.End, maxLines = 2,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        modifier = Modifier.widthIn(max = maxWidth),
    )
}

/**
 * A row with its own content: [startAction] before it, [endActions] and the › ([arrow]) after it.
 * With [onClick] the whole row is pressed.
 */
@Composable
internal fun ListRow(
    modifier: Modifier = Modifier,
    startAction: (@Composable () -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    arrow: Boolean = false,
    insideMargin: PaddingValues = RowInsideMargin,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    /**
     * A picture before the words (an avatar). Unlike an icon ([startAction]), which belongs to the
     * title and stands on its line, a picture belongs to the whole row: in its vertical middle,
     * [RowPictureGap] before the words.
     */
    picture: (@Composable () -> Unit)? = null,
    /** Under the row's own line, across the row: what belongs to it but is not its name. */
    bottomAction: (@Composable () -> Unit)? = null,
    /** The hairline under the row ([rowDivider]); off where what follows in the card is not a row. */
    divider: Boolean = true,
    dashedDivider: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().heightIn(min = RowMinHeight).rowDivider(divider, dashedDivider)
            .then(
                if (onClick != null) Modifier.clickable(enabled = enabled, onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
                else Modifier
            )
            // A picture is as far from the row's top and bottom as from its side.
            .padding(if (picture != null && insideMargin === RowInsideMargin) PaddingValues(16.dp) else insideMargin),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (picture != null) {
                picture()
                Spacer(Modifier.width(RowPictureGap))
            }
            // The icon before the words belongs to the title: it stands on the title's line,
            // whatever follows under it and however tall the row's end is.
            Row(Modifier.weight(1f), verticalAlignment = Alignment.Top) {
                if (startAction != null) {
                    Box(Modifier.height(lineHeightDp(playerTextStyles.headline1)), contentAlignment = Alignment.Center) { startAction() }
                    Spacer(Modifier.width(RowIconGap))
                }
                Column(Modifier.weight(1f), content = content)
            }
            if (endActions != null || arrow) {
                Spacer(Modifier.width(12.dp))
                endActions?.invoke(this)
                if (arrow) Chevron(Modifier.padding(start = if (endActions != null) 8.dp else 0.dp))
            }
        }
        bottomAction?.invoke()
    }
}

/**
 * The ordinary row: a title (15) and, under it, what it means (12). At its end the value set now
 * ([value]), anything else ([endActions]) and, where the row opens something, the › ([arrow]).
 * A row that cannot be used is grey and says so to a screen reader; it can still be pressed where
 * [onClick] explains why.
 */
@Composable
internal fun ListRow(
    title: String?,
    modifier: Modifier = Modifier,
    summary: String? = null,
    titleColor: Color = PrimaryText,
    summaryColor: Color = SecondaryText,
    value: String? = null,
    valueColor: Color = SecondaryText,
    startAction: (@Composable () -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    arrow: Boolean = false,
    insideMargin: PaddingValues = RowInsideMargin,
    /** Grey words: the row cannot be used now. */
    greyed: Boolean = false,
    enabled: Boolean = true,
    bottomAction: (@Composable () -> Unit)? = null,
    divider: Boolean = true,
    /** A picture before the words (an avatar), in the row's vertical middle. */
    picture: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    // A name and its value alone: the value takes all the room the name leaves, so a long value
    // is not broken while half the row is empty.
    val inline = !value.isNullOrEmpty() && summary.isNullOrEmpty() && !title.isNullOrEmpty()
    val end: (@Composable RowScope.() -> Unit)? =
        if ((value.isNullOrEmpty() || inline) && endActions == null) null
        else ({
            if (!value.isNullOrEmpty() && !inline) RowValue(value, if (greyed) DisabledText else valueColor)
            endActions?.invoke(this)
        })
    ListRow(
        modifier = if (greyed) modifier.semantics { if (onClick == null) disabled() else stateDescription = NOT_AVAILABLE } else modifier,
        startAction = startAction, endActions = end, arrow = arrow, insideMargin = insideMargin,
        enabled = enabled, bottomAction = bottomAction, divider = divider, picture = picture, onClick = onClick,
    ) {
        if (inline) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = if (greyed) DisabledText else titleColor, style = playerTextStyles.headline1, modifier = Modifier.widthIn(max = rowShare()))
                Text(
                    endAligned(value), color = if (greyed) DisabledText else valueColor, style = playerTextStyles.body1, textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
            }
            return@ListRow
        }
        // Greyed: the name alone turns light. What stands under it (often the reason) stays readable.
        if (!title.isNullOrEmpty()) Text(title, color = if (greyed) DisabledText else titleColor, style = playerTextStyles.headline1)
        if (!summary.isNullOrEmpty()) {
            Text(
                summary, color = summaryColor, style = playerTextStyles.body2,
                modifier = Modifier.padding(top = if (title.isNullOrEmpty()) 0.dp else 2.dp),
            )
        }
    }
}

/** A row that is switched on and off at once, with nothing to confirm. */
@Composable
internal fun SwitchRow(
    title: String,
    checked: Boolean,
    summary: String? = null,
    summaryColor: Color = SecondaryText,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    ListRow(
        title = title, summary = summary, summaryColor = summaryColor, greyed = !enabled,
        modifier = Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        // The row is the switch: the drawing beside it takes no press and no focus of its own.
        endActions = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
    )
}

/**
 * One of several choices, of which one is taken: the chosen row's title is blue and a tick stands
 * at the row's end, on the title's line. A row that is not chosen has no mark (maintainer
 * 2026-12-27: “加上空心圆就变成复选框了，还是不加好”). [trailing] is what the row shows at its end besides.
 */
@Composable
internal fun ChoiceRow(
    selected: Boolean,
    title: String,
    summary: String? = null,
    summaryColor: Color = SecondaryText,
    greyed: Boolean = false,
    /** The icon of the operation the choice stands for, before its words. */
    startAction: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    /** What belongs to the title and stands right after it, on its baseline (a gender sign). */
    afterTitle: (@Composable RowScope.() -> Unit)? = null,
    /** Off where what follows belongs to this choice (a box under it): the two read as one. */
    divider: Boolean = true,
    onClick: () -> Unit,
) {
    val titleLine = lineHeightDp(playerTextStyles.headline1)
    Box(
        Modifier.fillMaxWidth().heightIn(min = RowMinHeight).rowDivider(divider)
            .then(if (greyed) Modifier.semantics { stateDescription = NOT_AVAILABLE } else Modifier)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(RowInsideMargin),
        contentAlignment = Alignment.CenterStart,
    ) {
        // A row lower than its least height stands in the middle of it as a whole; inside, every
        // mark stands on the first line of the title, also where the title takes two lines.
        Row(verticalAlignment = Alignment.Top) {
            if (startAction != null) {
                Box(Modifier.height(titleLine), contentAlignment = Alignment.Center) { startAction() }
                Spacer(Modifier.width(RowIconGap))
            }
            Column(Modifier.weight(1f)) {
                Row {
                    Text(
                        title, style = playerTextStyles.headline1,
                        color = when {
                            greyed -> DisabledText
                            selected -> ActionColor
                            else -> PrimaryText
                        },
                        modifier = Modifier.alignByBaseline().weight(1f, fill = false),
                    )
                    afterTitle?.invoke(this)
                }
                // What a choice means stays grey when it is chosen; under a choice that cannot be
                // taken it is the reason, and stays as easy to read.
                if (!summary.isNullOrEmpty()) Text(summary, color = summaryColor, style = playerTextStyles.body2, modifier = Modifier.padding(top = 2.dp))
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically, content = trailing)
            }
            // A row that shows a value keeps the tick's room when it is not chosen, so the values
            // of the rows stand under each other.
            if (selected || trailing != null) {
                Box(Modifier.padding(start = 12.dp).size(width = 13.dp, height = titleLine), contentAlignment = Alignment.Center) {
                    if (selected) RowTick(tint = if (greyed) DisabledText else ActionColor)
                }
            }
        }
    }
}

/** The height of a line of [style]: its line height is given in em (playerStyle), or in sp. */
@Composable
internal fun lineHeightDp(style: androidx.compose.ui.text.TextStyle): Dp = with(LocalDensity.current) {
    val height = style.lineHeight
    when {
        // The size first, then its share: large text grows less than small text on Android 14 and
        // later, so the product as one size would be converted too small.
        height.isEm -> style.fontSize.toDp() * height.value
        height.isSp -> height.toDp()
        else -> style.fontSize.toDp() * 1.45f
    }
}

/** The circle of a row that is ticked or not on its own: blue with a white tick when it is. */
@Composable
internal fun CheckCircle(checked: Boolean, enabled: Boolean = true) {
    val fill = when {
        !checked -> Color.Transparent
        enabled -> ActionColor
        else -> FaintMarkColor
    }
    Box(
        Modifier.requiredSize(22.dp).clip(CircleShape).background(fill)
            .then(if (checked) Modifier else Modifier.border(1.5.dp, FaintMarkColor, CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(TickIcon, contentDescription = null, tint = playerColors.onPrimary, modifier = Modifier.size(16.dp))
    }
}

/**
 * A row that is ticked or not on its own, the circle before its words. Like every mark of a row
 * (the tick of a choice, the ›), the circle stands on the first line of the words, not in the
 * middle of a row of several lines. A label that is a whole sentence ([sentence]: a condition
 * under a choice) is set as text, 14 regular, so that it does not outweigh the choices' names.
 * [onHelp] adds the “?” that explains it, on the first line as well, ending on the row's end line.
 */
@Composable
internal fun CheckRow(
    checked: Boolean,
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
    sentence: Boolean = false,
    onHelp: (() -> Unit)? = null,
    onToggle: () -> Unit,
) {
    val titleStyle = if (sentence) playerTextStyles.body1 else playerTextStyles.headline1
    val titleLine = lineHeightDp(titleStyle)
    Box(
        Modifier.fillMaxWidth().heightIn(min = RowMinHeight).rowDivider()
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(RowInsideMargin),
        contentAlignment = Alignment.CenterStart,
    ) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(width = 22.dp, height = titleLine), contentAlignment = Alignment.Center) { CheckCircle(checked, enabled) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) PrimaryText else DisabledText, style = titleStyle)
            if (!summary.isNullOrEmpty()) {
                Text(summary, color = SecondaryText, style = playerTextStyles.body2, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (onHelp != null) {
            Spacer(Modifier.width(12.dp))
            // 24 across in a 48 press area; drawn on the first line, its edge on the row's end line.
            Box(Modifier.size(width = 24.dp, height = titleLine), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.requiredSize(48.dp).clip(CircleShape).clickable(onClickLabel = "查看说明", role = Role.Button, onClick = onHelp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(22.dp).border(1.5.dp, ActionColor, CircleShape), contentAlignment = Alignment.Center) {
                        Text("?", color = ActionColor, style = playerTextStyles.body2, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
    }
}

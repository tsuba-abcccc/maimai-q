package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.layout.FirstBaseline
import kotlin.math.roundToInt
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.rounded.Close
import top.yukonga.miuix.kmp.basic.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.*
import com.abcccc.maimaiqueue.phone.emphasize
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.IconButton

// The parts of the player app's sheets (the sheet itself: AppSheet.kt). The shared phone/PhoneSheets
// helpers stay for the management app; these declarations are in the player's own package, so the
// player's sheet call sites use them without changing their words or behaviour.

/** A sheet state with a custom DialogTopArea heading has no title above what scrolls. */
@Composable
fun ClearSheetHeader() {
    val page = LocalSheetPage.current ?: return
    if (page.title != null) page.title = null
    if (page.icon != null) page.icon = null
}

/** The title of a sheet; [AppSheet] keeps it at the top, above what scrolls. */
@Composable
fun SheetTitle(title: String, icon: OperationIcon? = null) {
    val page = LocalSheetPage.current
    if (page != null) {
        if (page.title != title) page.title = title
        if (page.icon != icon) page.icon = icon
        return
    }
    val modifier = Modifier.fillMaxWidth().padding(horizontal = TitleInset)
    if (icon != null) OperationDialogTitle(title, icon, modifier, gap = TitleIconGap)
    else Text(title, style = playerTextStyles.title3, color = PrimaryText, modifier = modifier)
}

@Composable
internal fun ReadOnlySheet(title: String, body: String, onDismiss: () -> Unit) {
    AppSheet(onDismiss = onDismiss) {
        SheetTitle(title)
        body.split("\n\n").forEachIndexed { index, paragraph -> SheetText(paragraph, follows = index > 0) }
    }
}

/** The sentence under a sheet's title: it starts where the title does. */
@Composable
fun SheetText(
    text: String,
    centred: Boolean = false,
    emphasized: String = "",
    /** A paragraph after a paragraph: 8 above it. The sentence under a title has 12. */
    follows: Boolean = false,
) {
    Text(
        emphasize(text, emphasized),
        style = playerTextStyles.body1,
        color = SecondaryText,
        textAlign = if (centred) TextAlign.Center else null,
        modifier = Modifier.padding(top = if (follows) 8.dp else 12.dp).padding(horizontal = TitleInset).fillMaxWidth(),
    )
}

/** From a sheet's title, or the sentence under it, to the first card. */
@Composable
fun SheetTopLine() {
    Spacer(Modifier.height(14.dp))
}

/**
 * Why something in a sheet cannot go on, or what to mind: coloured words on the sheet itself, amber
 * or red, a heading over them where there is one. No tinted card (docs/mobile-ui-guide.md, 状态).
 */
@Composable
fun SheetNotice(text: String, danger: Boolean = false, title: String? = null) {
    val fore = if (danger) NoShowStatusColor else WarningText
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).padding(horizontal = TitleInset)) {
        if (!title.isNullOrEmpty()) Text(title, color = fore, style = playerTextStyles.headline1, fontWeight = FontWeight.SemiBold)
        // Under a coloured title the explanation is grey: one line carries the colour.
        Text(text, color = if (title.isNullOrEmpty()) fore else SecondaryText, style = playerTextStyles.body1, modifier = Modifier.padding(top = if (title.isNullOrEmpty()) 0.dp else 2.dp))
    }
}

/** Align the optical centre with the first line of Chinese text, even when it wraps. */
@Composable
internal fun iconBaseline(icon: OperationIcon, size: androidx.compose.ui.unit.Dp, style: androidx.compose.ui.text.TextStyle): Int =
    with(LocalDensity.current) {
        (size.toPx() * (icon.opticalCentreY / 24f) + style.fontSize.toPx() * CJK_CENTRE_ABOVE_BASELINE).roundToInt()
    }

/**
 * An icon and the words it belongs to, on a row or a button: 8 from the drawing of the icon to the
 * words (a title has 12), and the middle of the drawing on the middle of the characters, not of the
 * line (maintainer 2026-12-27: “标题和正文适用的间距不应该一概而论”, “做到视觉居中”).
 */
@Composable
internal fun IconLabel(
    text: String,
    icon: OperationIcon?,
    color: Color,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    iconSize: androidx.compose.ui.unit.Dp = 18.dp,
    iconColor: Color = color,
    maxLines: Int = Int.MAX_VALUE,
) {
    if (icon == null) {
        Text(text, color = color, style = style, textAlign = TextAlign.Center, maxLines = maxLines, modifier = modifier)
        return
    }
    val toIconTop = iconBaseline(icon, iconSize, style)
    Row(modifier) {
        OperationIconImage(icon, iconColor, iconSize, Modifier.alignBy { toIconTop }.operationIconInk(icon, iconSize))
        Spacer(Modifier.width(8.dp))
        Text(text, color = color, style = style, maxLines = maxLines, modifier = Modifier.alignBy(FirstBaseline))
    }
}

/** What a button of a sheet is: one main button at most, red only for the last step of leaving or removing. */
internal enum class SheetButtonKind { PRIMARY, DANGER, SECONDARY, QUIET, DISABLED }

/** A button of a sheet or a page's foot: 52 high, the icon of its operation before its name. */
@Composable
internal fun SheetButton(
    text: String,
    kind: SheetButtonKind,
    modifier: Modifier = Modifier,
    icon: OperationIcon? = null,
    onClick: () -> Unit,
) {
    val fill = when (kind) {
        SheetButtonKind.PRIMARY -> ActionColor
        SheetButtonKind.DANGER -> DestructiveFill
        SheetButtonKind.SECONDARY -> CardBackground
        SheetButtonKind.QUIET -> PreviewBackground
        SheetButtonKind.DISABLED -> DisabledBackground
    }
    val ink = when (kind) {
        SheetButtonKind.PRIMARY -> playerColors.onPrimary
        SheetButtonKind.DANGER -> playerColors.onError
        SheetButtonKind.SECONDARY, SheetButtonKind.QUIET -> ActionColor
        SheetButtonKind.DISABLED -> DisabledText
    }
    Button(
        onClick = onClick,
        // Grey, it still takes a press and says why ([SheetActions]).
        modifier = modifier.heightIn(min = 52.dp)
            .then(if (kind == SheetButtonKind.DISABLED) Modifier.semantics { stateDescription = NOT_AVAILABLE } else Modifier),
        cornerRadius = 12.dp,
        minHeight = 52.dp,
        insideMargin = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(color = fill, contentColor = ink),
    ) {
        IconLabel(text, icon, ink, playerTextStyles.button)
    }
}

/**
 * The way out of a sheet, left of its main button: 返回 where a step came before it, which leads
 * back there; 取消 otherwise, which closes the sheet (maintainer 2026-12-27: “用返回按键代替取消比较合适”).
 * Pressed on purpose, so neither asks about unsaved changes.
 */
@Composable
internal fun SheetLeaveButton(modifier: Modifier = Modifier, onCancel: () -> Unit) {
    val back = LocalSheetBack.current
    val dismissThen = LocalSheetDismissThen.current
    SheetButton(if (back != null) "返回" else "取消", SheetButtonKind.SECONDARY, modifier) {
        if (back != null) back() else if (dismissThen != null) dismissThen(onCancel) else onCancel()
    }
}

/**
 * The two buttons of a sheet, equally wide and as tall as each other; they stay at its bottom.
 * [icon]: one icon stands once in a sheet, on its title. The button carries an icon only where the
 * way chosen has its own, another one (移除登记 chosen in 结束本轮 and 未到场), or where the title has none.
 */
@Composable
fun SheetActions(
    confirmText: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    danger: Boolean = false,
    icon: OperationIcon? = null,
    enabled: Boolean = true,
    disabledReason: String? = null,
) {
    val context = LocalContext.current
    SheetFooter {
        Row(Modifier.fillMaxWidth().padding(top = SheetFooterGap).height(IntrinsicSize.Min)) {
            SheetLeaveButton(Modifier.weight(1f).fillMaxHeight(), onCancel)
            Spacer(Modifier.width(10.dp))
            SheetButton(
                confirmText,
                when {
                    !enabled -> SheetButtonKind.DISABLED
                    danger -> SheetButtonKind.DANGER
                    else -> SheetButtonKind.PRIMARY
                },
                Modifier.weight(1f).fillMaxHeight(),
                icon,
            ) {
                if (enabled) onConfirm()
                else if (!disabledReason.isNullOrBlank()) showDisabledActionReason(context, null, disabledReason)
            }
        }
    }
}


@Composable
internal fun RadioGroupCard(content: @Composable ColumnScope.() -> Unit) {
    FormCard(Modifier.selectableGroup(), content)
}

/** Mobile choices keep the same keys and availability rules as the terminal. */
@Composable
internal fun ChoiceList(choices: List<DialogChoice>, selected: String?, onSelect: (DialogChoice) -> Unit) {
    RadioGroupCard {
        choices.forEach { choice ->
            RadioRow(
                selected = selected == choice.key,
                title = choice.title,
                description = choice.description,
                enabled = choice.enabled,
                disabledReason = choice.disabledReason,
            ) { onSelect(choice) }
        }
    }
}

/** A choice among several ([ChoiceRow]), with what the terminal's choices carry at their end. */
@Composable
fun RadioRow(
    selected: Boolean,
    title: String,
    description: String? = null,
    descriptionColor: Color = SecondaryText,
    enabled: Boolean = true,
    badge: String? = null,
    wait: String? = null,
    disabledReason: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    afterTitle: (@Composable RowScope.() -> Unit)? = null,
    /** A box under this choice belongs to it: no line between the two. */
    continuesBelow: Boolean = false,
    icon: OperationIcon? = null,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    ChoiceRow(
        selected = selected,
        title = title,
        summary = description,
        summaryColor = descriptionColor,
        greyed = !enabled,
        divider = !continuesBelow,
        startAction = icon?.let { { RowOperationIcon(it, if (!enabled) DisabledText else if (selected) ActionColor else PrimaryText) } },
        trailing = when {
            wait != null -> ({ WaitEstimate(wait) })
            else -> trailing
        },
        // What qualifies the name stands right after it: 推荐, or the sign of a gender.
        afterTitle = when {
            badge != null -> ({ Text(badge, color = ActionColor, style = playerTextStyles.body2, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp).alignByBaseline()) })
            else -> afterTitle
        },
        // A choice that cannot be taken is grey; pressed, it says why, unless the reason stands under it.
        onClick = {
            if (enabled) onClick()
            else if (disabledReason == null || description?.contains(disabledReason) != true) showDisabledActionReason(context, null, disabledReason)
        },
    )
}

@Composable
internal fun PreferenceCheckRow(
    checked: Boolean,
    title: String,
    summary: String,
    enabled: Boolean = true,
    onHelp: () -> Unit,
    onChange: (Boolean) -> Unit,
) {
    TickRow(checked, title, summary, enabled = enabled, onHelp = onHelp) { onChange(!checked) }
}

/**
 * A tick box row of a sheet ([CheckRow]), with its optional “?” button. A label that ends with a
 * full stop is a sentence and is set as one.
 */
@Composable
fun TickRow(
    checked: Boolean,
    title: String,
    description: String?,
    enabled: Boolean = true,
    onHelp: (() -> Unit)? = null,
    onToggle: () -> Unit,
) {
    CheckRow(
        checked = checked, title = title, summary = description, enabled = enabled,
        sentence = title.endsWith("。"), onHelp = onHelp, onToggle = onToggle,
    )
}

/** The icon of an operation before a row's words: 18 across, placed by its drawing. */
@Composable
internal fun RowOperationIcon(icon: OperationIcon, tint: Color = PrimaryText) {
    OperationIconImage(icon, tint, 18.dp, Modifier.operationIconInk(icon, 18.dp))
}

/**
 * What an operation will do, one row for each registration or place, in the same card and on the
 * same lines as every other list (the terminal's DialogResultList has its own). A nickname heads
 * its row and what happens to it stands under it, a line each, in the colour of its state; where a
 * place is meant and not a player, the row is a plain sentence. Where any row has an icon, all of
 * them keep its column, so that the nicknames stand in one line.
 */
@Composable
internal fun ResultRows(rows: List<com.abcccc.maimaiqueue.ResultRow>) {
    val iconColumn = rows.any { it.icon != null }
    FormCard {
        rows.forEach { row ->
            ListRow(
                startAction = if (iconColumn) ({ LogRowIcon(row.icon, row.iconColor) }) else null,
                bottomAction = row.card?.let { card ->
                    {
                        // The next group as the queue page draws its position, nicknames only.
                        PlayerPositionRow(card.label, null, playing = false, overtime = false) { modifier ->
                            card.nicknames.forEach { nickname ->
                                Text(
                                    nickname, color = PrimaryText, style = playerTextStyles.headline1, maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = modifier.background(CardBackground, RoundedCornerShape(ControlCorner)).padding(horizontal = 12.dp, vertical = 9.dp)
                                        .evenLines(playerTextStyles.headline1.fontSize),
                                )
                            }
                        }
                    }
                },
            ) {
                val place = row.place
                if (place != null) {
                    Text(place, color = PrimaryText, style = playerTextStyles.body1)
                } else {
                    row.name?.let { Text(it, color = PrimaryText, style = playerTextStyles.headline1) }
                    row.outcomes.forEachIndexed { index, outcome ->
                        val top = if (index == 0 && row.name == null) 0.dp else 2.dp
                        Text(
                            outcome.text, color = outcome.color, modifier = Modifier.padding(top = top),
                            style = if (row.name == null) playerTextStyles.body1 else playerTextStyles.body2,
                        )
                    }
                }
            }
        }
    }
}

/** Keep a pending command or a result with recovery instructions readable. */
@Composable
internal fun PersistentResult(
    result: com.abcccc.maimaiqueue.phone.ResultBanner,
    running: Boolean,
    onClose: () -> Unit,
) {
    val color = when (result.kind) {
        com.abcccc.maimaiqueue.phone.BannerKind.SUCCESS -> SuccessText
        com.abcccc.maimaiqueue.phone.BannerKind.FAILURE -> Destructive
        else -> SystemBlue
    }
    Card(
        // A card on the cards' line, as every other; the colour is in its first line, not around it.
        Modifier.fillMaxWidth().padding(horizontal = ControlEdge, vertical = 6.dp),
        cornerRadius = CardCorner,
        insideMargin = PaddingValues(0.dp),
    ) {
        ListRow(
            modifier = Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
            divider = false,
            title = result.title,
            titleColor = color,
            summary = result.detail.ifBlank { null },
            // A sign that can be pressed is not drawn in the colour of the words beside it.
            endActions = if (running) null else ({
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = ActionColor)
                }
            }),
        )
    }
}

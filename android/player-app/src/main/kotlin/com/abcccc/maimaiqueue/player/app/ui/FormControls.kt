package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.PreviewBackground
import com.abcccc.maimaiqueue.PrimaryText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.runtime.getValue
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.abcccc.maimaiqueue.CardBackground
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.Destructive
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.ActionColor
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.theme.MiuixTheme

// The Miuix pieces of the profile forms (maintainer 2026-12-23): the same section title, card,
// text field and help line on 昵称和性别, QQ 号, 默认游玩偏好 and 排队通知.

/**
 * The noun heading above a group (12, semibold, grey, as the heading of a list in a sheet): it starts
 * where a title does, 4 inside the cards' edge.
 */
@Composable
internal fun FormTitle(
    text: String,
    /** Right under a sheet's top ([SheetTopLine]): the same 18 as before a card that has no heading. */
    first: Boolean = false,
) {
    Text(
        text,
        color = SecondaryText,
        style = playerTextStyles.subtitle,
        modifier = Modifier.fillMaxWidth().padding(start = TitleInset, end = TitleInset, top = if (first) 4.dp else 14.dp, bottom = 8.dp),
    )
}

/** A Miuix [Card] holding native preference rows, edge to edge and without rules. */
@Composable
internal fun FormCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val ground = CardBackground
    Card(
        modifier.fillMaxWidth().padding(vertical = 4.dp),
        cornerRadius = CardCorner,
        insideMargin = PaddingValues(0.dp),
    ) {
        // The rows draw a hairline under themselves ([rowDivider]); the one under the last row,
        // on the card's own edge, is covered here.
        Column(
            Modifier.fillMaxWidth().drawWithContent {
                drawContent()
                drawRect(ground, Offset(0f, size.height - 2f), Size(size.width, 2f))
            },
            content = content,
        )
    }
}

/**
 * A card of words: a first line that may carry a state's colour, then paragraphs. Under a group's
 * heading there is always a container (maintainer 2026-12-27: “一个层级下方不能一个容器都没有”), so
 * a group that is only text stands in this card, not on the page. White as every card, never tinted:
 * the colour is in the words. The words are 16 from the card's left, top and bottom by what is drawn.
 */
@Composable
internal fun TextCard(
    title: String? = null,
    titleColor: Color = com.abcccc.maimaiqueue.PrimaryText,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    FormCard(modifier) {
        // 14 above and 15 under the lines put what is drawn 16 from the card's top and bottom, as
        // it is from the left: the line height adds its own few dp, more under the smaller text.
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 15.dp)) {
            if (title != null) {
                Text(title, color = titleColor, style = playerTextStyles.headline1, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
            }
            // Paragraph to paragraph 8, as everywhere.
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

/**
 * What stands where a list would, while there is nothing to list: reading, nothing there yet, or
 * ([failed], red) that it could not be read, with 重新读取. One look for every such place. Where an
 * older list stays on the page, a failure is a red [FormHelp] under it instead.
 */
@Composable
internal fun StateCard(text: String, note: String? = null, failed: Boolean = false, onRetry: (() -> Unit)? = null) {
    FormCard {
        ListRow(divider = onRetry != null) {
            CardText(text, if (failed) Destructive else SecondaryText)
            if (!note.isNullOrEmpty()) CardText(note)
        }
        if (onRetry != null) ListRow(title = "重新读取", titleColor = ActionColor, onClick = onRetry)
    }
}

/** A paragraph in a [TextCard]. */
@Composable
internal fun CardText(text: String, color: Color = SecondaryText) {
    Text(text, color = color, style = playerTextStyles.body1, modifier = Modifier.fillMaxWidth())
}

/** A paragraph in a [TextCard], with a part of it set off. */
@Composable
internal fun CardText(text: androidx.compose.ui.text.AnnotatedString, color: Color = SecondaryText) {
    Text(text, color = color, style = playerTextStyles.body1, modifier = Modifier.fillMaxWidth())
}

/**
 * One line to type in, drawn as Miuix's text field. Its own keeps the placeholder at 17 whatever
 * the text's size, so the words shrank and the field grew lower with the first letter; here both
 * are the same size and the field keeps its height.
 */
@Composable
internal fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    autoFocus: Boolean = false,
    trailingIcon: (@Composable () -> Unit)? = null,
    /**
     * What the keyboard's own confirming key does: the page's main button, and only where that
     * button can be pressed. Null where another field follows, which the key then goes to.
     */
    onDone: (() -> Unit)? = null,
    hasNext: Boolean = false,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    if (autoFocus) {
        LaunchedEffect(Unit) {
            // After the page has been laid out, or the request finds no field yet.
            delay(150)
            if (runCatching { focus.requestFocus() }.getOrDefault(false)) keyboard?.show()
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = MiuixTheme.colorScheme
    val outline by animateDpAsState(if (focused) 2.dp else 0.dp, label = "field outline")
    val shape = RoundedCornerShape(ControlCorner)
    val style = playerTextStyles.body1
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        // 4 over and under it, as a card has: a heading, a field and a card keep one rhythm.
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp).then(if (autoFocus) Modifier.focusRequester(focus) else Modifier),
        textStyle = style.copy(color = PrimaryText),
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (password) KeyboardType.Password else keyboardType,
            imeAction = when {
                hasNext -> androidx.compose.ui.text.input.ImeAction.Next
                onDone != null -> androidx.compose.ui.text.input.ImeAction.Done
                else -> androidx.compose.ui.text.input.ImeAction.Default
            },
        ),
        // Null keeps what the key does by itself (Next goes to the next field).
        keyboardActions = if (onDone == null) androidx.compose.foundation.text.KeyboardActions.Default
            else androidx.compose.foundation.text.KeyboardActions(onDone = { onDone() }),
        interactionSource = interaction,
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { field ->
            Row(
                // As a button: what is typed in and what is pressed are one kind of control (12, 52 high); cards have 14.
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape).background(PreviewBackground)
                    .then(if (outline > 0.dp) Modifier.border(outline, if (error) Destructive else colors.primary, shape) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.weight(1f).padding(start = 16.dp, end = if (trailingIcon == null) 16.dp else 0.dp, top = 12.dp, bottom = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(label, color = if (error) Destructive else SecondaryText, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    field()
                }
                trailingIcon?.invoke()
            }
        },
    )
}

/** The grey line under a field or a group, or what is wrong in red. */
@Composable
internal fun FormHelp(text: String, error: Boolean = false, color: Color = if (error) Destructive else SecondaryText) {
    val requester = remember { BringIntoViewRequester() }
    if (error) LaunchedEffect(text) { requester.bringIntoView() }
    Text(
        text,
        color = color,
        style = if (error) playerTextStyles.body1 else playerTextStyles.body2,
        modifier = Modifier.padding(start = TitleInset, end = TitleInset, top = 6.dp).bringIntoViewRequester(requester),
    )
}

/** A note under the content: text, so it starts where a title does (the shared one starts at the edge). */
@Composable
internal fun PageNote(
    text: String,
    color: Color = SecondaryText,
    centred: Boolean = false,
    top: androidx.compose.ui.unit.Dp = 12.dp,
) {
    Text(
        text,
        color = color,
        style = playerTextStyles.body2,
        textAlign = if (centred) androidx.compose.ui.text.style.TextAlign.Center else null,
        modifier = Modifier.padding(top = top).padding(horizontal = TitleInset).fillMaxWidth(),
    )
}

/**
 * Over the main button at a page's foot, on the text line (the shared one starts at the edge and is
 * 管理端's too): why it cannot be used yet, amber; or, red, why the last press of it failed
 * ([error]). Nothing where there is nothing to say.
 */
@Composable
internal fun BarReason(text: String?, error: Boolean = false) {
    if (text.isNullOrEmpty()) return
    Text(
        text, color = if (error) Destructive else com.abcccc.maimaiqueue.WarningText, style = playerTextStyles.body1,
        modifier = Modifier.padding(horizontal = TitleInset).padding(bottom = 8.dp).fillMaxWidth(),
    )
}

/** A switch row with its explanation underneath. */
@Composable
internal fun FormSwitchRow(
    title: String,
    description: String?,
    checked: Boolean,
    enabled: Boolean = true,
    errorText: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    SwitchRow(
        title = title,
        checked = checked,
        summary = description,
        summaryColor = if (errorText) Destructive else SecondaryText,
        enabled = enabled,
        onChange = onChange,
    )
}

/** A row with its value at the end and the ›, opening another page or sheet. */
@Composable
internal fun FormValueRow(title: String, value: String, notice: Boolean = false, onClick: () -> Unit) {
    ListRow(title = title, value = value, valueColor = if (notice) ActionColor else SecondaryText, arrow = true, onClick = onClick)
}

/** A row with its value at the end and no ›, for what cannot be opened. */
@Composable
internal fun FormInfoRow(title: String, value: String) {
    ListRow(title = title, value = value)
}

package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.Destructive
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.Text
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

// The Miuix pieces of the profile forms (maintainer 2026-12-23): the same section title, card,
// text field and help line on 昵称和性别, QQ 号, 默认游玩偏好 and 排队通知.

/** A Miuix [SmallTitle] above a group, with the margins the profile pages share. */
@Composable
internal fun FormTitle(text: String) {
    SmallTitle(
        text = text,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    )
}

/** A Miuix [Card] holding native preference rows, edge to edge and without rules. */
@Composable
internal fun FormCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        cornerRadius = 14.dp,
        insideMargin = PaddingValues(0.dp),
        content = content,
    )
}

/** A Miuix [TextField] with the form's colours, error state and corner radius. */
@Suppress("DEPRECATION")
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
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp).then(if (autoFocus) Modifier.focusRequester(focus) else Modifier),
        colors = TextFieldDefaults.textFieldColors(
            // Miuix's default secondaryContainer comes from the neutral palette, so it stays
            // grey under Monet. The variant takes the Monet secondary palette's tint instead.
            backgroundColor = MiuixTheme.colorScheme.secondaryContainerVariant,
            labelColor = if (error) Destructive else MiuixTheme.colorScheme.onSurfaceVariantSummary,
            borderColor = if (error) Destructive else MiuixTheme.colorScheme.primary,
        ),
        label = label,
        useLabelAsPlaceholder = true,
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType),
        trailingIcon = trailingIcon,
        cornerRadius = 14.dp,
    )
}

/** The grey line under a field or a group, or what is wrong in red. */
@Composable
internal fun FormHelp(text: String, error: Boolean = false, color: Color = if (error) Destructive else SecondaryText) {
    Text(
        text,
        color = color,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp),
    )
}

/** A native Miuix switch row with its explanation underneath. */
@Composable
internal fun FormSwitchRow(
    title: String,
    description: String?,
    checked: Boolean,
    enabled: Boolean = true,
    errorText: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    SwitchPreference(
        checked = checked,
        onCheckedChange = onChange,
        title = title,
        summary = description,
        summaryColor = if (errorText) BasicComponentDefaults.summaryColor(Destructive) else BasicComponentDefaults.summaryColor(),
        enabled = enabled,
    )
}

/** A native row with its value at the end and an arrow, opening another page or dialog. */
@Composable
internal fun FormValueRow(title: String, value: String, onClick: () -> Unit) {
    ArrowPreference(
        title = title,
        endActions = {
            if (value.isNotEmpty())
                Text(
                    text = value,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
        },
        onClick = onClick,
    )
}

/** A native row with its value at the end and no arrow, for information that cannot be opened. */
@Composable
internal fun FormInfoRow(title: String, value: String) {
    BasicComponent(
        title = title,
        endActions = {
            Text(
                text = value,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantActions,
            )
        },
    )
}

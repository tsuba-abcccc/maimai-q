package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.abcccc.maimaiqueue.*
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

@Composable
internal fun RowGroup(top: Dp = 10.dp, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.padding(top = top).fillMaxWidth(), content = content)
}

@Composable
internal fun RowDivider(inset: Dp = 16.dp) {
    HorizontalDivider(
        Modifier.padding(horizontal = inset),
        thickness = Dp.Hairline,
        color = Separator,
    )
}

@Composable
internal fun DetailRow(label: String, value: String, notice: Boolean = false, onClick: () -> Unit) {
    ArrowPreference(
        label,
        endActions = {
            if (value.isNotEmpty())
                Text(
                    value,
                    color = if (notice) SystemBlue else SecondaryText,
                    modifier = Modifier.widthIn(max = 155.dp),
                    fontSize = 15.sp,
                )
        },
        onClick = onClick,
    )
}

@Composable
internal fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    errorText: Boolean = false,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    SwitchPreference(
        checked,
        onChange,
        title,
        summary = description,
        enabled = enabled,
        summaryColor =
            BasicComponentDefaults.summaryColor(if (errorText) Destructive else SecondaryText),
    )
}

@Composable
internal fun SectionLabel(
    text: String,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    top: Dp = 18.dp,
) {
    Row(
        Modifier.padding(top = top).fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), color = SecondaryText, fontSize = 14.sp)
        if (action != null && onAction != null)
            Text(
                action,
                Modifier.clickable(onClick = onAction),
                color = SystemBlue,
                fontSize = 14.sp,
            )
    }
}

@Composable
internal fun BarButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    secondary: Boolean = false,
    danger: Boolean = false,
    icon: ImageVector? = null,
) {
    val accent = if (danger) playerColors.error else SystemBlue
    val ink =
        when {
            !enabled -> TertiaryText
            secondary -> accent
            danger -> playerColors.onError
            else -> playerColors.onPrimary
        }
    Button(
        onClick,
        modifier.fillMaxWidth().heightIn(min = 52.dp),
        enabled,
        colors =
            ButtonDefaults.buttonColors(
                color = if (secondary) CardBackground else accent,
                contentColor = ink,
                disabledColor = DisabledBackground,
            ),
    ) {
        if (icon != null) {
            Icon(icon, null, tint = ink, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = ink, fontSize = 17.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun HeaderButton(
    text: String,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    secondary: Boolean = false,
    onClick: () -> Unit,
) {
    // Disabled-looking actions must still explain why the action isn't available.
    val ink =
        when {
            !enabled -> TertiaryText
            secondary -> SystemBlue
            else -> playerColors.onPrimary
        }
    val fill =
        when {
            !enabled -> DisabledBackground
            secondary -> CardBackground
            else -> SystemBlue
        }
    Button(
        onClick,
        minWidth = 0.dp,
        minHeight = 44.dp,
        insideMargin = PaddingValues(horizontal = 14.dp),
        colors = ButtonDefaults.buttonColors(color = fill),
    ) {
        if (icon != null) Icon(icon, null, tint = ink, modifier = Modifier.size(18.dp))
        Text(text, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun SheetPrimary(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    danger: Boolean = false,
    icon: OperationIcon? = null,
) {
    val dismissThen = LocalSheetDismissThen.current
    Spacer(Modifier.height(16.dp))
    BarButton(
        text,
        onClick = { if (dismissThen != null) dismissThen(onClick) else onClick() },
        enabled = enabled,
        danger = danger,
        icon = icon?.imageVector,
    )
}

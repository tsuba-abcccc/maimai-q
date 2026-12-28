package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.*
import com.abcccc.maimaiqueue.*
import top.yukonga.miuix.kmp.basic.*

@Composable
internal fun RowGroup(top: Dp = 10.dp, content: @Composable ColumnScope.() -> Unit) {
    // The same card as every list of the app ([FormCard] has 4 above and below it).
    FormCard(Modifier.padding(top = (top - 4.dp).coerceAtLeast(0.dp)), content)
}

/**
 * A button across a page or a card: 52 high, corner 12, filled blue (or red where it removes or
 * leaves), or white with blue words as the [secondary] one. The icon of its operation stands before
 * its name as on every button ([IconLabel]). Greyed where it cannot be used.
 */
@Composable
internal fun BarButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    secondary: Boolean = false,
    danger: Boolean = false,
    icon: OperationIcon? = null,
) {
    val accent = if (danger) DestructiveFill else ActionColor
    val ink =
        when {
            !enabled -> DisabledText
            secondary -> if (danger) Destructive else ActionColor
            danger -> playerColors.onError
            else -> playerColors.onPrimary
        }
    Button(
        onClick,
        modifier.fillMaxWidth().heightIn(min = 52.dp),
        enabled,
        cornerRadius = 12.dp,
        insideMargin = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        colors =
            ButtonDefaults.buttonColors(
                color = if (secondary) CardBackground else accent,
                contentColor = ink,
                disabledColor = DisabledBackground,
            ),
    ) {
        IconLabel(text, icon, ink, playerTextStyles.button)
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
    // The one button of a sheet stays at its bottom; where a step came before, 返回 is left of it.
    SheetFooter {
        val dismissThen = LocalSheetDismissThen.current
        val back = LocalSheetBack.current
        val kind = when {
            !enabled -> SheetButtonKind.DISABLED
            danger -> SheetButtonKind.DANGER
            else -> SheetButtonKind.PRIMARY
        }
        val press = { if (enabled) { if (dismissThen != null) dismissThen(onClick) else onClick() } }
        Row(Modifier.fillMaxWidth().padding(top = SheetFooterGap).height(IntrinsicSize.Min)) {
            if (back != null) {
                SheetButton("返回", SheetButtonKind.SECONDARY, Modifier.weight(1f).fillMaxHeight(), onClick = back)
                Spacer(Modifier.width(10.dp))
            }
            SheetButton(text, kind, Modifier.weight(1f).fillMaxHeight(), icon, press)
        }
    }
}

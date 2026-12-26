package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import top.yukonga.miuix.kmp.basic.Icon
import com.abcccc.maimaiqueue.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.LOG_FILTER_ALL
import com.abcccc.maimaiqueue.LogFilterOption
import com.abcccc.maimaiqueue.PrimaryText
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * A filter of 操作日志 on a phone (log categories 一, 1.4.0): “机台：全部 ▾”, blue while it
 * filters; a tap opens its choices in a sheet, each with the line that says what it holds.
 * [options] start after 全部, which comes first.
 */
@Composable
fun LogFilterChip(
    name: String,
    options: List<LogFilterOption>,
    selected: Set<String>,
    onSelect: (Set<String>) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val all = listOf(LogFilterOption(LOG_FILTER_ALL, "全部")) + options
    // A machine that is gone from the venue leaves its filter without a choice: shown as 全部.
    val chosen = all.filter { it.value != LOG_FILTER_ALL && it.value in selected }
    val filtering = chosen.isNotEmpty()
    val valueLabel = when {
        chosen.isEmpty() -> "全部"
        chosen.size == 1 -> chosen.first().label
        else -> "${chosen.size} 项"
    }
    // With Monet off the theme's secondary button is a different grey from the TipCard above;
    // use the TipCard background (CardBackground) for the unfiltered chips in that case.
    val usingCardBackground = !LocalAppearance.current.monet
    val ink = when {
        filtering -> MiuixTheme.colorScheme.onPrimary
        usingCardBackground -> PrimaryText
        else -> MiuixTheme.colorScheme.onSecondaryVariant
    }
    // Right chevron, rotating 90° clockwise to down while the sheet is open and back after it closes.
    val chevronRotation by animateFloatAsState(if (open) 90f else 0f, label = "filter chevron")
    // A native Miuix chip: the secondary button when 全部, the primary button once it filters.
    Button(
        onClick = { open = true },
        modifier = Modifier.height(36.dp),
        cornerRadius = 18.dp,
        minWidth = 0.dp,
        minHeight = 36.dp,
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        colors = when {
            filtering -> ButtonDefaults.buttonColorsPrimary()
            usingCardBackground -> ButtonDefaults.buttonColors(color = CardBackground, contentColor = PrimaryText)
            else -> ButtonDefaults.buttonColors()
        },
    ) {
        Text(
            "$name：$valueLabel",
            color = ink,
            fontSize = 12.sp,
            fontWeight = if (filtering) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
        Spacer(Modifier.width(2.dp))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(18.dp).rotate(chevronRotation),
        )
    }
    if (open) {
        AppSheet(onDismiss = { open = false }) {
            SheetTitle(name)
            SheetTopLine()
            Card(
                Modifier.fillMaxWidth(),
                cornerRadius = 14.dp,
                insideMargin = PaddingValues(0.dp),
                colors = CardDefaults.defaultColors(),
            ) {
                // Multi-select: every choice is a native checkbox, 全部 clears the set. The sheet
                // stays open while boxes are ticked; its top-right X closes it.
                CheckboxPreference(
                    title = "全部",
                    checked = chosen.isEmpty(),
                    onCheckedChange = { onSelect(emptySet()) },
                )
                options.forEach { option ->
                    CheckboxPreference(
                        title = option.label,
                        summary = option.description,
                        checked = option.value in selected,
                        onCheckedChange = { checked ->
                            onSelect(if (checked) selected + option.value else selected - option.value)
                        },
                    )
                }
            }
        }
    }
}

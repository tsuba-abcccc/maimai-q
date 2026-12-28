package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import com.abcccc.maimaiqueue.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.LOG_FILTER_ALL
import com.abcccc.maimaiqueue.LogFilterOption
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.FaintMarkColor
import com.abcccc.maimaiqueue.SoftAction
import com.abcccc.maimaiqueue.ActionColor
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults

/**
 * A filter of 操作日志 on a phone (log categories 一, 1.4.0): “机台：全部 ›”, blue while it
 * filters; a tap opens its choices in a sheet, each with the line that says what it holds.
 * [options] start after 全部, which comes first. One choice at a time, as on every client; the
 * set holds one value or none (全部).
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
    // The small button of the app (corner 12, as 加入排队 in the venue card): white while it
    // shows everything, the soft blue ground and blue words once it filters.
    val ink = if (filtering) ActionColor else PrimaryText
    Button(
        onClick = { open = true },
        modifier = Modifier.height(40.dp),
        cornerRadius = 12.dp,
        minWidth = 0.dp,
        minHeight = 40.dp,
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        colors = ButtonDefaults.buttonColors(color = if (filtering) SoftAction else CardBackground, contentColor = ink),
    ) {
        Text(
            "$name：$valueLabel",
            color = ink,
            style = playerTextStyles.body2,
            fontWeight = if (filtering) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
        Spacer(Modifier.width(6.dp))
        Chevron(tint = if (filtering) ActionColor else FaintMarkColor)
    }
    if (open) {
        AppSheet(onDismiss = { open = false }) {
            SheetTitle(name)
            SheetTopLine()
            // One is taken, as on the terminal and in 网页端 (全部 first): the list behind the sheet
            // follows and the sheet closes, with nothing to confirm.
            RadioGroupCard {
                ChoiceRow(selected = chosen.isEmpty(), title = "全部") {
                    onSelect(emptySet())
                    open = false
                }
                options.forEach { option ->
                    ChoiceRow(selected = option.value in selected, title = option.label, summary = option.description) {
                        onSelect(setOf(option.value))
                        open = false
                    }
                }
            }
        }
    }
}

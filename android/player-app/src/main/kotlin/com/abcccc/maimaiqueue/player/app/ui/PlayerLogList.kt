package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.SecondaryText
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.operationIconInk
import com.abcccc.maimaiqueue.OperationIconImage
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.phone.LogRowContent
import com.abcccc.maimaiqueue.phone.LogTiles

/**
 * The icon before a log row's title: its drawing starts on the text line, where the words of the
 * rows without an icon start, and every icon has the same slot, so the titles stand in one column.
 */
@Composable
internal fun LogRowIcon(icon: com.abcccc.maimaiqueue.OperationIcon?, tint: androidx.compose.ui.graphics.Color = PrimaryText) {
    Box(Modifier.width(LogIconSlot).height(20.dp)) {
        if (icon != null) {
            OperationIconImage(icon, tint, 20.dp, Modifier.requiredSize(20.dp).offset(x = (20.dp - LogIconSlot) / 2 - 20.dp * (icon.inkStart / 24f)))
        }
    }
}

/** The same place for the pencil of 修改登记昵称, whose drawing starts at 3 of its 24 grid. */
@Composable
internal fun PencilRowIcon(tint: androidx.compose.ui.graphics.Color = PrimaryText) {
    Box(Modifier.width(LogIconSlot).height(20.dp)) {
        top.yukonga.miuix.kmp.basic.Icon(
            AppIcons.Pencil, contentDescription = null, tint = tint,
            modifier = Modifier.requiredSize(20.dp).offset(x = (20.dp - LogIconSlot) / 2 - 20.dp * (3f / 24f)),
        )
    }
}

/** The widest drawing of an operation's icon at 20 (转至, 19 of its 24 grid) fits in it. */
internal val LogIconSlot = 18.dp

/** The same first line in the registration menu and the full log. Leave the icon column
 * empty for operations without a symbol. The clock follows the first baseline too. */
@Composable
private fun LogHeading(icon: OperationIcon?, title: String, color: Color, clock: String? = null) {
    val style = playerTextStyles.headline1
    Row(Modifier.fillMaxWidth()) {
        if (icon == null) {
            Spacer(Modifier.width(LogIconSlot))
        } else {
            val size = 18.dp
            val baseline = iconBaseline(icon, size, style)
            Box(Modifier.width(LogIconSlot).alignBy { baseline }) {
                OperationIconImage(icon, color, size, Modifier.operationIconInk(icon, size, inset = 1.2.dp))
            }
        }
        Spacer(Modifier.width(RowIconGap))
        Text(title, color = color, style = style, modifier = Modifier.weight(1f).alignByBaseline())
        if (clock != null) {
            Spacer(Modifier.width(12.dp))
            Text(clock, style = playerTextStyles.body2, color = SecondaryText, modifier = Modifier.alignByBaseline())
        }
    }
}

/**
 * One row of a log list: the operation with its icon and, at the end, the time; under it the log's
 * tiles or sentence, its outcomes, the machine and the source. The › belongs to the whole row and
 * stands in its vertical middle, as every row's.
 */
@Composable
internal fun MiuixLogListRow(row: LogRowContent, onClick: () -> Unit) {
    ListRow(arrow = true, onClick = onClick) {
        LogHeading(row.icon, row.title, PrimaryText, row.clock)
        Column(Modifier.fillMaxWidth().padding(start = LogIconSlot + RowIconGap, top = 2.dp)) {
            if (row.tiles.isNotEmpty()) {
                LogTiles(row.tiles)
            } else if (row.sentence.isNotEmpty()) {
                Text(row.sentence, style = playerTextStyles.body2, color = SecondaryText)
            }
            val hasLead = row.tiles.isNotEmpty() || row.sentence.isNotEmpty()
            row.outcomes.forEachIndexed { index, outcome ->
                Column(Modifier.padding(top = if (index == 0) { if (hasLead) 6.dp else 0.dp } else 7.dp)) {
                    Text(outcome.title, style = playerTextStyles.footnote1, color = SecondaryText)
                    if (outcome.tiles.isNotEmpty()) LogTiles(outcome.tiles, modifier = Modifier.padding(top = 5.dp))
                }
            }
            Row(Modifier.padding(top = 4.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(row.meta, style = playerTextStyles.footnote1, color = SecondaryText, modifier = Modifier.weight(1f))
                if (row.mine) {
                    Text("与我有关", style = playerTextStyles.footnote2, color = SystemBlue, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * The log of a registration in its sheet: its latest records as they are (the operation, when),
 * then 查看日志, the one row that opens the whole log. A record has no › of its own: with one,
 * “加入排队 ›” read as the way to join (review 2026-12-27).
 */
@Composable
internal fun MiuixMenuLogBox(rows: List<com.abcccc.maimaiqueue.MenuLogRow>, nowMillis: Long, onOpen: () -> Unit) {
    FormCard(Modifier.padding(top = 4.dp)) {
        rows.forEachIndexed { index, row ->
            // A gap replaces this row's hairline. It occupies no extra space.
            ListRow(dashedDivider = rows.getOrNull(index + 1)?.gapAbove == true) {
                LogHeading(row.item.icon, row.item.title, SecondaryText, com.abcccc.maimaiqueue.menuLogTime(row.item, nowMillis))
            }
        }
        ListRow(arrow = true, onClick = onOpen) {
            LogHeading(OperationIcon.LOG, "查看日志", PrimaryText)
        }
    }
}

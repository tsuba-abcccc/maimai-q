package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.OperationIconImage
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.TertiaryText
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.phone.LogRowContent
import com.abcccc.maimaiqueue.phone.LogTiles
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * One row of a log list, in Miuix's native list style: an [ArrowPreference] with the operation's
 * icon at the start, its time at the end, and the log's tiles/sentence/outcomes in its bottom slot.
 */
@Composable
internal fun MiuixLogListRow(row: LogRowContent, onClick: () -> Unit) {
    ArrowPreference(
        title = row.title,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        startAction = {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                row.icon?.let { OperationIconImage(it, PrimaryText, 20.dp) }
            }
        },
        endActions = {
            Text(
                row.clock,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        },
        bottomAction = {
            Column(Modifier.fillMaxWidth().padding(start = 28.dp)) {
                if (row.tiles.isNotEmpty()) {
                    LogTiles(row.tiles)
                } else if (row.sentence.isNotEmpty()) {
                    Text(
                        row.sentence,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                val hasLead = row.tiles.isNotEmpty() || row.sentence.isNotEmpty()
                row.outcomes.forEachIndexed { index, outcome ->
                    Column(Modifier.padding(top = if (index == 0) { if (hasLead) 6.dp else 0.dp } else 7.dp)) {
                        Text(
                            outcome.title,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        if (outcome.tiles.isNotEmpty()) {
                            LogTiles(outcome.tiles, modifier = Modifier.padding(top = 5.dp))
                        }
                    }
                }
                Row(
                    Modifier.padding(top = 4.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        row.meta,
                        style = MiuixTheme.textStyles.footnote2,
                        color = TertiaryText,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    if (row.mine) {
                        Text(
                            "与我有关",
                            style = MiuixTheme.textStyles.footnote2,
                            color = SystemBlue,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
        onClick = onClick,
    )
}

/** The recent-log list of a registration menu: Miuix native rows, each opening the whole log. */
@Composable
internal fun MiuixMenuLogBox(rows: List<com.abcccc.maimaiqueue.MenuLogRow>, nowMillis: Long, onOpen: () -> Unit) {
    FormCard(Modifier.padding(top = 4.dp)) {
        if (rows.isEmpty()) {
            ArrowPreference(
                title = "查看日志",
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                startAction = { OperationIconImage(com.abcccc.maimaiqueue.OperationIcon.LOG, PrimaryText, 20.dp) },
                onClick = onOpen,
            )
        } else {
            rows.forEach { row ->
                val ago = row.item.timestampMillis?.let { com.abcccc.maimaiqueue.menuLogAgo(it, nowMillis) }
                ArrowPreference(
                    title = row.item.title,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    startAction = {
                        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                            row.item.icon?.let { OperationIconImage(it, PrimaryText, 20.dp) }
                        }
                    },
                    endActions = {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                row.item.clock,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            if (ago != null) {
                                Text(
                                    ago,
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = TertiaryText,
                                )
                            }
                        }
                    },
                    onClick = onOpen,
                )
            }
        }
    }
}

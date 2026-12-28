package com.abcccc.maimaiqueue

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The margins of every whole page: the home page, the join pages, the step pages, 设置, 操作日志
 * and 调整等待顺序 (maintainer, 2026-12-22: “整个终端的UI样式不要多变，保持一个样子”).
 */
internal val TerminalPagePadding = PaddingValues(start = 32.dp, end = 32.dp, top = 20.dp, bottom = QueueSpacing.XL)

/**
 * The line height of a page title: a little above the 30 sp text, so that the line under it is
 * close (maintainer, 2026-12-22, on the home page: “这行和上一行也有很大空隙，不应该是这样的”).
 */
internal val PageTitleLineHeight = 36.sp

/**
 * The top of every whole page (docs/ui-guide.md, 整页顶部): 返回 on its own line, then the title
 * with the time at the line's end, as on the home page, then the page's explanation, or its count,
 * in one sentence. 返回, the title and the sentence start at the same left edge as the page's
 * content (maintainer, 2026-12-22: “标题、返回按钮、下方说明文字的对齐和间距非常不协调”).
 * 调整等待顺序 has 取消 in place of 返回 and 完成 after the time, since it saves only on 完成.
 */
@Composable
internal fun TerminalPageHeader(
    title: String,
    /** Null on the first page of a flow that cannot be left, such as first-run setup. */
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** The back button's words, such as 返回玩家资料库 or 取消. */
    backText: String = "返回",
    /** One sentence under the title; ⋮ in it is drawn as the 更多 button. */
    subtitle: String? = null,
    /** Leaves the sentence's line free on a page without one. */
    keepsSubtitleLine: Boolean = false,
    /** The operation's icon before the title, as a dialog's title has it (加入排队, 操作日志). */
    icon: OperationIcon? = null,
    /** After the time, such as 完成. */
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val nowMillis = rememberCurrentMinuteMillis()
    Column(
        // The back button is 48 high for the finger, with air above its words: the top comes up
        // into the page's top margin by that air.
        modifier.fillMaxWidth().layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val pull = 8.dp.roundToPx()
            layout(placeable.width, placeable.height - pull) { placeable.place(0, -pull) }
        }
    ) {
        Box(Modifier.height(MinTouchTarget)) {
            if (onBack != null) {
                // The arrow, not the button's touch area, lines up with the title's first character.
                Box(Modifier.offset(x = (-10).dp)) { AppBackButton(onBack, backText) }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                OperationDialogTitle(
                    title,
                    icon,
                    Modifier.weight(1f),
                    fontSize = QueueTextSize.PageTitle,
                    lineHeight = PageTitleLineHeight
                )
            } else {
                Text(
                    title,
                    color = PrimaryText,
                    fontSize = QueueTextSize.PageTitle,
                    lineHeight = PageTitleLineHeight,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(nowMillis)),
                color = PrimaryText,
                fontSize = QueueTextSize.Control,
                fontWeight = FontWeight.Medium
            )
            trailing()
        }
        if (!subtitle.isNullOrEmpty()) {
            // As close under the title as the line under 排队登记 on the home page.
            Spacer(Modifier.height(2.dp))
            MoreIconText(
                subtitle,
                color = SecondaryText,
                fontSize = QueueTextSize.Body,
                lineHeight = 20.sp
            )
        } else if (keepsSubtitleLine) {
            Spacer(Modifier.height(2.dp + with(LocalDensity.current) { 20.sp.toDp() }))
        }
    }
}

/** The space between a page's top and what follows it. */
@Composable
internal fun TerminalPageHeaderGap() {
    Spacer(Modifier.height(QueueSpacing.L))
}

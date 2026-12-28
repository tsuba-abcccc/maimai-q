package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.phone.*

import top.yukonga.miuix.kmp.basic.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.*
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.player.TestNotice

/** On the tabs, while a test is shown. */
@Composable
fun TestNoticeBox() {
    if (LocalTesting.current) StatusNoticeCard(TestNotice.TITLE, TestNotice.TEXT, WarningText)
}

enum class AppTab(val label: String) {
    QUEUE("排队状态"),
    SCAN("扫码"),
    LOGS("操作日志"),
    PROFILE("玩家资料")
}

/** The pages of the bottom bar, in its order. 扫码 is an operation, not a page: it has its own button. */
internal val BarPages = listOf(AppTab.QUEUE, AppTab.LOGS, AppTab.PROFILE)

/** Above the bar, what is behind it fades out over this height, so no half line shows between its blocks. */
internal val BarFade = 22.dp

/**
 * The bottom bar (docs/mobile-ui-guide.md, 七; maintainer 2026-12-27: “底部栏用悬浮样式吧”): it floats,
 * in two blocks. On the left the three pages one stays on; on the right 扫码, the one filled button of
 * the page, which opens the camera and is left again. [checkIn]: the player has an online
 * registration waiting for check-in, so the button says what the scan is for, as the website's.
 */
@Composable
fun AppTabBar(selected: AppTab, checkIn: Boolean = false, onSelect: (AppTab) -> Unit) {
    val page = PageBackground
    val shape = RoundedCornerShape(20.dp)
    val blockShadow = if (night) Color.Black.copy(alpha = .5f) else Color.Black.copy(alpha = .16f)
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .drawBehind {
                val fade = BarFade.toPx()
                drawRect(Brush.verticalGradient(listOf(page.copy(alpha = 0f), page), endY = fade), size = Size(size.width, fade))
                drawRect(page, Offset(0f, fade), Size(size.width, size.height - fade))
            }
            // Nothing behind the bar is pressed through the room between its blocks.
            .swallowPresses()
            .navigationBarsPadding()
            .padding(start = ControlEdge, end = ControlEdge, top = BarFade, bottom = 22.dp),
    ) {
        val scale = LocalDensity.current.fontScale
        // Too narrow for the words beside the icon (320 dp, large text): the icon goes over them.
        val words = if (checkIn) "扫码签到" else "扫码"
        // The three names of four characters with a little room beside each, then the button with
        // its icon and its own words: where that does not fit, the button's icon goes over its words.
        val needed = with(LocalDensity.current) {
            (QueueTextSize.Label.toDp() * 4 + 8.dp) * 3 + 10.dp + 70.dp + QueueTextSize.Control.toDp() * words.length
        }
        val stacked = maxWidth < needed
        val height = if (stacked) 60.dp * scale.coerceIn(1f, 1.2f) else 60.dp
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (stacked) 8.dp else 10.dp)) {
            Row(
                Modifier.weight(1f).height(height)
                    .shadow(8.dp, shape, clip = false, ambientColor = blockShadow, spotColor = blockShadow)
                    .clip(shape).background(if (night) lerp(CardBackground, Color.White, .05f) else CardBackground)
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarPages.forEach { tab ->
                    val on = tab == selected
                    val ink = if (on) ActionColor else SecondaryText
                    Column(
                        Modifier.weight(1f).fillMaxHeight()
                            .selectable(on, role = Role.Tab, onClick = { onSelect(tab) }),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(tabIcon(tab), contentDescription = null, tint = ink, modifier = Modifier.size(24.dp))
                        Text(
                            tab.label, color = ink, fontSize = QueueTextSize.Label, lineHeight = 14.sp,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
            }
            val ink = playerColors.onPrimary
            val scanModifier = Modifier.height(height)
                .shadow(8.dp, shape, clip = false, ambientColor = blockShadow, spotColor = blockShadow)
                .clip(shape).background(ActionColor)
                .clickable(role = Role.Button, onClick = { onSelect(AppTab.SCAN) })
            if (stacked) {
                Column(
                    scanModifier.padding(horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    ScanMark(checkIn, ink, 24.dp)
                    Text(words, color = ink, fontSize = QueueTextSize.Label, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
                }
            } else {
                Row(scanModifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    ScanMark(checkIn, ink, 22.dp)
                    Spacer(Modifier.width(RowIconGap))
                    Text(words, color = ink, style = playerTextStyles.button, maxLines = 1)
                }
            }
        }
    }
}

/** 扫码's own icon; 扫码签到 carries the icon of 签到, the operation it leads to. */
@Composable
private fun ScanMark(checkIn: Boolean, ink: Color, size: androidx.compose.ui.unit.Dp) {
    OperationIconImage(if (checkIn) OperationIcon.CHECK_IN else OperationIcon.SCAN, ink, size)
}

internal fun tabIcon(tab: AppTab): ImageVector = when (tab) {
    AppTab.QUEUE -> AppIcons.QueueTab
    AppTab.SCAN -> AppIcons.ScanTab
    AppTab.LOGS -> com.abcccc.maimaiqueue.OperationIcon.LOG.imageVector
    AppTab.PROFILE -> com.abcccc.maimaiqueue.OperationIcon.PLAYER_PROFILE.imageVector
}

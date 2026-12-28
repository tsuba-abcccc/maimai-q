package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.SystemBlue
import androidx.compose.foundation.layout.padding
import com.abcccc.maimaiqueue.operationIconInk
import com.abcccc.maimaiqueue.OperationIconImage
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.phone.*
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.PrimaryText

// The sheets of joining: J0 加入排队 and N3 允许 maimai Q 在后台运行.

/** J0 加入排队: scanning the terminal's code, or 线上登记 (grey with the website's reason when closed). */
@Composable
fun JoinChooserSheet(view: QueueView, onScan: () -> Unit, onOnline: () -> Unit, onOther: () -> Unit, onClose: () -> Unit) {
    val pageState = view.state
    val onlineOpen = pageState != null && QueueSnapshot.onlineRegistrationAvailable(pageState)
    // Already in the queue: the page's own answer at once, as the website, not after two more pages.
    val own = view.ownRegistration?.takeIf { view.resolution.location != null }
    if (own != null) {
        AppSheet(onDismiss = onClose) {
            val dismissThen = LocalSheetDismissThen.current
            AlreadyQueuedContent(alreadyQueuedStatus(own))
            FormCard(Modifier.padding(top = 12.dp)) {
                ListRow(
                    title = "为他人线上加入排队",
                    summary = pageState?.takeIf { !onlineOpen }?.let { QueueSnapshot.onlineRegistrationSummary(it) + "。" },
                    greyed = !onlineOpen,
                    // Grey, the row says why itself: it takes no press.
                    arrow = onlineOpen,
                    onClick = if (!onlineOpen) null else ({ if (dismissThen != null) dismissThen(onOther) else onOther() }),
                )
            }
            SheetPrimary("查看我的排队", onClick = onClose)
        }
        return
    }
    AppSheet(onDismiss = onClose) {
        val dismissThen = LocalSheetDismissThen.current
        SheetTitle("加入排队", OperationIcon.JOIN_QUEUE)
        SheetTopLine()
        TestSheetNotice()
        // The two ways to join.
        FormCard {
            ListRow(
                title = "扫描现场终端上的二维码",
                summary = "扫描现场终端首页的二维码后，在手机上选择机台。提交成功后无需签到。",
                // 扫码 has its own icon, another one than the title's (加入排队), so this branch carries it.
                startAction = { OperationIconImage(OperationIcon.SCAN, PrimaryText, 18.dp, Modifier.operationIconInk(OperationIcon.SCAN, 18.dp)) },
                arrow = true,
                onClick = { if (dismissThen != null) dismissThen(onScan) else onScan() },
            )
            // Under a button title the small text is a whole sentence (copy table J0).
            val summary = (pageState?.let(QueueSnapshot::onlineRegistrationSummary) ?: "现场终端离线，暂不能线上加入排队") + "。"
            ListRow(
                title = "线上加入排队",
                summary = summary,
                // No icon of its own (it would be the title's plus again): the room of one keeps
                // the two rows' words in one column.
                startAction = { Spacer(Modifier.width(18.dp * (20f / 24f))) },
                greyed = !onlineOpen,
                // Grey, the row says why itself: it takes no press.
                arrow = onlineOpen,
                onClick = if (!onlineOpen) null else ({ if (dismissThen != null) dismissThen(onOnline) else onOnline() }),
            )
        }
    }
}

/** 已在排队 in a sheet: the sentence, then in a card how the registration stands and where it is. */
@Composable
internal fun AlreadyQueuedContent(status: AlreadyQueuedStatus) {
    SheetTitle(ALREADY_QUEUED_TITLE)
    SheetText(ALREADY_QUEUED_TEXT)
    SheetTopLine()
    TextCard(status.title, SystemBlue) { CardText(status.line) }
}

/** N3 允许 maimai Q 在后台运行, once after reminders were first switched on (design 3.5). */
@Composable
fun BackgroundRunningSheet(onSettings: () -> Unit, onClose: () -> Unit) {
    AppSheet(onDismiss = onClose) {
        SheetTitle("允许 maimai Q 在后台运行")
        SheetText("部分手机会在锁屏后结束后台应用，导致排队提醒延迟或丢失。请在系统设置中允许 maimai Q 在后台运行，并关闭对它的省电限制。")
        SheetText("设置项的名称和位置因手机品牌而异。")
        SheetPrimary("前往设置", onClick = onSettings)
    }
}

package com.abcccc.maimaiqueue.player.app.ui

import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.TertiaryText
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.showDisabledActionReason
import com.abcccc.maimaiqueue.phone.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import top.yukonga.miuix.kmp.preference.ArrowPreference

// The sheets of joining: J0 加入排队 and N3 允许 maimai Q 在后台运行.

/** J0 加入排队: scanning the terminal's code, or 线上登记 (grey with the website's reason when closed). */
@Composable
fun JoinChooserSheet(view: QueueView, onScan: () -> Unit, onOnline: () -> Unit, onClose: () -> Unit) {
    val pageState = view.state
    val onlineOpen = pageState != null && QueueSnapshot.onlineRegistrationAvailable(pageState)
    AppSheet(onDismiss = onClose) {
        val dismissThen = LocalSheetDismissThen.current
        val context = LocalContext.current
        SheetTitle("加入排队", OperationIcon.JOIN_QUEUE)
        SheetTopLine()
        TestSheetNotice()
        // The two ways to join, as native ArrowPreference rows.
        FormCard {
            ArrowPreference(
                title = "扫描现场终端上的二维码",
                summary = "扫描现场终端首页的二维码后，在手机上选择机台。提交成功后无需签到。",
                onClick = { if (dismissThen != null) dismissThen(onScan) else onScan() },
            )
            // Under a button title the small text is a whole sentence (copy table J0).
            val summary = (pageState?.let(QueueSnapshot::onlineRegistrationSummary) ?: "现场终端离线，暂不能线上加入排队") + "。"
            ArrowPreference(
                title = "线上加入排队",
                summary = summary,
                titleColor = if (onlineOpen) BasicComponentDefaults.titleColor() else BasicComponentDefaults.titleColor(color = TertiaryText),
                summaryColor = if (onlineOpen) BasicComponentDefaults.summaryColor() else BasicComponentDefaults.summaryColor(color = TertiaryText),
                onClick = {
                    if (onlineOpen) {
                        if (dismissThen != null) dismissThen(onOnline) else onOnline()
                    } else {
                        showDisabledActionReason(context, "线上加入排队", summary)
                    }
                },
            )
        }
    }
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

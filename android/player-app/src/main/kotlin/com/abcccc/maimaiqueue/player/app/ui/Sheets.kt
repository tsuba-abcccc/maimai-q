package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.QueueTextSize
import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.player.TestNotice

/** In a sheet that offers operations, while a test is shown. */
@Composable
fun TestSheetNotice() {
    if (LocalTesting.current) SheetNotice(TestNotice.LINE)
}

/** What an explanation sheet shows; [countdownSeconds] 5 when it opened by itself on first use, 0 from “?”. */
data class Explanation(
    val title: String,
    val blocks: List<com.abcccc.maimaiqueue.player.DetailBlock>,
    val countdownSeconds: Int
)

/**
 * The explanation of a tick box (the website's PairedQueueIntroduction): opened by “?” at any
 * time, and by itself the first time the box is ticked, when it can be closed after 5 seconds.
 */
@Composable
fun ExplanationSheet(explanation: Explanation, onClose: () -> Unit) {
    var remaining by androidx.compose.runtime.remember(explanation) { androidx.compose.runtime.mutableIntStateOf(explanation.countdownSeconds) }
    LaunchedEffect(explanation) {
        while (remaining > 0) {
            kotlinx.coroutines.delay(1_000)
            remaining -= 1
        }
    }
    AppSheet(onDismiss = { if (remaining == 0) onClose() }, dismissible = remaining == 0) {
        SheetTitle(explanation.title)
        explanation.blocks.forEachIndexed { index, block ->
            SheetText(block.text, follows = index > 0)
            block.items.forEach { item ->
                Row(Modifier.padding(start = TitleInset, end = TitleInset, top = 4.dp)) {
                    Text("·", color = SecondaryText, style = playerTextStyles.body1)
                    Spacer(Modifier.width(6.dp))
                    Text(item, color = SecondaryText, style = playerTextStyles.body1)
                }
            }
        }
        if (explanation.countdownSeconds > 0) {
            val label = if (remaining > 0) com.abcccc.maimaiqueue.player.PairedQueueCopy.detailsCountdown(remaining)
                else "我知道了"
            SheetPrimary(label, onClick = onClose, enabled = remaining == 0)
        }
    }
}

/**
 * Waiting for the terminal (A8): the spinner, the website's sentence and 在后台等待. [confirming]:
 * the server has not answered and the request is being sent again, which the website says instead.
 */
@Composable
fun WaitingContent(onBackground: () -> Unit, confirming: Boolean = false) {
    Box(Modifier.fillMaxWidth().padding(top = 22.dp), contentAlignment = Alignment.Center) {
        InfiniteProgressIndicator(color = SystemBlue, strokeWidth = 3.dp, size = 34.dp)
    }
    PageNote(
        if (confirming) {
            com.abcccc.maimaiqueue.player.CommandDelivery.CONFIRMING_OPERATION_NOTICE
        } else {
            com.abcccc.maimaiqueue.player.QueueCommandRunner.QUEUE_COMMAND_SUBMITTED_NOTICE
        },
        centred = true
    )
    SheetFooter {
        SheetButton("在后台等待", SheetButtonKind.SECONDARY, Modifier.fillMaxWidth().padding(top = SheetFooterGap), onClick = onBackground)
    }
}

/** A5's steps (plan 第八章): the ⋮ of the first is drawn as the terminal's button itself. */
@Composable
fun KeptBindingSteps(nickname: String) {
    val steps = listOf(
        "点按现场终端右上角的 ${com.abcccc.maimaiqueue.MORE_BUTTON_MARK}。",
        "点按“玩家资料库”。",
        "在玩家资料库中点按“$nickname”。",
        "点按“绑定玩家账户”。",
        "用此设备扫描现场终端上显示的二维码，并设置密码。"
    )
    Column(Modifier.padding(start = TitleInset, end = TitleInset, top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        steps.forEachIndexed { index, step ->
            Row {
                Text(
                    "${index + 1}",
                    color = SecondaryText,
                    fontSize = QueueTextSize.Control,
                    lineHeight = playerTextStyles.body1.lineHeight,
                    modifier = Modifier.width(12.dp)
                )
                Spacer(Modifier.width(10.dp))
                com.abcccc.maimaiqueue.MoreIconText(step, color = PrimaryText, fontSize = QueueTextSize.Control, lineHeight = playerTextStyles.body1.lineHeight)
            }
        }
    }
}

const val KEPT_BINDING_FOOT = "完成后，此设备将改为登录这份资料的玩家账户；其他设备将不再记住这份玩家资料。"

/** A5 绑定玩家账户 (plan 第七章 7.1): from the terminal's home page, five steps. */
@Composable
fun KeptBindingSheet(nickname: String, onScan: () -> Unit, onClose: () -> Unit) {
    AppSheet(onDismiss = onClose) {
        SheetTitle(BIND_ACCOUNT)
        KeptBindingSteps(nickname)
        PageNote(KEPT_BINDING_FOOT)
        SheetPrimary("扫描二维码", onClick = onScan, icon = OperationIcon.SCAN)
    }
}

/** A6 取消记住这份玩家资料？ */
@Composable
fun ForgetKeptSheet(nickname: String, onForget: () -> Unit, onBack: () -> Unit) {
    AppSheet(onDismiss = onBack) {
        SheetTitle("取消记住这份玩家资料？")
        SheetText("此设备的“我的排队”将不再显示“$nickname”的登记，也不再接收排队通知。玩家资料和登记不受影响。")
        SheetActions(
            confirmText = FORGET_KEPT,
            onConfirm = onForget,
            onCancel = onBack,
            danger = true,
        )
    }
}

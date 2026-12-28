package com.abcccc.maimaiqueue

import androidx.compose.foundation.background
import com.abcccc.maimaiqueue.phone.SheetTopLine
import com.abcccc.maimaiqueue.phone.SheetActions
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.AppSheet
import com.abcccc.maimaiqueue.phone.FullPage
import com.abcccc.maimaiqueue.phone.PageNote
import com.abcccc.maimaiqueue.phone.RowChevron
import com.abcccc.maimaiqueue.phone.RowDivider
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SectionLabel
import com.abcccc.maimaiqueue.phone.SheetPrimary
import com.abcccc.maimaiqueue.phone.SheetTextButton
import com.abcccc.maimaiqueue.phone.SheetTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

// 等待执行的操作 (docs/plans/management-additions-2026-12.md, 一; mockup frames A1–A3): the row
// under the queue tab's title while operations wait for the terminal, the page that lists them
// with the results of the last 10 minutes, and 撤销 for what the terminal has not taken yet.
// Sizes: the mockup's px (already at 86 %) ÷ 0.86 in sp, its spacing in dp.

/** The light blue outline of a white button (#B8D7FF). */
internal val ManagementOutlineBlue = Color(0xFFB8D7FF)

/** A1: “N 项操作等待现场终端执行” under the title lines; nothing while none waits. */
@Composable
internal fun ManagementPendingCommandsRow(state: ManagementState, overview: ManagementOverview) {
    val count = overview.pendingCommandCount
    if (!overview.capabilities.commandQueue || count <= 0) return
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardBackground)
            .border(1.dp, ManagementOutlineBlue, RoundedCornerShape(14.dp))
            .clickable { state.open(ManagementPage.Commands) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(color = SystemBlue, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            "$count 项操作等待现场终端执行",
            color = SystemBlue,
            fontSize = QueueTextSize.Control,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 21.sp,
            modifier = Modifier.weight(1f)
        )
        RowChevron(20.dp)
    }
}

/** A2: the operations waiting for the terminal, then the results of the last 10 minutes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ManagementCommandsPage(state: ManagementState) {
    var list by remember { mutableStateOf<ManagementCommandList?>(null) }
    var readAtMillis by remember { mutableLongStateOf(0L) }
    var failed by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var cancelling by remember { mutableStateOf<ManagementQueuedCommand?>(null) }
    val guard = remember { ManagementCancelGuard() }
    val scope = rememberCoroutineScope()
    suspend fun read() {
        runCatching { state.api().fetchCommandList() }
            .onSuccess {
                list = it
                readAtMillis = System.currentTimeMillis()
                failed = false
            }
            .onFailure { if (it is CancellationException) throw it else failed = true }
    }
    // Read again with every reading of the overview: the 30-second refresh, pull to refresh and
    // the refresh after an operation.
    LaunchedEffect(state.overview) { read() }
    val clock = rememberManagementQueueClock()
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            refreshing = true
            state.refresh()
            scope.launch {
                read()
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize()
    ) {
        FullPage(
            title = "等待执行的操作",
            subtitle = "现场终端尚未取走的操作可以撤销。",
            onBack = { state.back() }
        ) {
            val shown = list
            if (shown == null) {
                PageNote(
                    if (failed) "暂时无法读取等待执行的操作，请稍后重试。" else "正在读取",
                    centred = true,
                    top = 40.dp
                )
                return@FullPage
            }
            // Counted on the server's clock, moved on by the time since it was read.
            val now = shown.serverTimeMillis + (clock - readAtMillis).coerceAtLeast(0L)
            if (shown.waiting.isEmpty() && shown.recent.isEmpty()) {
                PageNote("当前没有等待执行的操作。", centred = true, top = 40.dp)
                return@FullPage
            }
            if (shown.waiting.isNotEmpty()) {
                SectionLabel("等待执行")
                RowGroup {
                    shown.waiting.forEachIndexed { index, command ->
                        if (index > 0) RowDivider()
                        ManagementCommandRow(
                            command,
                            now,
                            onCancel = if (guard.offers(command)) ({ cancelling = command }) else null
                        )
                    }
                }
            }
            if (shown.recent.isNotEmpty()) {
                SectionLabel("最近 10 分钟")
                RowGroup {
                    shown.recent.forEachIndexed { index, command ->
                        if (index > 0) RowDivider()
                        ManagementCommandRow(command, now, onCancel = null)
                    }
                }
            }
        }
    }
    cancelling?.let { command ->
        val ago = managementTimeAgo(command.createdAtMillis, (list?.serverTimeMillis ?: clock) + (clock - readAtMillis).coerceAtLeast(0L))
        AppSheet(onDismiss = { cancelling = null }) {
            SheetTitle("撤销“${command.title}”？")
            Text(
                joinDetail(command.subject, "${ago}由${command.sourceLabel}发出"),
                color = SecondaryText,
                fontSize = QueueTextSize.Body,
                lineHeight = 20.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
            Text(
                "现场终端尚未取走这项操作。撤销后，这项操作将不会执行，当前的排队状态和设置保持不变。",
                color = SecondaryText,
                fontSize = QueueTextSize.Body,
                lineHeight = 21.sp,
                modifier = Modifier.padding(top = 10.dp)
            )
            SheetActions(
                confirmText = "撤销操作",
                onConfirm = {
                cancelling = null
                // A second tap (the sheet still closing) sends nothing.
                if (guard.begin(command.commandId)) {
                    var succeeded = false
                    state.cancelQueuedCommand(
                        command,
                        onDone = { succeeded = true },
                        onFinished = {
                            guard.finish(command.commandId, succeeded)
                            scope.launch { read() }
                        }
                    )
                }
            },
                onCancel = { cancelling = null }
            )
        }
    }
}

/**
 * 撤销: green 已撤销… with whom it was for; red with the server's sentence when the terminal has
 * taken it meanwhile (现场终端已开始处理，无法撤销。) or it has finished.
 */
private fun ManagementState.cancelQueuedCommand(command: ManagementQueuedCommand, onDone: () -> Unit, onFinished: () -> Unit) {
    direct(
        ManagementOperationLabel("撤销${command.title}", command.subject, managementCancelledTitle(command.title)),
        onDone = onDone,
        onFinished = onFinished
    ) { api ->
        try {
            api.cancelCommand(command.commandId)
        } catch (refused: ManagementApiException) {
            throw managementCancelRefusal(refused)
        }
        command.subject
    }
}

/**
 * 撤销 sent once: a row being taken back, or taken back, offers 撤销 no more (its row hides the
 * button at once, before the list is read again), and a second tap sends nothing.
 */
internal class ManagementCancelGuard {
    var sending by mutableStateOf(emptySet<String>())
        private set
    var cancelled by mutableStateOf(emptySet<String>())
        private set

    /** Whether [commandId] may be sent now; it is then being sent. */
    fun begin(commandId: String): Boolean {
        if (commandId in sending || commandId in cancelled) return false
        sending = sending + commandId
        return true
    }

    fun finish(commandId: String, succeeded: Boolean) {
        sending = sending - commandId
        if (succeeded) cancelled = cancelled + commandId
    }

    fun offers(command: ManagementQueuedCommand): Boolean =
        managementCommandCancellable(command) && command.commandId !in sending && command.commandId !in cancelled
}

/**
 * The refusal of 撤销 in the server's words; a finished command that the server returns without
 * a sentence is told by its state (现场终端已执行。).
 */
internal fun managementCancelRefusal(refused: ManagementApiException): ManagementApiException {
    if (refused.code != "COMMAND_FINISHED") return refused
    val answer = refused.body?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return refused
    if (answer.has("error") && answer.optString("error").isNotBlank()) return refused
    val command = (answer.optJSONObject("command") ?: answer).let(::parseManagementQueuedCommand)
    val status = managementCommandStatus(command).first.takeIf { it.isNotBlank() } ?: return refused
    return ManagementApiException(refused.statusCode, if (status.endsWith("。")) status else "$status。", refused.code, refused.body)
}

/** One operation (.op): its name, whom it is for·from where·when, its state, and 撤销 where it can. */
@Composable
private fun ManagementCommandRow(command: ManagementQueuedCommand, nowMillis: Long, onCancel: (() -> Unit)?) {
    val (status, tone) = managementCommandStatus(command)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 14.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(command.title, color = PrimaryText, fontSize = QueueTextSize.CardTitle, fontWeight = FontWeight.SemiBold, lineHeight = 23.sp)
            Text(
                joinDetail(command.subject, command.sourceLabel, managementTimeAgo(command.createdAtMillis, nowMillis)),
                color = SecondaryText,
                fontSize = QueueTextSize.Caption,
                lineHeight = 17.5.sp,
                modifier = Modifier.padding(top = 1.dp)
            )
            if (status.isNotEmpty()) {
                Text(
                    status,
                    color = when (tone) {
                        ManagementCommandTone.WAITING -> SystemBlue
                        ManagementCommandTone.DONE -> SuccessText
                        ManagementCommandTone.NOT_DONE -> NoShowStatusColor
                        ManagementCommandTone.CANCELLED -> TertiaryText
                    },
                    fontSize = QueueTextSize.Caption,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 17.5.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
        if (onCancel != null) {
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.height(36.dp).clip(RoundedCornerShape(10.dp)).background(CardBackground)
                    .border(1.dp, ManagementOutlineBlue, RoundedCornerShape(10.dp))
                    .clickable(onClick = onCancel).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("撤销", color = SystemBlue, fontSize = QueueTextSize.Control, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

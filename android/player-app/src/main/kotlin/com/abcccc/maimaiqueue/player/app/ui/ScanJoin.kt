package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.GenderMark
import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.OperationIconPath
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.strokeIcon
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.Separator
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.TertiaryText
import com.abcccc.maimaiqueue.TickIcon
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.player.FormProblems
import com.abcccc.maimaiqueue.player.CommandDelivery
import com.abcccc.maimaiqueue.player.DetailBlock
import com.abcccc.maimaiqueue.player.NotificationSettings
import com.abcccc.maimaiqueue.player.PairedQueueCopy
import com.abcccc.maimaiqueue.player.PlayPreference
import com.abcccc.maimaiqueue.player.QrLink
import com.abcccc.maimaiqueue.player.QueueActions
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.player.ScanChoices
import com.abcccc.maimaiqueue.player.ScanCompletion
import com.abcccc.maimaiqueue.player.ScanProfile
import com.abcccc.maimaiqueue.player.ScanRegistrationFlow
import com.abcccc.maimaiqueue.player.ScanRegistrationRules
import com.abcccc.maimaiqueue.player.ScanState
import com.abcccc.maimaiqueue.player.ScanStep
import com.abcccc.maimaiqueue.player.SoloPassCopy
import com.abcccc.maimaiqueue.player.WaitEstimateCopy

// 扫码加入排队 (design 四, mockup J1–J3-a): the terminal's QR code of step 2 of its join flow,
// with the player's own profile. The steps, the request and the sentences are the scan page's
// (MobileRegistrationFlow.vue) through ScanRegistrationFlow; where the app words a sentence
// differently, the copy table (docs/plans/player-app-copy.md, 二之三) says why.

/** A join page that may ask 排队期间在这台手机上提醒 the first time (design 3.5). */
interface JoinReminderQuestion {
    /** The tick; null when it is not asked. */
    var reminderTick: Boolean?
    var reminderError: String
}

/** The scan flow of one QR code. It lives in AppState, so that 在后台等待 keeps it going. */
class ScanJoinState(val link: QrLink) : JoinReminderQuestion {
    var flow: ScanRegistrationFlow? = null
    var state by mutableStateOf(ScanState(ScanStep.LOADING))
    var choices by mutableStateOf(ScanChoices(selectedPreference = null))
    var completion by mutableStateOf(ScanCompletion())
    /** Whether 补全资料 came first; its answers are then sent with the registration. */
    var completing by mutableStateOf(false)
    /** 返回 of 确认加入排队 goes back to 补全资料 when that came first. */
    var showingCompletion by mutableStateOf(false)
    var closingAcknowledged = false
    var closingWarningVisible by mutableStateOf(false)
    /** 在后台等待 was pressed: the result comes as a banner on 排队状态. */
    var inBackground by mutableStateOf(false)
    /** J3's tick 排队期间在这台手机上提醒; null when it is not asked (design 3.5: the first join only). */
    override var reminderTick by mutableStateOf<Boolean?>(null)
    override var reminderError by mutableStateOf("")
    var explanation by mutableStateOf<Explanation?>(null)
    /** U35: where the player's registration already is, when they have one (shown instead of J1). */
    var alreadyQueued by mutableStateOf<String?>(null)
    /** The explanations opened by themselves in this flow, so that each opens once. */
    val explained = mutableSetOf<String>()
}

/** What the pages of the flow ask of AppState. */
class ScanJoinCallbacks(
    val onBack: () -> Unit,
    val onSubmit: () -> Unit,
    val onContinueCompletion: () -> Unit,
    val onBackground: () -> Unit,
    val onRetryOpen: () -> Unit,
    val onResend: () -> Unit,
    val onRetryResult: () -> Unit,
    val onConfirmClosing: () -> Unit,
    /** 查看排队状态 / 返回排队状态. */
    val onLeave: () -> Unit,
    /** A machine of 排队机台, for a code without one (design J1-p2). */
    val onChooseMachine: (String) -> Unit = {}
)

/** The terminal's sentence while the result is being confirmed, without 请保持页面打开 (copy table). */
const val CONFIRMING_REGISTRATION_DETAIL_APP = "暂时无法连接服务端，正在确认这次登记的结果。"

@Composable
fun ScanJoinScreen(join: ScanJoinState, view: QueueView?, callbacks: ScanJoinCallbacks) {
    val state = join.state
    val alreadyQueued = join.alreadyQueued
    if (alreadyQueued != null && (state.step == ScanStep.CONFIRM || state.step == ScanStep.COMPLETE)) {
        // U35: the online join's 已在排队 page, before anything is filled in.
        ResultPage(
            mark = null,
            top = 180.dp,
            title = "已在排队",
            text = "这名玩家已经有一份有效登记，不能重复加入。",
            note = alreadyQueued,
            primary = "查看我的排队" to callbacks.onLeave
        )
        return
    }
    when (state.step) {
        ScanStep.CONFIRM -> if (join.showingCompletion) CompletionPage(join, callbacks) else ConfirmPage(join, view, callbacks)
        ScanStep.COMPLETE -> CompletionPage(join, callbacks)
        ScanStep.LOADING, ScanStep.SUBMITTING, ScanStep.PENDING -> WaitingPage(state, callbacks)
        ScanStep.SUCCESS -> JoinedPage(join, view, callbacks)
        ScanStep.REJECTED -> ResultPage(
            mark = ResultMark.FAILED,
            top = 150.dp,
            title = "这次登记没有执行",
            text = state.resultDetail,
            note = scanAgainNote(state.resultDetail),
            primary = "返回排队状态" to callbacks.onLeave
        )
        ScanStep.ERROR -> ResultPage(
            mark = ResultMark.WARNING,
            top = 150.dp,
            title = "无法继续使用这张二维码",
            text = state.errorDetail,
            primary = "重试" to callbacks.onRetryOpen,
            secondary = "返回排队状态" to callbacks.onLeave
        )
        ScanStep.SUBMIT_ERROR -> ResultPage(
            mark = ResultMark.WARNING,
            top = 150.dp,
            title = "暂时无法确认提交结果",
            text = state.resultDetail,
            note = "重新提交不会创建重复的登记。",
            primary = "重新提交" to callbacks.onResend,
            secondary = "返回排队状态" to callbacks.onLeave
        )
        ScanStep.RESULT_ERROR -> ResultPage(
            mark = ResultMark.WARNING,
            top = 150.dp,
            title = "暂时无法读取处理结果",
            text = state.resultDetail,
            primary = "重新读取处理结果" to callbacks.onRetryResult,
            secondary = "返回排队状态" to callbacks.onLeave
        )
    }
    join.explanation?.let { explanation -> ExplanationSheet(explanation) { join.explanation = null } }
    if (join.closingWarningVisible) ClosingWarningSheet(join, callbacks)
}

/** The scan page's sentence for a session that has ended (J3-a, C2-a), when no reason is given. */
// The code itself is named, as the terminal names its card 使用移动设备扫码 (maintainer 2026-12-21).
const val MOBILE_REGISTRATION_ENDED = "这张二维码已经失效。如需继续，请重新扫描现场终端上正在显示的二维码。"

/** The way on after a reason: 如需继续，请重新扫描…, unless the reason already says to scan again. */
fun scanAgainNote(reason: String): String? =
    "如需继续，请重新扫描现场终端上正在显示的二维码。".takeUnless { "请重新扫描" in reason }

/** J1 确认加入排队. */
@Composable
private fun ConfirmPage(join: ScanJoinState, view: QueueView?, callbacks: ScanJoinCallbacks) {
    val state = join.state
    val data = state.data ?: return
    val session = data.session ?: return
    val profile = state.profile ?: return
    val choices = join.choices
    val needsCurrent = ScanRegistrationRules.needsCurrentPreference(session, profile)
    val passingForSoloDefault = ScanRegistrationRules.passingForSoloDefault(data, session, profile, choices)
    val blockedReason = ScanRegistrationRules.blockedReason(session, profile, choices)
    FullPage(
        title = "加入排队",
        icon = OperationIcon.JOIN_QUEUE,
        subtitle = ScanRegistrationRules.confirmationSubtitle(session),
        onBack = callbacks.onBack,
        bottom = {
            BarReason(blockedReason)
            BarButton(
                "完成并加入排队",
                onClick = callbacks.onSubmit,
                icon = OperationIcon.JOIN_QUEUE.imageVector,
                enabled = blockedReason == null
            )
        }
    ) {
        ProfileSummaryCard(profile, view.ownAvatarUrl(profile.profileId, profile.publicPlayerId))
        SectionLabel("机台")
        if (session.machineChoice && state.machineCaption.isNotEmpty()) FieldHelp(state.machineCaption)
        RowGroup {
            if (session.machineChoice) {
                // J1-p2: the code on the terminal's home page names no machine; the machines are
                // listed as the website's 选择机台 lists them, chosen as in the online join (J4).
                data.machines.filter { !it.id.isNullOrEmpty() }.forEachIndexed { index, machine ->
                    if (index > 0) RowDivider(0.dp)
                    val chosen = machine.id == session.machineId
                    MachineRadioRow(
                        selected = chosen,
                        name = com.abcccc.maimaiqueue.player.MachineConfigurations.formatMiddleDots(machine.name.ifEmpty { machine.id.orEmpty() }),
                        description = ScanRegistrationRules.machineChoiceDescription(machine),
                        badge = "",
                        wait = if (chosen) {
                            ScanRegistrationRules.newRegistrationWaitSummary(data, session, choices) ?: ScanRegistrationRules.machineChoiceWait(machine)
                        } else {
                            ScanRegistrationRules.machineChoiceWait(machine)
                        },
                        enabled = machine.available
                    ) { machine.id?.let(callbacks.onChooseMachine) }
                }
            } else {
                val machine = view?.machines?.firstOrNull { it.id == session.machineId }
                JoinMachineRow(
                    name = session.machineName,
                    summary = machine?.let(QueueSnapshot::machineSummary),
                    wait = ScanRegistrationRules.newRegistrationWaitSummary(data, session, choices)
                )
            }
        }
        val passingTick: @Composable (Boolean) -> Unit = { nested ->
            TickRow(
                nested = nested,
                checked = choices.allowsPassing,
                title = SoloPassCopy.SOLO_TICK_BOX_LABEL,
                description = SoloPassCopy.SOLO_TICK_BOX_NOTE,
                onHelp = { join.explanation = passingExplanation(0) }
            ) {
                val turnedOn = !choices.allowsPassing
                join.choices = choices.copy(allowsPassing = turnedOn)
                if (turnedOn && !profile.passingExplanationShown && join.explained.add("passing")) {
                    join.explanation = passingExplanation(5)
                }
            }
        }
        if (needsCurrent) {
            SectionLabel("本次游玩偏好")
            RowGroup {
                RadioRow(
                    choices.selectedPreference == "SOLO",
                    PlayPreference.SOLO.label,
                    QueueActions.preferenceDescription(PlayPreference.SOLO)
                ) { join.choices = choices.copy(selectedPreference = "SOLO") }
                if (ScanRegistrationRules.showsPassingTickBox(data, session, profile, choices)) passingTick(true)
                RowDivider(0.dp)
                RadioRow(
                    choices.selectedPreference == "OPEN_TO_JOIN",
                    PlayPreference.OPEN_TO_JOIN.label,
                    QueueActions.preferenceDescription(PlayPreference.OPEN_TO_JOIN),
                    badge = QueueActions.PREFERENCE_RECOMMENDED_BADGE
                ) { join.choices = choices.copy(selectedPreference = "OPEN_TO_JOIN") }
            }
        } else if (passingForSoloDefault) {
            SectionLabel("本次游玩偏好")
            RowGroup {
                Text(
                    "本次将使用“单人游玩”。",
                    color = PrimaryText,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
                )
                passingTick(false)
            }
        }
        if (ScanRegistrationRules.rememberOffered(data, session, profile)) {
            RowGroup {
                TickRow(choices.rememberPreference, QueueActions.REMEMBER_PREFERENCE_LABEL, null) {
                    join.choices = choices.copy(rememberPreference = !choices.rememberPreference)
                }
            }
        }
        val pairedName = session.pairedMachineName
        if (ScanRegistrationRules.showsPairedTickBox(session) && pairedName != null) {
            RowGroup {
                TickRow(
                    choices.allowsPairedArrangement,
                    PairedQueueCopy.tickBoxLabel(pairedName),
                    PairedQueueCopy.TICK_BOX_NOTE,
                    onHelp = { join.explanation = pairedExplanation(pairedName, 0) }
                ) {
                    val turnedOn = !choices.allowsPairedArrangement
                    join.choices = choices.copy(allowsPairedArrangement = turnedOn)
                    if (turnedOn && !profile.pairedQueueExplanationShown && join.explained.add("paired")) {
                        join.explanation = pairedExplanation(pairedName, 5)
                    }
                }
            }
        }
        if (ScanRegistrationRules.singlePlayerMachine(session)) {
            PageNote("${session.machineName} 仅能容纳一人游玩，本次将使用“单人游玩”。玩家资料中的默认游玩偏好不会改变。")
        }
        PageNote("这份登记在现场扫码创建，提交成功后无需签到。")
        if (state.errorDetail.isNotEmpty()) FieldHelp(state.errorDetail, error = true)
    }
}

private fun pairedExplanation(pairedName: String, countdown: Int) =
    Explanation(PairedQueueCopy.DETAILS_TITLE, PairedQueueCopy.detailsBlocks(pairedName), countdown)

private fun passingExplanation(countdown: Int) =
    Explanation(SoloPassCopy.DETAILS_TITLE, SoloPassCopy.detailsBlocks().map { DetailBlock(it) }, countdown)

/**
 * The avatar picture of the player account signed in, when the profile shown is its own (by id or
 * by player number); null for anyone else's profile, which the server gives without a picture.
 */
fun QueueView?.ownAvatarUrl(profileId: String?, publicPlayerId: String?): String? {
    val own = this?.data?.account?.profile ?: return null
    val matches = own.profileId == profileId || (!publicPlayerId.isNullOrEmpty() && own.publicPlayerId == publicPlayerId)
    return own.avatarUrl?.takeIf { matches }
}

/** The profile card of J1 and J4 (.pcard): avatar 48, nickname with the gender mark, and the player number. */
@Composable
fun ProfileSummaryCard(
    profileId: String,
    nickname: String,
    gender: String?,
    publicPlayerId: String?,
    /** The profile's own picture, where it is known (see [ownAvatarUrl]); else the letter circle. */
    avatarUrl: String? = null
) {
    Row(
        Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardBackground)
            .border(1.dp, Separator, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (avatarUrl != null) PlayerAvatarPicture(avatarUrl, 48) else PlayerAvatarCircle(profileId, nickname, 48)
        Spacer(Modifier.width(12.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(nickname, color = PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp, modifier = Modifier.alignByBaseline())
                GenderMark(gender, 17.sp)
            }
            // The card says who it is, as the terminal's profile card: the nickname and the player
            // number only (2026-12-22); the QQ is the player's own and is not repeated here.
            publicPlayerId?.let {
                Text("玩家编号 $it", color = SecondaryText, fontSize = com.abcccc.maimaiqueue.QueueTextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
private fun ProfileSummaryCard(profile: ScanProfile, avatarUrl: String?) =
    ProfileSummaryCard(profile.profileId, profile.nickname, profile.gender, profile.publicPlayerId, avatarUrl)

/** The one read-only row of 排队机台 (J1): the machine's name, counts, 新登记预计等待. */
@Composable
private fun JoinMachineRow(name: String, summary: String?, wait: String?) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, color = PrimaryText, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp)
            if (!summary.isNullOrEmpty()) Text(summary, color = SecondaryText, fontSize = 12.sp, lineHeight = 18.sp)
        }
        if (wait != null) {
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 10.dp)) {
                Text(WaitEstimateCopy.NEW_REGISTRATION_WAIT_LABEL, color = TertiaryText, fontSize = 12.sp, lineHeight = 16.sp)
                Text(wait, color = PrimaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
            }
        }
    }
}

/** J1-a 补全资料: the scan page's step for a profile the terminal created without these settings. */
@Composable
private fun CompletionPage(join: ScanJoinState, callbacks: ScanJoinCallbacks) {
    val state = join.state
    val profile = state.profile ?: return
    val completion = join.completion
    FullPage(
        title = "补全资料",
        subtitle = "确认 QQ 显示范围和排队通知设置后，才能继续使用“${profile.nickname}”这份资料。",
        onBack = callbacks.onBack,
        bottom = {
            if (!ScanRegistrationRules.completionValid(profile, completion)) BarReason(FormProblems.qqNumber(completion.qqNumber))
            BarButton(
                "继续核对",
                onClick = callbacks.onContinueCompletion,
                enabled = ScanRegistrationRules.completionValid(profile, completion)
            )
        }
    ) {
        if (!profile.qqPresent) {
            SectionLabel("QQ 号")
            InputField(
                value = completion.qqNumber,
                onValueChange = { typed -> join.completion = completion.copy(qqNumber = typed.filter(Char::isDigit).take(12)) },
                placeholder = "5 至 12 位数字",
                keyboardType = KeyboardType.Number
            )
        } else {
            PageNote("原有 QQ 号会继续保留，无需重新填写。")
        }
        SectionLabel("QQ 显示范围")
        RowGroup {
            RadioRow(completion.qqVisibility == "TERMINAL_ONLY", "仅现场终端显示", null) {
                join.completion = completion.copy(qqVisibility = "TERMINAL_ONLY")
            }
            RowDivider(0.dp)
            RadioRow(completion.qqVisibility == "PUBLIC_WEBSITE", "在所有设备上显示", null) {
                join.completion = completion.copy(qqVisibility = "PUBLIC_WEBSITE")
            }
        }
        SectionLabel("排队通知")
        NotificationSettingsGroup(completion.notifications) { join.completion = completion.copy(notifications = it) }
        if (state.errorDetail.isNotEmpty()) FieldHelp(state.errorDetail, error = true)
    }
}

/** The scan page's 排队通知 (MobileProfileSettings.vue): the main switch, then the four kinds. */
@Composable
fun NotificationSettingsGroup(settings: NotificationSettings, onChange: (NotificationSettings) -> Unit) {
    RowGroup {
        SwitchRow("接收排队通知", NOTIFICATIONS_OFF_LINE, settings.enabled) { onChange(settings.copy(enabled = it)) }
        RowDivider()
        NotificationKindRows(settings) { kind, on -> onChange(settings.with(kind, on)) }
    }
}

/** J2: the spinner, what the app is waiting for, and 在后台等待. */
@Composable
private fun WaitingPage(state: ScanState, callbacks: ScanJoinCallbacks) {
    val (title, text) = when {
        state.step == ScanStep.LOADING -> "正在读取玩家资料" to null
        state.confirming -> CommandDelivery.CONFIRMING_RESULT_TITLE to CONFIRMING_REGISTRATION_DETAIL_APP
        state.step == ScanStep.SUBMITTING -> "正在提交登记" to null
        else -> "正在等待现场终端确认" to null
    }
    WaitingLayout(title, text, onBackground = if (state.step == ScanStep.LOADING) null else callbacks.onBackground)
}

/** J2's layout: the spinner 44 at 220, the title, the text, a note, and 在后台等待 when there is one. */
@Composable
internal fun WaitingLayout(
    title: String,
    text: String? = null,
    note: String? = null,
    onBack: (() -> Unit)? = null,
    onBackground: (() -> Unit)?
) {
    FullPage(
        title = "",
        onBack = onBack,
        bottom = if (onBackground == null) null else ({ BarButton("在后台等待", onClick = onBackground, secondary = true) })
    ) {
        Spacer(Modifier.height(220.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            InfiniteProgressIndicator(color = SystemBlue, strokeWidth = 3.dp, size = 44.dp)
        }
        CentredTitle(title, top = 20.dp)
        if (text != null) CentredText(text, top = ResultTextTop, horizontal = 12.dp)
        if (note != null) CentredText(note, top = ResultNoteTop, horizontal = 12.dp)
    }
}

/** J3 已加入排队. */
@Composable
private fun JoinedPage(join: ScanJoinState, view: QueueView?, callbacks: ScanJoinCallbacks) {
    FullPage(title = "", onBack = null, bottom = { BarButton("查看排队状态", onClick = callbacks.onLeave) }) {
        ResultMarkIcon(ResultMark.DONE, top = 96.dp)
        CentredTitle("已加入排队", top = 16.dp)
        CentredText(join.state.resultDetail, top = ResultTextTop)
        if (view != null) JoinedPositionCard(view)
        PageNote("这份登记在现场扫码创建，无需签到。", centred = true)
        val tick = join.reminderTick
        if (tick != null) {
            RowGroup(top = 16.dp) {
                TickRow(tick, "排队期间在这台手机上提醒", "通知栏常驻显示位置和预计时间，并按“排队通知”中的选择提醒。") {
                    join.reminderTick = !tick
                    join.reminderError = ""
                }
            }
            if (join.reminderError.isNotEmpty()) FieldHelp(join.reminderError, error = true)
        }
    }
}

/**
 * Under the title of a result or waiting page: the text keeps more distance from the title than
 * one paragraph from the next (maintainer 2026-12-22); the website's OutcomePage has the same.
 */
internal val ResultTextTop = 12.dp
internal val ResultNoteTop = 8.dp

/**
 * The mark above a result's title: lines in the colour of the title, with no circle behind them
 * (maintainer 2026-12-22), the same drawings as the website's OutcomePage.
 */
enum class ResultMark(val icon: ImageVector) {
    DONE(TickIcon),
    FAILED(strokeIcon("result-failed", OperationIconPath("M18 6 6 18"), OperationIconPath("m6 6 12 12"), lineWidth = 2.6f)),
    WARNING(
        strokeIcon(
            "result-warning",
            OperationIconPath("m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3"),
            OperationIconPath("M12 9v4"),
            OperationIconPath("M12 17h.01")
        )
    )
}

/** J3-a and the scan page's other end states: the mark (none where the page only tells something), the title, the reason, a note and the buttons. */
@Composable
internal fun ResultPage(
    mark: ResultMark?,
    top: Dp,
    title: String,
    text: String,
    note: String? = null,
    primary: Pair<String, () -> Unit>,
    secondary: Pair<String, () -> Unit>? = null,
    /** The operation's icon on the second button (为他人线上加入排队). */
    secondaryIcon: OperationIcon? = null,
    extra: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {}
) {
    FullPage(
        title = "",
        onBack = null,
        bottom = {
            BarButton(primary.first, onClick = primary.second)
            if (secondary != null) {
                Spacer(Modifier.height(8.dp))
                BarButton(secondary.first, onClick = secondary.second, secondary = true, icon = secondaryIcon?.imageVector)
            }
        }
    ) {
        if (mark != null) ResultMarkIcon(mark, top = top)
        CentredTitle(title, top = if (mark != null) 16.dp else top)
        if (text.isNotEmpty()) CentredText(text, top = ResultTextTop)
        if (note != null) {
            Text(
                note,
                color = SecondaryText,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = ResultNoteTop)
            )
        }
        extra()
    }
}

@Composable
private fun ResultMarkIcon(mark: ResultMark, top: Dp) {
    Box(Modifier.padding(top = top).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Icon(mark.icon, contentDescription = null, tint = PrimaryText, modifier = Modifier.size(44.dp))
    }
}

@Composable
internal fun CentredTitle(text: String, top: Dp) {
    Text(
        text,
        color = PrimaryText,
        fontSize = com.abcccc.maimaiqueue.phone.PageTitleSize,
        fontWeight = FontWeight.SemiBold,
        lineHeight = com.abcccc.maimaiqueue.phone.PageTitleLine,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = top)
    )
}

@Composable
internal fun CentredText(text: String, top: Dp, horizontal: Dp = 0.dp) {
    Text(
        text,
        color = SecondaryText,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(start = horizontal, end = horizontal, top = top)
    )
}

/** J5 可能无法在闭店前游玩, before the registration is sent. */
@Composable
private fun ClosingWarningSheet(join: ScanJoinState, callbacks: ScanJoinCallbacks) {
    val data = join.state.data ?: return
    val session = data.session ?: return
    AppSheet(onDismiss = { join.closingWarningVisible = false }) {
        SheetTitle(WaitEstimateCopy.CLOSING_WARNING_TITLE)
        SheetText(ScanRegistrationRules.closingWarningSentence(data, session))
        SheetActions(
            confirmText = WaitEstimateCopy.CLOSING_WARNING_CONFIRM,
            icon = OperationIcon.JOIN_QUEUE,
            onConfirm = callbacks.onConfirmClosing,
            onCancel = { join.closingWarningVisible = false }
        )
    }
}

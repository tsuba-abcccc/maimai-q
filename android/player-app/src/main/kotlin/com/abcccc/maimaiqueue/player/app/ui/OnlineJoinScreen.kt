package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.WarningText
import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.OnlineRegistrationStatusColor
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.player.CommandDelivery
import com.abcccc.maimaiqueue.player.DetailBlock
import com.abcccc.maimaiqueue.player.OnlineCheckInCopy
import com.abcccc.maimaiqueue.player.OnlineCheckInRule
import com.abcccc.maimaiqueue.player.OnlineJoinAudience
import com.abcccc.maimaiqueue.player.OnlineJoinChoices
import com.abcccc.maimaiqueue.player.OnlineJoinContext
import com.abcccc.maimaiqueue.player.OnlineJoinFlow
import com.abcccc.maimaiqueue.player.OnlineJoinMachine
import com.abcccc.maimaiqueue.player.OnlineJoinRules
import com.abcccc.maimaiqueue.player.OnlineJoinStep
import com.abcccc.maimaiqueue.player.PairedQueueCopy
import com.abcccc.maimaiqueue.player.PlayPreference
import com.abcccc.maimaiqueue.player.PlayerApi
import com.abcccc.maimaiqueue.player.QueueActions
import com.abcccc.maimaiqueue.player.RegistrationLocation
import com.abcccc.maimaiqueue.player.SoloPassCopy
import com.abcccc.maimaiqueue.player.ThreadSleepWaiter
import com.abcccc.maimaiqueue.player.WaitEstimateCopy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 线上登记 (design 四, mockup J4, J4-a, J5): the website's online join on the queue page
// (QueueStatusPanel.vue) through OnlineJoinFlow, with the player's own profile (SELF) or, as on the
// website, someone else's looked up by QQ number (OTHER). The sentences are the website's; where
// the app words one differently, the copy table (二之五) says why.

/** One online join. It lives in AppState, so that 在后台等待 keeps it going. */
class OnlineJoinController(
    val audience: OnlineJoinAudience,
    private val scope: CoroutineScope,
    api: PlayerApi,
    /** The queue page as it is now, read again for every step. */
    private val contextOf: () -> OnlineJoinContext?,
    private val locationsOf: () -> List<RegistrationLocation>,
    /** Whether this controller is still the one AppState shows. */
    private val current: (OnlineJoinController) -> Boolean,
    /** A result that arrives after 在后台等待. */
    private val onBackgroundResult: (ResultBanner) -> Unit,
    private val onSuccess: (OnlineJoinController) -> Unit,
    /** The machine whose details the player came from; selected first. */
    private val presetMachineId: String? = null
) : JoinReminderQuestion {
    private val flow = OnlineJoinFlow(api, ThreadSleepWaiter, audience)
    var state by mutableStateOf(flow.state)
        private set
    var qq by mutableStateOf("")
    var choices by mutableStateOf(OnlineJoinChoices(machineId = "", preference = null))
    var busy by mutableStateOf(false)
        private set
    /** J5: the machine asked about, and whether confirming the warning goes on to submit (or to choosing it). */
    var closingWarning by mutableStateOf<Pair<String, Boolean>?>(null)
    var explanation by mutableStateOf<Explanation?>(null)
    val explained = mutableSetOf<String>()
    /** Why the machine selected is, under the machines (as the scan join). */
    var machineCaption by mutableStateOf("")
        private set
    var inBackground by mutableStateOf(false)
    override var reminderTick by mutableStateOf<Boolean?>(null)
    override var reminderError by mutableStateOf("")

    fun context(): OnlineJoinContext? = contextOf()

    fun options(): List<OnlineJoinMachine> = context()?.let { OnlineJoinRules.machineOptions(state.lookup, it) }.orEmpty()

    fun machine(): OnlineJoinMachine? = options().firstOrNull { it.id == choices.machineId }

    fun existingText(): String = OnlineJoinRules.existingRegistrationText(state.lookup?.existingRegistration, locationsOf())

    /** For SELF looks the own profile up at once; its page never waits for something that was not started. */
    fun start(ownQq: String?) {
        if (audience != OnlineJoinAudience.SELF) return
        if (ownQq == null || context() == null) {
            state = flow.cannotLookUp()
            return
        }
        qq = ownQq
        lookUp()
    }

    /** 查询玩家资料, and the reading of the own profile. */
    fun lookUp() {
        val context = context() ?: return
        if (busy) return
        busy = true
        scope.launch {
            state = withContext(Dispatchers.IO) { flow.lookUp(qq, context) }
            busy = false
            if (state.step == OnlineJoinStep.CONFIRM) {
                val options = OnlineJoinRules.machineOptions(state.lookup, context)
                val chosen = OnlineJoinRules.preselectedMachine(options, state.lookup?.profile, context, System.currentTimeMillis(), presetMachineId)
                machineCaption = chosen?.second.orEmpty()
                if (chosen != null) applyMachine(chosen.first)
            }
        }
    }

    fun selectMachine(machine: OnlineJoinMachine) {
        if (!machine.available || busy) return
        val context = context() ?: return
        if (state.step == OnlineJoinStep.CONFIRM && machine.id != choices.machineId &&
            OnlineJoinRules.needsClosingWarning(machine, choices, context, System.currentTimeMillis())
        ) {
            closingWarning = machine.id to false
            return
        }
        choose(machine)
    }

    private fun choose(machine: OnlineJoinMachine) {
        if (machine.id != choices.machineId) machineCaption = com.abcccc.maimaiqueue.player.ScanRegistrationRules.CHOSEN_CAPTION
        applyMachine(machine)
    }

    private fun applyMachine(machine: OnlineJoinMachine) {
        choices = choices.copy(machineId = machine.id, preference = OnlineJoinRules.initialPreference(machine, state.lookup?.profile))
        flow.answersChanged()
        state = flow.state
    }

    fun selectPreference(preference: String) {
        choices = choices.copy(preference = preference, allowsPassingAnswer = if (preference == "SOLO") choices.allowsPassingAnswer else null)
        flow.answersChanged()
        state = flow.state
    }

    fun setPassing(on: Boolean) {
        choices = choices.copy(allowsPassingAnswer = on)
        flow.answersChanged()
        state = flow.state
    }

    fun setPaired(on: Boolean) {
        choices = choices.copy(queuesAtBoth = on)
        flow.answersChanged()
        state = flow.state
    }

    /** 完成并加入排队; 可能无法在闭店前游玩 is asked first for a machine that runs past closing (J5). */
    fun submit() {
        val context = context() ?: return
        if (busy) return
        val machine = machine()
        if (machine != null && OnlineJoinRules.needsClosingWarning(machine, choices, context, System.currentTimeMillis())) {
            closingWarning = machine.id to true
            return
        }
        busy = true
        scope.launch {
            state = withContext(Dispatchers.IO) { flow.submit(choices, context) }
            busy = false
            follow()
        }
    }

    /** Continue the selection or submission interrupted by the closing warning. */
    fun confirmClosing() {
        val (machineId, submitting) = closingWarning ?: return
        closingWarning = null
        choices = choices.copy(closingAcknowledgedMachineIds = choices.closingAcknowledgedMachineIds + machineId)
        if (submitting) submit() else options().firstOrNull { it.id == machineId && it.available }?.let(::choose)
    }

    /** 重新提交 when the result is unknown. */
    fun resend() {
        if (busy) return
        busy = true
        scope.launch {
            state = withContext(Dispatchers.IO) { flow.resend() }
            busy = false
            follow()
        }
    }

    /** Reads the terminal's answer every 1.5 seconds while it is pending (as the website). */
    private suspend fun follow() {
        while (state.step == OnlineJoinStep.PENDING && current(this)) {
            delay(OnlineJoinFlow.COMMAND_POLL_INTERVAL_MS)
            if (!current(this)) return
            state = withContext(Dispatchers.IO) { flow.pollCommand() }
        }
        if (!current(this)) return
        if (state.step == OnlineJoinStep.SUCCESS) onSuccess(this)
        if (inBackground && state.step != OnlineJoinStep.PENDING) {
            onBackgroundResult(
                when (state.step) {
                    OnlineJoinStep.SUCCESS -> ResultBanner(BannerKind.SUCCESS, onlineResultTitle(state.resultRegistrationId), state.resultDetail)
                    OnlineJoinStep.REJECTED -> ResultBanner(BannerKind.FAILURE, "这次线上登记没有执行", state.resultDetail)
                    OnlineJoinStep.UNKNOWN -> ResultBanner(BannerKind.FAILURE, "暂时无法确认登记是否已经提交", "重新提交不会创建重复的登记。")
                    else -> ResultBanner(BannerKind.FAILURE, "这次线上登记没有执行", state.error)
                }
            )
        }
    }
}

/** What the pages of the online join ask of AppState. */
class OnlineJoinCallbacks(
    val onBack: () -> Unit,
    val onOther: () -> Unit,
    val onRetry: () -> Unit,
    val onBackground: () -> Unit,
    /** 查看排队状态 and the other ways back to 排队状态. */
    val onLeave: () -> Unit,
    /** 登录玩家账户, for a player who is not signed in: joining with the own profile. */
    val onSignIn: (() -> Unit)? = null
)

internal fun onlineResultTitle(registrationId: String?): String =
    if (registrationId.isNullOrBlank()) "线上登记处理结果" else "已加入排队"

private fun QueueView?.currentLocation(id: String?): RegistrationLocation? {
    if (id.isNullOrBlank() || this == null || state?.terminalOnline != true || state.snapshotStale) return null
    return locations.firstOrNull { it.registration.registrationId == id }
}

@Composable
private fun OnlineJoinSuccess(
    receipt: String,
    registrationId: String?,
    view: QueueView?,
    self: Boolean,
    incomplete: Boolean,
    onLeave: () -> Unit,
    reminders: @Composable () -> Unit,
) {
    val location = view.currentLocation(registrationId)
    val registration = location?.registration
    val rule = view.checkInRule()
    val kept = self && view?.profileKept == true
    val pending = registration?.onlineRegistrationPendingCheckIn == true
    val operational = location?.machine?.operational != false
    val facts = if (pending) checkInPresentation(rule, registration, operational, kept, self) else null
    // The receipt describes creation. A more recent snapshot may already show a check-in or pause.
    val changed = registration != null && (!pending || !operational ||
        QueueSnapshot.hasRestartedOnlineCheckInWindow(registration) || registration.temporaryAwaySkippedTurns > 0)
    ResultPage(
        mark = if (registrationId.isNullOrBlank()) null else ResultMark.DONE,
        title = onlineResultTitle(registrationId),
        text = if (changed) location.label else receipt,
        primary = "查看排队状态" to onLeave,
    ) {
        if (facts != null || changed) {
            TextCard(
                facts?.heading ?: if (registration?.onlineRegistrationCheckedIn == true) "已在现场完成签到" else "当前登记无需签到。",
                if (facts != null || registration?.onlineRegistrationCheckedIn == true) OnlineRegistrationStatusColor else PrimaryText,
                Modifier.padding(top = 24.dp),
            ) {
                if (facts != null) {
                    if (incomplete) CardText("签到前，请先在现场终端补全玩家资料。", PrimaryText)
                    if (operational) CardText(if (self) OnlineCheckInCopy.how(rule, profileKept = kept) else OnlineCheckInCopy.howForOther(rule), PrimaryText)
                    // A normal creation receipt already includes the turn rule. A changed window supersedes it.
                    if (changed || receipt.isBlank()) CardText(facts.notice, PrimaryText)
                }
            }
            if ((facts != null && facts.rules.isNotEmpty()) || changed) {
                FormCard(Modifier.padding(top = 12.dp)) {
                    if (facts != null && facts.rules.isNotEmpty()) ResultDetails("查看签到规则", "签到规则", facts.rules)
                    if (changed) ResultDetails("查看登记回执", "登记回执", receipt)
                }
            }
        }
        reminders()
    }
}

@Composable
private fun ResultDetails(label: String, title: String, text: String) {
    var open by remember { mutableStateOf(false) }
    FormValueRow(label, "") { open = true }
    if (open) ReadOnlySheet(title, text) { open = false }
}

private fun QueueView?.checkInRule(): OnlineCheckInRule =
    this?.snapshot?.fields?.onlineCheckIn ?: OnlineCheckInRule.BEFORE_1_1_0

@Composable
fun OnlineJoinScreen(join: OnlineJoinController, view: QueueView?, callbacks: OnlineJoinCallbacks) {
    val state = join.state
    val self = join.audience == OnlineJoinAudience.SELF
    when (state.step) {
        OnlineJoinStep.SELF_LOADING -> WaitingLayout("正在读取玩家资料", onBackground = null)
        OnlineJoinStep.SELF_ERROR -> ResultPage(
            mark = ResultMark.WARNING,
            title = "暂时无法确认你的玩家资料",
            text = state.error,
            primary = "重新读取玩家资料" to callbacks.onRetry,
            secondary = "为他人线上加入排队" to callbacks.onOther,
            onBack = callbacks.onBack,
        )
        OnlineJoinStep.LOOKUP -> LookupPage(join, callbacks)
        OnlineJoinStep.CONFIRM -> ConfirmOnlinePage(join, view, callbacks)
        OnlineJoinStep.EXISTING -> {
            val existing = state.lookup?.existingRegistration
            val current = view.currentLocation(existing?.optString("registration_id"))
            val pending = current?.registration?.onlineRegistrationPendingCheckIn
                ?: (existing?.optBoolean("online_registration_pending_check_in") == true)
            ResultPage(
                mark = null,
                title = ALREADY_QUEUED_TITLE,
                text = if (self) ALREADY_QUEUED_TEXT else ALREADY_QUEUED_TEXT_OTHER,
                primary = (if (self) "查看我的排队" else "查看排队状态") to callbacks.onLeave,
                secondary = if (self) "为他人线上加入排队" to callbacks.onOther else null,
            ) {
                TextCard(current?.label ?: join.existingText(), SystemBlue, Modifier.padding(top = 24.dp)) {
                    if (pending) {
                        val machineId = existing?.optString("machine_id")
                        val machine = current?.machine ?: view?.machines?.find { it.id == machineId }
                        val facts = checkInPresentation(
                            view.checkInRule(), current?.registration, machine?.operational != false,
                            kept = self && view?.profileKept == true, self = self,
                            skipped = current?.registration?.temporaryAwaySkippedTurns
                                ?: existing?.optInt("temporary_away_skipped_turns") ?: 0,
                        )
                        CardText(facts.heading, OnlineRegistrationStatusColor)
                        if (state.lookup?.profile?.setupComplete == false) {
                            CardText("签到前，请先在现场终端补全玩家资料。", PrimaryText)
                        }
                        CardText(facts.notice, PrimaryText)
                    }
                }
            }
        }
        OnlineJoinStep.PENDING -> WaitingLayout(
            if (state.confirming) CommandDelivery.CONFIRMING_RESULT_TITLE else "正在等待现场终端确认",
            if (state.confirming) CONFIRMING_REGISTRATION_DETAIL_APP else null,
            note = if (state.lookup?.profile?.setupComplete == false) "现场终端确认创建后，到场时须先补全玩家资料，才能签到。" else null,
            onBackground = callbacks.onBackground
        )
        OnlineJoinStep.UNKNOWN -> ResultPage(
            mark = ResultMark.WARNING,
            title = "暂时无法确认登记是否已经提交",
            text = "重新提交不会创建重复的登记。",
            primary = "重新提交" to { join.resend() },
            secondary = "返回排队状态" to callbacks.onLeave
        )
        OnlineJoinStep.REJECTED -> ResultPage(
            mark = ResultMark.FAILED,
            title = "这次线上登记没有执行",
            text = state.resultDetail,
            primary = (if (self) "重新读取玩家资料" else "重新查询") to callbacks.onRetry,
            secondary = "返回排队状态" to callbacks.onLeave
        )
        OnlineJoinStep.SUCCESS -> OnlineJoinSuccess(
            receipt = state.resultDetail,
            registrationId = state.resultRegistrationId,
            view = view,
            self = self,
            incomplete = state.lookup?.profile?.setupComplete == false,
            onLeave = callbacks.onLeave,
        ) {
            val tick = join.reminderTick
            if (tick != null) {
                RowGroup(top = 16.dp) {
                    TickRow(tick, "排队期间在这台手机上提醒", "通知栏常驻显示位置和预计时间，并按“排队通知”中的选择提醒。") {
                        join.reminderTick = !tick
                        join.reminderError = ""
                    }
                }
                if (join.reminderError.isNotEmpty()) FormHelp(join.reminderError, error = true)
            }
        }
    }
    join.explanation?.let { explanation -> ExplanationSheet(explanation) { join.explanation = null } }
    join.closingWarning?.let { (machineId, submitting) ->
        val context = join.context()
        val machine = join.options().firstOrNull { it.id == machineId }
        if (context != null && machine != null) {
            AppSheet(onDismiss = { join.closingWarning = null }) {
                SheetTitle(WaitEstimateCopy.CLOSING_WARNING_TITLE)
                SheetText(OnlineJoinRules.closingWarningText(machine, join.options(), context, System.currentTimeMillis(), submitting = submitting))
                SheetActions(
                    confirmText = if (submitting) WaitEstimateCopy.CLOSING_WARNING_CONFIRM else "选择 ${machine.name}",
                    icon = OperationIcon.JOIN_QUEUE.takeIf { submitting },
                    onConfirm = join::confirmClosing,
                    onCancel = { join.closingWarning = null }
                )
            }
        }
    }
}

/** J4-a 为他人线上加入排队: the QQ number, then 查询玩家资料. The machine is chosen on the next page. */
@Composable
private fun LookupPage(join: OnlineJoinController, callbacks: OnlineJoinCallbacks) {
    val context = join.context()
    val lookUp = { if (!join.busy) join.lookUp() }
    FullPage(
        title = "为他人线上加入排队",
        subtitle = "使用已在现场终端创建的玩家资料。",
        onBack = callbacks.onBack,
        bottom = { BarButton(if (join.busy) "正在查询" else "查询玩家资料", onClick = lookUp, enabled = !join.busy) },
    ) {
        if (callbacks.onSignIn != null) {
            FormCard {
                ListRow(
                    title = "登录玩家账户",
                    summary = "登录后使用你的玩家资料加入，到现场扫码即可签到。",
                    arrow = true,
                    onClick = callbacks.onSignIn,
                )
            }
        }
        FormTitle("QQ 号")
        FormTextField(
            value = join.qq,
            onValueChange = { typed -> join.qq = typed.filter(Char::isDigit).take(12) },
            label = "输入玩家资料绑定的 QQ 号",
            error = join.state.error.isNotEmpty(),
            keyboardType = KeyboardType.Number,
            autoFocus = callbacks.onSignIn == null,
            onDone = lookUp,
        )
        if (join.state.error.isNotEmpty()) FormHelp(join.state.error, error = true)
        FormHelp("没有找到资料时，请先在现场终端依次点按右上角的 ⋮ 和“玩家资料库”，创建玩家资料并填写 QQ 号。")
    }
}

/** J4 确认加入排队 (own profile, or the one looked up). */
@Composable
private fun ConfirmOnlinePage(join: OnlineJoinController, view: QueueView?, callbacks: OnlineJoinCallbacks) {
    val state = join.state
    val lookup = state.lookup ?: return
    val profile = lookup.profile
    val context = join.context() ?: return
    val machine = join.machine()
    val options = join.options()
    val choices = join.choices
    val self = join.audience == OnlineJoinAudience.SELF
    FullPage(
        title = if (self) "线上加入排队" else "为他人线上加入排队",
        onBack = callbacks.onBack,
        bottom = {
            if (state.error.isNotEmpty()) BarReason(state.error, error = true)
            else BarReason(OnlineJoinRules.blockedReason(machine, profile, choices))
            BarButton(
                if (join.busy) "正在提交" else "完成并加入排队",
                onClick = join::submit,
                // The page's title is a branch of 加入排队 and carries no icon (maintainer 2026-12-27),
                // so the button that joins carries the plus.
                icon = OperationIcon.JOIN_QUEUE.takeUnless { join.busy },
                enabled = !join.busy && OnlineJoinRules.canSubmit(machine, profile, choices),
            )
        },
    ) {
        ProfileSummaryCard(
            profile.profileId ?: profile.qqNumber, profile.nickname, profile.gender, profile.publicPlayerId,
            view.ownAvatarUrl(profile.profileId, profile.publicPlayerId),
            more = if (!self) null else ({
                ListRow(title = "为他人线上加入排队", arrow = true, enabled = !join.busy, divider = false, onClick = callbacks.onOther)
            }),
        )
        // About this profile, so under it; the card of 签到 holds what is the same for everyone.
        if (!profile.setupComplete) {
            SheetNotice("这份玩家资料尚未补全排队通知设置和 QQ 显示范围。线上登记可以先创建，到场后须先在现场终端补全资料，才能签到。")
        }
        MachineChoices(join, context)
        // About the machine chosen, so it stands with the machines (as on the terminal and the website).
        val paired = OnlineJoinRules.pairedMachine(machine, options)
        if (paired != null) {
            FormCard {
                PreferenceCheckRow(
                    choices.queuesAtBoth,
                    PairedQueueCopy.tickBoxLabel(paired.name),
                    PairedQueueCopy.TICK_BOX_NOTE,
                    onHelp = { join.explanation = Explanation(PairedQueueCopy.DETAILS_TITLE, PairedQueueCopy.detailsBlocks(paired.name), 0) }
                ) { turnedOn ->
                    join.setPaired(turnedOn)
                    if (turnedOn && !profile.pairedQueueExplanationShown && join.explained.add("paired")) {
                        join.explanation = Explanation(PairedQueueCopy.DETAILS_TITLE, PairedQueueCopy.detailsBlocks(paired.name), 5)
                    }
                }
            }
        }
        val operations = context.queueOperations
        val passingAvailable = OnlineJoinRules.passingAvailable(machine, profile, operations)
        val passingChoice: @Composable () -> Unit = {
            PreferenceCheckRow(
                OnlineJoinRules.passingTicked(machine, profile, choices, operations),
                SoloPassCopy.SOLO_TICK_BOX_LABEL,
                SoloPassCopy.SOLO_TICK_BOX_NOTE,
                onHelp = {
                    join.explanation = Explanation(SoloPassCopy.DETAILS_TITLE, SoloPassCopy.detailsBlocks().map { DetailBlock(it) }, 0)
                },
            ) { on ->
                join.setPassing(on)
                if (on && !profile.passingExplanationShown && join.explained.add("passing")) {
                    join.explanation = Explanation(SoloPassCopy.DETAILS_TITLE, SoloPassCopy.detailsBlocks().map { DetailBlock(it) }, 5)
                }
            }
        }
        if (machine != null && OnlineJoinRules.singlePlayerMachine(machine)) {
            OneSeatPreference(machine.name)
        } else if (OnlineJoinRules.needsPreference(machine, profile)) {
            val showsPassing = passingAvailable && choices.preference == "SOLO"
            FormTitle("本次游玩偏好")
            RadioGroupCard {
                RadioRow(
                    choices.preference == "SOLO", PlayPreference.SOLO.label, QueueActions.preferenceDescription(PlayPreference.SOLO),
                    continuesBelow = showsPassing,
                ) { join.selectPreference("SOLO") }
                if (showsPassing) passingChoice()
                RadioRow(
                    choices.preference == "OPEN_TO_JOIN",
                    PlayPreference.OPEN_TO_JOIN.label,
                    QueueActions.preferenceDescription(PlayPreference.OPEN_TO_JOIN),
                    badge = QueueActions.PREFERENCE_RECOMMENDED_BADGE
                ) { join.selectPreference("OPEN_TO_JOIN") }
            }
        } else {
            DefaultPreference(
                profile.defaultPreference,
                note = when {
                    !self -> OnlineJoinRules.OTHER_PREFERENCE_NOTE
                    view?.profileKept == true -> OnlineJoinRules.KEPT_PREFERENCE_NOTE
                    else -> OnlineJoinRules.DEFAULT_PREFERENCE_NOTE
                },
                tick = passingChoice.takeIf { OnlineJoinRules.soloByDefault(machine, profile) && passingAvailable },
            )
        }
        val rule = context.state.onlineCheckIn
        FormTitle("签到")
        val turnNotice = OnlineCheckInCopy.turnNotice(rule)
        val conditions = "创建后，这份登记会显示为“线上登记·待签到”。" +
            OnlineCheckInCopy.expiryText(rule) + turnNotice +
            // For somebody else, who checks in is said in the card of the consent below.
            if (self) OnlineCheckInCopy.how(rule, profileKept = view?.profileKept == true) else ""
        // The group's own card: a heading always has a container under it (maintainer 2026-12-27).
        TextCard(OnlineCheckInCopy.noticeTitle(rule), OnlineRegistrationStatusColor) {
            CardText(emphasize(conditions, turnNotice, PrimaryText))
        }
        FormHelp(AFTER_CHECK_IN)
        if (!self) {
            // What to tell the player one joins for is about the check-in as well: the group's second card.
            TextCard("请确认已取得这名玩家的同意", WarningText, Modifier.padding(top = 8.dp)) {
                CardText("请把机台和签到规则告知这名玩家。" + OnlineCheckInCopy.howForOther(rule))
            }
        }
    }
}

@Composable
private fun MachineChoices(join: OnlineJoinController, context: OnlineJoinContext) {
    val groups = OnlineJoinRules.machineGroups(join.state.lookup, context)
    FormTitle("机台")
    groups.forEach { group ->
        if (groups.size > 1) PageNote(group.name)
        RadioGroupCard {
            group.machines.forEach { machine ->
                val row = OnlineJoinRules.machineRow(machine, context)
                // The wait follows the switch for the two machines, as the website's summary.
                val wait = if (machine.id == join.choices.machineId && join.state.step == OnlineJoinStep.CONFIRM) {
                    OnlineJoinRules.waitSummary(machine, join.options(), join.choices) ?: row.wait
                } else {
                    row.wait
                }
                MachineRadioRow(
                    selected = machine.id == join.choices.machineId,
                    name = machine.name,
                    description = row.description,
                    badge = row.badge,
                    late = OnlineJoinRules.lateForClosing(machine, context, System.currentTimeMillis()).takeIf { machine.available },
                    wait = if (machine.registrationCount == 0) "" else wait,
                    enabled = machine.available,
                ) {
                    join.selectMachine(machine)
                }
            }
        }
    }
    if (join.machineCaption.isNotEmpty()) FormHelp(join.machineCaption)
}

/**
 * A machine row with a round mark, as the terminal's radio list (2026-12-22): name and its line,
 * then 新登记预计等待 on the right, or why it cannot be chosen in grey words (no tag).
 */
@Composable
internal fun MachineRadioRow(
    selected: Boolean,
    name: String,
    description: String,
    badge: String,
    wait: String,
    enabled: Boolean,
    /** 可能晚于 HH:mm 闭店, in the place of what is queued there: it can be chosen, and the player should know first. */
    late: String? = null,
    onClick: () -> Unit
) {
    val status = late ?: description.ifBlank { badge }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Keep long estimates and the machine name readable at 320 dp or with larger system text.
        val minimumWidth = if (wait.length > 7) 360.dp else 312.dp
        val stacked = enabled && wait.isNotBlank() && maxWidth < minimumWidth * LocalDensity.current.fontScale
        val summary = if (stacked) {
            listOf(status, WaitEstimateCopy.NEW_REGISTRATION_WAIT_LABEL, wait).filter { it.isNotBlank() }.joinToString("\n")
        } else status
        RadioRow(
            selected = selected,
            title = name,
            description = summary.ifBlank { null },
            descriptionColor = if (late != null) WarningText else SecondaryText,
            enabled = enabled,
            disabledReason = if (enabled) null else status.ifBlank { null },
            wait = wait.takeIf { enabled && it.isNotBlank() && !stacked },
            onClick = onClick,
        )
    }
}

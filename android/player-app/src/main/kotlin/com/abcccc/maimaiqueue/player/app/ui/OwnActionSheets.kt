package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.ui.platform.LocalContext
import com.abcccc.maimaiqueue.QueueTextSize
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import com.abcccc.maimaiqueue.MenuNote
import com.abcccc.maimaiqueue.MenuSecondLine
import com.abcccc.maimaiqueue.MenuHeadline
import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.GenderMark
import com.abcccc.maimaiqueue.MenuAction
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.player.AccountRegistration
import com.abcccc.maimaiqueue.player.CommandDelivery
import com.abcccc.maimaiqueue.player.PairedQueueCopy
import com.abcccc.maimaiqueue.player.PlayPreference
import com.abcccc.maimaiqueue.player.PlayerApi
import com.abcccc.maimaiqueue.player.QueueActionMode
import com.abcccc.maimaiqueue.player.QueueActions
import com.abcccc.maimaiqueue.player.QueueCommand
import com.abcccc.maimaiqueue.player.OnSiteCheckInFollower
import com.abcccc.maimaiqueue.player.QueueCommandOutcome
import com.abcccc.maimaiqueue.player.QueueCommandRunner
import com.abcccc.maimaiqueue.player.QueueOperation
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.player.RemoteMachine
import com.abcccc.maimaiqueue.player.SoloPassCopy
import com.abcccc.maimaiqueue.player.app.data.VenueRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 本人的登记 (design 2.3, mockup Q5, A1, A3–A5, A8, A8-b, A9): the menu and the sheets of its
// operations, with the website's rules and sentences (QueueActions), sending the commands as the
// website does (QueueCommandRunner).

sealed interface OwnSheet {
    data object Menu : OwnSheet
    data object Preference : OwnSheet
    /** [targetId] null: 选择要转至的机台 first. */
    data class Transfer(val targetId: String?) : OwnSheet
    data object PostponeChoices : OwnSheet
    data class PostponeConfirm(val mode: QueueActionMode) : OwnSheet
    data object Leave : OwnSheet
    /**
     * 解除固定组合？ after 确认更改游玩偏好 of a fixed pair's member that has chosen a preference
     * (the website's release_pair, as on the terminal); 返回 goes back to 更改游玩偏好.
     */
    data object ReleasePair : OwnSheet
    data class Explain(val title: String, val reason: String, val icon: OperationIcon?) : OwnSheet
    /** [icon]: the operation's, before the title of every step of it, also while it runs and when it failed. */
    data class Waiting(val title: String, val detail: String, val icon: OperationIcon? = null) : OwnSheet
    /** [danger] false for a result that is not known (the website words it apart from a refusal). */
    data class Failed(val title: String, val heading: String, val text: String, val danger: Boolean = true, val icon: OperationIcon? = null) : OwnSheet
    /** A7: this registration's log, in place of the menu. */
    data object Log : OwnSheet
    /** A6 修改登记昵称. */
    data object Rename : OwnSheet
    /** A2 与朋友共同游玩: [selectedId] null while choosing the friend's registration. */
    data class FriendPair(val selectedId: String?) : OwnSheet
}

/** The open sheet of one's own registration, the result banner, and the commands in flight. */
class OwnActions(private val apiOf: () -> PlayerApi?, private val repositoryOf: () -> VenueRepository?) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var parentPosition by mutableStateOf<DetailSheet.Position?>(null)
    private var openSheet by mutableStateOf<OwnSheet?>(null)
    /** The open sheet; another one clears [refusal]. */
    var sheet: OwnSheet?
        get() = openSheet
        set(value) {
            if (value != openSheet) refusal = ""
            if (value == null) parentPosition = null
            openSheet = value
        }
    var banner by mutableStateOf<ResultBanner?>(null)
    /**
     * Why the confirmation just tapped was not sent, shown on it above its button (the website's
     * detailActionError): what the page holds now is checked again before sending.
     */
    var refusal by mutableStateOf("")
    private var runner: QueueCommandRunner? = null
    private var runnerApi: PlayerApi? = null
    /** A command on the player's own registration is being sent or followed (the website's queueCommandRun). */
    var runningCommand by mutableStateOf(false)
        private set
    /** The server has not answered yet and the same request is being sent again. */
    var confirming by mutableStateOf(false)
        private set

    /**
     * The progress line while a command on the own registration runs, also after 在后台等待 (the
     * website's ownRunNotice); empty otherwise. Every operation of the registration waits for it.
     */
    val runNotice: String
        get() = when {
            !running -> ""
            confirming -> CommandDelivery.CONFIRMING_OPERATION_NOTICE
            else -> QueueCommandRunner.QUEUE_COMMAND_SUBMITTED_NOTICE
        }

    // 更改游玩偏好
    var preference by mutableStateOf<PlayPreference?>(null)
    var passing by mutableStateOf(false)
    var pairedTick by mutableStateOf(false)
    /** The fixed pair's own 允许后方的登记越过 (the website's SoloPassTickBox fixed-pair). */
    var pairPassing by mutableStateOf(false)

    // 修改登记昵称
    var renameText by mutableStateOf("")
    var renameError by mutableStateOf("")

    // Only a flow opened from the registration menu has that menu as a parent.
    var fromMenu by mutableStateOf(false)
        private set

    fun backTarget(): OwnSheet? = when (sheet) {
        OwnSheet.Log, OwnSheet.Rename -> OwnSheet.Menu
        is OwnSheet.FriendPair, OwnSheet.ReleasePair -> OwnSheet.Preference
        is OwnSheet.PostponeConfirm -> OwnSheet.PostponeChoices
        OwnSheet.Preference, is OwnSheet.Transfer, OwnSheet.Leave, OwnSheet.PostponeChoices,
        is OwnSheet.Explain, is OwnSheet.Failed -> if (fromMenu) OwnSheet.Menu else null
        else -> null
    }

    /** 查看日志 of the menu (A7). */
    val log = RegistrationLogState()

    fun openLog(view: QueueView) {
        if (view.resolution.location?.registration?.registrationId == null) return
        sheet = OwnSheet.Log
        loadLog(view, reset = true)
    }

    fun loadLog(view: QueueView, reset: Boolean) {
        val api = apiOf() ?: return
        val id = view.resolution.location?.registration?.registrationId ?: return
        scope.launch { log.load(api, view.snapshot?.fields?.queueId, id, reset) }
    }

    fun openRename(view: QueueView) {
        fromMenu = true
        renameText = view.resolution.location?.registration?.displayId.orEmpty()
        renameError = ""
        sheet = OwnSheet.Rename
    }

    fun openFriendPair(selectedId: String?) {
        sheet = OwnSheet.FriendPair(selectedId)
    }
    /** The explanation of a tick box over 更改游玩偏好; [explained] keeps each first-time opening to once. */
    var explanation by mutableStateOf<Explanation?>(null)
    val explained = mutableSetOf<String>()

    val running: Boolean get() = runningCommand || runner?.isRunning == true

    /** Opens what [mode] leads to; the cancels are sent at once, without a confirmation (design 2.3). */
    fun open(mode: QueueActionMode, view: QueueView) {
        fromMenu = sheet == OwnSheet.Menu
        val registration = view.ownRegistration ?: return
        when (mode) {
            QueueActionMode.POSTPONE -> sheet = OwnSheet.PostponeChoices
            QueueActionMode.LEAVE -> sheet = OwnSheet.Leave
            QueueActionMode.TRANSFER -> {
                val others = otherMachines(view)
                sheet = OwnSheet.Transfer(if (others.size == 1) others[0].id else null)
            }
            QueueActionMode.PREFERENCE -> {
                preference = QueueActions.initialPreferenceChoice(registration)
                passing = QueueActions.initialPassingChoices(registration).passing
                pairPassing = QueueActions.initialPassingChoices(registration).pairPassing
                pairedTick = registration.alsoQueuesAtPairedMachine
                sheet = OwnSheet.Preference
            }
            QueueActionMode.CANCEL_DEFER -> submit(view, listOf(QueueCommand(QueueOperation.CANCEL_DEFER_ONE_ROUND)), "取消暂缓一次", "", OperationIcon.POSTPONE)
            QueueActionMode.CANCEL_SKIP_ONE_TURN -> submit(view, listOf(QueueCommand(QueueOperation.CANCEL_SKIP_ONE_TURN)), "取消轮空一次", "", OperationIcon.POSTPONE)
            QueueActionMode.CANCEL_TEMPORARY_LEAVE -> submit(view, listOf(QueueCommand(QueueOperation.CANCEL_TEMPORARY_LEAVE)), "取消暂时离开", "", OperationIcon.POSTPONE)
            else -> Unit
        }
    }

    fun explain(title: String, reason: String, icon: OperationIcon?) {
        fromMenu = sheet == OwnSheet.Menu
        sheet = OwnSheet.Explain(title, reason, icon)
    }

    fun otherMachines(view: QueueView): List<RemoteMachine> {
        val registration = view.ownRegistration
        return view.data.accountQueue?.queue?.machines.orEmpty().filter { it.id != registration?.machineId }
    }

    /**
     * Sends [commands] and waits for the terminal (A8); the result closes the sheet with a banner or
     * says why not. As the website's submitDetailQueueCommands, whether the first command can be
     * sent is checked again on what the page holds now; if not, the reason is shown instead.
     */
    fun submit(view: QueueView, commands: List<QueueCommand>, title: String, detail: String, icon: OperationIcon? = null) {
        val api = apiOf() ?: return
        val registration = view.ownRegistration ?: return
        if (commands.isEmpty() || running) return
        val reason = ownActionUnavailableReason(view, QueueActionMode.of(commands.first().operation))
        if (reason.isNotEmpty()) {
            refuse(title, reason, icon)
            return
        }
        if (runnerApi !== api) {
            runner = QueueCommandRunner(api)
            runnerApi = api
        }
        val commandRunner = runner ?: return
        runningCommand = true
        confirming = false
        sheet = OwnSheet.Waiting(title, detail, icon)
        val pairedName = view.data.accountQueue?.queue?.machines?.firstOrNull { it.id == registration.pairedMachineId }?.name
        scope.launch {
            val outcome = try {
                withContext(Dispatchers.IO) {
                    commandRunner.run(
                        source = "own",
                        registration = registration,
                        state = view.data.accountQueue,
                        commands = commands,
                        pairedMachineName = pairedName,
                        queueOperations = view.snapshot?.fields?.capabilities?.queueOperations,
                        // While a request without an answer is sent again, the waiting says so (the website's run.confirming).
                        onConfirming = { now -> scope.launch { confirming = now } }
                    )
                }
            } finally {
                runningCommand = false
                confirming = false
            }
            repositoryOf()?.refresh()
            show(outcome, title, icon)
            // The terminal's new queue may arrive a moment later (maintainer 2026-11-30).
            repositoryOf()?.refreshAfterChange(now = false)
        }
    }

    /**
     * 现场签到 by the terminal's on-site code (design 3.7, T2): the server has sent the check-in;
     * this waits for the terminal's answer as the other operations do, with 在后台等待.
     */
    fun followCheckIn(api: PlayerApi, commandId: String, background: Boolean = false) {
        val title = OnSiteCheckInFollower.TITLE
        if (!background) sheet = OwnSheet.Waiting(title, "", OperationIcon.CHECK_IN)
        scope.launch {
            val result = withContext(Dispatchers.IO) { OnSiteCheckInFollower(api).follow(commandId) }
            repositoryOf()?.refresh()
            when (result.kind) {
                QueueCommandOutcome.Kind.SUCCESS -> {
                    if (sheet is OwnSheet.Waiting) sheet = null
                    banner = ResultBanner(BannerKind.SUCCESS, result.title, result.detail)
                }
                QueueCommandOutcome.Kind.PENDING -> {
                    if (sheet is OwnSheet.Waiting) sheet = null
                    banner = ResultBanner(BannerKind.RUNNING, result.title, result.detail)
                }
                else -> if (sheet is OwnSheet.Waiting) {
                    sheet = OwnSheet.Failed(title, result.title, result.detail, icon = OperationIcon.CHECK_IN)
                } else {
                    banner = ResultBanner(BannerKind.FAILURE, result.title, result.detail)
                }
            }
            repositoryOf()?.refreshAfterChange(now = false)
        }
    }

    private fun show(outcome: QueueCommandOutcome?, title: String, icon: OperationIcon?) {
        if (outcome == null) {
            sheet = null
            return
        }
        when (outcome.kind) {
            QueueCommandOutcome.Kind.SUCCESS -> {
                if (sheet is OwnSheet.Waiting) sheet = null
                banner = ResultBanner(BannerKind.SUCCESS, outcome.title, outcome.notice.ifEmpty { "现场终端已完成这次操作。" })
            }
            QueueCommandOutcome.Kind.PENDING -> {
                if (sheet is OwnSheet.Waiting) sheet = null
                banner = ResultBanner(BannerKind.RUNNING, outcome.title, outcome.error.ifEmpty { outcome.notice })
            }
            else -> {
                // What was applied before what was not, as the website's banner says it.
                val text = ownOutcomeText(outcome)
                val unknown = outcome.kind == QueueCommandOutcome.Kind.UNKNOWN
                val failed = OwnSheet.Failed(title, outcome.title, text, danger = !unknown, icon = icon)
                if (sheet is OwnSheet.Waiting) sheet = failed else banner = ResultBanner(BannerKind.FAILURE, outcome.title, text)
            }
        }
    }

    /**
     * A command not sent because [reason] holds now: said on the open confirmation, as the
     * website's dialog says it; from the card or the menu, where nothing is open to say it on,
     * in the sheet that explains a grey button.
     */
    private fun refuse(title: String, reason: String, icon: OperationIcon?) {
        when (sheet) {
            null, OwnSheet.Menu, is OwnSheet.Explain, is OwnSheet.Waiting, is OwnSheet.Failed, OwnSheet.Log ->
                sheet = OwnSheet.Explain(title, reason, icon)
            else -> refusal = reason
        }
    }
}

/** What the website adds after a run that was not carried out in full (QueueStatusPanel.vue, the outcome's banner). */
const val REFRESH_AND_CONFIRM_AGAIN = "请刷新最新状态后重新确认。"

/**
 * The sentence of a run that did not succeed, as the website's banner words it: what the terminal
 * applied, then what it did not and why, and for a refusal the line to refresh and confirm again.
 */
fun ownOutcomeText(outcome: QueueCommandOutcome): String = when (outcome.kind) {
    QueueCommandOutcome.Kind.ERROR -> "${outcome.notice}${outcome.error}$REFRESH_AND_CONFIRM_AGAIN"
    QueueCommandOutcome.Kind.UNKNOWN -> "${outcome.notice}${outcome.error}"
    else -> outcome.notice
}

/**
 * Whether 更改游玩偏好 is offered on the player's own registration: on a machine for two players,
 * or where the machine has a paired machine (the website's ownOperations).
 */
fun preferenceEntryOffered(registration: AccountRegistration, machines: List<RemoteMachine>?): Boolean =
    registration.machineCapacity > 1 || pairedMachineName(registration, machines) != null

/** The name of the paired machine of [registration]'s machine, or null (the website's accountPairedMachineName). */
fun pairedMachineName(registration: AccountRegistration, machines: List<RemoteMachine>?): String? {
    val pairedId = registration.pairedMachineId?.takeIf(String::isNotEmpty) ?: return null
    return machines?.firstOrNull { it.id == pairedId }?.name?.takeIf(String::isNotEmpty)
}

/**
 * What the confirmation of a transfer by hand adds for a registration that lets the system
 * arrange it between two machines, or an empty string (the website's detailTransferPrompt).
 */
fun transferPairedNotice(registration: AccountRegistration, machines: List<RemoteMachine>?, target: RemoteMachine): String {
    if (!registration.alsoQueuesAtPairedMachine) return ""
    val pairedName = pairedMachineName(registration, machines) ?: return ""
    return PairedQueueCopy.transferNotice(
        displayId = registration.displayId,
        sourceMachineName = registration.machineName,
        pairedMachineName = pairedName,
        destinationIsPairedMachine = target.id == registration.pairedMachineId,
        destinationMachineName = target.name
    )
}

/** The transfer command's fields: the target and, when known, its stable id, which the server checks (the website's submitDetailTransfer). */
fun transferCommandExtra(target: RemoteMachine): Map<String, Any?> = buildMap {
    put("target_machine_id", target.id)
    target.stableId?.let { put("expected_target_machine_stable_id", it) }
}

/** Every sheet of one's own registration, over 排队状态. */
@Composable
fun OwnActionSheets(
    actions: OwnActions,
    view: QueueView,
    onLog: () -> Unit,
    onProfile: () -> Unit,
    /** 扫码签到 of a pending registration: this sheet covers the bottom bar, which has it otherwise. */
    onScanCheckIn: () -> Unit,
    onParent: (() -> Unit)? = null,
    /** 玩家操作现场队列, for what the menu offers while the registration plays; null offers none. */
    operations: QueueOperations? = null
) {
    val sheet = actions.sheet ?: return
    val registration = view.ownRegistration
    val close = { actions.sheet = null }
    val waiting = sheet is OwnSheet.Waiting
    val back: (() -> Unit)? = when {
        sheet == OwnSheet.Log && actions.log.opened != null -> ({ actions.log.opened = null })
        sheet == OwnSheet.Menu -> onParent
        // A chosen way of postponing is on the sheet of the ways: what was before it is the same.
        sheet is OwnSheet.PostponeConfirm -> if (actions.fromMenu) ({ actions.sheet = OwnSheet.Menu }) else null
        else -> actions.backTarget()?.let { parent -> { actions.sheet = parent } }
    }
    val page = when {
        sheet == OwnSheet.Log -> actions.log.opened ?: sheet::class
        sheet is OwnSheet.PostponeConfirm -> OwnSheet.PostponeChoices::class
        else -> sheet::class
    }
    // The sheet under this one, where it is one of these (the menu's own parent is another sheet).
    // 延后游玩's confirmation is drawn on the sheet of its choices, so what is under both is the same.
    val under: Any? = when {
        sheet == OwnSheet.Log && actions.log.opened != null -> sheet::class
        sheet == OwnSheet.Menu -> null
        sheet is OwnSheet.PostponeConfirm -> OwnSheet.Menu::class.takeIf { actions.fromMenu }
        else -> actions.backTarget()?.let { it::class }
    }
    AppSheet(onDismiss = close, dismissible = !waiting, onBack = back, pageKey = page, backKey = under) {
        when (sheet) {
            OwnSheet.Log, is OwnSheet.Explain, is OwnSheet.Waiting, is OwnSheet.Failed -> Unit
            else -> if (LocalTesting.current) {
                TestSheetNotice()
                Spacer(Modifier.height(12.dp))
            }
        }
        when (sheet) {
            OwnSheet.Menu -> MenuContent(actions, view, operations, onLog, onProfile, onScanCheckIn)
            OwnSheet.Preference -> PreferenceContent(actions, view, registration, close)
            OwnSheet.ReleasePair -> ReleasePairContent(actions, view, registration)
            is OwnSheet.Transfer -> TransferContent(actions, view, registration, sheet.targetId, close)
            OwnSheet.PostponeChoices -> PostponeChoicesContent(actions, view, registration, null, close)
            is OwnSheet.PostponeConfirm -> PostponeChoicesContent(actions, view, registration, sheet.mode, close)
            OwnSheet.Leave -> LeaveContent(actions, view, registration, close)
            is OwnSheet.Explain -> {
                SheetTitle(sheet.title, sheet.icon)
                SheetText(sheet.reason)
            }
            is OwnSheet.Waiting -> {
                SheetTitle(sheet.title, sheet.icon)
                if (sheet.detail.isNotEmpty()) SheetText(sheet.detail)
                SheetTopLine()
                WaitingContent(onBackground = close, confirming = actions.confirming)
            }
            OwnSheet.Log -> RegistrationLogContent(
                actions.log,
                view.resolution.location?.registration?.displayId.orEmpty(),
                view.machines,
                view.ownRegistrationIds,
                onRetry = { actions.loadLog(view, reset = true) },
                onMore = { actions.loadLog(view, reset = false) },
            )
            OwnSheet.Rename -> RenameContent(actions, view, registration)
            is OwnSheet.FriendPair -> FriendPairContent(actions, view, registration, sheet.selectedId)
            is OwnSheet.Failed -> {
                SheetTitle(sheet.title, sheet.icon)
                SheetNotice(sheet.text, danger = sheet.danger, title = sheet.heading)
            }
        }
    }
    actions.explanation?.let { explanation -> ExplanationSheet(explanation) { actions.explanation = null } }
}

/** Why the confirmation was not sent, above its button (the website's detailActionError in the dialog). */
@Composable
private fun RefusalLine(actions: OwnActions) {
    if (actions.refusal.isNotEmpty()) FormHelp(actions.refusal, error = true)
}

/**
 * One's own registration, in the order of what the sheet is for: who and in what state (the avatar
 * and the nickname, the state in its colour, the partner or the preference, its notes), then what
 * can be done with it, then where else it leads.
 */
@Composable
private fun MenuContent(
    actions: OwnActions,
    view: QueueView,
    operations: QueueOperations?,
    onLog: () -> Unit,
    onProfile: () -> Unit,
    onScanCheckIn: () -> Unit,
) {
    ClearSheetHeader()
    val location = view.resolution.location ?: return
    val registration = location.registration
    val name = registration.displayId
    val playing = location.kind == com.abcccc.maimaiqueue.player.RegistrationPlace.PLAYING
    val pending = registration.onlineRegistrationPendingCheckIn
    val profile = view.data.account?.profile
    val avatarUrl = profile?.avatarUrl
    val renameOffered = QueueActions.registrationRenameOffered(view.ownRegistration, view.snapshot?.fields?.capabilities?.queueOperations)

    // The last few entries of its log, read when the menu opens; any row opens the whole log.
    LaunchedEffect(registration.registrationId) { actions.loadLog(view, reset = true) }
    val logs = actions.log.logs
    val logRows = remember(logs) { registrationMenuLogRows(logs) }
    // The state first, in its colour, then the wait under it; skips and no-shows in their colours.
    val head = registrationHead(view, location, own = true)

    // The registration's own sheet, in the order of what it is for: who and in what state, then
    // what can be done with it (the four operations in one row, each with its name), then where
    // else it leads. The state is said by its words in their colour, not by a tinted top.
    SheetFullWidth {
        Column(Modifier.fillMaxWidth().padding(horizontal = PageTitleEdge)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (avatarUrl != null) {
                    PlayerAvatarPicture(avatarUrl, 44)
                    Spacer(Modifier.width(12.dp))
                }
                // The sign beside the nickname is the player's own: the queue tells nobody the gender of others.
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(
                            name,
                            color = PrimaryText,
                            style = playerTextStyles.title3,
                            modifier = Modifier.weight(1f, fill = false).alignByBaseline()
                        )
                        GenderMark(
                            profile?.gender?.takeIf { registration.registrationType != "TEMPORARY" },
                            QueueTextSize.DialogTitle
                        )
                    }
                    RegistrationIdentityLine(registration)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (head.headline.isNotEmpty()) MenuHeadline(head.headline)
            head.second?.let { MenuSecondLine(it) }
            MenuSecondLine(
                QueueSnapshot.registrationPartnerText(registration, location.registrations, location.commonPlayPreview, playing)
                    ?: QueueSnapshot.preferencePillLabel(registration)
            )
            if (registration.noShowCount > 0) MenuNote(NO_SHOW_CLEARS_NOTE)
            if (pending) PendingCheckInNote(view, registration)
            PairedArrangementNote(view, registration)
            PassingSentence(view, registration, tellsHowToCancel = true)
            RegistrationEstimateNotes(view, location)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = SheetSideMargin).padding(top = 16.dp)) {
            val checkIn = MenuAction(
                title = "扫码签到", icon = OperationIcon.CHECK_IN, description = "",
                onClick = { actions.sheet = null; onScanCheckIn() },
            ).takeIf { scanIsForCheckIn(view) }
            val items = listOfNotNull(checkIn) + ownMenuActions(actions, view)
            QueueOperations(items, showLabels = true)
            // While a command on this registration runs, the website's progress line under the operations.
            actions.runNotice.takeIf(String::isNotEmpty)?.let { PageNote(it, centred = true, top = 10.dp) }
            // Where else the registration leads: rows that open something, each with its ›.
            FormCard(Modifier.padding(top = 12.dp)) {
                if (renameOffered) {
                    ListRow(title = "修改登记昵称", startAction = { PencilRowIcon(if (actions.running) com.abcccc.maimaiqueue.DisabledText else PrimaryText) }, arrow = true, greyed = actions.running, onClick = {
                        if (actions.running) actions.explain("修改登记昵称", actions.runNotice, null) else actions.openRename(view)
                    })
                }
                ListRow(title = "玩家资料", startAction = { LogRowIcon(OperationIcon.PLAYER_PROFILE) }, arrow = true, onClick = onProfile)
            }
            MiuixMenuLogBox(logRows, view.nowMillis, onLog)
            if (operations != null) OwnSituations(view, registration, operations)
        }
        Spacer(Modifier.height(12.dp))
    }
}

/**
 * What the system may do with the player's own registration between the two machines of a pair, and
 * where to turn it off (the website's accountPairedQueueStatusParts, the terminal's
 * PairedMachineArrangementStatusText), with what happens now in blue.
 */
@Composable
private fun PairedArrangementNote(view: QueueView, registration: com.abcccc.maimaiqueue.player.QueueRegistration) {
    val own = view.ownRegistration?.takeIf { it.registrationId == registration.registrationId && it.alsoQueuesAtPairedMachine } ?: return
    val pairedName = view.data.accountQueue?.queue?.machines?.firstOrNull { it.id == own.pairedMachineId }?.name ?: return
    val parts = PairedQueueCopy.statusParts(
        pairedMachineName = pairedName,
        skipsThisRound = own.skipsPairedMachineThisRound,
        announced = own.pairedArrangementAnnounced,
        notBeforeMillis = own.pairedArrangementNotBefore,
        nowMillis = view.nowMillis,
        previewPosition = QueueSnapshot.pairedPreviewPosition(view.machines, own.registrationId)
    )
    MenuNote(
        androidx.compose.ui.text.buildAnnotatedString {
            append(parts.before)
            pushStyle(androidx.compose.ui.text.SpanStyle(color = com.abcccc.maimaiqueue.SystemBlue, fontWeight = FontWeight.SemiBold))
            append(parts.highlighted)
            pop()
            append(parts.after)
        }
    )
}

/** The actions of the menu, with the same rules as the card's (design 2.3). */
fun ownMenuActions(actions: OwnActions, view: QueueView): List<MenuAction> {
    val location = view.resolution.location ?: return emptyList()
    val registration = view.ownRegistration
    val state = view.state ?: return emptyList()
    val context = view.data.accountQueue?.queue
    val terminalOnline = state.terminalOnline && (context?.terminalOnline ?: true)
    val operations = view.snapshot?.fields?.capabilities?.queueOperations
    val others = actions.otherMachines(view)
    // While a command on the registration runs, every operation waits for it (the website disables them).
    val runNotice = actions.runNotice
    fun reason(mode: QueueActionMode): String = when {
        runNotice.isNotEmpty() -> runNotice
        view.resolution.ambiguous -> "此玩家账户关联了多份登记，请在现场终端核对你的登记。"
        else -> QueueActions.unavailableReason(terminalOnline, context?.remoteActions ?: false, registration, mode, operations)
            .ifEmpty { if (mode == QueueActionMode.TRANSFER) QueueActions.transferEntryUnavailableReason(registration, others) else "" }
    }
    val playing = location.kind == com.abcccc.maimaiqueue.player.RegistrationPlace.PLAYING
    val pending = location.registration.onlineRegistrationPendingCheckIn
    val third = QueueActions.postponeEntry(
        location.registration.deferredOnce,
        location.registration.skipsOneTurn,
        location.registration.temporarilyAway
    )
    // 更改游玩偏好 only where there is something to change: two players, or a paired machine (the website's ownOperations).
    val preferenceOffered = registration == null || preferenceEntryOffered(registration, context?.machines)
    val entries = buildList {
        if (!pending && preferenceOffered) add(Triple(QueueActionMode.PREFERENCE, "更改游玩偏好", OperationIcon.CHANGE_PREFERENCE))
        // The name under the round button is the name of the sheet it opens, which names the machine:
        // with the machine's own name four names would not stand in one row.
        if (!pending && !playing && view.machines.size > 1) add(Triple(QueueActionMode.TRANSFER, OWN_TRANSFER_LABEL, OperationIcon.TRANSFER))
        if (!pending && !playing) add(Triple(third.first, third.second, OperationIcon.POSTPONE))
        add(Triple(QueueActionMode.LEAVE, "退出排队", OperationIcon.LEAVE_QUEUE))
    }
    return entries.map { (mode, title, icon) ->
        val why = reason(mode)
        MenuAction(
            title = title,
            description = why,
            onClick = {
                if (why.isEmpty()) actions.open(mode, view) else actions.explain(title, why, icon)
            },
            destructive = mode == QueueActionMode.LEAVE,
            enabled = why.isEmpty(),
            icon = icon,
            subtitle = if (mode == QueueActionMode.PREFERENCE) QueueSnapshot.preferenceLabel(location.registration) else "",
        )
    }
}

/** A player's avatar as the terminal draws it without a picture: the first character on one of six colours. */
@Composable
fun PlayerAvatarCircle(seed: String, nickname: String, size: Int) {
    val colors = listOf(
        Color(0xFF2F6B9A), Color(0xFF3B7D5C), Color(0xFF8B5E83),
        Color(0xFFA05A4A), Color(0xFF58677C), Color(0xFF8A6A24)
    )
    val color = colors[(seed.hashCode() and Int.MAX_VALUE) % colors.size]
    val initial = nickname.codePoints().findFirst().let { if (it.isPresent) String(Character.toChars(it.asInt)) else "" }
    Box(Modifier.size(size.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Text(initial, color = Color.White, fontSize = if (size >= 64) QueueTextSize.PageTitle else QueueTextSize.SectionTitle, fontWeight = FontWeight.SemiBold)
    }
}

/** A1 更改游玩偏好. */
@Composable
private fun PreferenceContent(actions: OwnActions, view: QueueView, registration: AccountRegistration?, close: () -> Unit) {
    registration ?: return
    val text = QueueActions.preferenceChooserText(registration)
    SheetTitle(text.title, OperationIcon.CHANGE_PREFERENCE)
    SheetText(text.intro)
    if (text.fixedPairNote.isNotEmpty()) SheetText(text.fixedPairNote, follows = true)
    if (text.singleMachineNote.isNotEmpty()) SheetText(text.singleMachineNote, follows = true)
    SheetTopLine()
    val operations = view.snapshot?.fields?.capabilities?.queueOperations
    val offers = preferenceOffers(view, registration)
    val passingOffered = offers.passing
    val pairPassingOffered = offers.pairPassing
    // Every group of the sheet has its heading, a noun, as the pages of joining have theirs.
    var firstGroup = true
    if (registration.machineCapacity > 1) {
        FormTitle("本次游玩偏好", first = firstGroup)
        firstGroup = false
        RadioGroupCard {
            val passingBox = actions.preference == PlayPreference.SOLO && passingOffered
            RadioRow(
                actions.preference == PlayPreference.SOLO, PlayPreference.SOLO.label, QueueActions.preferenceDescription(PlayPreference.SOLO),
                continuesBelow = passingBox,
            ) {
                actions.preference = PlayPreference.SOLO
            }
            if (passingBox) {
                val passingExplanation = { countdown: Int ->
                    Explanation(SoloPassCopy.DETAILS_TITLE, SoloPassCopy.detailsBlocks().map { com.abcccc.maimaiqueue.player.DetailBlock(it) }, countdown)
                }
                PreferenceCheckRow(
                    actions.passing,
                    SoloPassCopy.SOLO_TICK_BOX_LABEL,
                    SoloPassCopy.SOLO_TICK_BOX_NOTE,
                    onHelp = { actions.explanation = passingExplanation(0) }
                ) {
                    actions.passing = it
                    if (actions.passing && view.data.account?.profile?.passingIntroduced != true && actions.explained.add("passing")) {
                        actions.explanation = passingExplanation(5)
                    }
                }
            }
            RadioRow(actions.preference == PlayPreference.OPEN_TO_JOIN, PlayPreference.OPEN_TO_JOIN.label, QueueActions.preferenceDescription(PlayPreference.OPEN_TO_JOIN)) {
                actions.preference = PlayPreference.OPEN_TO_JOIN
            }
        }
    }
    val pairedName = offers.pairedName
    if (pairedName != null) {
        // The box of 自动在两台机台之间安排登记 stands under 机台, as on the pages of joining.
        FormTitle("机台", first = firstGroup)
        firstGroup = false
        FormCard {
            // The website's PairedQueueTickBox: a fixed pair cannot turn it on (the note says why);
            // turned on while the registration already waits, it counts after a round.
            val blockedByFixedPair = registration.fixedPair && !actions.pairedTick
            val note = when {
                blockedByFixedPair -> PairedQueueCopy.FIXED_PAIR_REASON
                !registration.alsoQueuesAtPairedMachine && registration.position != com.abcccc.maimaiqueue.player.RegistrationPlace.PLAYING ->
                    PairedQueueCopy.LATER_NOTE
                else -> PairedQueueCopy.TICK_BOX_NOTE
            }
            val pairedExplanation = { countdown: Int ->
                Explanation(PairedQueueCopy.DETAILS_TITLE, PairedQueueCopy.detailsBlocks(pairedName), countdown)
            }
            PreferenceCheckRow(
                actions.pairedTick,
                PairedQueueCopy.tickBoxLabel(pairedName),
                note,
                enabled = !blockedByFixedPair,
                onHelp = { actions.explanation = pairedExplanation(0) }
            ) {
                actions.pairedTick = it
                if (actions.pairedTick && view.data.account?.profile?.pairedMachineQueueingIntroduced != true && actions.explained.add("paired")) {
                    actions.explanation = pairedExplanation(5)
                }
            }
        }
    }
    // A member of a fixed pair has its pair under 其他方式, marked, with the pair's passing choice
    // inside the row, as on the terminal; a tap keeps the pair after a preference was chosen above.
    val pairPartner = QueueSnapshot.fixedPartnerName(view.locations, view.resolution.location?.registration)
    if (registration.fixedPair && pairPartner != null) {
        val kept = actions.preference == null
        FormTitle(QueueActions.FRIEND_PAIR_SECTION_LABEL, first = firstGroup)
        firstGroup = false
        RadioGroupCard {
            RadioRow(
                selected = kept,
                title = "与朋友共同游玩",
                description = "当前与“$pairPartner”组成固定组合。",
                continuesBelow = pairPassingOffered && kept,
                icon = OperationIcon.FORM_PAIR,
            ) { actions.preference = null }
            if (pairPassingOffered && kept) {
                val pairExplanation = { countdown: Int ->
                    Explanation(SoloPassCopy.DETAILS_TITLE, SoloPassCopy.detailsBlocks(fixedPair = true).map { com.abcccc.maimaiqueue.player.DetailBlock(it) }, countdown)
                }
                PreferenceCheckRow(
                    actions.pairPassing,
                    SoloPassCopy.FIXED_PAIR_TICK_BOX_LABEL,
                    SoloPassCopy.FIXED_PAIR_TICK_BOX_NOTE,
                    onHelp = { actions.explanation = pairExplanation(0) }
                ) {
                    actions.pairPassing = it
                    if (actions.pairPassing && view.data.account?.profile?.passingIntroduced != true && actions.explained.add("pair-passing")) {
                        actions.explanation = pairExplanation(5)
                    }
                }
            }
        }
    }
    // 其他方式 → 与朋友共同游玩, apart from the choices above (as on the terminal).
    if (QueueActions.friendPairOffered(registration, operations)) {
        val entry = QueueActions.friendPairEntry(registration, QueueSnapshot.pageRegistrationsOf(view.locations))
        val available = entry.reason.isEmpty()
        val context = LocalContext.current
        FormTitle(QueueActions.FRIEND_PAIR_SECTION_LABEL, first = firstGroup)
        firstGroup = false
        FormCard {
            // An entry to the next sheet (›), with the icon of the fixed pair; grey where it cannot
            // be used now, with the reason under it.
            ListRow(
                title = entry.title,
                summary = entry.description,
                startAction = { RowOperationIcon(OperationIcon.FORM_PAIR, if (available) PrimaryText else com.abcccc.maimaiqueue.DisabledText) },
                arrow = available,
                greyed = !available,
                onClick = if (available) ({ actions.openFriendPair(null) }) else null,
            )
        }
    }
    val commands = preferenceCommands(actions, view, registration)
    // What is shown as chosen when the sheet opens is not a change: 确认 waits for one, and a
    // swipe closes the sheet without asking.
    val changed = preferenceChanged(actions, view, registration)
    UnsavedSheetChanges(changed)
    RefusalLine(actions)
    SheetActions(
        confirmText = "确认",
        onConfirm = {
        // A member of a fixed pair that has chosen a preference releases the pair: as on the
        // terminal and the website, a second question first (confirmDetailPreferenceChange).
        if (QueueActions.preferenceChangeReleasesFixedPair(registration, actions.preference)) {
            actions.sheet = OwnSheet.ReleasePair
        } else {
            actions.submit(view, commands, text.title, "", OperationIcon.CHANGE_PREFERENCE)
        }
    },
        onCancel = close,
        enabled = changed && !actions.running,
        disabledReason = "请先更改游玩偏好。".takeIf { !changed },
    )
}

/** What 更改游玩偏好 offers besides the two preferences: the passing boxes and the paired machine's box ([pairedName] null where not offered). */
private class PreferenceOffers(val passing: Boolean, val pairPassing: Boolean, val pairedName: String?)

private fun preferenceOffers(view: QueueView, registration: AccountRegistration): PreferenceOffers {
    val operations = view.snapshot?.fields?.capabilities?.queueOperations
    val passingSupported = SoloPassCopy.terminalSupportsQueueOperation(operations, "SET_ALLOWS_PASSING")
    val pairedName = view.data.accountQueue?.queue?.machines?.firstOrNull { it.id == registration.pairedMachineId }?.name
    return PreferenceOffers(
        passing = passingSupported && !registration.fixedPair,
        // A fixed pair's own box, while the pair is kept (no preference chosen), where the terminal
        // lets a fixed pair allow passing (the website's detailPairPassingOffered).
        pairPassing = registration.fixedPair && passingSupported && view.data.accountQueue?.queue?.fixedPairPassingSupported == true,
        pairedName = pairedName?.takeIf { SoloPassCopy.terminalSupportsQueueOperation(operations, "SET_PAIRED_MACHINE_QUEUEING") }
    )
}

/** The commands of the choices made on 更改游玩偏好 (QueueActions.preferenceChangeCommands). */
private fun preferenceCommands(actions: OwnActions, view: QueueView, registration: AccountRegistration): List<QueueCommand> {
    val offers = preferenceOffers(view, registration)
    return QueueActions.preferenceChangeCommands(
        registration,
        actions.preference,
        pairedTick = if (offers.pairedName != null) actions.pairedTick else null,
        passing = if (offers.passing && actions.preference == PlayPreference.SOLO) actions.passing else null,
        pairPassing = if (offers.pairPassing && actions.preference == null) actions.pairPassing else null
    )
}

/** Whether those choices differ from what the registration has now (QueueActions.preferenceChangeMade). */
private fun preferenceChanged(actions: OwnActions, view: QueueView, registration: AccountRegistration): Boolean {
    val offers = preferenceOffers(view, registration)
    return QueueActions.preferenceChangeMade(
        registration,
        actions.preference,
        pairedTick = if (offers.pairedName != null) actions.pairedTick else null,
        passing = if (offers.passing && actions.preference == PlayPreference.SOLO) actions.passing else null,
        pairPassing = if (offers.pairPassing && actions.preference == null) actions.pairPassing else null
    )
}

/** 解除固定组合？ (the website's release_pair dialog): 确认 sends the preference change, 取消 goes back to it. */
@Composable
private fun ReleasePairContent(actions: OwnActions, view: QueueView, registration: AccountRegistration?) {
    registration ?: return
    val prompt = QueueActions.releaseFixedPairConfirmation(
        registration,
        actions.preference,
        QueueSnapshot.fixedPartnerName(view.locations, view.resolution.location?.registration)
    ) ?: return
    val location = view.resolution.location
    val partner = location?.let { fixedPartnerOf(it.machine, it.registration) }
    SheetTitle(prompt.title, OperationIcon.DISSOLVE_PAIR)
    if (partner == null) {
        SheetText(prompt.detail)
    } else {
        // As the terminal's 解除固定组合？: the sentence, then what each of the two becomes.
        SheetText(
            if (location.kind == com.abcccc.maimaiqueue.player.RegistrationPlace.PLAYING) {
                "本轮游玩照常进行，解除在本轮游玩结束后生效。"
            } else {
                "解除后，等待位置会重新划分，两份登记不一定再在同一轮游玩。"
            }
        )
        SheetTopLine()
        FormTitle("确认后的变化", first = true)
        ResultRows(
            listOf(
                com.abcccc.maimaiqueue.ResultRow(
                    name = registration.displayId,
                    outcomes = listOf(com.abcccc.maimaiqueue.ResultOutcome("本次游玩偏好改为“${(actions.preference ?: PlayPreference.OPEN_TO_JOIN).label}”"))
                ),
                com.abcccc.maimaiqueue.ResultRow(
                    name = partner.displayId,
                    outcomes = listOf(com.abcccc.maimaiqueue.ResultOutcome(OPEN_TO_JOIN_OUTCOME))
                )
            )
        )
        releasedPairNote(registration)?.let { FormHelp(it) }
    }
    RefusalLine(actions)
    SheetActions(
        confirmText = "确认",
        onConfirm = {
        actions.submit(view, preferenceCommands(actions, view, registration), QueueActions.preferenceChooserText(registration).title, "", OperationIcon.CHANGE_PREFERENCE)
    },
        onCancel = { actions.sheet = OwnSheet.Preference },
        enabled = !actions.running
    )
}

/**
 * The name of 转至 on a phone's buttons, whatever the number of other machines: four names fit one
 * row under the round buttons, and the sheet names the machine (the terminal's button says
 * “转至 机台 B” where there is one other machine).
 */
internal const val OWN_TRANSFER_LABEL = "转至其他机台"

/**
 * A3 转至, as the terminal's 转至其他机台？ (2026-12-22): choosing and confirming in one sheet, the
 * machines as the terminal's radio list, what else moving changes under it, then 取消／确认.
 */
@Composable
private fun TransferContent(actions: OwnActions, view: QueueView, registration: AccountRegistration?, targetId: String?, close: () -> Unit) {
    registration ?: return
    val others = actions.otherMachines(view)
    val rows = QueueActions.transferChooserRows(registration, others, QueueSnapshot.waitingPositionCounts(view.machines))
    SheetTitle("转至其他机台？", OperationIcon.TRANSFER)
    SheetText("“${registration.displayId}”当前在 ${registration.machineName}。转至其他机台后会排在队尾，原来的位置不会保留。")
    SheetTopLine()
    FormTitle("机台", first = true)
    if (rows.isEmpty()) {
        // A heading has its card under it, also where there is nothing to choose from.
        StateCard("当前没有其他已配置的机台。")
    } else {
        ChoiceList(
            rows.map { row ->
                // As the terminal's row: what is there, then the wait after moving, without a second 后.
                val after = when {
                    row.wait.endsWith("可以游玩") -> "，转入后${row.wait}"
                    row.wait.startsWith("约") || row.wait.firstOrNull()?.isDigit() == true -> "，转入后预计等待${row.wait}"
                    else -> ""
                }
                com.abcccc.maimaiqueue.DialogChoice(
                    row.id,
                    row.name,
                    if (row.reason.isNotEmpty()) row.reason.removePrefix("${row.name} ").removePrefix("的") else "${row.description.removeSuffix("。")}$after。",
                    enabled = row.reason.isEmpty(),
                    // The row is named by the machine: the reason need not name it again.
                    disabledReason = row.reason.removePrefix("${row.name} ").removePrefix("的").ifEmpty { null }
                )
            },
            selected = targetId,
            onSelect = { actions.sheet = OwnSheet.Transfer(it.key) }
        )
    }
    val target = others.firstOrNull { it.id == targetId }
    // What else moving there changes (a fixed pair, a machine for one player, the arrangement
    // between two machines, a postponement); the first sentence is the lead's.
    // The partner left behind is a row of 确认后的变化, as the terminal's MachineTransferDetails.
    val partner = view.resolution.location?.takeIf { target != null }?.let { fixedPartnerOf(it.machine, it.registration) }
    if (partner != null) {
        FormTitle("确认后的变化")
        ResultRows(
            listOf(pairDissolvedRow(partner, registration.displayId, "留在 ${registration.machineName}，$OPEN_TO_JOIN_OUTCOME", withPostponement = false))
        )
    }
    val pairSentences = if (partner != null && registration.fixedPair) 2 else 1
    QueueActions.transferConfirmation(
        registration,
        target,
        target?.let { transferPairedNotice(registration, view.data.accountQueue?.queue?.machines, it) }.orEmpty()
    )?.details?.drop(pairSentences)?.forEach { FormHelp(it) }
    // Why the machine can no longer take the registration, should that have changed since (the website's detailTransferTargetReason).
    val targetReason = target?.let { QueueActions.transferTargetUnavailableReason(registration, it) }.orEmpty()
    // The machine the sheet opened with (the only other one) is no choice of the player's.
    val openedWith = remember { targetId }
    UnsavedSheetChanges(targetId != openedWith)
    if (targetReason.isNotEmpty()) SheetNotice(targetReason)
    RefusalLine(actions)
    SheetActions(
        confirmText = "确认",
        onConfirm = {
            val chosen = target ?: return@SheetActions
            actions.submit(view, listOf(QueueCommand(QueueOperation.TRANSFER_MACHINE, transferCommandExtra(chosen))), "转至 ${chosen.name}", "", OperationIcon.TRANSFER)
        },
        onCancel = close,
        enabled = target != null && targetReason.isEmpty() && !actions.running,
        disabledReason = targetReason.ifEmpty { if (target == null) "请先选择要转至的机台。" else null }
    )
}

/**
 * A4 延后游玩, as the terminal's dialog (2026-12-22): the three ways as one radio list, each with the
 * case it is for (or why it is grey); the chosen way's outcome under it, and 取消／确认. [selected]
 * is the chosen way, kept in [OwnSheet.PostponeConfirm].
 */
@Composable
private fun PostponeChoicesContent(
    actions: OwnActions,
    view: QueueView,
    registration: AccountRegistration?,
    selected: QueueActionMode?,
    close: () -> Unit
) {
    registration ?: return
    val heading = QueueActions.postponeChooserHeading(registration)
    SheetTitle(heading.title, OperationIcon.POSTPONE)
    SheetText("暂不能游玩时，请选择延后方式。")
    if (registration.fixedPair) SheetText("这组登记是固定组合，两份登记会一起处理。", follows = true)
    SheetTopLine()
    val context = view.data.accountQueue?.queue
    val operations = view.snapshot?.fields?.capabilities?.queueOperations
    val terminalOnline = view.state?.terminalOnline == true && (context?.terminalOnline ?: true)
    val cards = QueueActions.postponeChoiceCards(context?.rules) { mode ->
        QueueActions.unavailableReason(terminalOnline, context?.remoteActions ?: false, registration, mode, operations)
    }
    FormTitle("延后方式", first = true)
    ChoiceList(
        cards.map { card ->
            com.abcccc.maimaiqueue.DialogChoice(
                card.mode.name,
                card.title,
                card.reason.ifEmpty { card.facts.firstOrNull()?.second.orEmpty() },
                enabled = card.reason.isEmpty(),
                disabledReason = card.reason.ifEmpty { null }
            )
        },
        selected?.name,
        onSelect = { actions.sheet = OwnSheet.PostponeConfirm(QueueActionMode.valueOf(it.key)) }
    )
    val confirmation = selected?.let { QueueActions.postponeConfirmation(registration, it) }
    if (confirmation != null) {
        PostponeOutcome(
            listOfNotNull(
                registration.displayId,
                view.resolution.location?.let { fixedPartnerOf(it.machine, it.registration) }?.displayId
            ),
            registration.temporaryAwaySkippedTurns,
            selected
        )
    }
    UnsavedSheetChanges(selected != null)
    RefusalLine(actions)
    SheetActions(
        confirmText = "确认",
        onConfirm = {
            if (confirmation != null) {
                actions.submit(view, listOf(QueueCommand(confirmation.operation)), confirmation.title, confirmation.detail, OperationIcon.POSTPONE)
            }
        },
        onCancel = close,
        enabled = confirmation != null && !actions.running,
        disabledReason = if (confirmation == null) "请先选择延后方式。" else null
    )
}

/**
 * What a way of postponing does, as the terminal's row of 确认后的变化 (QueueAbsenceDialog): the
 * skipped turns so far, what happens at the turn and when it ends, then the rule under the list.
 */
@Composable
private fun PostponeOutcome(names: List<String>, skipped: Int, mode: QueueActionMode) {
    val outcomes = when (mode) {
        QueueActionMode.DEFER -> listOf("跳过这一次进入游玩位置的机会，等待顺序不变", "跳过一次后自动解除")
        // Few skip three times in a row, so the limit is only stressed once it is near.
        QueueActionMode.SKIP_ONE_TURN -> when {
            skipped >= 3 -> listOf("下一次轮到时自动移除，不会移至队尾", "轮到之前可以取消")
            skipped == 2 -> listOf("轮到时移至队尾，计第 3 次轮空", "移至队尾后自动解除；轮到之前可以取消")
            else -> listOf("轮到时移至队尾，计一次轮空", "移至队尾后自动解除；轮到之前可以取消")
        }
        else -> listOf(
            if (skipped >= 3) "下一次轮到时仍未取消，自动移除" else "每次轮到时移至队尾，计一次轮空",
            "离开期间不参与游玩组合"
        )
    }
    val defers = mode == QueueActionMode.DEFER
    val note = when {
        defers -> null
        mode == QueueActionMode.SKIP_ONE_TURN ->
            (if (skipped == 2) "此后再轮到时，如果仍设置了轮空一次或暂时离开，登记会自动移除。" else "") + SKIPPED_TURNS_RULE
        else -> "返回后，请手动取消暂时离开。" +
            (if (skipped < 3) "累计轮空 3 次后，再次轮到时仍未取消，登记会自动移除。" else "") + SKIPPED_TURNS_RULE
    }
    FormTitle("确认后的变化")
    ResultRows(
        listOf(
            com.abcccc.maimaiqueue.ResultRow(
                OperationIcon.POSTPONE,
                com.abcccc.maimaiqueue.AbsenceStatusColor,
                names.joinToString("、"),
                listOfNotNull(
                    com.abcccc.maimaiqueue.ResultOutcome("已轮空 $skipped 次", com.abcccc.maimaiqueue.AbsenceStatusColor).takeIf { skipped > 0 && !defers }
                ) + outcomes.mapIndexed { index, text ->
                    com.abcccc.maimaiqueue.ResultOutcome(
                        text,
                        if (index == 0 && skipped >= 3 && !defers) com.abcccc.maimaiqueue.Destructive else SecondaryText
                    )
                }
            )
        )
    )
    note?.let { FormHelp(it) }
}

private const val SKIPPED_TURNS_RULE = "轮空一次和暂时离开期间的轮空次数合并计算，游玩一轮后清零。"

/** What a postponement of the two becomes when their pair ends (the terminal's fixedPairAbsenceRetentionNotice). */
private fun releasedPairNote(registration: AccountRegistration): String? = when {
    registration.temporarilyAway -> "两份登记的暂时离开不会因解除固定组合而取消。共同轮空的次数计入两份登记，此前的轮空次数各自保留。"
    registration.skipsOneTurn -> "两份登记的轮空一次不会因解除固定组合而取消。"
    registration.deferredOnce -> "两份登记的暂缓一次不会因解除固定组合而取消。"
    else -> null
}

/** A5 退出排队？ */
@Composable
private fun LeaveContent(actions: OwnActions, view: QueueView, registration: AccountRegistration?, close: () -> Unit) {
    val confirmation = QueueActions.leaveConfirmation(registration) ?: return
    SheetTitle(confirmation.title, OperationIcon.LEAVE_QUEUE)
    val partner = view.resolution.location?.let { fixedPartnerOf(it.machine, it.registration) }
    if (partner == null || registration == null) {
        SheetText(confirmation.detail)
        if (confirmation.note.isNotEmpty()) SheetText(confirmation.note, follows = true)
    } else {
        // What becomes of the fixed partner is a row, as on the terminal (LeaveQueueConfirmation).
        SheetText("“${registration.displayId}”退出排队后，这份登记将立即失效。仍需游玩时，请重新加入排队。")
        SheetTopLine()
        FormTitle("确认后的变化", first = true)
        ResultRows(
            listOf(
                com.abcccc.maimaiqueue.ResultRow(
                    OperationIcon.LEAVE_QUEUE,
                    com.abcccc.maimaiqueue.Destructive,
                    registration.displayId,
                    listOf(com.abcccc.maimaiqueue.ResultOutcome("退出排队", com.abcccc.maimaiqueue.Destructive))
                ),
                pairDissolvedRow(partner, registration.displayId, "留在原位置，$OPEN_TO_JOIN_OUTCOME")
            )
        )
        if (confirmation.note.isNotEmpty()) FormHelp(confirmation.note)
    }
    RefusalLine(actions)
    SheetActions(
        confirmText = "确认",
        onConfirm = {
        actions.submit(view, listOf(QueueCommand(confirmation.operation)), confirmation.title, "", OperationIcon.LEAVE_QUEUE)
    },
        onCancel = close,
        danger = true,
        enabled = !actions.running
    )
}

/** A6 修改登记昵称 (the website's RegistrationRenameForm). */
@Composable
private fun RenameContent(actions: OwnActions, view: QueueView, registration: AccountRegistration?) {
    registration ?: return
    val pageRegistrations = QueueSnapshot.pageRegistrationsOf(view.locations)
    val taken = QueueActions.registrationNameTaken(actions.renameText, registration, pageRegistrations)
    SheetTitle(QueueActions.RENAME_TITLE)
    SheetText(QueueActions.RENAME_INTRO)
    SheetTopLine()
    FormTitle(QueueActions.RENAME_LABEL, first = true)
    FormTextField(
        value = actions.renameText,
        onValueChange = {
            actions.renameText = QueueActions.limitRegistrationName(it)
            actions.renameError = ""
        },
        label = QueueActions.RENAME_PLACEHOLDER,
        error = actions.renameError.isNotEmpty() || taken,
        autoFocus = true
    )
    // What is wrong with what was typed, then the rule, which always stands there.
    actions.renameError.ifEmpty { if (taken) QueueActions.RENAME_TAKEN_HINT else "" }
        .takeIf(String::isNotEmpty)?.let { FormHelp(it, error = true) }
    FormHelp(QueueActions.RENAME_HINT)
    UnsavedSheetChanges(actions.renameText.trim() != registration.displayId, DiscardQuestion.typed("登记昵称"))
    RefusalLine(actions)
    SheetActions(
        confirmText = "确认",
        onConfirm = {
        val name = actions.renameText.trim()
        when {
            name.isEmpty() -> actions.renameError = QueueActions.RENAME_MISSING
            taken -> actions.renameError = QueueActions.RENAME_TAKEN
            name == registration.displayId -> actions.sheet = OwnSheet.Menu
            else -> actions.submit(
                view,
                listOf(QueueCommand(QueueOperation.RENAME_REGISTRATION, extra = mapOf("display_id" to name))),
                QueueActions.RENAME_TITLE,
                ""
            )
        }
    },
        onCancel = { actions.sheet = OwnSheet.Menu },
        enabled = !actions.running && actions.renameText.isNotBlank() && !taken,
        disabledReason = when {
            actions.renameText.isBlank() -> QueueActions.RENAME_MISSING
            taken -> QueueActions.RENAME_TAKEN
            else -> null
        }
    )
}

/**
 * A2 与朋友共同游玩, as the terminal's 选择朋友的登记 (FriendPairStep.SELECT_EXISTING): the friends'
 * registrations as one choice, each with its place and preference or why it cannot be chosen; then,
 * the effect of pairing and the consent of both, in the same sheet.
 */
@Composable
private fun FriendPairContent(actions: OwnActions, view: QueueView, registration: AccountRegistration?, selectedId: String?) {
    registration ?: return
    val rows = QueueActions.friendPairCandidateRows(registration, QueueSnapshot.pageRegistrationsOf(view.locations))
    val operations = view.snapshot?.fields?.capabilities?.queueOperations
    // A new pair is asked whether it lets others pass, where the terminal lets a fixed pair allow it.
    val passingOffered = SoloPassCopy.terminalSupportsQueueOperation(operations, "SET_ALLOWS_PASSING") &&
        view.data.accountQueue?.queue?.fixedPairPassingSupported == true
    // A friend who becomes unavailable while the sheet is open is no longer chosen.
    val friend = rows.firstOrNull { it.id == selectedId && it.reason.isEmpty() }
    SheetTitle(QueueActions.FRIEND_PAIR_SELECT_TITLE, OperationIcon.FORM_PAIR)
    SheetText("选择朋友在 ${registration.machineName} 的登记，与“${registration.displayId}”组成固定组合。")
    SheetTopLine()
    FormTitle("朋友的登记", first = true)
    if (rows.isEmpty()) {
        StateCard(QueueActions.FRIEND_PAIR_NO_CANDIDATE_REASON)
    } else {
        RadioGroupCard {
            rows.forEach { row ->
                RadioRow(
                    selected = row.id == friend?.id,
                    title = row.name,
                    description = if (row.reason.isEmpty()) row.description.removeSuffix("。") else row.description,
                    enabled = row.reason.isEmpty(),
                    disabledReason = row.reason.ifEmpty { null },
                ) { actions.openFriendPair(row.id) }
            }
        }
    }
    val positions = view.resolution.location?.machine?.let(com.abcccc.maimaiqueue.player.PlayerQueueActions::ownWaitingPositions).orEmpty()
    fun placeOf(id: String?) = positions.indexOfFirst { position -> position.registrations.any { it.registrationId == id } }
    val ownPlace = placeOf(registration.registrationId)
    val friendPlace = if (friend == null) -1 else placeOf(friend.id)
    val validChoice = friend != null && ownPlace >= 0 && friendPlace >= 0
    var allowPassing by remember(registration.registrationId, friend?.id) { mutableStateOf(false) }
    // Consent belongs to the two players and the actual consequences visible at the time.
    var agreed by remember(registration.registrationId, registration.displayId, friend?.id, friend?.name,
        ownPlace, friendPlace, passingOffered, allowPassing) { mutableStateOf(false) }
    if (friend != null && validChoice) {
        if (passingOffered) {
            FormTitle(SoloPassCopy.DETAILS_TITLE)
            FormCard {
                TickRow(
                    allowPassing,
                    SoloPassCopy.NEW_PAIR_TICK_BOX_LABEL,
                    SoloPassCopy.NEW_PAIR_TICK_BOX_NOTE,
                    onHelp = {
                        actions.explanation = Explanation(
                            SoloPassCopy.DETAILS_TITLE,
                            SoloPassCopy.detailsBlocks(fixedPair = true).map { com.abcccc.maimaiqueue.player.DetailBlock(it) },
                            0,
                        )
                    },
                ) { allowPassing = !allowPassing }
            }
        }
        FormTitle("确认后的变化")
        if (ownPlace != friendPlace) {
            val (earlier, later) = if (ownPlace < friendPlace) registration.displayId to friend.name else friend.name to registration.displayId
            val from = minOf(ownPlace, friendPlace).takeIf { it >= 0 }?.let { "从位置 ${registration.machineId}${it + 1} 后移，" } ?: "后移，"
            ResultRows(
                listOf(
                    com.abcccc.maimaiqueue.ResultRow(
                        name = earlier,
                        outcomes = listOf(com.abcccc.maimaiqueue.ResultOutcome("${from}与“$later”在同一轮游玩", com.abcccc.maimaiqueue.WarningText))
                    )
                )
            )
        } else {
            // The same list as where a turn changes: who, then what happens to them.
            ResultRows(
                listOf(
                    com.abcccc.maimaiqueue.ResultRow(
                        name = "${registration.displayId}、${friend.name}",
                        outcomes = listOf(com.abcccc.maimaiqueue.ResultOutcome("游玩轮次不变"))
                    )
                )
            )
        }
        FormHelp("其他允许他人加入的登记可能重新组合，游玩轮次不会推迟。")
        // The two players' consent is a group of its own, a control in its card (it is not one
        // of the changes above).
        FormTitle("双方同意")
        FormCard { TickRow(agreed, QueueActions.FRIEND_PAIR_CONSENT, null) { agreed = !agreed } }
    }
    val reason = when {
        friend == null -> "请先选择朋友的登记。"
        !validChoice -> "等待顺序已变化，请重新选择朋友的登记。"
        !agreed -> QueueActions.FRIEND_PAIR_CONSENT_MISSING
        else -> null
    }
    // What is still to be chosen is plain from the page and said when 确认 is pressed; that the choice
    // made no longer stands is not.
    if (friend != null && !validChoice && reason != null) SheetNotice(reason)
    UnsavedSheetChanges(friend != null)
    RefusalLine(actions)
    SheetActions(
        confirmText = "确认",
        enabled = reason == null && !actions.running,
        disabledReason = reason,
        onCancel = { actions.sheet = OwnSheet.Preference },
        onConfirm = {
            if (friend != null && agreed && validChoice && !actions.running) {
                val extra = buildMap<String, Any?> {
                    put("partner_registration_id", friend.id)
                    if (passingOffered) put("allows_passing", allowPassing)
                }
                actions.submit(
                    view, listOf(QueueCommand(QueueOperation.CREATE_FIXED_PAIR, extra = extra)),
                    QueueActions.FRIEND_PAIR_ENTRY_TITLE, "", OperationIcon.FORM_PAIR,
                )
            }
        },
    )
}

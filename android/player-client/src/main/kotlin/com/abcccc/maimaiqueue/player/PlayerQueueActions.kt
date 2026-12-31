package com.abcccc.maimaiqueue.player

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

// 玩家操作现场队列 (1.4.0; docs/plans/remote-player-operations-2026-12.md 二.4, 三, 四, 5.1, 七;
// contract docs/plans/remote-player-operations-contract-2026-12.md 五, 六; mockups P1–P11): a
// signed-in player queueing here, who has confirmed being on site, may end the round, record a
// no-show, remove registrations, advance to a waiting position and return the playing
// registrations to the waiting order of other players.
//
// Word for word the website's public-site/src/queue/playerQueueActions.js, which ports the
// terminal's position menu as the web management console has it. Change them together.

/** The sentences of plan 七 and contract 五, 六. */
object PlayerQueueCopy {
    const val ON_SITE_CONFIRMATION_TITLE = "在现场扫码后可以操作"
    const val ON_SITE_CONFIRMATION_TEXT = "扫描现场终端上的二维码后，可以使用移动设备操作队列。"
    const val BLOCKED_TEXT = "管理员已停用这个账户使用移动设备操作队列的功能。"
    const val TERMINAL_OFFLINE_TEXT = "现场终端离线，暂不能使用移动设备操作队列。"
    const val ROUND_JUST_STARTED_TEXT = "这一轮刚刚开始，请稍后再结束本轮。"
    const val OWN_REMOVAL_TEXT = "移除你的登记，请使用“退出排队”。"
    const val OWN_NO_SHOW_TEXT = "这个位置中有你的登记，不能记录为未到场。"
    const val UNAVAILABLE_TEXT = "当前不能使用移动设备操作队列，请刷新后查看。"
    const val QUEUE_CHANGED_TEXT = "现场队列已经更新，请刷新后重试。"
    /** While a request waits for the terminal (the own operations' sentence). */
    const val SUBMITTED_NOTICE = "操作已提交，正在等待现场终端确认。"
    /** After ON_SITE_CONFIRMED (contract 五.2). */
    const val ON_SITE_CONFIRMED_TITLE = "已在现场确认"
    const val ON_SITE_CONFIRMED_TEXT = "现在可以使用移动设备操作队列。"
    /** The title of a refusal, as the green banner's counterpart. */
    const val NOT_DONE_TITLE = "操作未完成"

    // The terminal's sentences (QueueTerminalUi.kt).
    const val CORRECTION_SECTION_TITLE = "屏幕记录与现场不一致时"
    const val NO_SHOW_SECTION_TITLE = "玩家不在现场时"
    const val NO_ORDER_ADJUSTMENT_DESCRIPTION = "等待中的登记少于 2 份，不需要调整顺序。"
    const val QUEUE_MACHINE_STOPPED_REASON = "当前机台已停止使用，恢复正常使用前只能移除登记。"
    const val DEFER_ONE_ROUND_USED_REASON = "这份登记已暂缓过一次，游玩一轮之后才能再次暂缓。"
    const val ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY = "线上登记第一次轮到时未到场，只能移除登记。"
    const val ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE = "线上登记第一次轮到时不提供。"
    const val PAIRED_MACHINE_ARRIVAL_NO_SHOW_GENERAL_NOTICE =
        "自动转至当前机台后未到场的登记，能返回原机台时将恢复原来的等待顺序。" +
            "返回后，未到场记录不会增加，系统在两台机台之间的安排同时取消。其余登记按所选方式处理。"
    const val CLOSING_GRACE_END_ROUND_NOTICE =
        "闭店收尾期间，只能移除本轮玩家的登记并开始下一轮。"

    /**
     * The line every confirmation adds (plan 七). Every operation here sends the affected players a
     * notice that names the operator (PlayerNotices), so the line says so (copy consistency 2026-12-21).
     */
    fun operatorNote(name: String) = affectedOperatorNote(name)

    /** The line of a removal's confirmation. */
    fun removalOperatorNote(name: String, group: Boolean) =
        "操作日志和${if (group) "这组玩家" else "这名玩家"}收到的通知会写明由“$name”操作。"

    /** The line of 推进至此位置 and 撤回至等待顺序. */
    fun affectedOperatorNote(name: String) = "操作日志和受影响的玩家收到的通知会写明由“$name”操作。"

    /** The reminder on removing other players' registrations (maintainer, 2026-12-13/14). */
    fun removalReminder(group: Boolean) =
        "除非已确认${if (group) "这组玩家" else "这名玩家"}不会回来，或现场有明确要求，否则不应移除他人的登记。"

    /** The line beside the 未到场 button on a removal, when the button can be used. */
    fun removalNoShowExplanation(group: Boolean) = if (group) {
        "应记录这组玩家未到场，并选择如何处理这组登记。"
    } else {
        "应记录这名玩家未到场，并选择如何处理这份登记。"
    }

    internal fun noShowMoveToTailFits(players: String, repeated: Boolean) =
        if (repeated) "${players}会回来，但需要一些时间。" else "${players}会稍晚回来，或无法确认是否回来。"

    internal fun noShowRemoveFits(players: String, broad: Boolean) =
        if (broad) "${players}不会回来，或无法确认是否回来。" else "已确认${players}不会回来。"

    /** “小林”, or “Rin”和“Mika”. */
    fun quotedNames(registrations: List<QueueRegistration>) = registrations.joinToString("和") { "“${it.displayId}”" }

    /** 游玩位置 A. */
    fun playingPositionName(machine: QueueMachine) = "游玩位置 ${machine.id}"

    /**
     * The confirmation of 推进至此位置, in the terminal's words without its count of positions
     * (copy consistency 2026-12-21). [position] is 所选位置, or the position's name and a space.
     */
    fun advanceConfirmationText(position: String, names: String, playingPosition: String) =
        "请确认现场已轮到${position}中的${names}游玩。确认后，系统将从本轮开始，按轮换规则补记游玩轮次；" +
            "每补记一轮，该轮玩家的登记会回到队尾。暂缓一次、轮空一次、暂时离开和尚未签到的登记按各自规则处理，" +
            "不记为已经游玩。补记完成后，${names}的登记将进入${playingPosition}。"

    /** The names of what an outcome did, as the terminal's banner titles them. */
    fun successTitle(action: String, startsNext: Boolean = false): String = when (action) {
        PlayerQueueActions.FINISH_ROUND -> if (startsNext) "本轮已结束，下一轮已开始" else "本轮已结束"
        PlayerQueueActions.END_ROUND_ONLY -> "本轮已结束"
        PlayerQueueActions.REMOVE_CURRENT_ROUND_AND_START_NEXT -> "本轮登记已移除"
        // The selected resolution need not apply to a registration returned to its original machine.
        PlayerQueueActions.MARK_NO_SHOW -> "已记录未到场"
        PlayerQueueActions.REMOVE_REGISTRATIONS -> "登记已移除"
        PlayerQueueActions.ADVANCE_TO_WAITING_POSITION -> "游玩轮次已补记"
        PlayerQueueActions.RETURN_PLAYING_TO_WAITING_FRONT -> "登记已撤回至等待顺序"
        PlayerQueueActions.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND -> "登记已补入至游玩位置"
        PlayerQueueActions.ENTER_PLAYING_POSITION -> "登记已进入游玩位置"
        else -> "操作已完成"
    }
}

/** What the account's queue says of these operations (`queue.player_queue_actions`, contract 五). */
data class PlayerQueueAccess(
    val allowed: Boolean,
    /** BLOCKED, TERMINAL_OFFLINE, ON_SITE_CONFIRMATION_REQUIRED, …; null when allowed. */
    val reason: String?,
    val reasonText: String,
    val operatorName: String,
    /** The player's own registration. */
    val registrationId: String?,
    /**
     * The actions the terminal carries out for players (`operations`, 1.4.1): 补入至游玩位置 is
     * offered only where it lists MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND; empty where the
     * server leaves the field out (before 1.4.1).
     */
    val operations: List<String> = emptyList()
)

/** Why nothing can be sent now (plan 2.4, P10): with 扫码 ([scan]), or a reason alone. */
data class PlayerQueueGate(val scan: Boolean, val title: String?, val text: String)

/**
 * The flags of a registration that the queue page does not keep, read from the public snapshot as
 * the terminal uploaded it; older terminals leave them out ([nextGroup] then null).
 */
data class RegistrationExtras(
    val nextGroup: Boolean? = null,
    val deferOneRoundUsed: Boolean = false,
    val onlineRegistrationNotPlayed: Boolean = false
)

/**
 * 结束本轮 of the playing position, or of the waiting position that enters next (位置 A1, the
 * terminal's showsRoundEndShortcut; 1.4.1): whether it can be used, and why not where that part
 * alone is in the way; [removeCurrent]: its step offers 移除本轮玩家的登记并开始下一轮 (not over the
 * player's own registration in the playing position); [description]: the terminal's sentence under
 * the button on 位置 A1, empty on the playing position.
 */
data class EndRoundPart(
    val enabled: Boolean,
    val reason: String = "",
    val removeCurrent: Boolean = true,
    val description: String = ""
)

data class RemovePart(val title: String, val enabled: Boolean, val reason: String)

data class CorrectionPart(
    val action: String,
    val title: String,
    val description: String,
    val enabled: Boolean,
    /**
     * Done on the terminal only: a grey title whose sentence says so, without a button
     * (maintainer 2026-12-22). No gate holds it back and no scan opens it.
     */
    val onlyOnTerminal: Boolean = false,
    /** A second route shown after the main button, without adding a remote action. */
    val secondaryDescription: String? = null
)

data class NoShowPart(val title: String, val description: String, val enabled: Boolean)

/**
 * What another player's registration offers (1.4.1, the terminal's registration menu): [remove]
 * 移除登记; [correction] 撤回至等待顺序 on the playing position or 补入至游玩位置 on the group that
 * enters next; [noShow] 这名玩家未到场, null for a pending online registration.
 */
data class RegistrationActions(
    val gate: PlayerQueueGate?,
    val remove: RemovePart,
    val correction: CorrectionPart?,
    val noShow: NoShowPart?
)

/** What the player's own registration offers beside its own operations (PlayerQueueActions.ownActions). */
data class OwnRegistrationActions(
    val gate: PlayerQueueGate?,
    val endRound: EndRoundPart?,
    val correction: CorrectionPart?
)

/**
 * 结束本轮 in place of a machine's 新登记预计等待 while the player queues here (1.4.1, as the
 * management app's QueueRoundButton): the rules of the playing position's 结束本轮; [reason] is
 * empty under [gate], whose text then says why.
 */
data class MachineRoundButton(val enabled: Boolean, val reason: String, val gate: PlayerQueueGate?)

/** What the position sheet offers (P2–P4, P10). */
data class PositionActions(
    val gate: PlayerQueueGate?,
    val group: Boolean,
    /** The player's own registration is among them. */
    val own: Boolean,
    /** Only on the playing position. */
    val endRound: EndRoundPart?,
    val remove: RemovePart,
    val correction: CorrectionPart?,
    val noShow: NoShowPart?
)

data class NoShowCard(
    val resolution: String,
    val title: String,
    val summary: String,
    val facts: List<Pair<String, String>>,
    val reason: String,
    val destructive: Boolean
)

/** The no-show cards (P7). */
data class NoShowChoices(
    val group: Boolean,
    val title: String,
    val playingNotice: String,
    val intro: String,
    val pairedNotice: String,
    val cards: List<NoShowCard>
)

data class NoShowConfirmation(val title: String, val confirm: String, val text: String, val remove: Boolean)

data class EndRoundTexts(val main: String, val remove: String, val endOnly: String)

/** What the scan of 在现场扫码后可以操作 came to (1.4.1): [ok] the green banner, otherwise why not. */
data class OnSiteConfirmationResult(val ok: Boolean, val title: String, val text: String)

object PlayerQueueActions {
    const val FINISH_ROUND = "FINISH_ROUND"
    const val REMOVE_CURRENT_ROUND_AND_START_NEXT = "REMOVE_CURRENT_ROUND_AND_START_NEXT"
    const val END_ROUND_ONLY = "END_ROUND_ONLY"
    const val MARK_NO_SHOW = "MARK_NO_SHOW"
    const val REMOVE_REGISTRATIONS = "REMOVE_REGISTRATIONS"
    const val ADVANCE_TO_WAITING_POSITION = "ADVANCE_TO_WAITING_POSITION"
    const val RETURN_PLAYING_TO_WAITING_FRONT = "RETURN_PLAYING_TO_WAITING_FRONT"
    /** 补入至游玩位置 (1.4.1): only where [PlayerQueueAccess.operations] lists it. */
    const val MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND = "MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND"
    /** Adjust a waiting registration's order on the terminal. */
    const val ADJUST_WAITING_ORDER = "ADJUST_WAITING_ORDER"

    /**
     * 进入游玩位置 (maintainer 2026-12-27): only where [PlayerQueueAccess.operations] lists it. Where
     * it does, a no-show from the playing position leaves it empty, as on the terminal; elsewhere
     * the next round still starts by itself, since the phone could not start it.
     */
    const val ENTER_PLAYING_POSITION = "ENTER_PLAYING_POSITION"

    /** The ways of settling a no-show, as the terminal takes them. */
    const val NO_SHOW_DEFER = "DEFER_ONE_ROUND"
    const val NO_SHOW_DEFER_GROUP = "DEFER_GROUP_ONE_ROUND"
    const val NO_SHOW_MOVE_TO_TAIL = "MOVE_TO_TAIL"
    const val NO_SHOW_REMOVE = "REMOVE"

    /** The three ways of ending a round and 进入游玩位置 name no registration (contract 六). */
    private val ROUND_ACTIONS = setOf(FINISH_ROUND, REMOVE_CURRENT_ROUND_AND_START_NEXT, END_ROUND_ONLY, ENTER_PLAYING_POSITION)

    /** The internal 3 minutes of plan 4.3, never shown. */
    private const val ROUND_JUST_STARTED_MILLIS = 180_000L
    /** 推进至此位置 after a round of more than 20 minutes, as the terminal (canAdvanceToPlaying). */
    private const val ADVANCE_AFTER_MINUTES = 20L

    /** `queue.player_queue_actions` of GET /api/player-account/queue, or null when none is offered. */
    fun readAccess(queue: JSONObject?): PlayerQueueAccess? {
        val source = queue?.obj("player_queue_actions") ?: return null
        if (source.value("available") != true) return null
        val allowed = source.value("allowed") == true
        return PlayerQueueAccess(
            allowed = allowed,
            reason = if (allowed) null else source.string("reason")?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } ?: "UNAVAILABLE",
            reasonText = source.string("reason_text")?.trim().orEmpty(),
            operatorName = source.string("operator_name")?.trim().orEmpty(),
            registrationId = source.string("registration_id"),
            operations = (source.value("operations") as? JSONArray)?.let { array ->
                (0 until array.length()).mapNotNull { (array.opt(it) as? String)?.trim()?.uppercase()?.takeIf(String::isNotEmpty) }
            }.orEmpty()
        )
    }

    /** Why nothing can be sent now; null when the operations can be used. */
    fun accessGate(access: PlayerQueueAccess?, terminalOnline: Boolean = true, busy: Boolean = false): PlayerQueueGate? {
        if (access == null) return null
        return when {
            access.reason == "BLOCKED" -> PlayerQueueGate(false, null, PlayerQueueCopy.BLOCKED_TEXT)
            access.reason == "TERMINAL_OFFLINE" || !terminalOnline -> PlayerQueueGate(false, null, PlayerQueueCopy.TERMINAL_OFFLINE_TEXT)
            access.reason == "ON_SITE_CONFIRMATION_REQUIRED" ->
                PlayerQueueGate(true, PlayerQueueCopy.ON_SITE_CONFIRMATION_TITLE, PlayerQueueCopy.ON_SITE_CONFIRMATION_TEXT)
            !access.allowed -> PlayerQueueGate(false, null, access.reasonText.ifEmpty { PlayerQueueCopy.UNAVAILABLE_TEXT })
            busy -> PlayerQueueGate(false, null, PlayerQueueCopy.SUBMITTED_NOTICE)
            else -> null
        }
    }

    /** The registrations' extra flags by registration_id, from a raw public snapshot. */
    fun collectRegistrationExtras(data: JSONObject?): Map<String, RegistrationExtras> {
        val extras = LinkedHashMap<String, RegistrationExtras>()
        val sources = data?.value("machines")
        val machines: List<JSONObject> = when (sources) {
            is JSONArray -> (0 until sources.length()).mapNotNull { sources.opt(it) as? JSONObject }
            is JSONObject -> sources.keys().asSequence().mapNotNull { sources.opt(it) as? JSONObject }.toList()
            else -> emptyList()
        }
        fun add(registration: Any?) {
            val source = registration as? JSONObject ?: return
            val id = (source.value("registration_id") ?: source.value("registrationId")) as? String
            if (id.isNullOrEmpty()) return
            extras[id] = RegistrationExtras(
                nextGroup = if (source.has("next_group")) source.value("next_group") == true else null,
                deferOneRoundUsed = source.value("defer_one_round_used") == true,
                onlineRegistrationNotPlayed = source.value("online_registration_not_played") == true
            )
        }
        fun addAll(array: Any?) {
            val list = array as? JSONArray ?: return
            for (index in 0 until list.length()) add(list.opt(index))
        }
        for (machine in machines) {
            val playing = machine.value("playing")
            if (playing is JSONArray) addAll(playing) else addAll((playing as? JSONObject)?.value("registrations"))
            val waiting = (machine.value("waiting_positions") ?: machine.value("waitingPositions")) as? JSONArray ?: continue
            for (index in 0 until waiting.length()) {
                val position = waiting.opt(index)
                if (position is JSONArray) addAll(position) else addAll((position as? JSONObject)?.value("registrations"))
            }
        }
        return extras
    }

    private fun extraOf(extras: Map<String, RegistrationExtras>, registration: QueueRegistration) =
        registration.registrationId?.let(extras::get) ?: RegistrationExtras()

    /** The machine's own waiting positions, as the terminal holds them (not the order shown with previews). */
    fun ownWaitingPositions(machine: QueueMachine): List<QueuePosition> = machine.ownWaitingPositions ?: machine.waitingPositions

    private fun waitingRegistrationCount(machine: QueueMachine): Int = ownWaitingPositions(machine).sumOf { it.registrations.size }

    private fun orderAdjustmentPart(machine: QueueMachine): CorrectionPart {
        val part = onlyOnTerminalPart(machine, ADJUST_WAITING_ORDER)
        return if (machine.operational && waitingRegistrationCount(machine) < 2) {
            part.copy(description = PlayerQueueCopy.NO_ORDER_ADJUSTMENT_DESCRIPTION)
        } else {
            part
        }
    }

    private fun postponed(registration: QueueRegistration) =
        registration.temporarilyAway || registration.skipsOneTurn || registration.deferredOnce

    private fun canEnterPlaying(registration: QueueRegistration) =
        !registration.onlineRegistrationPendingCheckIn && !postponed(registration)

    /**
     * Who enters the playing position next, in waiting order: the terminal's own group where the
     * snapshot names it (next_group), less pending online registrations; otherwise the first
     * waiting position whose registrations can all enter.
     */
    fun nextWaitingGroup(machine: QueueMachine, extras: Map<String, RegistrationExtras>): List<QueueRegistration> {
        val positions = ownWaitingPositions(machine)
        val waiting = positions.flatMap { it.registrations }
        if (waiting.any { extraOf(extras, it).nextGroup != null }) {
            return waiting.filter { extraOf(extras, it).nextGroup == true && canEnterPlaying(it) }
        }
        return firstEnterableWaitingPosition(machine)
    }

    /**
     * The machine's own first waiting position whose registrations can all enter: who enters next
     * without the other machine of a pair (the terminal's queue.nextWaitingGroup()).
     */
    private fun firstEnterableWaitingPosition(machine: QueueMachine): List<QueueRegistration> =
        ownWaitingPositions(machine)
            .firstOrNull { position -> position.registrations.isNotEmpty() && position.registrations.all(::canEnterPlaying) }
            ?.registrations.orEmpty()

    private fun canMarkNoShow(machine: QueueMachine, registration: QueueRegistration, extras: Map<String, RegistrationExtras>): Boolean {
        if (!canEnterPlaying(registration)) return false
        if (machine.playing.any { it.registrationId == registration.registrationId }) return true
        return nextWaitingGroup(machine, extras).any { it.registrationId == registration.registrationId }
    }

    private fun noShowStateReason(registrations: List<QueueRegistration>): String {
        val subject = if (registrations.size > 1) "这组登记" else "这份登记"
        val away = registrations.any { it.temporarilyAway }
        val deferred = registrations.any { it.deferredOnce }
        val skips = registrations.any { it.skipsOneTurn }
        return when {
            registrations.any { it.onlineRegistrationPendingCheckIn } -> "${if (registrations.size > 1) subject else "这份线上登记"}尚未完成现场签到，不会进入游玩位置，不能记录为未到场。"
            listOf(away, deferred, skips).count { it } > 1 -> "这组登记中有暂缓一次、轮空一次或暂时离开的登记，本次不会进入游玩位置，不能记录为未到场。"
            away -> "${subject}处于暂时离开状态，本次不会进入游玩位置，不能记录为未到场。"
            skips -> "${subject}将轮空一次，本次会移至队尾，不能记录为未到场。"
            deferred -> "${subject}将暂缓一次，本次机会会被跳过，不能记录为未到场。"
            else -> ""
        }
    }

    /** Why the 未到场 button for [registrations] cannot be used, or empty when it can (the terminal's noShowUnavailableReason). */
    fun noShowReason(machine: QueueMachine, registrations: List<QueueRegistration>, extras: Map<String, RegistrationExtras>): String {
        if (!machine.operational) return PlayerQueueCopy.QUEUE_MACHINE_STOPPED_REASON
        noShowStateReason(registrations).takeIf { it.isNotEmpty() }?.let { return it }
        if (registrations.isNotEmpty() && registrations.all { canMarkNoShow(machine, it, extras) }) return ""
        return if (registrations.size > 1) {
            "现在还未轮到这个位置中的玩家游玩，不能记录为未到场。"
        } else {
            "现在还未轮到这名玩家游玩，不能记录为未到场。"
        }
    }

    private fun playedMinutes(machine: QueueMachine, nowMillis: Long): Long? {
        if (machine.playing.isEmpty()) return null
        val started = machine.playingStartedAt ?: return null
        return ((nowMillis - started) / 60_000L).coerceAtLeast(0L)
    }

    /** Whether the round began less than the internal 3 minutes ago (plan 4.3); false while its start is not known. */
    fun roundJustStarted(machine: QueueMachine, nowMillis: Long): Boolean {
        val started = machine.playingStartedAt ?: return false
        return machine.playing.isNotEmpty() && nowMillis - started < ROUND_JUST_STARTED_MILLIS
    }

    /** The machine's own waiting position holding exactly [registrations], or null. */
    fun ownPositionOf(machine: QueueMachine, registrations: List<QueueRegistration>): QueuePosition? {
        val ids = registrations.map { it.registrationId }
        if (ids.isEmpty() || ids.any { it.isNullOrEmpty() }) return null
        return ownWaitingPositions(machine).firstOrNull { position -> position.registrations.map { it.registrationId } == ids }
    }

    /** 推进至此位置 is offered (the terminal's canAdvanceToPlaying). */
    private fun canAdvanceTo(
        machine: QueueMachine,
        position: QueuePosition?,
        registrations: List<QueueRegistration>,
        extras: Map<String, RegistrationExtras>,
        nowMillis: Long
    ): Boolean {
        if (position == null || registrations.isEmpty() || machine.capacity != 2) return false
        val played = playedMinutes(machine, nowMillis) ?: return false
        val next = nextWaitingGroup(machine, extras).map { it.registrationId }.toSet()
        val ids = registrations.map { it.registrationId }.toSet()
        return played > ADVANCE_AFTER_MINUTES &&
            ownWaitingPositions(machine).firstOrNull() != position &&
            ids != next &&
            registrations.all(::canEnterPlaying)
    }

    /** The player's own registration plays on [machine]. */
    private fun ownPlaying(access: PlayerQueueAccess, machine: QueueMachine): Boolean =
        !access.registrationId.isNullOrEmpty() && machine.playing.any { it.registrationId == access.registrationId }

    /** [registrations] are exactly those who enter the playing position next (the terminal's nextGroupKeys). */
    private fun isNextGroup(machine: QueueMachine, registrations: List<QueueRegistration>, extras: Map<String, RegistrationExtras>): Boolean {
        val next = nextWaitingGroup(machine, extras).map { it.registrationId }
        return next.isNotEmpty() && next.none { it.isNullOrEmpty() } && next.toSet() == registrations.map { it.registrationId }.toSet()
    }

    /**
     * 结束本轮 of [machine]'s playing position, wherever it is offered (the position, 位置 A1, the
     * machine's heading): grey on a stopped machine, while the round has just started, and during
     * closing grace over the player's own playing registration, which only 退出排队 removes.
     */
    private fun endRoundPart(access: PlayerQueueAccess, machine: QueueMachine, nowMillis: Long, open: Boolean, closingGrace: Boolean): EndRoundPart {
        val own = ownPlaying(access, machine)
        val reason = when {
            !machine.operational -> PlayerQueueCopy.QUEUE_MACHINE_STOPPED_REASON
            closingGrace && own -> PlayerQueueCopy.OWN_REMOVAL_TEXT
            roundJustStarted(machine, nowMillis) -> PlayerQueueCopy.ROUND_JUST_STARTED_TEXT
            else -> ""
        }
        return EndRoundPart(enabled = open && reason.isEmpty(), reason = if (open) reason else "", removeCurrent = !own)
    }

    /** 补入至游玩位置 is offered for [registration] (the terminal's canMoveIntoPlaying, as section 四 of the 1.4.1 spec words it). */
    private fun canMoveIntoPlaying(machine: QueueMachine, registration: QueueRegistration, extras: Map<String, RegistrationExtras>): Boolean =
        machine.capacity == 2 &&
            machine.playing.size == 1 &&
            canEnterPlaying(registration) &&
            // Next both by the machine's own order and by the pair's: the terminal refuses it
            // otherwise, as when the registration ahead is to go to the other machine (review 2026-12-16).
            nextWaitingGroup(machine, extras).any { it.registrationId == registration.registrationId } &&
            firstEnterableWaitingPosition(machine).any { it.registrationId == registration.registrationId }

    /**
     * What the position sheet offers (P2–P4, P10), or null when nothing is shown: no access, or a
     * waiting position that does not match one of the machine's own. Under a gate everything is
     * grey and the descriptions stay as they are (P10).
     *
     * The player's own registration (access.registrationId) is never removed or recorded as absent
     * here: 退出排队 removes it. So on the playing position that holds it, the end-round step does
     * not offer 移除本轮玩家的登记并开始下一轮 (endRound.removeCurrent false), and during closing
     * grace ([closingGrace]), where that removal is the only way to end the round, 结束本轮 is grey.
     */
    fun positionActions(
        access: PlayerQueueAccess?,
        machine: QueueMachine?,
        registrations: List<QueueRegistration>,
        isPlaying: Boolean,
        extras: Map<String, RegistrationExtras>,
        nowMillis: Long,
        terminalOnline: Boolean,
        busy: Boolean,
        closingGrace: Boolean = false
    ): PositionActions? {
        if (access == null || machine == null || registrations.isEmpty()) return null
        val ownPosition = if (isPlaying) null else ownPositionOf(machine, registrations)
        if (!isPlaying && ownPosition == null) return null
        val gate = accessGate(access, terminalOnline, busy)
        val open = gate == null
        val group = registrations.size > 1
        val stopped = !machine.operational
        val own = !access.registrationId.isNullOrEmpty() && registrations.any { it.registrationId == access.registrationId }

        // 位置 A1 too, when it is the group that enters next and someone plays (1.4.1): the same
        // part, with the terminal's sentence; its rules look at the playing position.
        val endRound = when {
            isPlaying -> endRoundPart(access, machine, nowMillis, open, closingGrace)
            isNextGroup(machine, registrations, extras) && machine.playing.isNotEmpty() ->
                endRoundPart(access, machine, nowMillis, open, closingGrace).copy(
                    description = "结束${PlayerQueueCopy.playingPositionName(machine)} 中的本轮游玩，并选择本轮玩家的登记与下一轮的处理方式。" +
                        "这个位置中的登记不属于本轮玩家。"
                )
            else -> null
        }

        val remove = RemovePart(
            title = if (group) "移除这组登记" else "移除登记",
            enabled = open && !own,
            reason = if (open && own) PlayerQueueCopy.OWN_REMOVAL_TEXT else ""
        )

        var correction = when {
            isPlaying -> CorrectionPart(
                action = RETURN_PLAYING_TO_WAITING_FRONT,
                title = "撤回至等待顺序",
                description = if (group) {
                    "将整组按原顺序撤回等待顺序，${PlayerQueueCopy.playingPositionName(machine)} 会保持空缺。"
                } else {
                    "将这份登记撤回等待顺序，${PlayerQueueCopy.playingPositionName(machine)} 会保持空缺。"
                },
                enabled = open && !stopped
            )
            canAdvanceTo(machine, ownPosition, registrations, extras, nowMillis) -> if (own) {
                onlyOnTerminalPart(machine, ADVANCE_TO_WAITING_POSITION)
            } else {
                CorrectionPart(
                    action = ADVANCE_TO_WAITING_POSITION,
                    title = "推进至此位置",
                    description = "如果现场已轮到这个位置的玩家游玩，但屏幕上仍显示之前的轮次，可补记已完成的游玩轮次，将这个位置中的登记移入游玩位置。",
                    enabled = open && !stopped
                )
            }
            else -> null
        }
        val hasAdjustableWaitingPositions = !isPlaying && ownPosition != null && ownWaitingPositions(machine).size >= 2
        if (hasAdjustableWaitingPositions) {
            val terminalOrderDescription = "只能在现场终端上拖动等待位置的标题，即可交换它们的先后。"
            correction = correction?.copy(secondaryDescription = terminalOrderDescription)
                ?: CorrectionPart(
                    action = ADJUST_WAITING_ORDER,
                    title = "调整等待顺序",
                    description = terminalOrderDescription,
                    enabled = false,
                    onlyOnTerminal = true
                )
        }
        // The reason of this part alone replaces its description, as the no-show panel's does (P3, P4).
        if (correction != null && open && stopped) correction = correction.copy(description = PlayerQueueCopy.QUEUE_MACHINE_STOPPED_REASON)

        val noShow = if (registrations.none { it.onlineRegistrationPendingCheckIn }) {
            // A stopped machine says so first, as the correction's reason does.
            val reason = if (own && !stopped) PlayerQueueCopy.OWN_NO_SHOW_TEXT else noShowReason(machine, registrations, extras)
            NoShowPart(
                title = if (group) "这组玩家未到场" else "这名玩家未到场",
                description = if (open && reason.isNotEmpty()) {
                    reason
                } else if (group) {
                    "由现场其他玩家报告这组玩家未到场。"
                } else {
                    "由现场其他玩家报告这名玩家未到场。"
                },
                enabled = open && reason.isEmpty()
            )
        } else {
            null
        }

        return PositionActions(gate, group, own, endRound, remove, correction, noShow)
    }

    /**
     * Whom 这名玩家未到场 of [registration] reports: the registration with its fixed partner, as the
     * terminal reports a fixed pair together (review 2026-12-16; it used to name one of the two).
     */
    fun noShowRegistrationsOf(machine: QueueMachine, registration: QueueRegistration): List<QueueRegistration> {
        val pairId = registration.fixedPairId ?: return listOf(registration)
        val held = machine.playing + ownWaitingPositions(machine).flatMap { it.registrations }
        val partner = held.firstOrNull { it.registrationId != registration.registrationId && it.fixedPairId == pairId }
        return if (partner != null) listOf(registration, partner) else listOf(registration)
    }

    /**
     * What another player's [registration] offers (1.4.1, the terminal's registration menu), or
     * null: no access, the player's own registration (its operations are the player's own), or a
     * registration that is not [machine]'s own (a preview of the other machine of a pair). Under a
     * gate everything is grey and the descriptions stay as they are, as on a position.
     * [nowMillis] and [closingGrace] are taken as positionActions takes them; nothing of a single
     * registration depends on them yet.
     */
    @Suppress("UNUSED_PARAMETER")
    fun registrationActions(
        access: PlayerQueueAccess?,
        machine: QueueMachine?,
        registration: QueueRegistration?,
        isPlaying: Boolean,
        extras: Map<String, RegistrationExtras>,
        nowMillis: Long,
        terminalOnline: Boolean,
        busy: Boolean,
        closingGrace: Boolean = false
    ): RegistrationActions? {
        if (access == null || machine == null || registration == null) return null
        val id = registration.registrationId
        if (id.isNullOrEmpty() || id == access.registrationId) return null
        val held = if (isPlaying) machine.playing else ownWaitingPositions(machine).flatMap { it.registrations }
        if (held.none { it.registrationId == id }) return null
        val gate = accessGate(access, terminalOnline, busy)
        val open = gate == null
        val stopped = !machine.operational
        val playingName = PlayerQueueCopy.playingPositionName(machine)

        val remove = RemovePart(title = "移除登记", enabled = open, reason = "")

        var correction = when {
            isPlaying -> CorrectionPart(
                action = RETURN_PLAYING_TO_WAITING_FRONT,
                title = "撤回至等待顺序",
                description = withdrawRegistrationText(machine, registration),
                enabled = open && !stopped
            )
            MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND in access.operations && canMoveIntoPlaying(machine, registration, extras) -> CorrectionPart(
                action = MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND,
                title = "补入至游玩位置",
                description = "如果现场已有两名玩家共同游玩，但屏幕上的$playingName 中只有一份登记，可将这份登记补入其中。",
                enabled = open && !stopped,
                secondaryDescription = "或者在现场终端上调整这份登记在等待顺序中的先后。".takeIf {
                    waitingRegistrationCount(machine) >= 2
                }
            )
            !registration.onlineRegistrationPendingCheckIn -> orderAdjustmentPart(machine)
            else -> null
        }
        if (correction != null && open && stopped) correction = correction.copy(description = PlayerQueueCopy.QUEUE_MACHINE_STOPPED_REASON)

        val noShow = if (!registration.onlineRegistrationPendingCheckIn) {
            val reported = noShowRegistrationsOf(machine, registration)
            val own = reported.any { it.registrationId == access.registrationId }
            val reason = if (own && !stopped) PlayerQueueCopy.OWN_NO_SHOW_TEXT else noShowReason(machine, reported, extras)
            // A fixed pair is reported together (noShowRegistrationsOf), so it is named as a group.
            val group = reported.size > 1
            NoShowPart(
                title = if (group) "这组玩家未到场" else "这名玩家未到场",
                description = if (open && reason.isNotEmpty()) {
                    reason
                } else if (group) {
                    "由现场其他玩家报告这组玩家未到场。"
                } else {
                    "由现场其他玩家报告这名玩家未到场。"
                },
                enabled = open && reason.isEmpty()
            )
        } else {
            null
        }

        return RegistrationActions(gate, remove, correction, noShow)
    }

    /**
     * What the player's own [registration] offers beside its own operations (maintainer
     * 2026-12-22: what the terminal's menu offers, except what concerns players who are not
     * there), or null where there is nothing. 结束本轮 while it plays, and while its position enters
     * next. The correction is 撤回至等待顺序 of this registration alone while it plays; while it
     * waits, 补入至游玩位置 or 推进至此位置 where the terminal offers them, which say that they are
     * done on the terminal only. The gate is left out where nothing waits for it.
     */
    fun ownActions(
        access: PlayerQueueAccess?,
        machine: QueueMachine?,
        registration: QueueRegistration?,
        isPlaying: Boolean,
        extras: Map<String, RegistrationExtras>,
        nowMillis: Long,
        terminalOnline: Boolean,
        busy: Boolean,
        closingGrace: Boolean = false
    ): OwnRegistrationActions? {
        if (access == null || machine == null || registration == null || registration.onlineRegistrationPendingCheckIn) return null
        val id = registration.registrationId
        if (id.isNullOrEmpty() || id != access.registrationId) return null
        val place = if (isPlaying) {
            machine.playing
        } else {
            ownWaitingPositions(machine).firstOrNull { position -> position.registrations.any { it.registrationId == id } }?.registrations.orEmpty()
        }
        if (place.none { it.registrationId == id }) return null
        val view = positionActions(access, machine, place, isPlaying, extras, nowMillis, terminalOnline, busy, closingGrace) ?: return null
        val correction = when {
            isPlaying -> view.correction?.copy(
                description = if (view.gate == null && !machine.operational) {
                    PlayerQueueCopy.QUEUE_MACHINE_STOPPED_REASON
                } else {
                    withdrawRegistrationText(machine, registration)
                }
            )
            canMoveIntoPlaying(machine, registration, extras) -> onlyOnTerminalPart(machine, MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND).copy(
                secondaryDescription = "或者在现场终端上调整这份登记在等待顺序中的先后。".takeIf {
                    waitingRegistrationCount(machine) >= 2
                }
            )
            else -> view.correction ?: orderAdjustmentPart(machine)
        }
        if (view.endRound == null && correction == null) return null
        return OwnRegistrationActions(
            gate = if (view.endRound != null || correction?.onlyOnTerminal != true) view.gate else null,
            endRound = view.endRound,
            correction = correction
        )
    }

    /**
     * 补入至游玩位置 or 推进至此位置 of the player's own registration, done on the terminal only: with
     * 推进 a player could pass everybody ahead from a phone. It keeps its title, in grey, and says so
     * without a button (maintainer 2026-12-22: “保留灰色标题，点开之后里面没有按钮，显示只能去终端操作”);
     * left out, it would look as if it did not apply now. No scan on site opens it.
     */
    private fun onlyOnTerminalPart(machine: QueueMachine, action: String): CorrectionPart {
        val label = PlayerQueueCopy.playingPositionName(machine)
        val moves = action == MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND
        val adjusts = action == ADJUST_WAITING_ORDER
        return CorrectionPart(
            action = action,
            title = when {
                moves -> "补入至游玩位置"
                adjusts -> "调整等待顺序"
                else -> "推进至此位置"
            },
            description = when {
                !machine.operational -> PlayerQueueCopy.QUEUE_MACHINE_STOPPED_REASON
                moves -> "只能在现场终端上使用“补入至游玩位置”，将这份登记补入至$label，与${PlayerQueueCopy.quotedNames(machine.playing)}共同游玩。"
                adjusts -> "只能在现场终端上调整这份登记在等待顺序中的先后。"
                else -> "只能在现场终端上使用“推进至此位置”，将这个位置中的登记移入$label，补记之前已完成的游玩轮次。"
            },
            enabled = false,
            onlyOnTerminal = true
        )
    }

    /** What 撤回至等待顺序 does to [registration] alone of the playing position (the terminal's sentences). */
    fun withdrawRegistrationText(machine: QueueMachine, registration: QueueRegistration): String {
        val playingName = PlayerQueueCopy.playingPositionName(machine)
        return when {
            machine.playing.size < 2 -> "将这份登记撤回等待顺序，$playingName 会保持空缺。"
            registration.fixedPair -> "只撤回这份登记；确认后会解除固定组合，另一份登记继续留在$playingName。"
            else -> "只撤回这份登记；另一份登记会继续留在$playingName，双方游玩偏好保持不变。"
        }
    }

    /**
     * 结束本轮 in place of [machine]'s 新登记预计等待 (1.4.1): while the player queues at the venue
     * with these operations offered ([access] not null) and someone plays on [machine]; null shows
     * the estimate as before. Grey for the playing position's reasons.
     */
    fun machineRoundButton(
        access: PlayerQueueAccess?,
        machine: QueueMachine?,
        nowMillis: Long,
        terminalOnline: Boolean,
        busy: Boolean,
        closingGrace: Boolean = false
    ): MachineRoundButton? {
        if (access == null || machine == null || machine.playing.isEmpty()) return null
        val gate = accessGate(access, terminalOnline, busy)
        val part = endRoundPart(access, machine, nowMillis, gate == null, closingGrace)
        return MachineRoundButton(enabled = part.enabled, reason = part.reason, gate = gate)
    }

    /** The player can start a round from the phone: the terminal lists 进入游玩位置. */
    fun canStartRounds(access: PlayerQueueAccess?): Boolean = access != null && ENTER_PLAYING_POSITION in access.operations

    /**
     * 进入游玩位置 of [machine] where 结束本轮 stands while someone plays: nobody plays and a group
     * can enter. Null where it is not offered; grey for the reasons of 结束本轮.
     */
    fun enterPlayingButton(
        access: PlayerQueueAccess?,
        machine: QueueMachine?,
        extras: Map<String, RegistrationExtras>,
        terminalOnline: Boolean,
        busy: Boolean
    ): MachineRoundButton? {
        if (access == null || machine == null || !canStartRounds(access) || machine.playing.isNotEmpty()) return null
        if (nextWaitingGroup(machine, extras).isEmpty()) return null
        val gate = accessGate(access, terminalOnline, busy)
        val reason = if (machine.operational) "" else PlayerQueueCopy.QUEUE_MACHINE_STOPPED_REASON
        return MachineRoundButton(enabled = gate == null && reason.isEmpty(), reason = if (gate == null) reason else "", gate = gate)
    }

    /** The no-show cards (P7), word for word as the console's NoShowChoices. */
    fun noShowChoices(
        machine: QueueMachine,
        registrations: List<QueueRegistration>,
        playing: Boolean,
        extras: Map<String, RegistrationExtras>,
        allowDefer: Boolean
    ): NoShowChoices {
        val group = registrations.size > 1
        val removalOnly = registrations.any { extraOf(extras, it).onlineRegistrationNotPlayed }
        val machineRegistrations = machine.playing + ownWaitingPositions(machine).flatMap { it.registrations }
        fun partnerOf(registration: QueueRegistration): QueueRegistration? = registration.fixedPairId?.takeIf { it.isNotEmpty() }?.let { pairId ->
            machineRegistrations.firstOrNull { it.registrationId != registration.registrationId && it.fixedPairId == pairId }
        }
        val deferUsed = registrations.any { registration ->
            extraOf(extras, registration).deferOneRoundUsed || partnerOf(registration)?.let { extraOf(extras, it).deferOneRoundUsed } == true
        }
        val label = PlayerQueueCopy.playingPositionName(machine)
        val fixedPair = group && registrations.size == 2 && registrations.all { it.fixedPair }
        val occurrence = (if (registrations.size == 1) registrations[0].noShowCount else 0) + 1
        val anyPreviousNoShow = registrations.any { it.noShowCount > 0 }
        val baseIntro = when {
            group && removalOnly -> "组内有已完成签到、尚未游玩的线上登记。${PlayerQueueCopy.ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY}" +
                if (fixedPair) "需要保留另一份登记时，请先解除固定组合，再分别对两份登记记录未到场。" else "需要保留另一份登记时，请分别对两份登记记录未到场。"
            removalOnly -> "这份线上登记已完成签到，尚未游玩。${PlayerQueueCopy.ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY}"
            group && deferUsed -> "组内有登记已暂缓过一次，游玩一轮之后才能再次暂缓。请选择处理方式。"
            deferUsed -> "这份登记已暂缓过一次，游玩一轮之后才能再次暂缓。请选择处理方式。"
            group && !anyPreviousNoShow -> "以下操作会同时作用于组内全部登记。请选择处理方式。"
            group && !allowDefer -> "这组玩家中，至少一人已有未到场记录。系统规则不允许暂缓一次，请选择整组移至队尾或移除整组登记。"
            group -> "这组玩家中，至少一人已有未到场记录。确认仍会回来时可以暂缓一次或移至队尾，否则建议移除整组登记。"
            occurrence == 1 -> "请选择处理方式。"
            !allowDefer -> "系统规则不允许暂缓一次，请选择移至队尾或移除登记。"
            else -> "确认玩家仍会回来时可以暂缓一次或移至队尾，否则建议移除登记。"
        }
        // The title names the operation; the count opens the text (maintainer, 2026-12-22).
        val intro = if (group) baseIntro else "这是这名玩家第 $occurrence 次未到场。$baseIntro"
        val players = if (group) "这组玩家" else "玩家"
        val registrationWord = if (group) "这组登记" else "这份登记"
        val whole = if (group) "整组" else ""
        val deferReason = when {
            removalOnly -> PlayerQueueCopy.ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE
            deferUsed -> if (group) "组内有登记已暂缓过一次，游玩一轮之后才能再次暂缓。" else PlayerQueueCopy.DEFER_ONE_ROUND_USED_REASON
            !allowDefer -> "系统规则不允许暂缓一次。"
            else -> ""
        }
        return NoShowChoices(
            group = group,
            title = if (group) "记录这组玩家未到场" else "记录这名玩家未到场",
            playingNotice = when {
                !playing -> ""
                group -> "这组登记当前处于$label。如果游玩位置因此空出，系统会自动开始下一轮。"
                else -> "这份登记当前处于$label。如果游玩位置因此空出，系统会自动开始下一轮。"
            },
            intro = intro,
            pairedNotice = if (registrations.any { it.alsoQueuesAtPairedMachine }) PlayerQueueCopy.PAIRED_MACHINE_ARRIVAL_NO_SHOW_GENERAL_NOTICE else "",
            cards = listOf(
                NoShowCard(
                    resolution = if (group) NO_SHOW_DEFER_GROUP else NO_SHOW_DEFER,
                    title = if (group) "整组暂缓一次" else "暂缓一次",
                    summary = "${whole}跳过一次游玩机会",
                    facts = listOf(
                        "适用" to "${players}暂时不在现场，预计很快回来。",
                        "处理后" to if (playing) {
                            "${whole}离开$label 并回到队首，跳过本次机会。"
                        } else {
                            "${whole}跳过本次机会，${registrationWord}的等待顺序不变。"
                        },
                        "之后" to "跳过一次后自动解除。游玩一轮之前，${registrationWord}不能再次暂缓。"
                    ),
                    reason = deferReason,
                    destructive = false
                ),
                NoShowCard(
                    resolution = NO_SHOW_MOVE_TO_TAIL,
                    title = if (group) "整组移至队尾" else "移至队尾",
                    summary = "保留登记，${whole}移至队尾",
                    facts = listOf(
                        "适用" to PlayerQueueCopy.noShowMoveToTailFits(players, anyPreviousNoShow),
                        "处理后" to if (playing) "${whole}离开$label 并移至队尾。" else "${registrationWord}移至队尾。",
                        "之后" to "按正常轮换再次轮到，不需要再操作。"
                    ),
                    reason = if (removalOnly) PlayerQueueCopy.ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE else "",
                    destructive = false
                ),
                NoShowCard(
                    resolution = NO_SHOW_REMOVE,
                    title = if (group) "移除整组登记" else "移除登记",
                    summary = "${whole}从队列中移除",
                    facts = listOf(
                        "适用" to PlayerQueueCopy.noShowRemoveFits(players, anyPreviousNoShow || removalOnly),
                        "处理后" to "从队列中移除${registrationWord}。",
                        "之后" to "玩家如需继续游玩，须重新加入排队。"
                    ),
                    reason = "",
                    destructive = true
                )
            )
        )
    }

    /** 暂缓一次？ and the others of a no-show (the terminal's sentences). */
    fun noShowConfirmation(machine: QueueMachine, registrations: List<QueueRegistration>, playing: Boolean, resolution: String): NoShowConfirmation {
        val group = registrations.size > 1
        val subject = PlayerQueueCopy.quotedNames(registrations)
        val label = PlayerQueueCopy.playingPositionName(machine)
        val isDefer = resolution == NO_SHOW_DEFER || resolution == NO_SHOW_DEFER_GROUP
        val remove = resolution == NO_SHOW_REMOVE
        val actionLabel = when {
            isDefer -> if (group) "整组暂缓一次" else "暂缓一次"
            resolution == NO_SHOW_MOVE_TO_TAIL -> if (group) "整组移至队尾" else "移至队尾"
            else -> if (group) "移除这组登记" else "移除这份登记"
        }
        val outcome = when {
            playing && isDefer ->
                "${subject}的登记将离开$label，回到队首，未到场记录将增加一次。登记不会立即重新进入游玩位置，跳过这次游玩机会后会自动解除暂缓。"
            playing && resolution == NO_SHOW_MOVE_TO_TAIL ->
                "${subject}的登记将离开$label 并移至队尾，未到场记录将增加一次。如果游玩位置因此空出，系统会自动开始下一轮，刚移至队尾的登记本次不会重新进入游玩位置。"
            playing -> "${subject}的登记将从队列中移除，并记为未到场。如果游玩位置因此空出，系统会自动开始下一轮。"
            isDefer -> "${subject}的未到场记录将增加一次，登记的等待顺序不变。系统跳过这次游玩机会后会自动解除暂缓。"
            resolution == NO_SHOW_MOVE_TO_TAIL -> "${subject}的登记将移至队尾，未到场记录将增加一次。"
            else -> "${subject}的登记将从队列中移除，并记为未到场。"
        }
        // The general sentence about registrations moved here from the paired machine is added to
        // the outcome, not put in its place: the flag only says the player allowed such moves.
        val text = if (playing && registrations.any { it.alsoQueuesAtPairedMachine }) {
            outcome + PlayerQueueCopy.PAIRED_MACHINE_ARRIVAL_NO_SHOW_GENERAL_NOTICE
        } else {
            outcome
        }
        return NoShowConfirmation("$actionLabel？", if (remove) "确认移除" else "确认$actionLabel", text, remove)
    }

    /** The sentences of 结束本轮游玩 (P5). [nextName] names where the next group waits. */
    fun endRoundTexts(machine: QueueMachine, next: List<QueueRegistration>, nextName: String, closingGrace: Boolean): EndRoundTexts {
        val label = PlayerQueueCopy.playingPositionName(machine)
        val main = when {
            closingGrace -> "结束本轮后，本轮玩家的登记不会回到队尾。"
            // Nobody else can enter: this round's players go to the end and come straight back
            // (RoundPlanner.create), as the terminal says it (copy consistency 2026-12-21).
            next.isEmpty() -> (if (machine.waitingPositions.isNotEmpty()) "当前没有可以进入游玩位置的其他登记。" else "当前没有其他登记在等待。") +
                "如果结束本轮并开始下一轮，游玩位置中的登记将保持不变，系统将重新开始计时。如需空出游玩位置，请选择“仅结束本轮”。"
            else -> {
                val subject = if (nextName.isEmpty()) "下方的登记" else "$nextName 中的登记"
                "本轮玩家的登记会回到队尾。如果结束本轮并开始下一轮，${subject}将立即进入游玩位置。如需空出游玩位置，请选择“仅结束本轮”。"
            }
        }
        val remove = buildString {
            append("${PlayerQueueCopy.quotedNames(machine.playing)}的登记会从 ${machine.name} 队列中移除，不会回到队尾。")
            append(
                if (next.isNotEmpty()) "随后，${PlayerQueueCopy.quotedNames(next)}的登记将立即进入$label。"
                else "当前没有可以进入下一轮的登记，$label 将保持空缺。"
            )
            append("本轮玩家如需继续游玩，须重新加入排队。")
        }
        return EndRoundTexts(
            main = main,
            remove = remove,
            // A player cannot start the next round from a phone (no 进入游玩位置 among these operations).
            endOnly = "确认后，${machine.name} 本轮玩家的登记会回到队尾，$label 会保持空缺，需要在现场终端开始下一轮。"
        )
    }

    /** What a withdrawal adds where registrations of the position may be arranged between the two machines of a pair; empty otherwise. */
    fun withdrawPairedNotice(registrations: List<QueueRegistration>, pairedMachineName: String?): String {
        if (pairedMachineName.isNullOrEmpty()) return ""
        val affected = registrations.filter { it.alsoQueuesAtPairedMachine && !it.skipsPairedMachineThisRound }
        if (affected.isEmpty()) return ""
        val names = affected.take(3).joinToString("、") { "“${it.displayId}”" }
        val suffix = if (affected.size > 3) "等 ${affected.size} 份登记" else ""
        val subject = if (affected.size == 1) "这份登记" else "这些登记"
        return "$names${suffix}已允许系统在当前机台和 $pairedMachineName 之间安排登记。" +
            "撤回后，${subject}游玩一轮之前，不会被安排到另一机台。"
    }

    /**
     * The sentence of 撤回至等待顺序？: the position's, or for one registration of two playing (1.4.1)
     * what it does to that one alone.
     */
    fun withdrawConfirmationText(machine: QueueMachine, registrations: List<QueueRegistration>): String {
        // The terminal's sentences (ReturnPlayingToWaitingConfirmation and its one-registration
        // counterpart): the round is not recorded, and what the fixed pair and preferences become
        // (copy consistency 2026-12-21). A phone cannot reorder, so that half-sentence is left out.
        val label = PlayerQueueCopy.playingPositionName(machine)
        if (registrations.size == 1 && machine.playing.size > 1) {
            val registration = registrations[0]
            val remaining = machine.playing.first { it.registrationId != registration.registrationId }
            return if (registration.fixedPair) {
                "“${registration.displayId}”和“${remaining.displayId}”当前为固定组合。确认后，固定组合将解除，两份登记的本次游玩偏好都将改为“允许他人加入”。" +
                    "“${registration.displayId}”的登记将回到队首，“${remaining.displayId}”的登记仍在$label。"
            } else {
                "确认后，“${registration.displayId}”的登记将回到队首，“${remaining.displayId}”的登记仍在$label。两份登记的本次游玩偏好仍为“允许他人加入”。"
            }
        }
        return "如果这些登记对应的玩家均未参加本轮游玩，可撤回$label 中的全部登记。撤回后，这些登记将按原有顺序回到队首，系统不会记录本轮游玩。" +
            "$label 会保持空缺，系统不会自动开始下一轮。"
    }

    /**
     * The sentences of 补入至游玩位置？ for [registration], the terminal's (MoveIntoPlayingConfirmation):
     * whose preference changes, and the fixed pair it leaves (copy consistency 2026-12-21).
     */
    fun moveIntoPlayingText(machine: QueueMachine, registration: QueueRegistration): String = buildString {
        val label = PlayerQueueCopy.playingPositionName(machine)
        val current = machine.playing.filter { it.registrationId != registration.registrationId }
        append("确认后，“${registration.displayId}”的登记将进入$label")
        append(if (current.isEmpty()) "。" else "，与${PlayerQueueCopy.quotedNames(current)}共同游玩。")
        val solo = (current + registration).filter { !it.fixedPair && it.preference == "SOLO" }
        if (solo.isNotEmpty()) append("${PlayerQueueCopy.quotedNames(solo)}的本次游玩偏好将改为“允许他人加入”。")
        val partner = registration.fixedPairId?.let { pairId ->
            ownWaitingPositions(machine).flatMap { it.registrations }
                .firstOrNull { it.registrationId != registration.registrationId && it.fixedPairId == pairId }
        }
        if (partner != null) {
            append("“${registration.displayId}”当前与“${partner.displayId}”组成固定组合。补入后，这组固定组合将解除。")
            append("“${partner.displayId}”的登记仍在等待顺序中，本次游玩偏好将改为“允许他人加入”。")
        }
    }

    /**
     * What removing one registration of a fixed pair adds (1.4.1, the management app's
     * 移除这份登记？); empty otherwise.
     */
    fun removalFixedPairNotice(registrations: List<QueueRegistration>): String =
        if (registrations.size == 1 && registrations[0].fixedPair) "固定组合也将解除，另一份登记将保留在原位置，本次游玩偏好将改为“允许他人加入”。" else ""

    /**
     * What an ON_SITE_CONFIRMED answer means to the player (spec 二.5): 1.4.0 answered it only where
     * the player may act, without `allowed`; from 1.4.1 a scan that only confirms is answered
     * whether or not, with the reason in reason_text.
     */
    fun onSiteConfirmationResult(allowed: Boolean, reasonText: String): OnSiteConfirmationResult =
        if (allowed) {
            OnSiteConfirmationResult(true, PlayerQueueCopy.ON_SITE_CONFIRMED_TITLE, PlayerQueueCopy.ON_SITE_CONFIRMED_TEXT)
        } else {
            OnSiteConfirmationResult(false, PlayerQueueCopy.NOT_DONE_TITLE, reasonText.trim().ifEmpty { PlayerQueueCopy.UNAVAILABLE_TEXT })
        }

    /**
     * The result shown after the scan of 在现场扫码后可以操作: [result] as the answer gave it, or,
     * where an older server answered without saying (it opened a join), what the account's queue
     * says now ([access]).
     */
    fun onSiteConfirmationOutcome(result: OnSiteConfirmationResult?, access: PlayerQueueAccess?): OnSiteConfirmationResult {
        if (result != null) return result
        if (access?.allowed == true) return onSiteConfirmationResult(true, "")
        val gate = accessGate(access)
        return OnSiteConfirmationResult(false, PlayerQueueCopy.NOT_DONE_TITLE, if (gate != null && !gate.scan) gate.text else PlayerQueueCopy.UNAVAILABLE_TEXT)
    }

    /** A refusal of the code's request in that scan (a stale code, say): its sentence. */
    fun onSiteConfirmationError(message: String?): OnSiteConfirmationResult =
        OnSiteConfirmationResult(false, PlayerQueueCopy.NOT_DONE_TITLE, message?.trim().orEmpty().ifEmpty { PlayerQueueCopy.UNAVAILABLE_TEXT })

    /**
     * The request of [action] on [machine] as the player sees it: the queue, the machine and its
     * positions (its own grouping), and the registrations of the chosen position, none for the
     * three ways of ending a round.
     */
    fun requestBody(
        action: String,
        machine: QueueMachine,
        queueId: String,
        queueRevision: Long,
        machineConfigurationRevision: Int,
        registrationIds: List<String> = emptyList(),
        noShowResolution: String? = null,
        requestId: String = UUID.randomUUID().toString(),
        /** The playing position stays empty after a no-show ([canStartRounds]); left out, the next round starts. */
        keepsPlayingPositionEmpty: Boolean = false
    ): JSONObject = JSONObject().apply {
        put("request_id", requestId)
        put("action", action)
        put("machine_id", machine.id)
        put("expected_queue_id", queueId)
        put("expected_queue_revision", queueRevision)
        put("expected_machine_configuration_revision", machineConfigurationRevision)
        put("expected_machine_stable_id", machine.stableId ?: JSONObject.NULL)
        put("expected_playing_registration_ids", JSONArray(machine.playing.map { it.registrationId }))
        put(
            "expected_waiting_positions",
            JSONArray(ownWaitingPositions(machine).map { position -> JSONArray(position.registrations.map { it.registrationId }) })
        )
        put("registration_ids", JSONArray(if (action in ROUND_ACTIONS) emptyList() else registrationIds))
        if (action == MARK_NO_SHOW) {
            put("no_show_resolution", noShowResolution ?: JSONObject.NULL)
            if (keepsPlayingPositionEmpty) put("start_next_when_playing_becomes_empty", false)
        }
    }
}

/** How one player queue action ended. */
data class PlayerQueueActionOutcome(
    val kind: QueueCommandOutcome.Kind,
    val title: String,
    val detail: String,
    val loginRequired: Boolean = false
)

/** POST /api/player-account/queue-actions and the command's state. */
interface PlayerQueueActionTransport {
    fun submitPlayerQueueAction(body: JSONObject, fallbackMessage: String): JSONObject
    fun readCommand(commandId: String, fallbackMessage: String): JSONObject
}

/**
 * Sends one player queue action and follows it until the terminal answers (the website's
 * sendPlayerQueueAction). The same request is sent again unchanged while it gets no answer; a
 * refusal of the server itself (a 503 for an offline terminal carries its code) is not. The calls
 * block; run them off the main thread.
 */
class PlayerQueueActionSender(
    private val transport: PlayerQueueActionTransport,
    private val waiter: DeliveryWaiter = ThreadSleepWaiter
) {
    /** A refusal with the server's sentence: not to be sent again, whatever its status. */
    private class Refused(val error: PlayerApiException) : Exception(error.message)

    private fun <T> refusalsKept(attempt: () -> T): T = try {
        attempt()
    } catch (error: PlayerApiException) {
        if ((error.status ?: 0) >= 500 && error.code.isNullOrEmpty()) throw error
        throw Refused(error)
    }

    /**
     * Sends [body]; [title] is the green banner's title. [onConfirming] is told true while a
     * request without an answer is sent again, and false once the server answers.
     */
    fun send(body: JSONObject, title: String, onConfirming: (Boolean) -> Unit = {}): PlayerQueueActionOutcome {
        val created = try {
            CommandDelivery.retryWhileConnectionLost(waiter, onConnectionLost = { onConfirming(true) }) {
                refusalsKept { transport.submitPlayerQueueAction(body, SUBMIT_FAILED) }
            }
        } catch (refused: Refused) {
            val error = refused.error
            return if (error.code == "ACCOUNT_LOGIN_REQUIRED" || error.status == 401) {
                PlayerQueueActionOutcome(QueueCommandOutcome.Kind.ERROR, NOT_DONE_TITLE, LOGIN_EXPIRED, loginRequired = true)
            } else {
                PlayerQueueActionOutcome(QueueCommandOutcome.Kind.ERROR, NOT_DONE_TITLE, error.message ?: SUBMIT_FAILED)
            }
        } catch (error: Exception) {
            if (CommandDelivery.isConnectionLost(error)) return unknown()
            return PlayerQueueActionOutcome(QueueCommandOutcome.Kind.ERROR, NOT_DONE_TITLE, error.message ?: SUBMIT_FAILED)
        }
        onConfirming(false)
        val commandId = created.string("command_id")?.takeIf { it.isNotEmpty() } ?: body.getString("request_id")
        var status = created.string("status")?.uppercase() ?: "PENDING"
        var detail = created.string("result_detail").orEmpty()
        var attempt = 0
        while (status == "PENDING" && attempt < QueueCommandRunner.POLL_ATTEMPTS) {
            attempt += 1
            waiter.sleep(QueueCommandRunner.POLL_INTERVAL_MS)
            try {
                val payload = CommandDelivery.retryWhileConnectionLost(waiter, onConnectionLost = { onConfirming(true) }) {
                    refusalsKept { transport.readCommand(commandId, RESULT_UNREADABLE) }
                }
                onConfirming(false)
                status = payload.string("status")?.uppercase() ?: "PENDING"
                detail = payload.string("result_detail").orEmpty()
            } catch (refused: Refused) {
                val error = refused.error
                // A 404: the command is no longer this session's to read (signed out meanwhile, say),
                // so reading again cannot tell what the terminal did, as with a lost connection.
                if (error.status == 404) return unknown()
                if (error.code == "ACCOUNT_LOGIN_REQUIRED" || error.status == 401) return unknown(loginRequired = true)
                // Another failed reading says nothing about the command; it is read again.
            } catch (error: Exception) {
                if (CommandDelivery.isConnectionLost(error)) return unknown()
            }
        }
        return when (status) {
            "APPLIED" -> {
                val result = if (body.optString("action") == PlayerQueueActions.MARK_NO_SHOW) {
                    detail.ifBlank { APPLIED_DETAIL }
                } else APPLIED_DETAIL
                PlayerQueueActionOutcome(QueueCommandOutcome.Kind.SUCCESS, title, result)
            }
            "PENDING" -> PlayerQueueActionOutcome(QueueCommandOutcome.Kind.PENDING, "等待现场终端处理", "操作仍在等待现场终端处理，请稍后刷新查看。")
            else -> PlayerQueueActionOutcome(QueueCommandOutcome.Kind.ERROR, NOT_DONE_TITLE, detail.ifEmpty { "现场终端没有执行这次操作。" })
        }
    }

    private fun unknown(loginRequired: Boolean = false) = PlayerQueueActionOutcome(
        QueueCommandOutcome.Kind.UNKNOWN,
        CommandDelivery.UNKNOWN_OPERATION_TITLE,
        QueueCommandRunner.UNKNOWN_OPERATION_DETAIL,
        loginRequired
    )

    companion object {
        const val NOT_DONE_TITLE = "操作未完成"
        const val APPLIED_DETAIL = "现场终端已完成这次操作。"
        private const val LOGIN_EXPIRED = "登录状态已失效，请重新登录。"
        private const val SUBMIT_FAILED = "暂时无法提交这次操作。"
        private const val RESULT_UNREADABLE = "暂时无法读取现场处理结果。"
    }
}

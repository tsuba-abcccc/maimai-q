package com.abcccc.maimaiqueue

/**
 * 使用移动设备操作队列 (1.4.0, docs/plans/remote-player-operations-2026-12.md; was 玩家操作现场队列):
 * a player queueing here, signed in on the phone or the website and seen on site lately, ends a
 * round, reports a no-show, removes a registration, advances the queue to a position, takes the
 * playing registrations back to the waiting order, (1.4.1) moves a waiting one into the
 * playing position or lets the next group enter an empty one: every grey-card operation of the terminal's menus, for a position or one
 * registration. The server decides who may (contract 三, 六); the terminal carries
 * out the same management queue action the management app would send, names the player and
 * checks again what only it knows exactly.
 */
internal val PLAYER_QUEUE_ACTIONS = setOf(
    ManagementQueueAction.FINISH_ROUND,
    ManagementQueueAction.REMOVE_CURRENT_ROUND_AND_START_NEXT,
    ManagementQueueAction.END_ROUND_ONLY,
    ManagementQueueAction.MARK_NO_SHOW,
    ManagementQueueAction.REMOVE_REGISTRATIONS,
    ManagementQueueAction.ADVANCE_TO_WAITING_POSITION,
    ManagementQueueAction.RETURN_PLAYING_TO_WAITING_FRONT,
    // 1.4.1: the server sends it only to a terminal that lists it (player_queue_action_types).
    ManagementQueueAction.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND,
    // Maintainer 2026-12-27: the next group enters a playing position nobody plays at.
    ManagementQueueAction.ENTER_PLAYING_POSITION
)

private val PLAYER_ROUND_END_ACTIONS = setOf(
    ManagementQueueAction.FINISH_ROUND,
    ManagementQueueAction.REMOVE_CURRENT_ROUND_AND_START_NEXT,
    ManagementQueueAction.END_ROUND_ONLY
)

/** A round younger than this is not ended remotely (plan 4.3: an internal value, not shown). */
internal const val PLAYER_ROUND_JUST_STARTED_MILLIS = 3 * 60_000L

/** 推进至此位置 asks for a round older than this, as the terminal's own menu does. */
private const val ADVANCE_AFTER_PLAYED_MILLIS = 20 * 60_000L

/** How long the home banner offers 撤销本次操作 after a player's remote operation (plan 4.5). */
internal const val PLAYER_QUEUE_ACTION_UNDO_MILLIS = 30_000L

internal const val PLAYER_QUEUE_CHANGED = "现场队列已经更新，请刷新后重试。"
internal const val PLAYER_ROUND_JUST_STARTED = "这一轮刚刚开始，请稍后再结束本轮。"
/** 结束本轮 or 仅结束本轮 in 闭店收尾, which the pages no longer offer (review 2026-12-16). */
internal const val PLAYER_CLOSING_GRACE_ROUND_END = "闭店收尾期间，只能移除本轮玩家的登记并开始下一轮。"
internal const val PLAYER_OWN_POSITION_ADVANCE = "不能推进至你的登记所在的位置；需要时，请由其他玩家或现场终端操作。"
internal const val PLAYER_OWN_REMOVAL = "移除你的登记，请使用“退出排队”。"
internal const val PLAYER_OWN_NO_SHOW = "这个位置中有你的登记，不能记录为未到场。"
internal const val PLAYER_OWN_MOVE_INTO_PLAYING = "不能将你的登记补入至游玩位置；需要时，请由其他玩家或现场终端操作。"

internal data class PlayerQueueActionCommand(
    override val commandId: String,
    val operationClient: String? = null,
    /** What to do, exactly as a management queue action says it. */
    val action: ManagementQueueActionCommand,
    val actorProfileId: String,
    /** The nickname of the player's profile when the server took the command. */
    val actorName: String,
    /** The player's own registration in this queue, for the checks only the terminal can make. */
    val actorRegistrationId: String? = null
) : RemoteTerminalCommand {
    /** 移动端 for the player app's sessions, 网页端 otherwise, as for the players' own operations. */
    val auditLogSource: AuditLogSource
        get() = if (operationClient == PLAYER_APP_OPERATION_CLIENT) AuditLogSource.MOBILE_APP else AuditLogSource.WEBSITE_REMOTE

    val clientWord: String
        get() = if (auditLogSource == AuditLogSource.MOBILE_APP) "移动端" else "网页端"

    val queueActionOrigin: QueueActionOrigin
        get() = if (auditLogSource == AuditLogSource.MOBILE_APP) QueueActionOrigin.MOBILE_DEVICE else QueueActionOrigin.WEBSITE

    /** How banners and notices name the player: “北川”在移动端. */
    fun operatorPhrase(name: String = actorName): String = "“$name”在$clientWord"
}

/** The operation_client of the player app's commands (WEBSITE_REMOTE with operation_client MOBILE). */
internal const val PLAYER_APP_OPERATION_CLIENT = "MOBILE"

/**
 * Whether the terminal carries out [command] on [state], and how: [decideManagementQueueAction]
 * with the player's own checks before it (plan 2.1 and 4.3; never the player's own registration
 * removed or reported as a no-show, which the server refuses too) and the sentences a player is
 * told instead of the management app's. A round the player ends counts as a normal round for the
 * others who played it, not for the player (plan 2.2).
 */
internal fun decidePlayerQueueAction(
    command: PlayerQueueActionCommand,
    state: RemoteQueueExecutionState,
    appliedAtMillis: Long = System.currentTimeMillis(),
    appliedCommandIds: Set<String> = emptySet()
): ManagementQueueActionDecision {
    fun reject(detail: String) = ManagementQueueActionDecision.Reject(detail)
    val base = command.action
    if (command.commandId in appliedCommandIds) {
        return ManagementQueueActionDecision.AlreadyApplied("这项操作已经由现场终端执行。")
    }
    if (base.action !in PLAYER_QUEUE_ACTIONS) return reject("现场终端不能执行这项操作。")
    if (!state.websiteRemoteEnabled) return reject("现场终端已关闭与服务端同步，暂不能在线操作。")
    if (base.queueId != state.queueId) return reject(PLAYER_QUEUE_CHANGED)
    val queue = state.queues[base.machineId] ?: return reject(PLAYER_QUEUE_CHANGED)
    val actorId = command.actorRegistrationId
    // The basic conditions again (plan 2.1, 八), as far as the terminal knows them: the player's
    // own registration is still in the queue, at any machine, and is no online registration
    // still waiting for its check-in. The server names it whatever the validity, 不限 included.
    if (actorId != null && !actorStillQueueingOnSite(state, actorId)) return reject(PLAYER_QUEUE_CHANGED)
    // A fixed pair is absent together, as the terminal's own 这名玩家未到场 reports it: the partner
    // of a named registration is named too, so a player cannot report their own pair through
    // their partner, nor leave a partner behind unnamed (review 2026-12-16).
    val action = if (base.action == ManagementQueueAction.MARK_NO_SHOW) {
        base.copy(registrationIds = withFixedPartnerIds(queue, state.queueId, base.registrationIds))
    } else {
        base
    }
    when (base.action) {
        in PLAYER_ROUND_END_ACTIONS -> {
            val startedAt = queue.playingStartedAtMillis
            if (startedAt != null && appliedAtMillis - startedAt < PLAYER_ROUND_JUST_STARTED_MILLIS) {
                return reject(PLAYER_ROUND_JUST_STARTED)
            }
            // The terminal's own round end in 闭店收尾 offers removal alone (review 2026-12-16).
            if (state.closingGracePeriod && base.action != ManagementQueueAction.REMOVE_CURRENT_ROUND_AND_START_NEXT) {
                return reject(PLAYER_CLOSING_GRACE_ROUND_END)
            }
            // 移除本轮登记 with the player's own registration playing would take it out by name.
            if (
                base.action == ManagementQueueAction.REMOVE_CURRENT_ROUND_AND_START_NEXT && actorId != null &&
                queue.playing.any { publicRegistrationId(state.queueId, it.key) == actorId }
            ) {
                return reject(PLAYER_OWN_REMOVAL)
            }
        }
        // The order decides who enters, so it may be the player's own registration.
        ManagementQueueAction.ENTER_PLAYING_POSITION -> {
            if (queue.playing.isNotEmpty()) return reject(PLAYER_QUEUE_CHANGED)
        }
        ManagementQueueAction.REMOVE_REGISTRATIONS -> {
            if (actorId != null && actorId in base.registrationIds) return reject(PLAYER_OWN_REMOVAL)
        }
        ManagementQueueAction.MARK_NO_SHOW -> {
            if (actorId != null && actorId in action.registrationIds) return reject(PLAYER_OWN_NO_SHOW)
        }
        ManagementQueueAction.ADVANCE_TO_WAITING_POSITION -> {
            if (actorId != null && actorId in base.registrationIds) return reject(PLAYER_OWN_POSITION_ADVANCE)
            if (!playerMayAdvanceTo(queue, state, base, appliedAtMillis)) return reject(PLAYER_QUEUE_CHANGED)
        }
        ManagementQueueAction.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND -> {
            if (actorId != null && actorId in base.registrationIds) return reject(PLAYER_OWN_MOVE_INTO_PLAYING)
            if (!playerMayMoveIntoPlaying(queue, state, base)) return reject(PLAYER_QUEUE_CHANGED)
        }
        else -> Unit
    }
    val decision = decideManagementQueueAction(
        command = action,
        state = state,
        appliedAtMillis = appliedAtMillis,
        appliedCommandIds = appliedCommandIds,
        origin = command.queueActionOrigin,
        presence = PresenceRules(roundEnd = true, roundEndExcludedProfileId = command.actorProfileId)
    )
    return when (decision) {
        is ManagementQueueActionDecision.Reject -> reject(playerRejectionDetail(decision.detail))
        is ManagementQueueActionDecision.AlreadyApplied ->
            ManagementQueueActionDecision.AlreadyApplied("这项操作已经由现场终端执行。")
        is ManagementQueueActionDecision.Apply -> {
            val noShow = decision.action as? QueueAction.MarkNoShow
            if (noShow == null) decision
            else decision.copy(detail = playerNoShowResult(noShow, queue, decision.state).detail)
        }
    }
}

/** [ids] with the fixed partner of each registration they name, in the order named. */
internal fun withFixedPartnerIds(queue: MachineQueue, queueId: String, ids: List<String>): List<String> {
    val byId = queue.allRegistrations.associateBy { publicRegistrationId(queueId, it.key) }
    val byKey = queue.allRegistrations.associateBy(Registration::key)
    return buildList {
        ids.forEach { id ->
            add(id)
            val registration = byId[id] ?: return@forEach
            val partner = registration.fixedPartnerKey?.let(byKey::get)
                ?.takeIf { it.fixedPartnerKey == registration.key }
                ?: return@forEach
            val partnerId = publicRegistrationId(queueId, partner.key)
            if (partnerId !in ids && partnerId !in this) add(partnerId)
        }
    }
}

/** Whether the registration [actorId] names is in the queue now, checked in if it came from online. */
private fun actorStillQueueingOnSite(state: RemoteQueueExecutionState, actorId: String): Boolean =
    state.queues.values.asSequence()
        .flatMap { it.allRegistrations.asSequence() }
        .firstOrNull { publicRegistrationId(state.queueId, it.key) == actorId }
        ?.let { !it.requiresOnSiteCheckIn } == true

/** A refusal written for the management app (“……请刷新管理端后再操作。”) said to a player. */
internal fun playerRejectionDetail(detail: String): String =
    if ("管理端" in detail || "变化" in detail) PLAYER_QUEUE_CHANGED else detail

/**
 * The terminal's own conditions for 推进至此位置 (its position menu's canAdvanceToPlaying): a
 * machine for two whose round has gone past 20 minutes, a waiting position after the first that
 * does not enter next, whose registrations can all enter.
 */
private fun playerMayAdvanceTo(
    queue: MachineQueue,
    state: RemoteQueueExecutionState,
    command: ManagementQueueActionCommand,
    nowMillis: Long
): Boolean {
    if (state.machineCapacities[command.machineId] != 2) return false
    val startedAt = queue.playingStartedAtMillis ?: return false
    if (nowMillis - startedAt <= ADVANCE_AFTER_PLAYED_MILLIS) return false
    val selected = command.registrationIds.toSet()
    // The positions as players saw them (the published grouping), as the command names them.
    val positions = queue.shownWaitingPositionKeys()
    val index = positions.indexOfFirst { position ->
        position.map { publicRegistrationId(state.queueId, it) }.toSet() == selected
    }
    if (index <= 0) return false
    val next = queue.nextPlayingPositionPreviewAfterRoundEnd()?.nextRegistrations.orEmpty()
        .mapTo(mutableSetOf()) { publicRegistrationId(state.queueId, it.key) }
    if (next == selected) return false
    val byKey = queue.waiting.associateBy(Registration::key)
    return positions[index].all { key -> byKey[key]?.canEnterPlayingPosition == true }
}

/**
 * The terminal's own conditions for 补入至游玩位置 (its registration menu's canMoveIntoPlaying): a
 * machine for two with one registration playing, and a waiting registration of the group that
 * enters next, which can enter. The engine checks the position again.
 */
private fun playerMayMoveIntoPlaying(
    queue: MachineQueue,
    state: RemoteQueueExecutionState,
    command: ManagementQueueActionCommand
): Boolean {
    if (state.machineCapacities[command.machineId] != 2 || queue.playing.size != 1) return false
    val registration = queue.waiting.singleOrNull { registration ->
        publicRegistrationId(state.queueId, registration.key) in command.registrationIds
    } ?: return false
    return command.registrationIds.size == 1 &&
        queue.nextWaitingGroup().any { it.key == registration.key } &&
        registration.canEnterPlayingPosition
}

/** The home banner after a player's remote operation (plan 5.3 and 七): the terminal's own titles. */
internal data class PlayerQueueActionFeedback(
    val title: String,
    val detail: String,
    /** Red, as the terminal's own no-shows and removals; green otherwise. */
    val warning: Boolean
)

/** A reported player may be waiting at the original machine, even for a REMOVE command. */
private fun playerNoShowResult(
    action: QueueAction.MarkNoShow,
    before: MachineQueue,
    result: RemoteQueueExecutionState
): PlayerQueueActionFeedback {
    val origin = result.machinePartners[action.machineId]
    val waitingAtOrigin = result.queues[origin]?.waiting.orEmpty()
    val reported = before.allRegistrations.filter { it.key in action.registrationKeys }
    val (returned, remaining) = reported.partition { player ->
        before.playing.any { it.key == player.key } && waitingAtOrigin.any { it.key == player.key }
    }
    fun names(players: List<Registration>) = players.joinToString("、") { "“${it.displayId}”" }
    val returnedDetail = if (returned.isNotEmpty()) {
        val label = result.machineLabel(requireNotNull(origin))
        // The terminal's own sentence (pairedArrivalReturnedDetail), copy consistency 2026-12-21.
        pairedArrivalReturnedDetail(names(returned), label, result.machineLabel(action.machineId))
    } else ""
    if (remaining.isEmpty() && returned.isNotEmpty()) {
        return PlayerQueueActionFeedback(
            "登记已回到 ${result.machineLabel(requireNotNull(origin))}",
            returnedDetail,
            warning = true
        )
    }

    val subject = when {
        returned.isNotEmpty() -> "${names(remaining)}的登记"
        remaining.size > 1 -> "这组登记"
        else -> "这份登记"
    }
    val (title, detail) = when (action.resolution) {
        NoShowResolution.MOVE_TO_TAIL -> {
            val playing = result.queues.getValue(action.machineId).playing
            val reentered = remaining.filter { player -> playing.any { it.key == player.key } }
            when {
                reentered.isEmpty() -> "未到场，登记已移至队尾" to "${subject}已移至队尾。"
                reentered.size == remaining.size -> "已记录未到场" to
                    "${subject}已移至队尾，随后重新进入游玩位置。"
                else -> "已记录未到场" to
                    "${subject}已移至队尾，其中${names(reentered)}的登记随后重新进入游玩位置。"
            }
        }
        NoShowResolution.REMOVE -> "未到场，登记已移除" to "${subject}已移除。"
        NoShowResolution.DEFER_ONE_ROUND, NoShowResolution.DEFER_GROUP_ONE_ROUND -> {
            val after = result.queues.getValue(action.machineId).allRegistrations.associateBy { it.key }
            val pending = remaining.any { after[it.key]?.absenceStatus == QueueAbsenceStatus.DEFER_ONE_ROUND }
            if (pending) {
                // From the playing position it went back to the front; a waiting one has not moved.
                val fromPlaying = remaining.any { player -> before.playing.any { it.key == player.key } }
                "未到场，登记将暂缓一次" to
                    if (fromPlaying) "${subject}已回到队首，将暂缓一次。" else "${subject}将暂缓一次，等待顺序不变。"
            } else {
                "未到场，本次机会已跳过" to "本次机会已跳过，暂缓已自动解除。"
            }
        }
    }
    return PlayerQueueActionFeedback(
        if (returned.isEmpty()) title else "已记录未到场",
        returnedDetail + detail,
        warning = true
    )
}

/**
 * What the banner says after [command] changed [before] to the queues in [result]: the title the terminal
 * gives its own operation, and a detail that starts with who did it, such as “北川”在移动端结束了
 * 本轮，现在由“公开昵称”进入游玩位置 A。 [targetPositionLabel] is the position 推进至此位置 went
 * to, as players saw it (A2).
 */
internal fun playerQueueActionFeedback(
    command: PlayerQueueActionCommand,
    action: QueueAction,
    before: MachineQueue,
    result: RemoteQueueExecutionState,
    targetPositionLabel: String? = null
): PlayerQueueActionFeedback {
    val after = result.queues.getValue(command.action.machineId)
    val who = command.operatorPhrase()
    val playing = "游玩位置 ${command.action.machineId}"
    fun names(registrations: List<Registration>) = registrations.joinToString("、") { "“${it.displayId}”" }
    val entered = after.playing.filter { registration -> before.playing.none { it.key == registration.key } }
    val nextRound = if (entered.isEmpty()) "$playing 当前为空。" else "现在由${names(entered)}进入$playing。"
    return when (action) {
        is QueueAction.FinishRound -> PlayerQueueActionFeedback(
            if (entered.isEmpty()) "本轮已结束" else "本轮已结束，下一轮已开始",
            "${who}结束了本轮，$nextRound",
            warning = false
        )
        is QueueAction.EnterPlayingPosition -> PlayerQueueActionFeedback(
            // The title of the management app's own 进入游玩位置.
            "登记已进入游玩位置",
            "${who}开始了下一轮，$nextRound",
            warning = false
        )
        is QueueAction.EndRoundOnly -> PlayerQueueActionFeedback(
            "本轮已结束",
            "${who}结束了本轮，$playing 已空出，本轮玩家的登记已回到队尾。",
            warning = false
        )
        is QueueAction.RemoveCurrentRoundAndStartNext -> PlayerQueueActionFeedback(
            "本轮登记已移除",
            "${who}移除了${names(before.playing)}的登记，$nextRound",
            warning = true
        )
        is QueueAction.RemoveRegistrations -> {
            val removed = before.allRegistrations.filter { it.key in action.registrationKeys }
            PlayerQueueActionFeedback(
                if (removed.size > 1) "这组登记已移除" else "登记已移除",
                "${who}移除了${names(removed)}的登记。",
                warning = true
            )
        }
        is QueueAction.MarkNoShow -> {
            val reported = before.allRegistrations.filter { it.key in action.registrationKeys }
            val outcome = playerNoShowResult(action, before, result)
            val others = entered.filterNot { it.key in action.registrationKeys }
            outcome.copy(
                detail = "${who}报告${names(reported)}未到场，${outcome.detail}" +
                    (if (others.isEmpty()) "" else "${names(others)}的登记已进入$playing。")
            )
        }
        is QueueAction.AdvanceToWaitingPosition -> PlayerQueueActionFeedback(
            "游玩轮次已补记",
            "${who}将队列推进至" + (targetPositionLabel?.let { "位置 $it" } ?: "所选位置") +
                "，现在由${names(after.playing)}进入$playing。",
            warning = false
        )
        is QueueAction.ReturnPlayingToWaitingFront -> {
            val returned = before.playing.filter { it.key in action.registrationKeys }
            PlayerQueueActionFeedback(
                "登记已撤回至等待顺序",
                "${who}将${names(returned)}的登记撤回至等待顺序，" +
                    if (after.playing.isEmpty()) "$playing 保持空缺。" else "${names(after.playing)}的登记仍在$playing。",
                warning = false
            )
        }
        is QueueAction.MoveWaitingRegistrationIntoCurrentRound -> {
            val moved = before.waiting.filter { it.key == action.registrationKey }
            // The title of the terminal's own 补入至游玩位置.
            PlayerQueueActionFeedback(
                "登记已补入至游玩位置",
                "${who}将${names(moved)}的登记补入至$playing。${names(before.playing)}和${names(moved)}共同游玩。",
                warning = false
            )
        }
        else -> PlayerQueueActionFeedback("队列已更新", "${who}更新了现场队列。", warning = false)
    }
}

/**
 * The registrations [action] took out by name. They come back when the operation is undone,
 * unlike an online registration taken out on its own for not having checked in.
 */
internal fun QueueAction.namedRemovals(before: MachineQueue): Set<Int> = when (this) {
    is QueueAction.RemoveRegistrations -> registrationKeys
    is QueueAction.MarkNoShow -> if (resolution == NoShowResolution.REMOVE) registrationKeys else emptySet()
    is QueueAction.RemoveCurrentRoundAndStartNext -> before.playing.mapTo(mutableSetOf(), Registration::key)
    else -> emptySet()
}

package com.abcccc.maimaiqueue

import com.abcccc.maimaiqueue.phone.LogDiagramMachine
import com.abcccc.maimaiqueue.phone.LogDiagramPosition
import com.abcccc.maimaiqueue.phone.LogDiagramTile
import com.abcccc.maimaiqueue.phone.LogDiagramTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal data class ManagementRegistration(
    val registrationId: String,
    val displayId: String,
    val profileId: String?,
    val qqNumber: String?,
    val preference: String,
    val position: String,
    val waitingPosition: Int?,
    val pendingCheckIn: Boolean,
    val deferredOnce: Boolean,
    val temporarilyAway: Boolean,
    val fixedPair: Boolean,
    val fixedPairId: String?,
    val temporaryAwaySkippedTurns: Int,
    val alsoQueuesAtPairedMachine: Boolean = false,
    /** Queues at its own machine only until it has played a round; see the queue engine. */
    val skipsPairedMachineThisRound: Boolean = false,
    /** 轮空一次 is set: at its next turn the registration goes to the tail. */
    val skipsOneTurn: Boolean = false,
    /** 暂缓一次 was used and the registration has not played since. */
    val deferOneRoundUsed: Boolean = false,
    /**
     * A checked-in online registration that has not played a round yet: a no-show can only be
     * settled by removing it (snapshot field online_registration_not_played).
     */
    val onlineRegistrationNotPlayed: Boolean = false,
    /** TEMPORARY, PLAYER_PROFILE or ONLINE (as the snapshot names them). */
    val registrationType: String = "TEMPORARY",
    val createdAtMillis: Long? = null,
    /** When the online check-in time started (it may differ from [createdAtMillis]). */
    val onlineCheckInStartedAtMillis: Long? = null,
    /** 允许后方的登记越过 (单人游玩 lets the registration behind pass). */
    val allowsPassing: Boolean = false,
    val noShowCount: Int = 0,
    /** Whether the last no-show deferred it once (上次为暂缓一次) rather than moving it to the tail. */
    val lastNoShowActionWasDefer: Boolean = false,
    /** Registration IDs this one will pass (将越过“…”), as the terminal uploads them. */
    val passingOver: List<String> = emptyList(),
    /**
     * The terminal marks the registrations of its next group (it also marks pending online
     * registrations whose turn comes with it); null from servers that do not forward it.
     */
    val nextGroup: Boolean? = null,
    /** 可能转至: the terminal announced it may move this registration to the other machine. */
    val pairedArrangementAnnounced: Boolean = false,
    /** Not before this time (epoch milliseconds), when the terminal says so. */
    val pairedArrangementNotBeforeMillis: Long? = null,
    /** When it last played (N 分钟前游玩过); null when it has not played yet. */
    val lastPlayedAtMillis: Long? = null,
    /** Whether the server forwards last_played_at at all (else 尚未游玩 could be wrong). */
    val lastPlayedKnown: Boolean = false
)

internal data class ManagementWaitingPosition(
    val index: Int,
    val registrations: List<ManagementRegistration>,
    val estimatedWaitMinutes: Int?,
    val commonPlayPreview: String?,
    /** The estimate is the earliest time: a move between a pair of machines may change it. */
    val estimatedWaitUncertain: Boolean = false
)

internal data class ManagementMachine(
    val id: String,
    val name: String,
    val stableId: String?,
    val groupId: String,
    val capacity: Int,
    val operational: Boolean,
    val stopReason: String?,
    val stopReasonDetail: String?,
    val configuration: MachineConfiguration,
    val registrationCount: Int,
    val playingStartedAtMillis: Long?,
    val playing: List<ManagementRegistration>,
    val waitingPositions: List<ManagementWaitingPosition>,
    /** The other machine of the pair whose registrations may queue at both; null otherwise. */
    val pairedMachineId: String? = null,
    /** 新登记预计等待 (the terminal's estimate); null when it is not known. */
    val newRegistrationWaitMinutes: Int? = null,
    /**
     * The terminal's waiting order with the other machine of a pair (paired_waiting_positions);
     * null when the machine has none or the server does not forward it.
     */
    val pairedWaitingPositions: List<ManagementPairedWaitingPosition>? = null
) {
    val waiting: List<ManagementRegistration>
        get() = waitingPositions.flatMap(ManagementWaitingPosition::registrations)
}

internal data class ManagementLogEntry(
    val cursor: Long,
    val eventId: String,
    val occurredAtMillis: Long,
    val machineId: String?,
    val machineName: String?,
    val type: String,
    val title: String,
    val detail: String,
    val operationSource: String,
    val registrationIds: List<String>,
    /**
     * SETTINGS, PLAYER_PROFILE or SYSTEM for a record the terminal kept to itself before
     * (private_events, management-additions-api 八); null for a queue entry.
     */
    val kind: String? = null,
    /** MANAGEMENT for such a record; null for the public queue log. */
    val visibility: String? = null,
    /** The queue the entry belongs to, where the server says (a day's log spans several). */
    val queueId: String? = null,
    /** The visual log (1.4.0): the operation (its icon), the entry it is an outcome of, the name tiles. */
    val operation: String? = null,
    val parentEventId: String? = null,
    val subjects: List<ManagementLogSubject> = emptyList(),
    /** Whether the server keeps the queue right after it (fetchLog). */
    val hasLayout: Boolean = false,
    /**
     * The player who did it from a phone or a computer (玩家操作现场队列, 1.4.0): their profile, and
     * the nickname the entry's “由“北川”操作。” names; null otherwise.
     */
    val actorProfileId: String? = null,
    val actorName: String? = null
)

/** A name tile of an entry: one registration, or the two of a fixed pair, and what became of it. */
internal data class ManagementLogSubject(val registrationIds: List<String>, val names: List<String>, val outcome: String)

internal data class ManagementLogsPage(
    val logs: List<ManagementLogEntry>,
    val nextCursor: Long?
)

internal data class ManagementProfile(
    val id: String,
    val publicPlayerId: String?,
    val nickname: String,
    val gender: String,
    val defaultPreference: String,
    val qqNumber: String?,
    val qqVisibility: String,
    val terminalEditingAllowed: Boolean,
    val visitedVenuesPublic: Boolean,
    val venueVisitVisibility: VenueVisitVisibility = VenueVisitVisibility.FULL,
    val webAccountBound: Boolean,
    val profileRevision: Long,
    val updatedAtMillis: Long,
    val avatarUrl: String? = null,
    val usageCount: Int = 0,
    val lastUsedAtMillis: Long? = null,
    /** The profile is complete from 1 on (CURRENT_PLAYER_PROFILE_SETUP_VERSION). */
    val setupVersion: Int = 0,
    /** Devices the bound account is signed in on; null from a server that does not say. */
    val accountSessionCount: Int? = null,
    /**
     * Devices that keep this profile without an account (1.4.0, 在此设备上记住这份资料); null from a
     * server before it, and for a bound profile.
     */
    val memoryDeviceCount: Int? = null,
    /**
     * On 不允许操作的玩家 (玩家操作现场队列, 1.4.0, contract 二.5); null from a server that does not
     * keep the list.
     */
    val playerQueueActionsBlocked: Boolean? = null
)

internal data class ManagementCapabilities(
    val queueReadAll: Boolean,
    val queueEditAll: Boolean,
    val queueReorder: Boolean,
    val registrationControl: Boolean,
    val machineStatusEdit: Boolean,
    val machineConfigurationEdit: Boolean,
    val businessHoursEdit: Boolean,
    val commonPlayPreviewEdit: Boolean,
    /** Whether the terminal lets the management app choose the machines that share registrations. */
    val pairedMachineQueueEdit: Boolean = false,
    /** The terminal carries out SET_ALLOWS_PASSING (允许后方的登记越过). */
    val allowsPassingEdit: Boolean = false,
    /** …and for a fixed pair too (both registrations as one choice). */
    val fixedPairPassingEdit: Boolean = false,
    val profileReadPrivate: Boolean,
    val profileEditAll: Boolean,
    val profileDelete: Boolean,
    val profileResetPassword: Boolean,
    val terminalPolicyEdit: Boolean,
    val auditRead: Boolean,
    // The management additions (management-additions-api, 服务端实现时的调整 2): false while the
    // terminal's last upload does not show it carries them out; a missing flag counts as false.
    /** 等待执行的操作 (A1–A3); true on every server that has the additions. */
    val commandQueue: Boolean = false,
    val venueNamesEdit: Boolean = false,
    val terminalSizeEdit: Boolean = false,
    val terminalUpdateCheck: Boolean = false,
    val profileCreate: Boolean = false,
    val profileQqEdit: Boolean = false,
    val playerAccountUnbind: Boolean = false,
    /** Done by the server alone, so available whatever the terminal is (missing counts as true). */
    val playerAccountSignOut: Boolean = true,
    val batchTemporaryRegistrations: Boolean = false,
    val queueRollback: Boolean = false
)

internal data class ManagementTerminalPolicy(
    val supported: Boolean,
    val managementAppBound: Boolean,
    val revision: Long,
    val allowOnlineRegistration: Boolean,
    val allowDeferOneRound: Boolean,
    val allowTemporaryLeave: Boolean,
    val oneBotSyncEnabled: Boolean
)

internal data class ManagementTerminalSettings(
    val supported: Boolean,
    val revision: Long,
    val showCommonPlayPreview: Boolean,
    val registrationControlOpen: Boolean,
    val businessHours: BusinessHoursSettings,
    val machineGroups: List<MachineGroupConfiguration>,
    val defaultMachineGroupId: String,
    /** Null when the terminal does not report the setting, as one older than the feature. */
    val pairedMachineQueue: PairedMachineQueueConfiguration? = null
)

internal data class ManagementOverview(
    val venueId: String? = null,
    val venueDisabled: Boolean = false,
    val venueName: String,
    /** False while the server has no venue name yet and [venueName] is only the 未命名机厅 stand-in. */
    val venueNamed: Boolean = true,
    val venueCode: String?,
    val terminalName: String?,
    val terminalOnline: Boolean,
    val terminalLastSeenAtMillis: Long?,
    val queueId: String,
    val queueRevision: Long,
    val machineConfigurationRevision: Long,
    val receivedAtMillis: Long,
    val registrationOpen: Boolean,
    val queueRules: Map<String, Boolean>,
    val terminalPolicy: ManagementTerminalPolicy,
    val terminalSettings: ManagementTerminalSettings,
    val machines: List<ManagementMachine>,
    val profiles: List<ManagementProfile>,
    val capabilities: ManagementCapabilities,
    /** A test sync is shown to the players; what is shown here is the venue's own data. */
    val testSession: ManagementTestSession? = null,
    /**
     * The commands the terminal had handled when it built this queue (lower case); null from a
     * terminal or server that does not say.
     */
    val handledCommandIds: Set<String>? = null,
    /** Operations waiting for the terminal (WAITING and CLAIMED); 0 from an older server. */
    val pendingCommandCount: Int = 0,
    /** What the terminal last reported about itself (终端状态); null from an older server. */
    val terminalStatus: ManagementTerminalStatus? = null,
    /** From when the queue can be rolled back (回溯排队状态); null from an older server. */
    val rollback: ManagementRollbackInfo? = null,
    /** The days with log entries (YYYY-MM-DD, the venue's time zone), newest first. */
    val logDates: List<String> = emptyList(),
    /** The row 玩家操作现场队列 of 设置 (1.4.0, contract 二.4); null from a server before it. */
    val playerQueueActions: ManagementPlayerQueueActionsState? = null
)

internal data class ManagementTestSession(
    /** The venue's terminal tests, so it does not work on the venue's queue meanwhile. */
    val thisTerminal: Boolean,
    /** The test to name for 查看测试数据 (1.4.0); null from an older server. */
    val sessionId: String? = null,
    /** The testing terminal has uploaded its queue, so there is something to look at. */
    val ready: Boolean = false,
    /** This answer comes from the test (查看测试数据). */
    val viewing: Boolean = false
) {
    /** Whether 查看测试数据 can be offered. */
    val canView: Boolean get() = sessionId != null && ready && !viewing

    val notice: String
        get() = "测试同步中。这里显示正式数据，移动设备正在显示测试数据。" +
            (if (thisTerminal) "现场终端正在测试，测试结束后才能处理这里的操作。" else "") +
            (if (sessionId != null && !ready) "正在测试的终端上传队列后，可以在这里查看测试数据。" else "")
}

/** The header that names the test a request belongs to (the terminal's TEST_SYNC_HEADER). */
internal const val MANAGEMENT_TEST_SESSION_HEADER = "X-Queue-Test-Session"

/** The server's code for a request of a test that has ended. */
internal const val MANAGEMENT_TEST_SESSION_ENDED = "TEST_SESSION_ENDED"

internal data class ManagementCommandResult(
    val commandId: String,
    val status: String,
    val detail: String?,
    /** When the terminal (or the server) finished it; null while it waits. */
    val completedAtMillis: Long? = null,
    /** TERMINAL, SERVER (done by the server itself), SERVER_TIMEOUT …; null while it waits. */
    val resultSource: String? = null,
    /** The terminal's result_payload as JSON text (回溯后的变化); null when there is none. */
    val resultPayload: String? = null
)

internal data class ManagementTerminalActionRequest(
    val action: ManagementQueueAction,
    val machine: ManagementMachine,
    val registrationIds: List<String> = emptyList(),
    val profileId: String? = null,
    val friendProfileId: String? = null,
    val displayId: String? = null,
    val preference: String? = null,
    val targetMachine: ManagementMachine? = null,
    val sourcePositionIndex: Int? = null,
    val destinationPositionIndex: Int? = null,
    val desiredWaitingPositions: List<List<String>>? = null,
    val desiredRegistrationOrder: List<String>? = null,
    val noShowResolution: String? = null,
    val startNextWhenPlayingBecomesEmpty: Boolean = true,
    val advanceWhenPlayingEmpty: Boolean = false,
    val expectedPolicyRevision: Long? = null,
    val reason: String,
    val alsoQueuesAtPairedMachine: Boolean? = null
)

internal class ManagementApiException(
    val statusCode: Int,
    message: String,
    /** The server's code (COMMAND_ALREADY_CLAIMED …), where it gives one. */
    val code: String? = null,
    /** The whole answer, for a refusal that carries data (COMMAND_FINISHED carries the command). */
    val body: String? = null
) : Exception(message)

internal class ManagementApi(
    endpoint: String,
    private val token: String,
    /** 查看测试数据 (1.4.0): the test sync every request names; null for the venue's own data. */
    private val testSessionId: String? = null,
    private val venueId: String? = null,
    /** Called when the server says the test named has ended (from the network thread). */
    private val onTestEnded: (() -> Unit)? = null
) {
    private val normalizedEndpoint = endpoint.trim()

    suspend fun fetchOverview(): ManagementOverview = withContext(Dispatchers.IO) {
        val connection = openConnection(overviewEndpoint(), "GET")
        try {
            val body = readResponse(connection)
            parseOverview(body).also { overview ->
                if (venueId != null && overview.venueId != venueId) {
                    throw ManagementApiException(409, "机厅信息不一致。", "VENUE_MISMATCH")
                }
                if (overview.venueDisabled) throw ManagementApiException(409, "机厅已停用。", "VENUE_DISABLED")
            }
        } finally {
            connection.disconnect()
        }
    }

    suspend fun fetchLogs(
        queueId: String,
        before: Long? = null,
        limit: Int = 50,
        operationSource: String? = null,
        /** 机台 (a machine ID) and 类别 (an AuditLogGroup name) of log categories 一; ALL or null is every one. */
        machine: String? = null,
        group: String? = null,
        /** Only the entries that name this registration (a registration's 查看日志); the server filters. */
        registrationId: String? = null,
        /**
         * A past day (YYYY-MM-DD, the venue's time zone): every queue of that day, whatever its
         * queue ID, so the queue ID is not sent (management-additions-api 八).
         */
        date: String? = null
    ): ManagementLogsPage = withContext(Dispatchers.IO) {
        val query = buildString {
            val day = date?.trim()?.takeIf { it.isNotEmpty() }
            if (day != null) {
                append("?date=")
                append(java.net.URLEncoder.encode(day, "UTF-8"))
            } else {
                append("?queue_id=")
                append(java.net.URLEncoder.encode(queueId, "UTF-8"))
            }
            append("&limit=")
            append(limit.coerceIn(1, 100))
            operationSource?.takeIf { it.isNotBlank() && it != "ALL" }?.let {
                append("&source=")
                append(java.net.URLEncoder.encode(it, "UTF-8"))
            }
            machine?.takeIf { it.isNotBlank() && it != "ALL" }?.let {
                append("&machine=")
                append(java.net.URLEncoder.encode(it, "UTF-8"))
            }
            group?.takeIf { it.isNotBlank() && it != "ALL" }?.let {
                append("&group=")
                append(java.net.URLEncoder.encode(it, "UTF-8"))
            }
            registrationId?.trim()?.takeIf { it.isNotEmpty() }?.let {
                append("&registration_id=")
                append(java.net.URLEncoder.encode(it, "UTF-8"))
            }
            before?.let {
                append("&before=")
                append(it)
            }
        }
        val connection = openConnection(managementPath("/api/queue-management/logs$query"), "GET")
        try {
            parseLogs(readResponse(connection))
        } finally {
            connection.disconnect()
        }
    }

    /**
     * One entry's queue right after it (这项操作刚完成时, M2): an outcome gets its main entry's;
     * null where the server keeps none (an entry of a terminal before 1.4.0).
     */
    suspend fun fetchLogLayout(eventId: String): List<LogDiagramMachine>? = withContext(Dispatchers.IO) {
        val connection = openConnection(
            managementPath("/api/queue-management/logs/${java.net.URLEncoder.encode(eventId, "UTF-8")}"),
            "GET"
        )
        try {
            managementLogLayout(JSONObject(readResponse(connection)).optJSONObject("log")?.optJSONObject("layout"))
        } finally {
            connection.disconnect()
        }
    }

    suspend fun checkIn(
        registrationId: String,
        expectedQueueId: String,
        expectedMachineId: String,
        expectedPosition: String,
        expectedPendingCheckIn: Boolean,
        expectedMachineConfigurationRevision: Long,
        reason: String
    ): ManagementCommandResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("request_id", java.util.UUID.randomUUID().toString())
            put("operation", "CHECK_IN")
            put("registration_id", registrationId)
            put("expected_queue_id", expectedQueueId)
            put("expected_machine_id", expectedMachineId)
            put("expected_position", expectedPosition)
            put("expected_pending_check_in", expectedPendingCheckIn)
            put("expected_machine_configuration_revision", expectedMachineConfigurationRevision)
            put("reason", reason.trim().ifEmpty { "管理端立即签到" })
        }.toString()
        val connection = openConnection(commandEndpoint(), "POST").apply {
            doOutput = true
            val bytes = body.toByteArray(Charsets.UTF_8)
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            val response = readResponse(connection, body)
            parseCommandResult(response)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun createRegistration(
        profileId: String,
        expectedQueueId: String,
        machineId: String,
        machineStableId: String?,
        preference: String?,
        expectedMachineConfigurationRevision: Long,
        reason: String
    ): ManagementCommandResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("request_id", java.util.UUID.randomUUID().toString())
            put("profile_id", profileId)
            put("expected_queue_id", expectedQueueId)
            put("expected_machine_id", machineId)
            machineStableId?.let { put("expected_machine_stable_id", it) }
            put("expected_machine_configuration_revision", expectedMachineConfigurationRevision)
            preference?.let { put("preference", it) }
            put("reason", reason.trim().ifEmpty { "管理端创建登记" })
        }.toString()
        val connection = openConnection(
            managementPath("/api/queue-management/registrations"),
            "POST"
        ).apply {
            doOutput = true
            val bytes = body.toByteArray(Charsets.UTF_8)
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            parseCommandResult(readResponse(connection, body))
        } finally {
            connection.disconnect()
        }
    }

    suspend fun terminalQueueAction(
        overview: ManagementOverview,
        request: ManagementTerminalActionRequest
    ): ManagementCommandResult = withContext(Dispatchers.IO) {
        val machineStableId = request.machine.stableId
            ?: throw ManagementApiException(409, "无法确认目标机台，请刷新后重试。")
        val body = JSONObject().apply {
            put("request_id", java.util.UUID.randomUUID().toString())
            put("expected_queue_id", overview.queueId)
            put("expected_queue_revision", overview.queueRevision)
            put(
                "expected_machine_configuration_revision",
                overview.machineConfigurationRevision
            )
            put("expected_management_policy_revision", overview.terminalPolicy.revision)
            put("action", request.action.name)
            put("machine_id", request.machine.id)
            put("expected_machine_stable_id", machineStableId)
            put(
                "expected_playing_registration_ids",
                JSONArray(request.machine.playing.map(ManagementRegistration::registrationId))
            )
            put(
                "expected_waiting_positions",
                registrationIdGroupsJson(
                    request.machine.waitingPositions.map { position ->
                        position.registrations.map(ManagementRegistration::registrationId)
                    }
                )
            )
            // The server refuses registration IDs on machine-level actions (结束本轮 etc.).
            put(
                "registration_ids",
                JSONArray(if (request.action.machineOnly) emptyList() else request.registrationIds)
            )
            request.profileId?.let { put("profile_id", it) }
            request.friendProfileId?.let { put("friend_profile_id", it) }
            request.displayId?.trim()?.takeIf { it.isNotEmpty() }?.let {
                put("display_id", it)
            }
            request.preference?.let { put("preference", it) }
            request.targetMachine?.let { target ->
                put("target_machine_id", target.id)
                put(
                    "expected_target_machine_stable_id",
                    target.stableId
                        ?: throw ManagementApiException(
                            409,
                            "无法确认要转入的机台，请刷新后重试。"
                        )
                )
            }
            request.sourcePositionIndex?.let { put("source_position_index", it) }
            request.destinationPositionIndex?.let { put("destination_position_index", it) }
            request.desiredWaitingPositions?.let {
                put("desired_waiting_positions", registrationIdGroupsJson(it))
            }
            request.desiredRegistrationOrder?.let {
                put("desired_registration_order", JSONArray(it))
            }
            request.noShowResolution?.let { put("no_show_resolution", it) }
            request.alsoQueuesAtPairedMachine?.let { put("also_queues_at_paired_machine", it) }
            put(
                "start_next_when_playing_becomes_empty",
                request.startNextWhenPlayingBecomesEmpty
            )
            put("advance_when_playing_empty", request.advanceWhenPlayingEmpty)
            put("reason", request.reason.trim().ifEmpty { "管理端执行现场终端队列操作" })
        }.toString()
        val connection = openConnection(
            managementPath("/api/queue-management/terminal-actions"),
            "POST"
        ).apply {
            doOutput = true
            val bytes = body.toByteArray(Charsets.UTF_8)
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            parseCommandResult(readResponse(connection, body))
        } finally {
            connection.disconnect()
        }
    }

    suspend fun queueAction(
        profileId: String?,
        operation: String,
        queueId: String,
        registration: ManagementRegistration,
        machine: ManagementMachine,
        preference: String? = null,
        targetMachine: ManagementMachine? = null,
        machineConfigurationRevision: Long,
        /** Required by SET_ALLOWS_PASSING, refused by the server for every other operation. */
        allowsPassing: Boolean? = null
    ): ManagementCommandResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("request_id", java.util.UUID.randomUUID().toString())
            profileId?.let { put("profile_id", it) }
            put("operation", operation)
            put("expected_queue_id", queueId)
            put("expected_registration_id", registration.registrationId)
            put("expected_machine_id", machine.id)
            put("expected_position", registration.position)
            put(
                "expected_fixed_pair_id",
                registration.fixedPairId ?: JSONObject.NULL
            )
            put(
                "expected_absence_status",
                when {
                    registration.deferredOnce -> "DEFER_ONE_ROUND"
                    registration.skipsOneTurn -> "SKIP_ONE_TURN"
                    registration.temporarilyAway -> "TEMPORARILY_AWAY"
                    else -> "NONE"
                }
            )
            put("expected_temporary_away_skipped_turns", registration.temporaryAwaySkippedTurns)
            put("expected_pending_check_in", registration.pendingCheckIn)
            put("expected_machine_configuration_revision", machineConfigurationRevision)
            machine.stableId?.let { put("expected_machine_stable_id", it) }
            targetMachine?.stableId?.let { put("expected_target_machine_stable_id", it) }
            targetMachine?.let { put("target_machine_id", it.id) }
            preference?.let { put("preference", it) }
            allowsPassing?.let { put("allows_passing", it) }
        }.toString()
        val connection = openConnection(
            managementPath("/api/queue-management/queue-commands"),
            "POST"
        ).apply {
            doOutput = true
            val bytes = body.toByteArray(Charsets.UTF_8)
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            parseCommandResult(readResponse(connection, body))
        } finally {
            connection.disconnect()
        }
    }

    suspend fun reorderQueue(
        queueId: String,
        machine: ManagementMachine,
        expectedOrder: List<String>,
        desiredOrder: List<String>,
        machineConfigurationRevision: Long
    ): ManagementCommandResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("request_id", java.util.UUID.randomUUID().toString())
            put("expected_queue_id", queueId)
            put("machine_id", machine.id)
            machine.stableId?.let { put("expected_machine_stable_id", it) }
            put("expected_machine_configuration_revision", machineConfigurationRevision)
            put("expected_registration_order", JSONArray(expectedOrder))
            put("registration_order", JSONArray(desiredOrder))
            put("reason", "管理端调整等待顺序")
        }.toString()
        val connection = openConnection(
            managementPath("/api/queue-management/queue-reorders"),
            "POST"
        ).apply {
            doOutput = true
            val bytes = body.toByteArray(Charsets.UTF_8)
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            parseCommandResult(readResponse(connection, body))
        } finally {
            connection.disconnect()
        }
    }

    suspend fun fetchCommand(commandId: String): ManagementCommandResult = withContext(Dispatchers.IO) {
        val connection = openConnection("${commandEndpoint()}/$commandId", "GET")
        try {
            parseCommandResult(readResponse(connection))
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Sends only the fields given (2026-12-13): the server keeps every other field as it holds it
     * now, so an edit never puts back a value the player changed since the last refresh.
     */
    suspend fun updateProfile(
        profileId: String,
        nickname: String? = null,
        gender: String? = null,
        defaultPreference: String? = null,
        qqVisibility: String? = null,
        terminalEditingAllowed: Boolean? = null,
        visitedVenuesPublic: Boolean? = null,
        venueVisitVisibility: VenueVisitVisibility? = null
    ): ManagementCommandResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("request_id", java.util.UUID.randomUUID().toString())
            nickname?.let { put("nickname", it.trim()) }
            gender?.let { put("gender", it) }
            defaultPreference?.let { put("default_preference", it) }
            qqVisibility?.let { put("qq_visibility", it) }
            terminalEditingAllowed?.let { put("terminal_editing_allowed", it) }
            venueVisitVisibility?.let { put("venue_visit_visibility", it.name) }
            visitedVenuesPublic?.let { put("visited_venues_public", it) }
        }.toString()
        val connection = openConnection(
            managementPath("/api/queue-management/profiles/$profileId"),
            "PATCH"
        ).apply {
            doOutput = true
            val bytes = body.toByteArray(Charsets.UTF_8)
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            parseCommandResult(readResponse(connection, body))
        } finally {
            connection.disconnect()
        }
    }

    suspend fun deleteProfile(
        profileId: String,
        expectedProfileRevision: Long,
        expectedUpdatedAtMillis: Long,
        reason: String = "管理端删除玩家资料"
    ): ManagementCommandResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("request_id", java.util.UUID.randomUUID().toString())
            put("expected_profile_revision", expectedProfileRevision)
            put("expected_updated_at", expectedUpdatedAtMillis)
            put("reason", reason.trim().ifEmpty { "管理端删除玩家资料" })
            put("confirm", true)
        }.toString()
        val connection = openConnection(
            managementPath("/api/queue-management/profiles/$profileId"),
            "DELETE"
        ).apply {
            doOutput = true
            val bytes = body.toByteArray(Charsets.UTF_8)
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            parseCommandResult(readResponse(connection, body))
        } finally {
            connection.disconnect()
        }
    }

    suspend fun updatePassword(
        profileId: String,
        password: String,
        confirmation: String
    ): String = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("new_password", password)
            put("new_password_confirmation", confirmation)
        }.toString()
        val connection = openConnection(
            managementPath("/api/queue-management/profiles/$profileId/password"),
            "POST"
        ).apply {
            doOutput = true
            val bytes = body.toByteArray(Charsets.UTF_8)
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            val source = JSONObject(readResponse(connection, body))
            source.optionalString("detail") ?: "玩家账户密码已修改。"
        } finally {
            connection.disconnect()
        }
    }

    suspend fun updateTerminalPolicy(
        expectedQueueId: String,
        expectedPolicyRevision: Long,
        managementAppBound: Boolean,
        allowOnlineRegistration: Boolean,
        allowDeferOneRound: Boolean,
        allowTemporaryLeave: Boolean,
        oneBotSyncEnabled: Boolean,
        reason: String
    ): ManagementCommandResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("request_id", java.util.UUID.randomUUID().toString())
            put("expected_queue_id", expectedQueueId)
            put("expected_policy_revision", expectedPolicyRevision)
            put("management_app_bound", managementAppBound)
            put("allow_online_registration", allowOnlineRegistration)
            put("allow_defer_one_round", allowDeferOneRound)
            put("allow_temporary_leave", allowTemporaryLeave)
            put("onebot_sync_enabled", oneBotSyncEnabled)
            put("reason", reason.trim().ifEmpty { "管理端更新接管的设置" })
        }.toString()
        val connection = openConnection(
            managementPath("/api/queue-management/terminal-policy"),
            "PATCH"
        ).apply {
            doOutput = true
            val bytes = body.toByteArray(Charsets.UTF_8)
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            parseCommandResult(readResponse(connection, body))
        } finally {
            connection.disconnect()
        }
    }

    suspend fun updateRegistrationAvailability(
        expectedQueueId: String,
        expectedQueueRevision: Long,
        expectedPolicyRevision: Long,
        expectedMachineConfigurationRevision: Long,
        expectedRegistrationOpen: Boolean,
        registrationOpen: Boolean,
        expectedRegistrationIds: List<String>,
        confirmClearQueue: Boolean,
        reason: String
    ): ManagementCommandResult = submitManagementCommand(
        path = "/api/queue-management/registration-availability",
        body = JSONObject().apply {
            put("request_id", java.util.UUID.randomUUID().toString())
            put("expected_queue_id", expectedQueueId)
            put("expected_queue_revision", expectedQueueRevision)
            put("expected_management_policy_revision", expectedPolicyRevision)
            put("expected_machine_configuration_revision", expectedMachineConfigurationRevision)
            put("expected_registration_open", expectedRegistrationOpen)
            put("registration_open", registrationOpen)
            put("expected_registration_ids", JSONArray(expectedRegistrationIds.sorted()))
            put("confirm_clear_queue", confirmClearQueue)
            put("reason", reason.trim().ifEmpty {
                if (registrationOpen) "管理端开启登记排队" else "管理端关闭登记排队"
            })
        }
    )

    suspend fun updateTerminalSettings(
        expectedQueueId: String,
        expectedSettingsRevision: Long,
        expectedPolicyRevision: Long,
        expectedMachineConfigurationRevision: Long,
        expectedRegistrationOpen: Boolean,
        showCommonPlayPreview: Boolean,
        businessHours: BusinessHoursSettings,
        machineGroups: List<MachineGroupConfiguration>,
        defaultMachineGroupId: String,
        machines: List<ManagementMachine>,
        reason: String,
        pairedMachineQueue: PairedMachineQueueConfiguration? = null
    ): ManagementCommandResult = submitManagementCommand(
        path = "/api/queue-management/terminal-settings",
        body = JSONObject().apply {
            put("request_id", java.util.UUID.randomUUID().toString())
            put("expected_queue_id", expectedQueueId)
            put("expected_settings_revision", expectedSettingsRevision)
            put("expected_policy_revision", expectedPolicyRevision)
            put("expected_machine_configuration_revision", expectedMachineConfigurationRevision)
            put("expected_registration_open", expectedRegistrationOpen)
            put("show_common_play_preview", showCommonPlayPreview)
            put("business_hours", businessHours.toVenueSettingsJson())
            put("machine_groups", JSONArray().apply {
                machineGroups.forEach { group ->
                    put(JSONObject().apply {
                        put("id", group.id)
                        put("name", group.name)
                    })
                }
            })
            put("default_machine_group_id", defaultMachineGroupId)
            put("machines", JSONObject().apply {
                machines.forEach { machine ->
                    put(machine.id, machine.toTerminalSettingsJson())
                }
            })
            // Left out when the terminal does not report the setting; it then keeps its own.
            pairedMachineQueue?.let { settings ->
                put(
                    "paired_machine_queue_settings",
                    JSONObject().apply {
                        put("enabled", settings.enabled)
                        put(
                            "pairs",
                            JSONArray().apply {
                                settings.pairs.forEach { (first, second) ->
                                    put(JSONArray().apply { put(first); put(second) })
                                }
                            }
                        )
                    }
                )
            }
            put("reason", reason.trim().ifEmpty { "管理端更新终端设置" })
        }
    )

    suspend fun updateMachineStatus(
        expectedQueueId: String,
        expectedPolicyRevision: Long,
        expectedMachineConfigurationRevision: Long,
        machine: ManagementMachine,
        operational: Boolean,
        stopReason: String?,
        stopReasonDetail: String?,
        reason: String
    ): ManagementCommandResult = submitManagementCommand(
        path = "/api/queue-management/machine-status",
        body = JSONObject().apply {
            put("request_id", java.util.UUID.randomUUID().toString())
            put("expected_queue_id", expectedQueueId)
            put("expected_management_policy_revision", expectedPolicyRevision)
            put("expected_machine_configuration_revision", expectedMachineConfigurationRevision)
            put("machine_id", machine.id)
            put("expected_machine_stable_id", machine.stableId)
            put("expected_operational", machine.operational)
            put("operational", operational)
            put("stop_reason", stopReason ?: JSONObject.NULL)
            put("stop_reason_detail", stopReasonDetail ?: JSONObject.NULL)
            put("reason", reason.trim().ifEmpty {
                if (operational) "管理端恢复机台" else "管理端停止机台"
            })
        }
    )

    private suspend fun submitManagementCommand(
        path: String,
        body: JSONObject
    ): ManagementCommandResult = withContext(Dispatchers.IO) {
        val serialized = body.toString()
        val connection = openConnection(managementPath(path), "PATCH").apply {
            doOutput = true
            val bytes = serialized.toByteArray(Charsets.UTF_8)
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            parseCommandResult(readResponse(connection, serialized))
        } finally {
            connection.disconnect()
        }
    }

    /**
     * A request of the management additions (ManagementAdditionsApi.kt): [path] under the server
     * root, [body] sent as JSON (null sends none). Returns the answer's text; a refusal throws
     * [ManagementApiException] with the server's sentence and code.
     */
    suspend fun call(method: String, path: String, body: JSONObject? = null): String = withContext(Dispatchers.IO) {
        val serialized = body?.toString()
        val connection = openConnection(managementPath(path), method).apply {
            if (serialized != null) {
                doOutput = true
                val bytes = serialized.toByteArray(Charsets.UTF_8)
                setFixedLengthStreamingMode(bytes.size)
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            readResponse(connection, serialized)
        } finally {
            connection.disconnect()
        }
    }

    /** The public version list of the venue server (/api/versions), as raw JSON. */
    fun versions(): String {
        val connection = openConnection(managementPath("/api/versions"), "GET")
        try {
            return readResponse(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun overviewEndpoint(): String = managementPath("/api/queue-management/overview")

    private fun commandEndpoint(): String = managementPath("/api/queue-management/commands")

    private fun managementPath(path: String): String {
        val base = normalizedEndpoint.trimEnd('/')
        val root = when {
            base.contains("/api/queue-status") -> base.substringBefore("/api/queue-status")
            base.contains("/api/queue-management") -> base.substringBefore("/api/queue-management")
            base.endsWith("/api") -> base.removeSuffix("/api")
            else -> base
        }.trimEnd('/')
        return root + path
    }

    private fun openConnection(endpoint: String, method: String): HttpURLConnection =
        (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = NETWORK_TIMEOUT_MILLIS
            readTimeout = NETWORK_TIMEOUT_MILLIS
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
            testSessionId?.let { setRequestProperty(MANAGEMENT_TEST_SESSION_HEADER, it) }
            venueId?.let { setRequestProperty("X-Queue-Venue-ID", it) }
        }

    private fun readResponse(connection: HttpURLConnection, requestBody: String? = null): String {
        if (requestBody != null) {
            connection.outputStream.use { it.write(requestBody.toByteArray(Charsets.UTF_8)) }
        }
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (status !in 200..299) {
            val answer = runCatching { JSONObject(body) }.getOrNull()
            val detail = answer?.optString("error")
                ?.takeIf { it.isNotBlank() }
                ?: "服务端返回错误（HTTP ${status}），请稍后重试。"
            val code = answer?.takeIf { it.has("code") && !it.isNull("code") }?.optString("code")?.takeIf { it.isNotBlank() }
            // Never answered from the venue's data instead: the app goes back to it itself.
            if (code == MANAGEMENT_TEST_SESSION_ENDED && testSessionId != null) onTestEnded?.invoke()
            throw ManagementApiException(status, detail, code, body)
        }
        return body
    }

    private companion object {
        const val NETWORK_TIMEOUT_MILLIS = 15_000
    }
}

internal fun parseOverview(response: String): ManagementOverview {
    val source = JSONObject(response)
    val venue = source.optJSONObject("venue") ?: JSONObject()
    val terminal = source.optJSONObject("terminal") ?: JSONObject()
    val queue = source.optJSONObject("queue") ?: JSONObject()
    val machines = queue.optJSONArray("machines")?.let(::parseMachines).orEmpty()
    val profiles = source.optJSONArray("profiles")?.let(::parseProfiles).orEmpty()
    val capabilities = source.optJSONObject("capabilities") ?: JSONObject()
    val queueRules = queue.optJSONObject("queue_rules")?.let { rules ->
        buildMap {
            rules.keys().forEach { key -> put(key, rules.optBoolean(key, false)) }
        }
    }.orEmpty()
    val policy = queue.optJSONObject("terminal_policy") ?: JSONObject()
    val terminalSettingsSource = queue.optJSONObject("terminal_settings") ?: JSONObject()
    val parsedGroups = terminalSettingsSource.optJSONArray("machine_groups")?.let { groups ->
        buildList {
            repeat(groups.length()) { index ->
                val group = groups.optJSONObject(index) ?: return@repeat
                val id = group.optionalString("id") ?: return@repeat
                add(MachineGroupConfiguration(id, group.optString("name", "分组 ${index + 1}")))
            }
        }
    }.orEmpty()
    val businessHours = terminalSettingsSource.optJSONObject("business_hours")
        ?.toBusinessHoursSettingsOrNull()
        ?: BusinessHoursSettings()
    return ManagementOverview(
        venueId = venue.optionalString("id"),
        venueDisabled = venue.optString("status") == "DISABLED",
        testSession = source.optJSONObject("test_session")?.let {
            ManagementTestSession(
                thisTerminal = it.optBoolean("this_terminal", false),
                sessionId = it.optionalString("session_id"),
                ready = it.optBoolean("ready", false),
                viewing = it.optBoolean("viewing", false)
            )
        },
        // venue.name is null until it is filled in; optString would turn that into "null".
        venueName = venue.optionalString("name") ?: "未命名机厅",
        venueNamed = venue.optionalString("name") != null,
        venueCode = venue.optionalString("code"),
        terminalName = terminal.optionalString("name"),
        terminalOnline = terminal.optBoolean("online", false),
        terminalLastSeenAtMillis = terminal.optionalLong("last_seen_at"),
        queueId = queue.optString("queue_id"),
        queueRevision = queue.optLong("revision", 0L),
        machineConfigurationRevision = queue.optLong("machine_configuration_revision", 1L),
        receivedAtMillis = queue.optLong("received_at", 0L),
        handledCommandIds = queue.optJSONArray("handled_command_ids")?.let { ids ->
            (0 until ids.length()).mapNotNull { ids.optString(it).trim().lowercase().takeIf(String::isNotEmpty) }.toSet()
        },
        // The additions of management-additions-api (二, 四, 六, 八), all optional.
        pendingCommandCount = (source.takeIf { it.has("pending_command_count") } ?: queue)
            .optInt("pending_command_count", 0).coerceAtLeast(0),
        terminalStatus = source.optJSONObject("terminal_status")?.let(::parseManagementTerminalStatus),
        rollback = source.optJSONObject("rollback")?.let(::parseManagementRollbackInfo),
        logDates = source.optJSONArray("log_dates")?.let(::parseManagementLogDates).orEmpty(),
        playerQueueActions = source.optJSONObject("player_queue_actions")?.let(::parseManagementPlayerQueueActionsState),
        registrationOpen = queue.optBoolean("registration_open", true),
        queueRules = queueRules,
        terminalPolicy = ManagementTerminalPolicy(
            supported = policy.optBoolean("supported", false),
            managementAppBound = policy.optBoolean("management_app_bound", false),
            revision = policy.optLong("revision", 0L).coerceAtLeast(0L),
            allowOnlineRegistration = policy.optBoolean(
                "allow_online_registration",
                queueRules["allow_online_registration"] ?: true
            ),
            allowDeferOneRound = policy.optBoolean(
                "allow_defer_one_round",
                queueRules["allow_defer_one_round"] ?: true
            ),
            allowTemporaryLeave = policy.optBoolean(
                "allow_temporary_leave",
                queueRules["allow_temporary_leave"] ?: true
            ),
            oneBotSyncEnabled = policy.optBoolean("onebot_sync_enabled", false)
        ),
        terminalSettings = ManagementTerminalSettings(
            supported = terminalSettingsSource.optBoolean("supported", false),
            revision = terminalSettingsSource.optLong("revision", 0L).coerceAtLeast(0L),
            showCommonPlayPreview = terminalSettingsSource.optBoolean("show_common_play_preview", true),
            registrationControlOpen = queue.optBoolean("registration_open", true),
            businessHours = businessHours,
            machineGroups = parsedGroups.ifEmpty {
                listOf(MachineGroupConfiguration(DEFAULT_MACHINE_GROUP_ID, DEFAULT_MACHINE_GROUP_NAME))
            },
            defaultMachineGroupId = terminalSettingsSource.optString(
                "default_machine_group_id",
                DEFAULT_MACHINE_GROUP_ID
            ),
            pairedMachineQueue = terminalSettingsSource
                .optJSONObject("paired_machine_queue_settings")
                ?.let(::parsePairedMachineQueueConfiguration)
        ),
        machines = machines,
        profiles = profiles,
        capabilities = ManagementCapabilities(
            queueReadAll = capabilities.optBoolean("QUEUE_READ_ALL", true),
            queueEditAll = capabilities.optBoolean("QUEUE_EDIT_ALL", true),
            queueReorder = capabilities.optBoolean("QUEUE_REORDER", true),
            registrationControl = capabilities.optBoolean("REGISTRATION_CONTROL", false),
            machineStatusEdit = capabilities.optBoolean("MACHINE_STATUS_EDIT", false),
            machineConfigurationEdit = capabilities.optBoolean("MACHINE_CONFIGURATION_EDIT", false),
            businessHoursEdit = capabilities.optBoolean("BUSINESS_HOURS_EDIT", false),
            commonPlayPreviewEdit = capabilities.optBoolean("COMMON_PLAY_PREVIEW_EDIT", false),
            pairedMachineQueueEdit = capabilities.optBoolean("PAIRED_MACHINE_QUEUE_EDIT", false),
            allowsPassingEdit = capabilities.optBoolean("ALLOWS_PASSING_EDIT", false),
            fixedPairPassingEdit = capabilities.optBoolean("FIXED_PAIR_PASSING_EDIT", false),
            profileReadPrivate = capabilities.optBoolean("PROFILE_READ_PRIVATE", true),
            profileEditAll = capabilities.optBoolean("PROFILE_EDIT_ALL", true),
            profileDelete = capabilities.optBoolean("PROFILE_DELETE", false),
            profileResetPassword = capabilities.optBoolean("PROFILE_RESET_PASSWORD", true),
            terminalPolicyEdit = capabilities.optBoolean("TERMINAL_POLICY_EDIT", true),
            auditRead = capabilities.optBoolean("AUDIT_READ", true),
            commandQueue = capabilities.optBoolean("COMMAND_QUEUE", false),
            venueNamesEdit = capabilities.optBoolean("VENUE_NAMES_EDIT", false),
            terminalSizeEdit = capabilities.optBoolean("TERMINAL_SIZE_EDIT", false),
            terminalUpdateCheck = capabilities.optBoolean("TERMINAL_UPDATE_CHECK", false),
            profileCreate = capabilities.optBoolean("PROFILE_CREATE", false),
            profileQqEdit = capabilities.optBoolean("PROFILE_QQ_EDIT", false),
            playerAccountUnbind = capabilities.optBoolean("PLAYER_ACCOUNT_UNBIND", false),
            playerAccountSignOut = capabilities.optBoolean("PLAYER_ACCOUNT_SIGN_OUT", true),
            batchTemporaryRegistrations = capabilities.optBoolean("BATCH_TEMPORARY_REGISTRATIONS", false),
            queueRollback = capabilities.optBoolean("QUEUE_ROLLBACK", false)
        )
    )
}

private fun parseMachines(source: JSONArray): List<ManagementMachine> = buildList {
    repeat(source.length()) { index ->
        val machine = source.optJSONObject(index) ?: return@repeat
        val machineId = machine.optString("id")
        val playing = machine.optJSONArray("playing")?.let { registrations ->
            parseRegistrations(registrations, "PLAYING", null)
        }.orEmpty()
        val waitingPositions = buildList {
            val positions = machine.optJSONArray("waiting_positions") ?: JSONArray()
            repeat(positions.length()) { positionIndex ->
                val position = positions.optJSONObject(positionIndex) ?: return@repeat
                val queuePosition = position.optInt("index", positionIndex + 1)
                val registrations = position.optJSONArray("registrations")?.let {
                    parseRegistrations(it, "WAITING", queuePosition)
                }.orEmpty()
                if (registrations.isNotEmpty()) {
                    add(
                        ManagementWaitingPosition(
                            index = queuePosition,
                            registrations = registrations,
                            estimatedWaitMinutes = position.optInt(
                                "estimated_wait_minutes",
                                -1
                            ).takeIf { it >= 0 },
                            commonPlayPreview = position.optionalString("common_play_preview"),
                            estimatedWaitUncertain = position.optBoolean(
                                "estimated_wait_uncertain",
                                false
                            )
                        )
                    )
                }
            }
        }
        add(
            ManagementMachine(
                id = machineId,
                name = machine.optString("name", "机台 $machineId"),
                stableId = machine.optionalString("stable_id"),
                groupId = machine.optString("group_id", DEFAULT_MACHINE_GROUP_ID),
                capacity = machine.optJSONObject("configuration")
                    ?.optInt("capacity", 2)
                    ?.coerceIn(1, 2)
                    ?: 2,
                operational = machine.optBoolean("operational", false),
                stopReason = machine.optionalString("stop_reason"),
                stopReasonDetail = machine.optionalString("stop_reason_detail"),
                configuration = machine.optJSONObject("configuration")?.let(::parseMachineConfiguration)
                    ?: MachineConfiguration(
                        remark = machine.optString("remark", machine.optString("name", "机台 $machineId"))
                    ),
                registrationCount = machine.optInt(
                    "registration_count",
                    playing.size + waitingPositions.sumOf { it.registrations.size }
                ),
                playingStartedAtMillis = machine.optionalLong("playing_started_at"),
                playing = playing,
                waitingPositions = waitingPositions,
                pairedMachineId = machine.optionalString("paired_machine_id"),
                // 0 is a wait too (现在可以游玩), so not optionalLong, which drops it.
                newRegistrationWaitMinutes = if (machine.isNull("new_registration_estimated_wait_minutes")) {
                    null
                } else {
                    machine.optInt("new_registration_estimated_wait_minutes", 0).coerceAtLeast(0)
                },
                pairedWaitingPositions = machine.optJSONArray("paired_waiting_positions")?.let(::parsePairedWaitingPositions)
            )
        )
    }
}

private fun parseMachineConfiguration(source: JSONObject): MachineConfiguration = MachineConfiguration(
    remark = source.optString("remark", ""),
    gameType = runCatching { MachineGameType.valueOf(source.optString("game_type", MachineGameType.MAIMAI_DX.name)) }
        .getOrDefault(MachineGameType.MAIMAI_DX),
    customGameType = source.optionalString("custom_game_type").orEmpty(),
    server = runCatching { MachineServer.valueOf(source.optString("server", MachineServer.HIDDEN.name)) }
        .getOrDefault(MachineServer.HIDDEN),
    customServer = source.optionalString("custom_server").orEmpty(),
    gameVersion = source.optionalString("game_version").orEmpty(),
    showGameVersion = source.optBoolean("game_version_visible", false),
    capacity = source.optInt("capacity", DEFAULT_MACHINE_CAPACITY).coerceIn(1, 2),
    soloRoundMinutes = source.optInt("solo_round_minutes", DEFAULT_SOLO_ROUND_MINUTES),
    sharedRoundMinutes = source.optInt("shared_round_minutes", DEFAULT_SHARED_ROUND_MINUTES)
)

private fun parsePairedMachineQueueConfiguration(
    source: JSONObject
): PairedMachineQueueConfiguration? = runCatching {
    val pairs = source.getJSONArray("pairs")
    PairedMachineQueueConfiguration(
        enabled = source.getBoolean("enabled"),
        pairs = List(pairs.length()) { index ->
            val pair = pairs.getJSONArray(index)
            check(pair.length() == 2)
            pair.getString(0) to pair.getString(1)
        }
    )
}.getOrNull()

private fun parseRegistrations(
    source: JSONArray,
    position: String,
    waitingPosition: Int?
): List<ManagementRegistration> = buildList {
    repeat(source.length()) { index ->
        val registration = source.optJSONObject(index) ?: return@repeat
        add(
            ManagementRegistration(
                registrationId = registration.optString("registration_id"),
                displayId = registration.optString("display_id", "未命名登记"),
                profileId = registration.optionalString("profile_id"),
                qqNumber = registration.optionalString("qq_number"),
                preference = registration.optString("preference", "SOLO"),
                position = position,
                waitingPosition = waitingPosition,
                pendingCheckIn = registration.optBoolean("online_registration_pending_check_in", false),
                deferredOnce = registration.optBoolean("deferred_once", false),
                temporarilyAway = registration.optBoolean("temporarily_away", false),
                fixedPair = registration.optBoolean("fixed_pair", false),
                fixedPairId = registration.optionalString("fixed_pair_id"),
                temporaryAwaySkippedTurns = registration.optInt(
                    "temporary_away_skipped_turns", 0
                ).coerceIn(0, 3),
                alsoQueuesAtPairedMachine = registration.optBoolean(
                    "also_queues_at_paired_machine", false
                ),
                skipsPairedMachineThisRound = registration.optBoolean(
                    "skips_paired_machine_this_round", false
                ),
                skipsOneTurn = registration.optBoolean("skips_one_turn", false),
                deferOneRoundUsed = registration.optBoolean("defer_one_round_used", false),
                onlineRegistrationNotPlayed = registration.optBoolean("online_registration_not_played", false),
                registrationType = registration.optString("registration_type", "TEMPORARY"),
                createdAtMillis = registration.optionalLong("created_at"),
                onlineCheckInStartedAtMillis = registration.optionalLong("online_check_in_started_at"),
                allowsPassing = registration.optBoolean("allows_passing", false),
                noShowCount = registration.optInt("no_show_count", 0).coerceAtLeast(0),
                lastNoShowActionWasDefer = registration.optBoolean("last_no_show_action_was_defer", false),
                nextGroup = if (registration.has("next_group")) registration.optBoolean("next_group") else null,
                pairedArrangementAnnounced = registration.optBoolean("paired_arrangement_announced", false),
                pairedArrangementNotBeforeMillis = registration.optionalLong("paired_arrangement_not_before"),
                lastPlayedAtMillis = registration.optionalLong("last_played_at"),
                lastPlayedKnown = registration.has("last_played_at"),
                passingOver = registration.optJSONArray("passing_over")?.let { ids ->
                    (0 until ids.length()).mapNotNull { ids.optString(it).takeIf(String::isNotBlank) }
                }.orEmpty()
            )
        )
    }
}

private fun parseProfiles(source: JSONArray): List<ManagementProfile> = buildList {
    repeat(source.length()) { index ->
        val profile = source.optJSONObject(index) ?: return@repeat
        add(
            ManagementProfile(
                id = profile.optString("profile_id"),
                publicPlayerId = profile.optionalString("public_player_id"),
                nickname = profile.optString("nickname", "未命名玩家"),
                gender = profile.optString("gender", "UNDISCLOSED"),
                defaultPreference = profile.optString("default_preference", "ASK_EVERY_TIME"),
                qqNumber = profile.optionalString("qq_number"),
                qqVisibility = profile.optString("qq_visibility", "TERMINAL_ONLY"),
                webAccountBound = profile.optBoolean("web_account_bound", false),
                accountSessionCount = profile.optInt("account_session_count", -1).takeIf { it >= 0 },
                memoryDeviceCount = profile.optInt("memory_device_count", -1).takeIf { it >= 0 },
                playerQueueActionsBlocked = profile.opt("player_queue_actions_blocked") as? Boolean,
                terminalEditingAllowed = profile.optBoolean("terminal_editing_allowed", true),
                visitedVenuesPublic = profile.optBoolean("visited_venues_public", true),
                venueVisitVisibility = profile.optString("venue_visit_visibility", "")
                    .let { raw ->
                        VenueVisitVisibility.entries.firstOrNull { it.name == raw }
                            ?: if (profile.optBoolean("visited_venues_public", true)) VenueVisitVisibility.FULL
                            else VenueVisitVisibility.PRIVATE
                    },
                profileRevision = profile.optLong("profile_revision", 1L),
                updatedAtMillis = profile.optLong("updated_at", 0L),
                avatarUrl = profile.optionalString("avatar_url"),
                usageCount = profile.optInt("usage_count", 0),
                lastUsedAtMillis = profile.optionalLong("last_used_at"),
                setupVersion = profile.optInt("setup_version", 0)
            )
        )
    }
}

/** paired_waiting_positions as the server stores it (normalize_paired_waiting_positions). */
internal fun parsePairedWaitingPositions(positions: JSONArray): List<ManagementPairedWaitingPosition> =
    (0 until positions.length()).mapNotNull { index ->
        val position = positions.optJSONObject(index) ?: return@mapNotNull null
        val entries = position.optJSONArray("registrations")?.let { values ->
            (0 until values.length()).mapNotNull { entryIndex ->
                val entry = values.optJSONObject(entryIndex) ?: return@mapNotNull null
                val id = entry.optString("registration_id").takeIf(String::isNotBlank) ?: return@mapNotNull null
                ManagementPairedEntry(id, entry.optBoolean("paired_place_preview", false))
            }
        }.orEmpty()
        val minutes = if (position.isNull("estimated_wait_minutes")) null else position.optInt("estimated_wait_minutes")
        ManagementPairedWaitingPosition(
            entries = entries,
            estimatedWaitMinutes = minutes,
            // Uncertain only says something about minutes that are there.
            estimatedWaitUncertain = minutes != null && position.optBoolean("estimated_wait_uncertain", false),
            commonPlayPreviewId = position.optJSONObject("common_play_preview")
                ?.optString("registration_id")?.takeIf(String::isNotBlank)
        )
    }

internal fun parseCommandResult(response: String): ManagementCommandResult {
    val source = JSONObject(response)
    return ManagementCommandResult(
        commandId = source.optString("command_id"),
        status = source.optString("status", "PENDING"),
        detail = source.optionalString("result_detail") ?: source.optionalString("error"),
        completedAtMillis = if (source.isNull("completed_at")) null else source.optLong("completed_at"),
        resultSource = source.optionalString("result_source"),
        resultPayload = source.optJSONObject("result_payload")?.toString()
    )
}

internal fun parseLogs(response: String): ManagementLogsPage {
    val source = JSONObject(response)
    val logs = source.optJSONArray("logs") ?: JSONArray()
    val parsed = buildList {
        repeat(logs.length()) { index ->
            val log = logs.optJSONObject(index) ?: return@repeat
            val registrationIds = log.optJSONArray("registration_ids")?.let { ids ->
                buildList {
                    repeat(ids.length()) { idIndex ->
                        ids.optString(idIndex).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }.orEmpty()
            add(
                ManagementLogEntry(
                    cursor = log.optLong("cursor", 0L),
                    eventId = log.optString("event_id"),
                    occurredAtMillis = log.optLong("occurred_at", 0L), // already milliseconds
                    machineId = log.optionalString("machine_id"),
                    machineName = log.optionalString("machine_name"),
                    type = log.optString("type"),
                    title = log.optString("title", "队列事件"),
                    detail = log.optString("detail"),
                    operationSource = log.optString("operation_source", "UNKNOWN"),
                    registrationIds = registrationIds,
                    kind = log.optionalString("kind"),
                    visibility = log.optionalString("visibility"),
                    queueId = log.optionalString("queue_id"),
                    operation = log.optionalString("operation")?.trim()?.uppercase()
                        ?.takeIf { Regex("^[A-Z][A-Z_]*$").matches(it) },
                    parentEventId = log.optionalString("parent_event_id")?.trim()?.takeIf { it.isNotEmpty() },
                    subjects = managementLogSubjects(log.optJSONArray("subjects")),
                    hasLayout = log.optBoolean("has_layout", false),
                    actorProfileId = log.optionalString("actor_profile_id")?.trim()?.takeIf { it.isNotEmpty() },
                    actorName = log.optionalString("actor_name")?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
        }
    }
    return ManagementLogsPage(
        logs = parsed,
        nextCursor = source.optLong("next_cursor", 0L).takeIf { it > 0L }
    )
}

internal fun MachineConfiguration.toTerminalSettingsJson(): JSONObject = JSONObject().apply {
    put("game_type", gameType.name)
    put("custom_game_type", customGameType.trim().ifBlank { JSONObject.NULL })
    put("server", server.name)
    put("custom_server", customServer.trim().ifBlank { JSONObject.NULL })
    put("game_version", gameVersion.trim().ifBlank { JSONObject.NULL })
    put("game_version_visible", showGameVersion)
    put("capacity", capacity.coerceIn(1, 2))
    put("solo_round_minutes", soloRoundMinutes)
    put("shared_round_minutes", sharedRoundMinutes)
}

private fun ManagementMachine.toTerminalSettingsJson(): JSONObject = JSONObject().apply {
    // Tidied as the terminal tidies its own (a server only for game types that have one, 其他
    // for an empty custom name…), so a changed game type is never refused by the server.
    val tidied = MachineId.entries.firstOrNull { it.name == id }
        ?.let { normalizeMachineConfiguration(it, configuration) }
        ?: configuration
    put("stable_id", stableId ?: JSONObject.NULL)
    put("group_id", groupId)
    put("remark", configuration.remark.trim())
    put("configuration", tidied.toTerminalSettingsJson())
}

private fun JSONObject.optionalString(name: String): String? =
    if (!has(name) || isNull(name)) null else optString(name).trim().takeIf { it.isNotEmpty() }

private fun JSONObject.optionalLong(name: String): Long? =
    if (!has(name) || isNull(name)) null else optLong(name).takeIf { it > 0L }

private fun registrationIdGroupsJson(groups: List<List<String>>): JSONArray =
    JSONArray().apply {
        groups.forEach { group -> put(JSONArray(group)) }
    }

private val MANAGEMENT_LOG_OUTCOMES = setOf(
    "UNCHANGED", "PLAYING", "PENDING_CHECK_IN", "POSTPONED", "NO_SHOW", "NEW", "REMOVED", "ENDED"
)

/** The name tiles of an entry, as the website reads them (normalizeLogSubjects); a broken one is left out. */
internal fun managementLogSubjects(source: JSONArray?): List<ManagementLogSubject> = buildList {
    if (source == null) return@buildList
    repeat(source.length()) { index ->
        val item = source.optJSONObject(index) ?: return@repeat
        val ids = item.optJSONArray("registration_ids") ?: return@repeat
        val names = item.optJSONArray("names") ?: return@repeat
        val outcome = item.optString("outcome").uppercase()
        if (ids.length() == 0 || ids.length() != names.length() || outcome !in MANAGEMENT_LOG_OUTCOMES) return@repeat
        add(
            ManagementLogSubject(
                List(ids.length()) { ids.opt(it).toString() },
                List(names.length()) { names.opt(it).toString() },
                outcome
            )
        )
    }
}

/** The queue right after an entry (normalizeLogLayout of the website), as the shared diagram draws it. */
internal fun managementLogLayout(source: JSONObject?): List<LogDiagramMachine>? {
    val machines = source?.optJSONArray("machines") ?: return null
    val parsed = buildList {
        repeat(machines.length()) { index ->
            val machine = machines.optJSONObject(index) ?: return@repeat
            val name = machine.optString("name").trim()
            val positions = machine.optJSONArray("positions") ?: return@repeat
            if (name.isEmpty()) return@repeat
            add(
                LogDiagramMachine(
                    name,
                    buildList {
                        repeat(positions.length()) { positionIndex ->
                            val position = positions.optJSONObject(positionIndex) ?: return@repeat
                            val label = position.optString("label").trim()
                            if (label.isEmpty()) return@repeat
                            val tiles = position.optJSONArray("tiles") ?: JSONArray()
                            add(
                                LogDiagramPosition(
                                    label = label,
                                    previous = position.optionalString("previous")?.trim()?.takeIf { it.isNotEmpty() },
                                    playing = position.optBoolean("playing", false),
                                    departed = position.optBoolean("departed", false),
                                    tiles = buildList {
                                        repeat(tiles.length()) { tileIndex ->
                                            val tile = tiles.optJSONObject(tileIndex) ?: return@repeat
                                            val tileName = tile.optString("name").trim()
                                            if (tileName.isEmpty()) return@repeat
                                            add(
                                                LogDiagramTile(
                                                    tileName,
                                                    tile.optString("state").trim(),
                                                    LogDiagramTone.of(tile.optString("tone", "NORMAL").uppercase()),
                                                    tile.optBoolean("involved", false)
                                                )
                                            )
                                        }
                                    }
                                )
                            )
                        }
                    }
                )
            )
        }
    }
    return parsed.takeIf { it.isNotEmpty() }
}

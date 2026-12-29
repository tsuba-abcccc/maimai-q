package com.abcccc.maimaiqueue

import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 回溯排队状态 (docs/plans/management-additions-2026-12.md 六, interface in
 * docs/plans/management-additions-api-2026-12.md 六): the terminal keeps the whole queue state
 * after each queue entry of its log, for the current queue since registration opened, so that
 * 管理端 can put the queue back to how it was right after one of them.
 */
internal const val MAX_ROLLBACK_STATES = 500

/** The reasons 管理端 shows when the terminal does not roll back (contract 六, verbatim). */
internal const val ROLLBACK_REGISTRATION_CLOSED = "当前未使用登记排队，无法回溯。"
internal const val ROLLBACK_STATE_NOT_SAVED = "现场终端没有保存这项操作时的排队状态，无法回溯。"
internal const val ROLLBACK_OTHER_QUEUE = "现场终端已开始新的队列，无法回溯。"
internal const val ROLLBACK_CHANGED_MEANWHILE =
    "排队状态在确认期间有新的变动，本次回溯未执行。请重新查看回溯后的变化。"
internal const val ROLLBACK_NOTHING_AFTER = "这是最新的一项操作，排队状态无需回溯。"
internal const val ROLLBACK_NOT_POSSIBLE = "现场终端无法恢复这项操作时的排队状态。"
internal const val ROLLBACK_SAME_AS_NOW = "当前排队状态与这项操作刚完成时相同，无需回溯。"
internal const val ROLLBACK_MISSED_CHECK_IN_REASON = "这份登记因未签到已自动移除，本次回溯不会将其恢复。"
internal const val ROLLBACK_REJOINED_REASON = "这名玩家此后已重新加入排队，本次回溯将保留其当前的登记。"
internal const val ROLLBACK_SAME_NAME_REASON = "当前队列中已有同名的登记，本次回溯不会恢复这份登记。"

/** The title of the entry the terminal writes when it restores its queue after a restart. */
internal const val QUEUE_RESTORED_AFTER_RESTART_TITLE = "上次队列已恢复"
internal const val ROLLBACK_LOG_TITLE = "排队状态已回溯"

/** What a player is told when a registration ends; the last of them says how it ended. */
private val ENDING_NOTICES = setOf(
    PlayerNoticeKind.CHECK_IN_TIMED_OUT,
    PlayerNoticeKind.CHECK_IN_MISSED,
    PlayerNoticeKind.NO_SHOW_REMOVED,
    PlayerNoticeKind.REMOVED,
    PlayerNoticeKind.LEFT,
    PlayerNoticeKind.EXPIRED
)
private val MISSED_CHECK_IN_NOTICES = setOf(PlayerNoticeKind.CHECK_IN_TIMED_OUT, PlayerNoticeKind.CHECK_IN_MISSED)

/** How the registration [key] last ended in [newestFirst], by the notice its player was given. */
private fun lastEndingNotice(newestFirst: List<AuditLogEntry>, key: Int): PlayerNoticeKind? =
    newestFirst.firstNotNullOfOrNull { entry ->
        entry.playerNotices.firstOrNull { it.registrationKey == key && it.kind in ENDING_NOTICES }?.kind
    }

/** Names are compared as elsewhere: without case. */
private fun String.nameKey(): String = trim().lowercase()

private const val MAX_UNDONE_IN_PREVIEW = 50

/** Opening, closing and a new queue begin or end what can be rolled back; they are not points. */
private val NOT_ROLLBACK_POINTS = setOf(
    PublicQueueEventType.REGISTRATION_OPENED,
    PublicQueueEventType.REGISTRATION_CLOSED,
    PublicQueueEventType.QUEUE_RESET
)

/** A queue entry of the queue it was written in, which the queue can be rolled back to. */
internal fun AuditLogEntry.isRollbackPoint(): Boolean =
    queueId != null && publicEventType != null && publicEventType !in NOT_ROLLBACK_POINTS

/** The newest queue entry of [queueId]: what a rollback is checked against. */
internal fun latestQueueEventId(auditLogs: List<AuditLogEntry>, queueId: String): String? =
    auditLogs.firstOrNull { it.queueId == queueId && it.publicEventType != null }?.id

/** What the terminal uploads privately as `rollback`. */
internal data class RollbackAvailability(
    val queueId: String,
    val availableSinceMillis: Long?,
    val latestEventId: String?
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("queue_id", queueId)
        put("available_since", availableSinceMillis ?: JSONObject.NULL)
        put("latest_event_id", latestEventId ?: JSONObject.NULL)
    }
}

/** A saved point: the queue right after one operation, and what a rollback to it needs to know. */
internal class RollbackPoint(
    val state: PersistedQueueState,
    /** The entries the operation wrote: rolling back to any of them is rolling back to after all. */
    val eventIds: Set<String>
)

/**
 * The saved states, in files of their own under [directory] so that they outlast a restart.
 *
 * An entry is noted when it is appended, and the state is taken at the end of the operation that
 * wrote it: [noteAppended] asks [post] to take it once the operation is done (the main thread's
 * next message), and a save of the queue in between takes it as well. All entries of one
 * operation, on one machine or on two paired ones, share that state and form one point. The files
 * are written and read on one background thread, in the order they were asked for.
 */
internal class TerminalRollbackStore(
    initialDirectory: File,
    private val limit: Int = MAX_ROLLBACK_STATES,
    /** Runs a task after the current operation; the main thread's handler when null. */
    post: ((Runnable) -> Unit)? = null,
    private val directoryProvider: (() -> File)? = null
) {
    private var directory: File = initialDirectory
    private val post: (Runnable) -> Unit = post ?: run {
        val handler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
        val poster: (Runnable) -> Unit = { task -> handler.post(task) }
        poster
    }

    // ---- Kept on the caller's thread ----
    private class Pending(val eventId: String, val queueId: String, val timestampMillis: Long)
    private val pending = mutableListOf<Pending>()
    private var capture: (() -> PersistedQueueState)? = null
    private var captureScheduled = false

    // ---- Kept on [io] only ----
    private class Point(val eventId: String, val timestampMillis: Long, val group: Long, val stored: Boolean)
    private var loaded = false
    private var queueId: String? = null
    private var nextGroup = 1L
    /** In the order the entries were appended, oldest first. */
    private val points = mutableListOf<Point>()

    private data class Published(val queueId: String?, val availableSinceMillis: Long?, val latestEventId: String?)
    @Volatile
    private var published = Published(null, null, null)

    init {
        io.execute {
            ensureLoaded()
            publish()
        }
    }

    /**
     * Called for every entry appended to the log; [capture] gives the state at the end of the
     * operation that is writing it.
     */
    @Synchronized
    fun noteAppended(entry: AuditLogEntry, capture: (() -> PersistedQueueState)? = null) {
        if (!entry.isRollbackPoint()) return
        pending += Pending(entry.id, entry.queueId ?: return, entry.timestampMillis)
        if (capture == null) return
        this.capture = capture
        if (!captureScheduled) {
            captureScheduled = true
            post(Runnable { captureAtEndOfOperation() })
        }
    }

    private fun captureAtEndOfOperation() {
        val provider = synchronized(this) {
            captureScheduled = false
            capture.takeIf { pending.isNotEmpty() }
        } ?: return
        record(provider())
    }

    /**
     * Called with each state the terminal saves and at the end of each operation that wrote an
     * entry. Closing registration or another queue deletes everything saved (contract 六:
     * “关闭登记排队、开始新队列时全部删除”).
     */
    fun record(state: PersistedQueueState) {
        val taken = synchronized(this) {
            pending.filter { it.queueId == state.queueId }.also { pending.clear() }
        }
        val kept = state.copy(terminalCommandReceipts = emptyList(), commandsShownInQueue = emptyList())
        io.execute { store(kept, taken) }
    }

    fun clear() {
        synchronized(this) { pending.clear() }
        io.execute {
            ensureLoaded()
            clearAll()
            publish()
        }
    }

    /** What the terminal uploads as `rollback`; [auditLogs] only when nothing is noted yet. */
    fun availability(
        currentQueueId: String,
        registrationOpen: Boolean,
        auditLogs: List<AuditLogEntry>
    ): RollbackAvailability {
        val view = published
        val newestPending = synchronized(this) { pending.lastOrNull { it.queueId == currentQueueId }?.eventId }
        val ours = view.queueId == currentQueueId
        return RollbackAvailability(
            queueId = currentQueueId,
            availableSinceMillis = view.availableSinceMillis.takeIf { ours && registrationOpen },
            latestEventId = newestPending
                ?: view.latestEventId.takeIf { ours }
                ?: latestQueueEventId(auditLogs, currentQueueId)
        )
    }

    /** The point of [eventId] in [currentQueueId], read on the background thread; null when none. */
    suspend fun point(currentQueueId: String, eventId: String): RollbackPoint? =
        withContext(dispatcher) { readPoint(currentQueueId, eventId) }

    /** The noted entries of [currentQueueId] in the order they were appended, oldest first. */
    suspend fun appendOrder(currentQueueId: String): List<String> {
        val waiting = synchronized(this) {
            pending.filter { it.queueId == currentQueueId }.map { it.eventId }
        }
        return withContext(dispatcher) {
            ensureLoaded()
            if (queueId == currentQueueId) points.map { it.eventId } else emptyList()
        } + waiting
    }

    /** For tests: waits until everything asked of the background thread is done. */
    fun awaitIdle() {
        io.submit {}.get()
    }

    /** For tests: the entries that have a saved state, oldest first. */
    fun savedEventIds(): List<String> = io.submit(Callable {
        ensureLoaded()
        points.filter { it.stored }.map { it.eventId }
    }).get()

    /** For tests: the state saved for [eventId]. */
    fun savedState(currentQueueId: String, eventId: String): PersistedQueueState? =
        io.submit(Callable { readPoint(currentQueueId, eventId)?.state }).get()

    /** For tests: the time of the earliest saved state of [currentQueueId], null when there is none. */
    fun availableSince(currentQueueId: String, registrationOpen: Boolean): Long? {
        awaitIdle()
        return published.availableSinceMillis
            .takeIf { registrationOpen && published.queueId == currentQueueId }
    }

    private fun store(state: PersistedQueueState, taken: List<Pending>) {
        ensureLoaded()
        if (!state.registrationOpen) {
            if (queueId != null || points.isNotEmpty()) clearAll()
            publish()
            return
        }
        if (queueId != state.queueId) {
            clearAll()
            queueId = state.queueId
            writeIndex()
        }
        if (taken.isNotEmpty()) {
            val group = nextGroup++
            val stored = writeAtomically(
                File(directory, stateFileName(group)),
                LocalQueueStateRepository.Codec.encodeState(state).toString()
            )
            taken.forEach { points += Point(it.eventId, it.timestampMillis, group, stored) }
            prune()
            writeIndex()
        }
        publish()
    }

    private fun readPoint(currentQueueId: String, eventId: String): RollbackPoint? {
        ensureLoaded()
        if (queueId != currentQueueId) return null
        val point = points.lastOrNull { it.eventId == eventId && it.stored } ?: return null
        val content = runCatching {
            File(directory, stateFileName(point.group)).readText(Charsets.UTF_8)
        }.getOrNull() ?: return null
        val state = LocalQueueStateRepository.Codec.decodeState(content)
            ?.takeIf { it.queueId == currentQueueId }
            ?: return null
        return RollbackPoint(
            state = state,
            eventIds = points.filter { it.group == point.group }.mapTo(linkedSetOf()) { it.eventId }
        )
    }

    private fun publish() {
        published = Published(
            queueId = queueId,
            availableSinceMillis = points.firstOrNull { it.stored }?.timestampMillis,
            latestEventId = points.lastOrNull()?.eventId
        )
    }

    private fun prune() {
        while (points.size > limit) {
            val removed = points.removeAt(0)
            if (points.none { it.group == removed.group }) {
                File(directory, stateFileName(removed.group)).delete()
            }
        }
    }

    private fun clearAll() {
        points.clear()
        queueId = null
        directory.listFiles()?.forEach { it.delete() }
    }

    private fun ensureLoaded() {
        val requestedDirectory = directoryProvider?.invoke() ?: directory
        if (loaded && directory != requestedDirectory) {
            loaded = false
            queueId = null
            nextGroup = 1L
            points.clear()
            published = Published(null, null, null)
        }
        if (loaded) return
        directory = requestedDirectory
        loaded = true
        directory.mkdirs()
        val index = runCatching {
            JSONObject(File(directory, INDEX_FILE).readText(Charsets.UTF_8))
        }.getOrNull()?.takeIf { it.optInt("version") == INDEX_VERSION } ?: run {
            // Without its index nothing saved can be found again.
            directory.listFiles()?.forEach { it.delete() }
            return
        }
        queueId = index.optString("queue_id").takeIf { it.isNotEmpty() }
        nextGroup = index.optLong("next_group", 1L).coerceAtLeast(1L)
        val items = index.optJSONArray("points") ?: JSONArray()
        repeat(items.length()) { position ->
            val item = items.optJSONArray(position) ?: return@repeat
            val eventId = item.optString(0)
            val group = item.optLong(2, -1L)
            if (eventId.isEmpty() || group < 1L || group >= nextGroup) return@repeat
            val stored = item.optInt(3) == 1 && File(directory, stateFileName(group)).isFile
            points += Point(eventId, item.optLong(1), group, stored)
        }
        if (queueId == null) points.clear()
    }

    private fun writeIndex() {
        val index = JSONObject().apply {
            put("version", INDEX_VERSION)
            put("queue_id", queueId ?: JSONObject.NULL)
            put("next_group", nextGroup)
            put("points", JSONArray().apply {
                points.forEach {
                    put(JSONArray().put(it.eventId).put(it.timestampMillis).put(it.group).put(if (it.stored) 1 else 0))
                }
            })
        }
        writeAtomically(File(directory, INDEX_FILE), index.toString())
    }

    private fun writeAtomically(target: File, content: String): Boolean = runCatching {
        directory.mkdirs()
        val temporary = File(directory, "${target.name}.tmp")
        temporary.writeText(content, Charsets.UTF_8)
        if (!temporary.renameTo(target)) {
            target.delete()
            check(temporary.renameTo(target))
        }
    }.isSuccess

    private companion object {
        const val INDEX_FILE = "index.json"
        const val INDEX_VERSION = 2

        /** One thread for every store, so that a store made again never races the one before. */
        val io: ExecutorService = Executors.newSingleThreadExecutor { task ->
            Thread(task, "rollback-states").apply { isDaemon = true }
        }
        val dispatcher = io.asCoroutineDispatcher()

        fun stateFileName(group: Long): String = String.format(Locale.ROOT, "%012d.json", group)
    }
}

/** Where the saved states live; a test sync keeps its own, as it keeps its own preferences. */
internal fun rollbackStateDirectory(
    context: android.content.Context,
    installationRepository: LocalTerminalInstallationRepository =
        LocalTerminalInstallationRepository(context)
): File {
    val directoryName = (context as? TestSyncContext)?.let {
        "$ROLLBACK_TEST_DIRECTORY_PREFIX${it.sessionId}"
    } ?: installationRepository.getIdentity().venueContextOrNull()?.let { venueContext ->
        "rollback_states_${venueContext.storageKey.replace(':', '_')}"
    } ?: "rollback_states"
    return File(context.filesDir, directoryName)
}

/** A test's own saved states; deleted with the test's preferences (TestSync). */
internal const val ROLLBACK_TEST_DIRECTORY_PREFIX = "rollback_states_test_"

internal enum class RollbackChangeKind { RESTORED, TO_PLAYING, FROM_PLAYING, MOVED, STATE }

/** A registration that the rollback changes, as 管理端 lists it before confirming (R4). */
internal data class RollbackRegistrationChange(
    val registrationKey: Int,
    val name: String,
    val kind: RollbackChangeKind,
    val text: String,
    /** Where it is after the rollback, such as 游玩位置 A or 位置 A1. */
    val place: String
)

/** Created after the point and still there: kept at the end of its machine's waiting order. */
internal data class RollbackKeptRegistration(
    val registrationKey: Int,
    val name: String,
    val machineName: String
)

internal data class RollbackNotRestored(val name: String, val reason: String)

internal data class QueueRollbackPlan(
    val event: AuditLogEntry,
    val latestEventId: String,
    /** The queue entries after [event], newest first: what the rollback takes back. */
    val undone: List<AuditLogEntry>,
    /** The queue state after the rollback. */
    val state: QueueEngineState,
    val changes: List<RollbackRegistrationChange>,
    val keptAfter: List<RollbackKeptRegistration>,
    val notRestored: List<RollbackNotRestored>
) {
    val eventClockTime: String
        get() = noticeClockTime(event.timestampMillis)

    /** The log entry of the rollback: 排队状态已回溯, with a notice for every changed registration. */
    fun logEntry(source: AuditLogSource, nowMillis: Long): AuditLogEntry = createAuditLogEntry(
        category = AuditLogCategory.SYSTEM,
        title = ROLLBACK_LOG_TITLE,
        detail = rollbackLogDetail(eventClockTime, undone.size),
        source = source,
        timestampMillis = nowMillis,
        publicEventType = PublicQueueEventType.QUEUE_RESTORED,
        affectedRegistrationKeys = changes.map { it.registrationKey }
    ).copy(
        playerNotices = changes.map { change ->
            PlayerNotice(
                registrationKey = change.registrationKey,
                kind = if (change.kind == RollbackChangeKind.RESTORED) {
                    PlayerNoticeKind.RESTORED
                } else {
                    PlayerNoticeKind.ORDER_CHANGED
                },
                title = "排队状态已回溯",
                text = "排队状态已由管理端回溯到 $eventClockTime，这份登记当前在${change.place}。"
            )
        }
    )

    /** The result_payload of ROLLBACK_PREVIEW (contract 六). */
    fun previewPayload(
        queueId: String,
        machineNameOf: (AuditLogEntry) -> String?
    ): JSONObject = JSONObject().apply {
        put("event_id", event.id)
        put("event_time", event.timestampMillis)
        put("event_title", event.title)
        put("event_source", event.source.name)
        put("latest_event_id", latestEventId)
        put("undone", JSONArray().apply {
            undone.take(MAX_UNDONE_IN_PREVIEW).forEach { entry ->
                put(JSONObject().apply {
                    put("event_id", entry.id)
                    put("time", entry.timestampMillis)
                    put("title", entry.title)
                    put("subject", rollbackEntrySubject(entry))
                    put("source", entry.source.name)
                    put("machine_name", machineNameOf(entry) ?: JSONObject.NULL)
                })
            }
        })
        if (undone.size > MAX_UNDONE_IN_PREVIEW) put("undone_more", undone.size - MAX_UNDONE_IN_PREVIEW)
        put("changes", JSONArray().apply {
            changes.forEach { change ->
                put(JSONObject().apply {
                    put("registration_id", publicRegistrationId(queueId, change.registrationKey))
                    put("name", change.name)
                    put("kind", change.kind.name)
                    put("text", change.text)
                })
            }
        })
        put("kept_after", JSONArray().apply {
            keptAfter.forEach { kept ->
                put(JSONObject().apply {
                    put("registration_id", publicRegistrationId(queueId, kept.registrationKey))
                    put("name", kept.name)
                    put("machine_name", kept.machineName)
                })
            }
        })
        put("not_restored", JSONArray().apply {
            notRestored.forEach { item ->
                put(JSONObject().put("name", item.name).put("reason", item.reason))
            }
        })
    }
}

internal fun rollbackLogDetail(clockTime: String, undoneCount: Int): String =
    "已回溯到 $clockTime 的排队状态，此后 $undoneCount 项操作对队列的改动已取消。"

internal fun rollbackAppliedDetail(clockTime: String): String = "排队状态已回溯到 $clockTime。"

/** The names an entry is about, as its text quotes them first, such as “阿杰”. */
internal fun rollbackEntrySubject(entry: AuditLogEntry): String =
    Regex("“[^”]{1,40}”").findAll(entry.detail).map { it.value }.distinct().take(3)
        .joinToString("、")

internal sealed interface QueueRollbackDecision {
    data class Plan(val plan: QueueRollbackPlan) : QueueRollbackDecision
    data class Refuse(val detail: String) : QueueRollbackDecision
}

/** What the terminal holds now, for working out a rollback. */
internal class QueueRollbackInput(
    val queueId: String,
    val registrationOpen: Boolean,
    val state: QueueEngineState,
    /** The configured machines, in their order. */
    val machineIds: List<MachineId>,
    /** Newest first, as the terminal keeps them. */
    val auditLogs: List<AuditLogEntry>,
    val policy: QueueEnginePolicy,
    val machineName: (MachineId) -> String,
    /** The waiting position of a registration in a state, such as A1; null when it has none. */
    val waitingPosition: (QueueEngineState, MachineId, Int) -> String?,
    val nowMillis: Long = System.currentTimeMillis(),
    /** The queue's entries in the order they were appended, oldest first; null: the log's order. */
    val appendOrder: List<String>? = null
)

/**
 * Works out the rollback to the state saved right after the operation of [eventId] (contract
 * 六). With [expectedLatestEventId] (ROLLBACK_APPLY) the newest queue entry must still be that one.
 */
internal fun planQueueRollback(
    input: QueueRollbackInput,
    requestedQueueId: String,
    eventId: String,
    expectedLatestEventId: String?,
    point: (eventId: String) -> RollbackPoint?
): QueueRollbackDecision {
    fun refuse(detail: String) = QueueRollbackDecision.Refuse(detail)
    if (!input.registrationOpen) return refuse(ROLLBACK_REGISTRATION_CLOSED)
    if (requestedQueueId != input.queueId) return refuse(ROLLBACK_OTHER_QUEUE)
    val queueEntries = input.auditLogs.filter {
        it.queueId == input.queueId && it.publicEventType != null
    }
    val entriesById = queueEntries.associateBy(AuditLogEntry::id)
    // Newest first, in the order the entries were appended: after a restart the log is in the
    // order of its times, which need not be the same.
    val newestFirst = input.appendOrder?.asReversed()?.mapNotNull(entriesById::get) ?: queueEntries
    val latestEventId = input.appendOrder?.lastOrNull()
        ?: latestQueueEventId(input.auditLogs, input.queueId)
    if (expectedLatestEventId != null && expectedLatestEventId != latestEventId) {
        return refuse(ROLLBACK_CHANGED_MEANWHILE)
    }
    val event = entriesById[eventId] ?: return refuse(ROLLBACK_STATE_NOT_SAVED)
    val saved = point(eventId)?.takeIf { it.state.queueId == input.queueId }
        ?: return refuse(ROLLBACK_STATE_NOT_SAVED)
    // The entries of the same operation are not undone: the point is after all of them.
    val operation = saved.eventIds + eventId
    val operationIndex = newestFirst.indexOfFirst { it.id in operation }
    if (operationIndex < 0) return refuse(ROLLBACK_STATE_NOT_SAVED)
    val undone = newestFirst.take(operationIndex)
    if (undone.isEmpty() || latestEventId == null) return refuse(ROLLBACK_NOTHING_AFTER)

    val current = input.state
    val now = input.nowMillis
    val currentByKey = current.allRegistrations.associateBy(Registration::key)
    val machineNames = input.machineIds.map { it.name }.toSet()
    val savedState = saved.state
    val savedQueues = savedState.machines
        .filterKeys { it.name in machineNames && it.name in current.queues }
        .mapKeys { it.key.name }
        .mapValues { it.value.queue }
    val savedByKey = savedQueues.values.flatMap(MachineQueue::allRegistrations)
        .associateBy(Registration::key)
    val gone = savedByKey.values.filter { it.key !in currentByKey }

    // Removed for a missed check-in: decided for each registration by what its own player was
    // last told about its end, never by the kind of the entry (one entry can remove several).
    val missedCheckIn = gone.filter { registration ->
        lastEndingNotice(undone, registration.key) in MISSED_CHECK_IN_NOTICES
    }
    val missedKeys = missedCheckIn.mapTo(mutableSetOf(), Registration::key)
    // A player who registered again since: the current registration stays, the old one does not
    // come back as well (one player holds one registration).
    val currentProfiles = current.allRegistrations.mapNotNullTo(mutableSetOf()) { it.playerProfileId }
    val rejoined = gone.filter { registration ->
        registration.key !in missedKeys &&
            registration.playerProfileId != null && registration.playerProfileId in currentProfiles
    }
    // Nor does one whose name a registration of the queue now has.
    val currentNames = current.allRegistrations.mapTo(mutableSetOf()) { it.displayId.nameKey() }
    val rejoinedKeys = rejoined.mapTo(mutableSetOf(), Registration::key)
    val sameName = gone.filter { registration ->
        registration.key !in missedKeys && registration.key !in rejoinedKeys &&
            registration.displayId.nameKey() in currentNames
    }
    val excluded = missedKeys + rejoinedKeys + sameName.map(Registration::key)

    // Profile data are not rolled back: a profile's registration keeps its current name.
    fun withCurrentProfileData(registration: Registration): Registration {
        val now = currentByKey[registration.key] ?: return registration
        return if (registration.playerProfileId != null && registration.playerProfileId == now.playerProfileId) {
            registration.copy(displayId = now.displayId, gender = now.gender)
        } else {
            registration
        }
    }
    // No old check-in time comes back: a registration that is still there keeps its timer, one
    // that comes back and has to check in starts it now, and none is due the moment it is back.
    fun withCheckInTimer(registration: Registration): Registration {
        if (!registration.requiresOnSiteCheckIn) return registration
        val now0 = currentByKey[registration.key]
        val started = if (now0?.requiresOnSiteCheckIn == true) now0.onSiteCheckInStartedAtMillis else now
        val timed = registration.copy(onSiteCheckInStartedAtMillis = started)
        return if (timed.hasExpiredOnSiteCheckIn(now)) timed.copy(onSiteCheckInStartedAtMillis = now) else timed
    }
    // The playing time of the point comes back, also across a restart (the terminal keeps it when
    // it restores the queue; maintainer 2026-12-14: “保留当时的时间”), except where the machine was
    // stopped or restored since: there the timers start again, as when a machine is restored.
    val savedStatuses = savedState.machines.mapKeys { it.key.name }.mapValues { it.value.status }
    val timersRestart = current.queues.keys.filterTo(mutableSetOf()) { machine ->
        undone.any {
                it.publicEventType == PublicQueueEventType.MACHINE_RESTORED &&
                    it.category.name == "MACHINE_$machine"
            } ||
            (savedStatuses[machine]?.isOperational ?: true) != input.policy.isOperational(machine)
    }

    // Created after the point: at the end of its own machine's waiting order. One the system
    // arranged to the paired machine belongs to the machine it came from.
    val keptAfter = current.allRegistrations.filter { it.key !in savedByKey }
    val keptKeys = keptAfter.mapTo(mutableSetOf(), Registration::key)
    fun homeMachine(registration: Registration): String? {
        val here = current.queues.entries
            .firstOrNull { (_, queue) -> queue.allRegistrations.any { it.key == registration.key } }
            ?.key
        return current.pairedArrangements[registration.key]?.arrangedFromMachineId
            ?.takeIf { it in current.queues }
            ?: here
    }
    val keptByHome = keptAfter.groupBy(::homeMachine)
    val targetQueues = linkedMapOf<String, MachineQueue>()
    current.queues.keys.forEach { machine ->
        val base = (savedQueues[machine] ?: MachineQueue()).let { queue ->
            queue.copy(
                playing = queue.playing.map { withCheckInTimer(withCurrentProfileData(it)) },
                waiting = queue.waiting.map { withCheckInTimer(withCurrentProfileData(it)) },
                displayStandAloneKeys = emptySet()
            )
        }.removeAll(excluded)
        val appended = keptInCreationOrder(keptByHome[machine].orEmpty())
        val combined = if (appended.isEmpty()) {
            base
        } else {
            base.copy(
                playing = sanitizeFriendPairs(base.playing),
                waiting = sanitizeFriendPairs(base.waiting + appended)
            )
        }
        targetQueues[machine] = if (machine in timersRestart) {
            combined.restartPlayingTimer(now).restartPendingCheckInTimers(now)
        } else {
            combined
        }
    }
    // A name given back must not be another registration's name now: it keeps its current one.
    val nameCounts = targetQueues.values.flatMap(MachineQueue::allRegistrations)
        .groupingBy { it.displayId.nameKey() }.eachCount()
    fun withFreeName(registration: Registration): Registration {
        val now0 = currentByKey[registration.key] ?: return registration
        return if (
            registration.displayId != now0.displayId &&
            (nameCounts[registration.displayId.nameKey()] ?: 0) > 1
        ) {
            registration.copy(displayId = now0.displayId)
        } else {
            registration
        }
    }
    targetQueues.replaceAll { _, queue ->
        queue.copy(playing = queue.playing.map(::withFreeName), waiting = queue.waiting.map(::withFreeName))
    }

    val machineList = current.queues.keys.toList()
    val first = machineList.firstOrNull() ?: return refuse(ROLLBACK_NOT_POSSIBLE)
    val restoredOrders = savedState.machines
        .filterKeys { it.name in current.queues }
        .mapKeys { it.key.name }
        .mapValues { it.value.pairedOrder }
        .filterValues { it.isNotEmpty() }
    val targetKeys = targetQueues.values.flatMap(MachineQueue::allRegistrations)
        .mapTo(mutableSetOf(), Registration::key)
    val arrangements = buildMap {
        savedState.pairedArrangements.forEach { (key, record) ->
            if (key in targetKeys && key !in keptKeys) put(key, record)
        }
        current.pairedArrangements.forEach { (key, record) -> if (key in keptKeys) put(key, record) }
    }
    val outcome = QueueEngine.execute(
        state = current,
        action = QueueAction.RestoreSnapshot(
            machineId = first,
            expectedCurrentQueue = current.queue(first) ?: MachineQueue(),
            restoredQueue = targetQueues.getValue(first),
            alsoRestoredQueues = machineList.drop(1).associateWith { machine ->
                QueueAction.RestoredMachineQueue(
                    expectedCurrentQueue = current.queue(machine) ?: MachineQueue(),
                    restoredQueue = targetQueues.getValue(machine)
                )
            },
            restoredPairedMachineOrders = restoredOrders,
            restoredPairedArrangements = arrangements
        ),
        context = QueueActionContext(
            atMillis = now,
            origin = QueueActionOrigin.SYSTEM,
            policy = input.policy
        )
    )
    val execution = when (outcome) {
        is QueueActionExecution.Applied -> outcome
        is QueueActionExecution.Rejected -> return refuse(
            if (outcome.failure.code == QueueActionFailureCode.NO_STATE_CHANGE) ROLLBACK_SAME_AS_NOW else ROLLBACK_NOT_POSSIBLE
        )
    }
    val restored = execution.state
    if (restored.invariantViolations().isNotEmpty()) return refuse(ROLLBACK_NOT_POSSIBLE)

    val machineIdsByName = input.machineIds.associateBy { it.name }
    fun locate(state: QueueEngineState, key: Int): Pair<MachineId, Boolean>? {
        state.queues.forEach { (name, queue) ->
            val machine = machineIdsByName[name] ?: return@forEach
            if (queue.playing.any { it.key == key }) return machine to true
            if (queue.waiting.any { it.key == key }) return machine to false
        }
        return null
    }
    fun place(state: QueueEngineState, key: Int): String {
        val (machine, playing) = locate(state, key) ?: return ""
        if (playing) return "游玩位置 ${machine.name}"
        return input.waitingPosition(state, machine, key)?.let { "位置 $it" }
            ?: input.machineName(machine)
    }

    val changes = mutableListOf<RollbackRegistrationChange>()
    input.machineIds.forEach { machine ->
        restored.queue(machine.name)?.allRegistrations.orEmpty().forEach { after ->
            val before = currentByKey[after.key]
            val placeAfter = place(restored, after.key)
            if (before == null) {
                changes += RollbackRegistrationChange(
                    after.key, after.displayId, RollbackChangeKind.RESTORED,
                    "恢复登记·$placeAfter", placeAfter
                )
                return@forEach
            }
            val wasPlaying = locate(current, after.key)?.second == true
            val isPlaying = locate(restored, after.key)?.second == true
            val placeBefore = place(current, after.key)
            val (kind, positionText) = when {
                wasPlaying && !isPlaying -> RollbackChangeKind.FROM_PLAYING to "$placeBefore → $placeAfter"
                !wasPlaying && isPlaying -> RollbackChangeKind.TO_PLAYING to "回到$placeAfter"
                placeBefore != placeAfter -> RollbackChangeKind.MOVED to "$placeBefore → $placeAfter"
                else -> RollbackChangeKind.STATE to null
            }
            // Playing at the same machine before and after: the round may still start at another
            // time, which changes 已游玩 on the terminal, so it is listed too.
            val playStartText = if (wasPlaying && isPlaying && positionText == null) {
                val startedNow = current.queue(machine.name)?.playingStartedAtMillis
                restored.queue(machine.name)?.playingStartedAtMillis
                    ?.takeIf { it != startedNow }
                    ?.let { "已游玩时间改为从 ${noticeClockTime(it)} 起计算" }
            } else {
                null
            }
            val stateTexts = listOfNotNull(playStartText) + rollbackStateChangeTexts(before, after, currentByKey, restored)
            if (positionText == null && stateTexts.isEmpty()) return@forEach
            changes += RollbackRegistrationChange(
                after.key, after.displayId, kind,
                (listOfNotNull(positionText) + stateTexts).joinToString("，"), placeAfter
            )
        }
    }

    return QueueRollbackDecision.Plan(
        QueueRollbackPlan(
            event = event,
            latestEventId = latestEventId,
            undone = undone,
            state = restored,
            changes = changes,
            keptAfter = keptAfter.sortedWith(compareBy({ it.createdAtMillis }, { it.key })).map { kept ->
                val machine = locate(restored, kept.key)?.first
                RollbackKeptRegistration(
                    registrationKey = kept.key,
                    name = kept.displayId,
                    machineName = machine?.let(input.machineName).orEmpty()
                )
            },
            notRestored = missedCheckIn.map { RollbackNotRestored(it.displayId, ROLLBACK_MISSED_CHECK_IN_REASON) } +
                rejoined.map { RollbackNotRestored(it.displayId, ROLLBACK_REJOINED_REASON) } +
                sameName.map { RollbackNotRestored(it.displayId, ROLLBACK_SAME_NAME_REASON) }
        )
    )
}

/**
 * Registrations created after the point, waiting at the end in the order they were created, each
 * fixed pair side by side (decision 7 甲). Whoever plays now waits again.
 */
private fun keptInCreationOrder(registrations: List<Registration>): List<Registration> {
    val sorted = registrations.sortedWith(compareBy({ it.createdAtMillis }, { it.key }))
    val byKey = sorted.associateBy(Registration::key)
    val placed = mutableSetOf<Int>()
    return buildList {
        sorted.forEach { registration ->
            if (!placed.add(registration.key)) return@forEach
            add(registration)
            val partner = registration.fixedPartnerKey?.let(byKey::get)
            if (partner != null && partner.fixedPartnerKey == registration.key && placed.add(partner.key)) {
                add(partner)
            }
        }
    }
}

/** What a rollback changes about one registration apart from its place. */
internal fun rollbackStateChangeTexts(
    before: Registration,
    after: Registration,
    currentByKey: Map<Int, Registration>,
    restored: QueueEngineState
): List<String> = buildList {
    if (before.absenceStatus != after.absenceStatus) {
        absenceEndText(before.absenceStatus)?.let(::add)
        absenceStartText(after.absenceStatus)?.let(::add)
    } else if (
        after.temporaryAwaySkippedTurns != before.temporaryAwaySkippedTurns &&
        after.absenceStatus != QueueAbsenceStatus.NONE
    ) {
        add("已轮空 ${after.temporaryAwaySkippedTurns} 次")
    }
    if (before.requiresOnSiteCheckIn != after.requiresOnSiteCheckIn) {
        add(if (after.requiresOnSiteCheckIn) "恢复为待签到" else "已完成现场签到")
    }
    if (before.fixedPartnerKey != after.fixedPartnerKey || before.preference != after.preference) {
        val partnerName = after.fixedPartnerKey?.let { key ->
            restored.allRegistrations.firstOrNull { it.key == key }?.displayId
                ?: currentByKey[key]?.displayId
        }
        add(
            if (partnerName != null) {
                "与“$partnerName”组成固定组合"
            } else {
                "本次游玩偏好改为“${if (after.preference == PlayPreference.SOLO) "单人游玩" else "允许他人加入"}”"
            }
        )
    }
    if (before.allowsPassing != after.allowsPassing) {
        add(if (after.allowsPassing) "允许后方的登记越过" else "不再允许后方的登记越过")
    }
    if (before.alsoQueuesAtPairedMachine != after.alsoQueuesAtPairedMachine) {
        add(
            if (after.alsoQueuesAtPairedMachine) {
                "允许系统在两台机台之间安排"
            } else {
                "不再允许系统在两台机台之间安排"
            }
        )
    }
    if (before.displayId != after.displayId) add("昵称改为“${after.displayId}”")
}

private fun absenceStartText(status: QueueAbsenceStatus): String? = when (status) {
    QueueAbsenceStatus.NONE -> null
    QueueAbsenceStatus.DEFER_ONE_ROUND -> "将暂缓一次"
    QueueAbsenceStatus.SKIP_ONE_TURN -> "将轮空一次"
    QueueAbsenceStatus.TEMPORARILY_AWAY -> "暂时离开"
}

private fun absenceEndText(status: QueueAbsenceStatus): String? = when (status) {
    QueueAbsenceStatus.NONE -> null
    QueueAbsenceStatus.DEFER_ONE_ROUND -> "不再暂缓一次"
    QueueAbsenceStatus.SKIP_ONE_TURN -> "不再轮空一次"
    QueueAbsenceStatus.TEMPORARILY_AWAY -> "不再暂时离开"
}

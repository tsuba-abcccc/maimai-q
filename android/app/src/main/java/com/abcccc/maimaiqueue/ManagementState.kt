package com.abcccc.maimaiqueue

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.abcccc.maimaiqueue.phone.BannerKind
import com.abcccc.maimaiqueue.phone.ResultBanner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The state of the management app (docs/plans/management-redesign-2026-12.md): the connection,
// the data of the venue, the page shown over the tabs, and every operation with its result
// banner (blue while the terminal is waited for, green when it has done it, red when it has not).

internal const val MANAGEMENT_PREFERENCES = "management_app_preferences"
internal const val MANAGEMENT_ENDPOINT_KEY = "management_endpoint"
internal const val MANAGEMENT_TOKEN_KEY = "management_token"

/** Title of the blue banner while the terminal has not answered. */
internal const val MANAGEMENT_WAITING_TITLE = "正在等待现场终端确认"

/** Title of the red banner when the terminal refused. */
internal const val MANAGEMENT_REJECTED_TITLE = "现场终端未执行"

/** After 30 seconds without an answer; the app keeps following and shows the result later. */
internal const val MANAGEMENT_STILL_WAITING = "操作仍在等待现场终端处理，处理后会显示结果。"

/** Ends the detail of the green banner. */
internal const val MANAGEMENT_DONE_SUFFIX = "现场终端已执行"

/** A request that never reached the terminal: not sent, or refused by the server (修改密码's title). */
internal const val MANAGEMENT_NOT_DONE_TITLE = "未能完成"

/** 查看测试数据 (1.4.0): the line over every tab and page while the app looks at a test sync. */
internal const val MANAGEMENT_TEST_VIEW_LINE = "正在查看测试数据，操作不会保留。"

/** The way back to the venue's data, beside that line. */
internal const val MANAGEMENT_TEST_VIEW_LEAVE = "返回正式数据"

/** The test the app looked at has ended: why a request was refused, and what the app did. */
internal const val MANAGEMENT_TEST_ENDED_DETAIL = "测试同步已经结束，这次操作没有执行，已返回正式数据。"

/**
 * What an operation is called in its banners: [operation] the operation's name (暂缓一次), [subject]
 * whom or what it acts on (小林·位置 A3), [success] the green banner's title.
 */
internal data class ManagementOperationLabel(
    val operation: String,
    val subject: String,
    val success: String
)

/** A page over the tabs, opened by a row or a button; 返回 closes it. */
internal sealed interface ManagementPage {
    data object Choose : ManagementPage
    data object Venues : ManagementPage
    data object Instance : ManagementPage
    data class Venue(val id: String) : ManagementPage
    data class EditVenue(val venue: ManagedVenue? = null) : ManagementPage
    data class Usage(val id: String, val name: String) : ManagementPage
    data class Profile(val profileId: String) : ManagementPage
    data class ProfileField(val profileId: String, val field: String) : ManagementPage
    data class Settings(val section: String, val itemId: String? = null) : ManagementPage
    data class Reorder(val machineId: String) : ManagementPage
    data object CreateRegistration : ManagementPage
    data object Connect : ManagementPage
    /** 等待执行的操作 (management-additions A2). */
    data object Commands : ManagementPage
    /** 创建玩家资料 (C4). */
    data object CreateProfile : ManagementPage
    /** 批量创建临时登记 (C6), from 创建登记's 其他方式. */
    data object BatchCreate : ManagementPage
}

/** An operation sent to the terminal that has not been answered yet (the spinner on its tile). */
internal data class ManagementPendingOperation(
    var commandId: String?,
    val label: ManagementOperationLabel,
    val keys: Set<String>,
    val sentAtMillis: Long
)

internal class ManagementState(
    private val preferences: SharedPreferences,
    private val scope: CoroutineScope,
    defaultEndpoint: String,
    defaultToken: String
) {
    var endpoint by mutableStateOf(
        preferences.getString(MANAGEMENT_ENDPOINT_KEY, null)?.trim().orEmpty().ifBlank { defaultEndpoint.trim() }
    )
        private set
    var token by mutableStateOf(
        preferences.getString(MANAGEMENT_TOKEN_KEY, null)?.trim().orEmpty().ifBlank { defaultToken.trim() }
    )
        private set
    val configured: Boolean get() = endpoint.isNotBlank() && token.isNotBlank()

    var overview by mutableStateOf<ManagementOverview?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var banner by mutableStateOf<ResultBanner?>(null)
    var selectedTab by mutableStateOf(0)

    /** The pages over the tabs, the last one shown. */
    var pages by mutableStateOf<List<ManagementPage>>(emptyList())
        private set
    var pending by mutableStateOf<List<ManagementPendingOperation>>(emptyList())
        private set

    /**
     * The last request could not reach the server (no network, server down): the queue shown
     * is the last one read, and whether the terminal is online is unknown.
     */
    var serverUnreachable by mutableStateOf(false)
        private set

    /**
     * 查看测试数据 (1.4.0): the test sync the app looks at, named in every request; null for the
     * venue's own data, which the app always opens on.
     */
    var testSessionId by mutableStateOf<String?>(null)
        private set

    /** Counts the changes of the data looked at: an answer that comes back for the other is dropped. */
    private var dataGeneration = 0

    /** The data looked at now, for [isLookingAt] when a request's answer comes back. */
    val lookedAt: Int get() = dataGeneration

    /** Whether the data looked at is still the one of [generation] ([lookedAt] when the request was sent). */
    fun isLookingAt(generation: Int): Boolean = generation == dataGeneration

    /**
     * 玩家操作现场队列 (1.4.0): its settings and 不允许操作的玩家 as read or saved last. The server
     * keeps them itself, so they are read from their own address, not the overview; the settings
     * page and the list share them. [playerQueueActionsLoadError] says why they could not be read.
     */
    var playerQueueActions by mutableStateOf<ManagementPlayerQueueActions?>(null)
    var playerQueueActionsLoading by mutableStateOf(false)
        private set
    var playerQueueActionsLoadError by mutableStateOf<String?>(null)
        private set

    /**
     * The settings page's switch and 有效时间 as changed and not saved yet; null while the page
     * shows the settings read. Here, not in the page, which leaves the screen while 不允许操作的玩家
     * covers it; forgotten when it is saved, when the page is closed, when the data looked at
     * changes, and when the settings read say the same.
     */
    var playerQueueActionsDraft by mutableStateOf<ManagementPlayerQueueActionsDraft?>(null)
        private set
    var playerQueueActionsSaving by mutableStateOf(false)
        private set

    /** The settings as a reading or a change answered; a draft that now says the same is gone. */
    fun keepPlayerQueueActions(answer: ManagementPlayerQueueActions) {
        playerQueueActions = answer
        playerQueueActionsDraft = managementPlayerQueueActionsDraftAfterRead(playerQueueActionsDraft, answer)
    }

    /** The switch or 有效时间 of the settings page changed. */
    fun editPlayerQueueActions(enabled: Boolean, validity: String) {
        val settings = playerQueueActions ?: return
        playerQueueActionsDraft = managementPlayerQueueActionsEdited(playerQueueActionsDraft, settings, enabled, validity)
    }

    fun forgetPlayerQueueActionsDraft() {
        playerQueueActionsDraft = null
    }

    /**
     * 保存 of the settings page: the draft over the revision it was made from. Refused (409
     * SETTINGS_CHANGED: another admin saved meanwhile, say), the settings are read again and the
     * draft rebased on them ([managementPlayerQueueActionsRebased]): 保存 again sends the fields
     * this admin changed without undoing the other admin's.
     */
    fun savePlayerQueueActions(onDone: () -> Unit) {
        val draft = playerQueueActionsDraft ?: return
        if (playerQueueActionsSaving) return
        playerQueueActionsSaving = true
        val generation = dataGeneration
        var done = false
        direct(
            ManagementOperationLabel("保存使用移动设备操作队列的设置", overview?.venueName.orEmpty(), "使用移动设备操作队列的设置已更新。"),
            onDone = onDone,
            onFinished = {
                if (generation == dataGeneration) {
                    playerQueueActionsSaving = false
                    if (!done) {
                        loadPlayerQueueActions {
                            val fresh = playerQueueActions
                            val current = playerQueueActionsDraft
                            if (fresh != null && current != null) playerQueueActionsDraft = managementPlayerQueueActionsRebased(current, fresh)
                        }
                    }
                }
            }
        ) { api ->
            val saved = api.updatePlayerQueueActions(draft.base.revision, draft.enabled, draft.validity)
            done = true
            // An answer landing after 查看测试数据 or 返回正式数据 belongs to the data left.
            if (generation == dataGeneration) {
                playerQueueActionsDraft = null
                keepPlayerQueueActions(saved)
            }
            overview?.venueName
        }
    }

    fun loadPlayerQueueActions(onLoaded: (() -> Unit)? = null) {
        val generation = dataGeneration
        playerQueueActionsLoading = true
        scope.launch {
            val result = runCatching { api().fetchPlayerQueueActions() }
            if (generation != dataGeneration) return@launch
            result
                .onSuccess {
                    keepPlayerQueueActions(it)
                    playerQueueActionsLoadError = null
                    onLoaded?.invoke()
                }
                .onFailure { throwable ->
                    if (throwable !is CancellationException) {
                        playerQueueActionsLoadError = failureText(throwable, "暂时无法连接服务端。")
                    }
                }
            playerQueueActionsLoading = false
        }
    }

    var directory by mutableStateOf<ManagementDirectory?>(null)
        private set
    var venueId by mutableStateOf<String?>(null)
        private set
    var legacy by mutableStateOf(false)
        private set
    var unsynced by mutableStateOf(false)
        private set
    var directoryError by mutableStateOf<String?>(null)
        private set
    var listing by mutableStateOf(false)
        private set
    val canChoose get() = testSessionId == null && (directory?.active?.size ?: 0) > 1
    val currentVenue get() = directory?.venues?.find { it.id == venueId }
    private var directoryRead = 0
    private var refreshRead = 0

    fun instanceApi(): ManagementApi {
        check(testSessionId == null)
        return ManagementApi(endpoint, token)
    }

    fun reloadDirectory() {
        if (!configured || testSessionId != null) return
        val request = ++directoryRead
        val generation = dataGeneration
        val service = instanceApi()
        listing = true
        scope.launch {
            try {
                val next = service.readDirectory()
                if (generation != dataGeneration || request != directoryRead) return@launch
                val previous = directory
                val key = "management.venue.$endpoint.${next.id}"
                val saved = venueId ?: preferences.getString(key, null)
                val replaced = previous != null && previous.id != next.id
                if (replaced) preferences.edit().putString(key, "").apply()
                val id = if (replaced) null else selectedManagementVenue(next.active, saved)
                directory = next
                directoryError = if ((saved != null && id == null) || replaced)
                    "原机厅已停用或无法访问，请重新选择机厅。" else null
                serverUnreachable = false
                if (previous == null || replaced || id != venueId) useVenue(id)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (generation != dataGeneration || request != directoryRead) return@launch
                if (directory == null && (error as? ManagementApiException)?.statusCode == 404) {
                    val old = runCatching { service.fetchOverview() }.getOrNull()
                    if (generation != dataGeneration || request != directoryRead) return@launch
                    if (old != null && old.queueId.isNotBlank()) {
                        legacy = true
                        overview = old
                        directoryError = null
                        return@launch
                    }
                }
                directoryError = failureText(error, "暂时无法读取机厅列表。")
                if (error is java.io.IOException) serverUnreachable = true
            } finally {
                if (request == directoryRead) listing = false
            }
        }
    }

    fun chooseVenue(id: String) {
        if (serverUnreachable) return
        if (testSessionId != null || pending.any { it.commandId == null }) {
            fail("请等待当前操作提交完成，或返回正式数据后再切换机厅。")
            return
        }
        if (id == venueId) return back()
        if (directory?.active?.none { it.id == id } != false) return
        directoryError = null
        useVenue(id)
    }

    private fun useVenue(id: String?) {
        venueId = id
        val key = "management.venue.$endpoint.${directory?.id}"
        if (id != null) preferences.edit().putString(key, id).apply()
        banner = null
        switchData(null)
    }

    fun api(): ManagementApi {
        val looking = testSessionId
        val generation = dataGeneration
        return ManagementApi(endpoint, token, looking, venueId) {
            // From the network thread; back here, and only while that test is still looked at.
            scope.launch { if (generation == dataGeneration && testSessionId == looking) leaveTest(ended = true) }
        }
    }

    /** 查看测试数据: everything shown from now on is the test's [sessionId]. */
    fun viewTest(sessionId: String) {
        if (testSessionId == sessionId) return
        switchData(sessionId)
    }

    /**
     * 返回正式数据, or the test looked at has [ended]: the venue's data again, with a banner saying
     * so where nothing else is said (a refused operation says it in its own).
     */
    fun leaveTest(ended: Boolean = false) {
        if (testSessionId == null) return
        switchData(null)
        if (ended && (banner == null || banner?.kind == BannerKind.RUNNING)) {
            banner = ResultBanner(BannerKind.SUCCESS, "测试同步已结束", "已返回正式数据。")
        }
    }

    private fun switchData(sessionId: String?) {
        testSessionId = sessionId
        dataGeneration += 1
        listing = false
        loading = false
        unsynced = false
        // Nothing of the other side stays: its pages, its queue, its operations still followed.
        overview = null
        pages = emptyList()
        pending = emptyList()
        playerQueueActions = null
        playerQueueActionsDraft = null
        playerQueueActionsSaving = false
        playerQueueActionsLoadError = null
        playerQueueActionsLoading = false
        if (banner?.kind == BannerKind.RUNNING) banner = null
        if (venueId != null || legacy) refresh()
    }

    fun open(page: ManagementPage) {
        pages = pages + page
    }

    fun back() {
        pages = pages.dropLast(1)
    }

    fun closePages() {
        pages = emptyList()
    }

    fun isPending(key: String): Boolean = pending.any { key in it.keys }

    fun saveConnection(newEndpoint: String, newToken: String) {
        // Corrected when saved, not while typing (maintainer, 2026-11-29): https:// added,
        // http changed to https, a full-width colon changed to a half-width one.
        endpoint = correctServerAddressInput(newEndpoint).trimEnd('/')
        token = newToken.trim()
        preferences.edit()
            .putString(MANAGEMENT_ENDPOINT_KEY, endpoint)
            .putString(MANAGEMENT_TOKEN_KEY, token)
            .apply()
        directory = null
        legacy = false
        venueId = null
        directoryError = null
        banner = null
        switchData(null)
        if (configured) reloadDirectory()
    }

    fun refresh(onDone: (() -> Unit)? = null) {
        if (!configured) return
        if (venueId == null && !legacy) {
            if (!listing) reloadDirectory()
            onDone?.invoke()
            return
        }
        loading = true
        val generation = dataGeneration
        val attempt = ++refreshRead
        val service = api()
        scope.launch {
            runCatching { service.fetchOverview() }
                .onSuccess {
                    if (generation != dataGeneration || attempt != refreshRead) return@onSuccess
                    unsynced = false
                    overview = it
                    serverUnreachable = false
                }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    if (generation != dataGeneration || attempt != refreshRead || throwable.isTestEnded()) return@onFailure
                    when ((throwable as? ManagementApiException)?.code) {
                        "TERMINAL_NOT_READY" -> {
                            overview = null
                            unsynced = true
                            serverUnreachable = false
                            return@onFailure
                        }
                        "VENUE_NOT_FOUND", "VENUE_DISABLED", "VENUE_MISMATCH", "VENUE_ID_REQUIRED" -> {
                            legacy = false
                            reloadDirectory()
                            return@onFailure
                        }
                    }
                    if (throwable is java.io.IOException) {
                        // The header says 暂时无法连接服务端。 already; a banner on every
                        // automatic refresh popped up with nothing sent (end-to-end run).
                        serverUnreachable = true
                    } else if (pending.isEmpty() && banner == null) {
                        // Never over another banner: it replaced the failure of the operation
                        // just sent, which named it, with a bare reason.
                        fail(failureText(throwable, "暂时无法连接服务端。"), MANAGEMENT_NOT_DONE_TITLE)
                    }
                }
            if (generation == dataGeneration && attempt == refreshRead) loading = false
            if (generation == dataGeneration) onDone?.invoke()
        }
    }

    /**
     * Takes back a command nobody waits for any more (a rollback preview given up or closed),
     * without a banner: the server refuses it once the terminal has taken it, which is fine.
     */
    fun cancelQuietly(commandId: String) {
        if (commandId.isBlank()) return
        val target = api()
        scope.launch { runCatching { target.cancelCommand(commandId) } }
    }

    fun fail(detail: String, title: String = MANAGEMENT_REJECTED_TITLE) {
        banner = ResultBanner(BannerKind.FAILURE, title, detail)
    }

    /**
     * Sends an operation and follows it until the terminal answers (30 times a second), with the
     * banners. [keys] are the registrations and machines whose tiles spin meanwhile; [onDone]
     * runs when the terminal has done it.
     */
    fun track(
        label: ManagementOperationLabel,
        keys: Set<String> = emptySet(),
        onDone: (() -> Unit)? = null,
        /** The red banner gives the terminal's reason alone (回溯排队状态, mockup R6). */
        reasonOnlyWhenRefused: Boolean = false,
        /** The green banner's title from the terminal's own sentence where it gives one (检查更新). */
        successFromTerminal: Boolean = false,
        send: suspend (ManagementApi) -> ManagementCommandResult
    ) {
        val operation = ManagementPendingOperation(null, label, keys, System.currentTimeMillis())
        pending = pending + operation
        // The blue banner this operation shows, to tell later whether another has replaced it.
        var running = ResultBanner(BannerKind.RUNNING, MANAGEMENT_WAITING_TITLE, joinDetail(label.operation, label.subject))
        banner = running
        // Sent to the venue's data or to a test; what comes back after a switch is not shown.
        val generation = dataGeneration
        val api = api()
        scope.launch {
            // Sending: a failure here means the terminal never got it (or a chain stopped).
            val initial = try {
                send(api)
            } catch (cancelled: CancellationException) {
                pending = pending - operation
                throw cancelled
            } catch (throwable: Throwable) {
                if (generation != dataGeneration) return@launch
                // A chain of commands that stopped part of the way names its own title (操作未全部完成).
                if (throwable is ManagementChainStopped) fail(throwable.detail, throwable.title)
                else {
                    if (throwable is java.io.IOException) serverUnreachable = true
                    fail(
                        joinDetail(label.operation, label.subject, failureText(throwable, "请求没有送达服务端，请稍后再试。")),
                        MANAGEMENT_NOT_DONE_TITLE
                    )
                }
                pending = pending - operation
                // Refused by the server (the queue moved on, say): show the queue it means, as
                // the banner asks to refresh; the banner stays (end-to-end run, 2026-12-13).
                // A test that ended has switched to the venue's data, which reads it already.
                if (throwable !is java.io.IOException && !throwable.isTestEnded()) refresh()
                return@launch
            }
            if (generation != dataGeneration) return@launch
            operation.commandId = initial.commandId
            serverUnreachable = false
            // Following: the command is with the server, so a failed read says nothing about it.
            // Once a second for 30 seconds, then every 5 seconds until the terminal answers or
            // the server gives up on it (it expires waiting commands after 10 minutes): a
            // terminal that comes back later still carries it out, and the app says so then.
            runCatching {
                var result = initial
                var polls = 0
                val giveUpAt = System.currentTimeMillis() + MANAGEMENT_FOLLOW_LIMIT_MILLIS
                while (
                    result.isWaiting() && initial.commandId.isNotEmpty() &&
                    System.currentTimeMillis() < giveUpAt && generation == dataGeneration
                ) {
                    if (polls == 30) {
                        // Only in place of this operation's own banner: one another action put up
                        // meanwhile (a refused 撤销, say) stays (功能审查后的调整).
                        val shown = banner == null || banner === running
                        running = ResultBanner(BannerKind.RUNNING, MANAGEMENT_STILL_WAITING, joinDetail(label.operation, label.subject))
                        if (shown) banner = running
                    }
                    delay(if (polls < 30) 1_000L else 5_000L)
                    polls += 1
                    result = runCatching { api.fetchCommand(initial.commandId) }
                        .onFailure { if (it is CancellationException) throw it }
                        .getOrDefault(result)
                }
                result
            }.onSuccess { result ->
                if (generation != dataGeneration) {
                    // The app looks at the other data now; this operation's banner has gone with it.
                    pending = pending - operation
                    return@onSuccess
                }
                if (result.isDone()) {
                    // The terminal answers before its new queue reaches the server: keep the
                    // operation's tiles spinning and the banner blue until an overview the
                    // terminal uploaded after it arrives, so the green banner and the pages
                    // change together (and nobody taps a tile that is about to move).
                    awaitTerminalUpload(api, result, result.commandId.ifEmpty { initial.commandId }, generation)
                    if (generation != dataGeneration) return@onSuccess
                }
                when {
                    result.status.equals("REJECTED", true) || result.status.equals("FAILED", true) -> {
                        val reason = result.detail ?: "现场终端没有执行这次操作。"
                        fail(if (reasonOnlyWhenRefused) reason else joinDetail(label.operation, label.subject, reason))
                    }
                    // Taken back from 等待执行的操作: never reported as done. Taken back here, its
                    // banner (已撤销…) has replaced this one; taken back on another device, this
                    // one still waits blue, so it says the same as a cancel here would.
                    result.status.equals("CANCELLED", true) -> {
                        if (banner == null || banner === running) {
                            banner = ResultBanner(BannerKind.SUCCESS, managementCancelledTitle(label.operation), label.subject)
                        }
                    }
                    result.isWaiting() ->
                        banner = ResultBanner(BannerKind.RUNNING, MANAGEMENT_STILL_WAITING, joinDetail(label.operation, label.subject))
                    else -> {
                        val title = result.detail?.takeIf { successFromTerminal && it.isNotBlank() } ?: label.success
                        banner = ResultBanner(
                            BannerKind.SUCCESS,
                            title.removeSuffix("。"),
                            joinDetail(label.subject, MANAGEMENT_DONE_SUFFIX)
                        )
                        onDone?.invoke()
                    }
                }
                pending = pending - operation
                refresh()
            }.onFailure { throwable ->
                pending = pending - operation
                if (throwable is CancellationException) throw throwable
            }
        }
    }

    /**
     * Reads the overview until it holds the queue as the terminal left it after the command
     * [commandId] (at most [MANAGEMENT_UPLOAD_WAIT_MILLIS]; the venue's network can take several
     * seconds).
     */
    private suspend fun awaitTerminalUpload(
        api: ManagementApi,
        result: ManagementCommandResult,
        commandId: String,
        generation: Int
    ) {
        val completedAt = result.completedAtMillis ?: return
        val startedAt = System.currentTimeMillis()
        var limit = MANAGEMENT_UPLOAD_WAIT_MILLIS
        while (true) {
            val read = runCatching { api.fetchOverview() }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
            if (generation != dataGeneration) return
            if (read != null) {
                overview = read
                serverUnreachable = false
                if (managementOverviewShows(read, commandId, completedAt)) return
                // A terminal that names its commands will say it; wait for that a little longer
                // than for a guess by the time.
                if (read.handledCommandIds != null) limit = MANAGEMENT_NAMED_UPLOAD_WAIT_MILLIS
            }
            if (System.currentTimeMillis() - startedAt >= limit) return
            delay(1_000L)
        }
    }

    /** A queue operation of [request]; its success title is the action's own sentence. */
    fun queueAction(request: ManagementTerminalActionRequest, operation: String, subject: String, onDone: (() -> Unit)? = null) {
        val current = overview ?: return
        val keys = request.registrationIds.toSet() + buildSet {
            add(request.machine.id)
            request.targetMachine?.id?.let(::add)
        }
        track(
            ManagementOperationLabel(operation, subject, managementQueueActionSuccess(request)),
            keys,
            onDone
        ) { api -> api.terminalQueueAction(current, request) }
    }

    /** An operation that does not wait for the terminal (修改密码): green at once. */
    fun direct(
        label: ManagementOperationLabel,
        onDone: (() -> Unit)? = null,
        /** Runs when the request has ended, either way (not when the banner closes). */
        onFinished: (() -> Unit)? = null,
        send: suspend (ManagementApi) -> String?
    ) {
        banner = ResultBanner(BannerKind.RUNNING, "正在提交", joinDetail(label.operation, label.subject))
        val generation = dataGeneration
        val service = api()
        scope.launch {
            runCatching { send(service) }
                .onSuccess { detail ->
                    if (generation != dataGeneration) return@onSuccess
                    banner = ResultBanner(BannerKind.SUCCESS, label.success.removeSuffix("。"), detail ?: label.subject)
                    onDone?.invoke()
                    refresh()
                }
                .onFailure { throwable ->
                    if (generation == dataGeneration && throwable !is CancellationException) {
                        fail(failureText(throwable, "请求没有送达服务端，请稍后再试。"), MANAGEMENT_NOT_DONE_TITLE)
                    }
                }
            if (generation == dataGeneration) onFinished?.invoke()
        }
    }

    private fun failureText(throwable: Throwable, fallback: String): String = managementFailureText(throwable, fallback)
}

/** The green title of an operation taken back from 等待执行的操作 (A3): 已撤销暂缓一次. */
internal fun managementCancelledTitle(operation: String): String = "已撤销$operation"

private fun ManagementCommandResult.isWaiting() =
    status.uppercase() in setOf("PENDING", "PROCESSING", "IN_PROGRESS")

private fun ManagementCommandResult.isDone() = status.equals("APPLIED", true)

/** How long the app follows a command the terminal has not answered (the server expires it at 10 minutes). */
internal const val MANAGEMENT_FOLLOW_LIMIT_MILLIS = 11 * 60_000L

/** How long the app waits for the terminal's upload after it carried an operation out. */
internal const val MANAGEMENT_UPLOAD_WAIT_MILLIS = 15_000L

/** The same for a terminal that names the commands its uploads hold (an upload already under way, then the one with the change). */
internal const val MANAGEMENT_NAMED_UPLOAD_WAIT_MILLIS = 30_000L

/**
 * Whether [overview] holds the queue as the terminal left it after the command [commandId].
 *
 * The terminal names the commands it had handled when it built each upload, which settles it.
 * Without that (an older terminal or server) it goes by the time: received in a later whole
 * second than the command was completed. That is only a guess: an upload built before the
 * command and slow on the venue's network passes it, and comparing within the same second let
 * the banner turn green over the old queue in the end-to-end run (2026-12-13).
 */
internal fun managementOverviewShows(overview: ManagementOverview, commandId: String, completedAtMillis: Long): Boolean {
    val handled = overview.handledCommandIds
    return if (handled != null && commandId.isNotEmpty()) {
        commandId.trim().lowercase() in handled
    } else {
        overview.receivedAtMillis > completedAtMillis
    }
}

/**
 * The reason a request failed, in the app's words: the server's own sentence, the terminal's
 * sentences for network failures (never the system's English message), or [fallback].
 */
internal fun managementFailureText(throwable: Throwable, fallback: String): String = when {
    throwable.isTestEnded() -> MANAGEMENT_TEST_ENDED_DETAIL
    else -> managementPlainFailureText(throwable, fallback)
}

/** The server refused a request of a test that has ended (查看测试数据). */
internal fun Throwable.isTestEnded(): Boolean =
    this is ManagementApiException && code == MANAGEMENT_TEST_SESSION_ENDED

private fun managementPlainFailureText(throwable: Throwable, fallback: String): String = when (throwable) {
    is ManagementApiException -> throwable.message?.takeIf { it.isNotBlank() } ?: fallback
    is java.net.SocketTimeoutException -> "连接服务端超时。"
    is java.net.UnknownHostException -> "无法解析服务端地址。"
    is javax.net.ssl.SSLException -> "无法建立安全连接，请检查设备时间或服务端证书。"
    is java.net.ConnectException -> "无法连接服务端。"
    else -> fallback
}

internal fun joinDetail(vararg parts: String): String = parts.filter { it.isNotBlank() }.joinToString("·")

/**
 * [text] kept on one line where it can (word joiners between its characters, no-break spaces).
 * Only for Chinese text: between a number or a Latin letter and Chinese the joiners take away the
 * gap the system draws there (09:05 创建 became 09:05创建 in the end-to-end run).
 */
/**
 * A panel's description with its last word and full stop kept on one line, so a narrow panel
 * never leaves one character such as "用。" on a line of its own (2026-12-13). Only an ending
 * of Chinese characters is joined: word joiners would stop the spacing around Latin text.
 */
internal fun managementPanelDescription(text: String): String = com.abcccc.maimaiqueue.phone.panelDescription(text)

internal fun managementKeptTogether(text: String): String = com.abcccc.maimaiqueue.phone.keptTogether(text)

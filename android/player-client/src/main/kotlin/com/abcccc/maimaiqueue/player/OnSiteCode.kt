package com.abcccc.maimaiqueue.player

import org.json.JSONObject

// The terminal's on-site code read by the app (1.1.0, server S7; design 3.7). The server decides
// what the code does: a signed-in player whose online registration waits for check-in is checked
// in at once (maintainer 2026-11-30: “如果他已经有线上登记，就签到”); anyone else gets a scan
// session, as from the terminal's own 使用移动设备登记 code. The website does the same
// (MobileRegistrationFlow.vue, openOnSiteCode and followCheckIn), with the same sentences.

/** What POST /api/queue-mobile/on-site answered. */
sealed interface OnSiteAnswer {
    /**
     * A scan session, opened as the terminal's 使用移动设备登记 code opens one; [registrationUrl]
     * is its page on the website, for 在浏览器中打开.
     */
    data class Join(val sessionToken: String, val registrationUrl: String?) : OnSiteAnswer

    /** The check-in sent to the terminal; its result is read as a command's. */
    data class CheckIn(val commandId: String) : OnSiteAnswer

    /**
     * The player, already queueing, has confirmed being on site (玩家操作现场队列, contract 五.2):
     * back to the queue with 已在现场确认. A scan for the confirmation alone (1.4.1,
     * `confirm_on_site`) is answered so whatever came of it: [allowed] false with the server's
     * [reason] and [reasonText] (NOT_QUEUED for a player without a registration, BLOCKED, …);
     * the answer of a 1.4.0 server, without these fields, is a confirmation.
     */
    data class OnSiteConfirmed(
        val registrationId: String?,
        val machineId: String?,
        val allowed: Boolean = true,
        val reason: String? = null,
        val reasonText: String = ""
    ) : OnSiteAnswer

    companion object {
        fun fromJson(payload: JSONObject): OnSiteAnswer? = when (payload.string("kind")) {
            "CHECK_IN" -> payload.obj("command")?.string("command_id")?.takeIf(String::isNotEmpty)?.let(::CheckIn)
            "ON_SITE_CONFIRMED" -> OnSiteConfirmed(
                registrationId = payload.string("registration_id"),
                machineId = payload.string("machine_id"),
                allowed = payload.value("allowed") as? Boolean ?: true,
                reason = payload.string("reason")?.trim()?.takeIf(String::isNotEmpty),
                reasonText = payload.string("reason_text")?.trim().orEmpty()
            )
            "JOIN" -> payload.string("session_token")?.takeIf(String::isNotEmpty)?.let { token ->
                Join(token, payload.string("registration_url")?.takeIf(String::isNotEmpty))
            }
            else -> null
        }
    }
}

/** The request the app sends for a code it read; [requestId] makes a resend harmless. */
object OnSiteCodeRequest {
    /**
     * [confirmOnSite]: the scan of 在现场扫码后可以操作 (1.4.1), for the on-site confirmation alone:
     * a player already queueing is answered ON_SITE_CONFIRMED whatever came of it, never a scan
     * session.
     */
    fun payload(requestId: String, link: QrLink, confirmOnSite: Boolean = false): JSONObject = JSONObject()
        .put("request_id", requestId)
        .put("code", link.token)
        // Answered ON_SITE_CONFIRMED for a player already queueing (1.4.0). A server before 1.4.0
        // refuses the request for it: see [sendToAnyServer].
        .put(ACCEPTS_ON_SITE_CONFIRMED, true)
        .apply { if (confirmOnSite) put(CONFIRM_ON_SITE, true) }
        .apply { link.machineId?.let { put("machine_id", it) } }

    const val ACCEPTS_ON_SITE_CONFIRMED = "accepts_on_site_confirmed"
    const val CONFIRM_ON_SITE = "confirm_on_site"

    /** How every server up to 1.4.1 refuses a field of this request it does not know. */
    const val UNKNOWN_FIELD_REFUSAL = "请求包含不支持的字段。"

    /**
     * [send]s [payload]. An older server refuses a field it does not know with 400 and no code
     * (“请求包含不支持的字段。”), before it looks at the code: the newest field is then taken out
     * of [payload] and the request sent once more, as the website does (MobileRegistrationFlow.vue,
     * openOnSiteCode). First [CONFIRM_ON_SITE] (a server before 1.4.1, which still answers
     * ON_SITE_CONFIRMED for a player already queueing), then [ACCEPTS_ON_SITE_CONFIRMED] (before
     * 1.4.0). The fields stay out of the payload's later sends (the retries of [sendWhileSyncing]);
     * any other refusal is passed on as it came: only that answer is an older server's, and a
     * confirming scan resent without its field after any other 400 could open a new scan session
     * (review 2026-12-16).
     */
    fun <T> sendToAnyServer(payload: JSONObject, send: (JSONObject) -> T): T {
        while (true) {
            try {
                return send(payload)
            } catch (error: PlayerApiException) {
                if (
                    error.status != 400 || !error.code.isNullOrEmpty() ||
                    error.message != UNKNOWN_FIELD_REFUSAL
                ) throw error
                when {
                    payload.has(CONFIRM_ON_SITE) -> payload.remove(CONFIRM_ON_SITE)
                    payload.has(ACCEPTS_ON_SITE_CONFIRMED) -> payload.remove(ACCEPTS_ON_SITE_CONFIRMED)
                    else -> throw error
                }
            }
        }
    }

    /** The server's answer while the player's online registration made a moment ago has not reached it yet. */
    const val REGISTRATION_SYNCING = "REGISTRATION_SYNCING"
    const val SYNC_RETRIES = 3
    const val SYNC_RETRY_DELAY_MS = 2_000L

    /**
     * [send]s the request, and again while the server answers [REGISTRATION_SYNCING]: a scan a
     * moment after joining online, before the terminal's upload held the new registration
     * (2026-12-06). The server waits up to 10 seconds itself; then [SYNC_RETRIES] more times at
     * most, as the website does (MobileRegistrationFlow.vue, openOnSiteCode).
     */
    fun <T> sendWhileSyncing(waiter: DeliveryWaiter, send: () -> T): T {
        var retries = 0
        while (true) {
            try {
                return send()
            } catch (error: PlayerApiException) {
                if (error.code != REGISTRATION_SYNCING || retries >= SYNC_RETRIES) throw error
                retries += 1
                waiter.sleep(SYNC_RETRY_DELAY_MS)
            }
        }
    }
}

/** How a scan check-in ended, for the banner of 排队状态 or the sheet. */
data class OnSiteCheckInResult(val kind: QueueCommandOutcome.Kind, val title: String, val detail: String)

/**
 * Waits for the terminal to carry out a scan check-in, as the website's followCheckIn: a reading
 * every [POLL_INTERVAL_MS], [POLL_ATTEMPTS] at most. The calls block; run them off the main thread.
 */
class OnSiteCheckInFollower(
    private val transport: QueueCommandTransport,
    private val waiter: DeliveryWaiter = ThreadSleepWaiter
) {
    fun follow(commandId: String): OnSiteCheckInResult {
        val started = System.nanoTime()
        var pending = false
        for (attempt in 0 until POLL_ATTEMPTS) {
            if ((System.nanoTime() - started) / 1_000_000L >= POLL_INTERVAL_MS * POLL_ATTEMPTS) break
            waiter.sleep(POLL_INTERVAL_MS)
            // Polling already retries. Nesting the submission retries here could take
            // several minutes for each failed read.
            val command = try {
                transport.readCommand(commandId, RESULT_UNREADABLE)
            } catch (error: PlayerApiException) {
                if (error.code == "ACCOUNT_LOGIN_REQUIRED" || error.status == 401) {
                    return unknown(LOGIN_EXPIRED)
                }
                // This private command is no longer readable by this session.
                if (error.status == 404) return unknown()
                null
            } catch (_: Exception) {
                null
            }
            when (command?.string("status")) {
                "PENDING" -> pending = true
                "APPLIED" -> return OnSiteCheckInResult(QueueCommandOutcome.Kind.SUCCESS, DONE_TITLE, "")
                "REJECTED", "CANCELLED" -> return OnSiteCheckInResult(
                    QueueCommandOutcome.Kind.ERROR,
                    NOT_DONE_TITLE,
                    command.string("result_detail")?.takeIf(String::isNotEmpty) ?: "现场终端没有执行这次操作。"
                )
                else -> pending = false
            }
        }
        if (!pending) return unknown()
        return OnSiteCheckInResult(QueueCommandOutcome.Kind.PENDING, STILL_PENDING_TITLE, STILL_PENDING_DETAIL)
    }

    private fun unknown(detail: String = "请刷新查看登记的最新状态。") =
        OnSiteCheckInResult(QueueCommandOutcome.Kind.UNKNOWN, CommandDelivery.UNKNOWN_OPERATION_TITLE, detail)

    companion object {
        const val POLL_INTERVAL_MS = 1_500L
        const val POLL_ATTEMPTS = 40

        /** The sheet's title while the terminal carries out the check-in. */
        const val TITLE = "现场签到"
        const val DONE_TITLE = "现场签到已完成"
        const val NOT_DONE_TITLE = "操作未完成"
        const val STILL_PENDING_TITLE = "等待现场终端处理"
        const val STILL_PENDING_DETAIL = "操作仍在等待现场终端处理，请稍后刷新查看。"

        /** An account bound from 扫码签到 of the terminal, the check-in not sent on. */
        const val AFTER_BINDING_FAILED_TITLE = "签到没有完成"
        fun afterBindingFailed(detail: String): String = "玩家账户已绑定。${detail}请扫描现场终端首页的二维码完成签到。"
        private const val RESULT_UNREADABLE = "暂时无法读取现场处理结果。"
        private const val LOGIN_EXPIRED = "登录状态已失效，请重新登录。"
    }
}

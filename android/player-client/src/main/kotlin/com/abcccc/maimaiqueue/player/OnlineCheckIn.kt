package com.abcccc.maimaiqueue.player

import org.json.JSONObject

/**
 * How long an online registration may wait for its check-in, how many turns it may miss before it
 * is removed, and whether it is checked in by scanning only, as the terminal carries it out
 * (online_check_in of the snapshot and of the account's registrations). Terminals before 1.1.0 do
 * not say so: 30 minutes, none, and 已到场 on the terminal.
 */
data class OnlineCheckInRule(val minutes: Int, val skippedTurns: Int, val scan: Boolean = false) {
    val millis: Long get() = minutes * 60_000L

    companion object {
        val BEFORE_1_1_0 = OnlineCheckInRule(30, 0)

        fun fromJson(source: JSONObject?): OnlineCheckInRule {
            val minutes = source?.int("minutes")?.takeIf { it > 0 }
            val skippedTurns = (source?.int("skipped_turns") ?: source?.int("skippedTurns"))?.takeIf { it >= 0 }
            return if (minutes != null && skippedTurns != null) OnlineCheckInRule(minutes, skippedTurns, source.flag("scan")) else BEFORE_1_1_0
        }
    }
}

/** The website's sentences about the check-in (queueActionAvailability.js), word for word. */
object OnlineCheckInCopy {
    /**
     * What happens when the turn of an online registration comes before its check-in, set apart in
     * bold wherever it is said (maintainer, 2026-11-30: “也要强调线上登记被轮到时仍未签到会自动移除”).
     * [skippedTurns]: the turns the registration has missed already.
     */
    fun turnNotice(rule: OnlineCheckInRule, skippedTurns: Int = 0): String = when {
        skippedTurns > 0 -> "这份登记已轮空一次。即使未满 ${rule.minutes} 分钟，再次轮到进入游玩位置时仍未签到，登记会自动移除。"
        rule.skippedTurns > 0 ->
            "即使未满 ${rule.minutes} 分钟，首次轮到时仍未签到，登记也会轮空一次并移至队尾；再次轮到时仍未签到，登记会自动移除。"
        else -> "即使未满 ${rule.minutes} 分钟，轮到进入游玩位置时仍未签到，这份登记也会自动移除。"
    }

    /**
     * Where and how to check in, for a player who is not at the venue. [signedIn]: said to the
     * player in their own account, which the scan needs; otherwise to anybody.
     */
    fun how(rule: OnlineCheckInRule, signedIn: Boolean = true, profileKept: Boolean = false): String = when {
        !rule.scan -> "请到现场扫描现场终端首页的二维码，或在现场终端点按你的登记并选择“已到场”。"
        profileKept -> KEPT_PROFILE_CHECK_IN
        signedIn -> "请到现场扫描现场终端首页的二维码完成签到。"
        else -> "请到现场扫描现场终端首页的二维码，登录玩家账户后完成签到；还没有玩家账户时，请在现场终端点按你的登记，先绑定玩家账户。"
    }

    /**
     * A profile kept on this device without an account (1.4.0): the scan check-in is for bound
     * profiles only (2026-11-30), so the terminal binds first and checks in after (plan 第八章 A3).
     */
    const val KEPT_PROFILE_CHECK_IN_TITLE = "签到前需要绑定玩家账户"
    const val KEPT_PROFILE_CHECK_IN_STEPS = "请在现场终端点按这份登记并选择“扫码签到”，再用此设备扫描现场终端上的二维码，绑定后自动完成签到。"
    const val KEPT_PROFILE_CHECK_IN = "$KEPT_PROFILE_CHECK_IN_TITLE。$KEPT_PROFILE_CHECK_IN_STEPS"

    /** 为他人线上加入排队: who checks the registration in. */
    fun forOther(rule: OnlineCheckInRule): String = "请先取得这名玩家的同意。登记创建后，" + byThePlayer(rule)

    /** [how] of a registration made for somebody else, said to the one who made it (not “你的登记”). */
    fun howForOther(rule: OnlineCheckInRule): String =
        byThePlayer(rule) + if (rule.scan) "还没有玩家账户时，请在现场终端点按这份登记，先绑定玩家账户。" else ""

    private fun byThePlayer(rule: OnlineCheckInRule): String =
        "须由这名玩家本人到现场${if (rule.scan) "登录其玩家账户" else ""}完成签到；创建登记的人不能代为签到，也不能代替这名玩家操作这份登记。"

    /** The title of the notice in the online join. */
    fun noticeTitle(rule: OnlineCheckInRule): String = "须在 ${rule.minutes} 分钟内、轮到游玩之前完成签到"

    /** The time limit on its own, before [turnNotice] in the online join. */
    fun expiryText(rule: OnlineCheckInRule): String = "超过 ${rule.minutes} 分钟仍未签到，登记会自动移除。"

    /** An online registration that already exists and still has to check in (online join, 已在排队). */
    fun existingText(rule: OnlineCheckInRule): String =
        "这份线上登记仍需在创建后的 ${rule.minutes} 分钟内到现场完成签到，超过时限仍未签到的登记会自动移除。"

    /** The time limit of an online registration that still has to check in, then [turnNotice]. */
    fun limitText(
        restarted: Boolean,
        tellsHowToCheckIn: Boolean,
        rule: OnlineCheckInRule,
        skippedTurns: Int = 0,
        signedIn: Boolean = true,
        profileKept: Boolean = false
    ): String {
        val limit = if (restarted) {
            "这份登记的 ${rule.minutes} 分钟签到时限已重新开始计时。请在本次时限内完成现场签到，超过时限仍未签到的登记会自动移除。"
        } else {
            "请在创建线上登记后的 ${rule.minutes} 分钟内完成现场签到，超过时限仍未签到的登记会自动移除。"
        }
        return limit + turnNotice(rule, skippedTurns) + if (tellsHowToCheckIn) how(rule, signedIn, profileKept) else ""
    }

    /** 线上登记·待签到, with the turn it has missed. */
    fun stateText(skippedTurns: Int = 0): String =
        if (skippedTurns > 0) "线上登记·待签到（已轮空 $skippedTurns 次）" else "线上登记·待签到"

    /** The reminders' short sentence; the page says it in full. */
    fun turnReminder(rule: OnlineCheckInRule, skippedTurns: Int): String =
        if (skippedTurns < rule.skippedTurns) {
            "轮到进入游玩位置时仍未签到，这份登记会轮空一次并移至队尾。"
        } else {
            "轮到进入游玩位置时仍未签到，这份登记会自动移除。"
        }
}

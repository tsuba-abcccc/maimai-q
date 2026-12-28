package com.abcccc.maimaiqueue.player

/**
 * Waits in words, word for word as the website writes them (public-site/src/queue/
 * waitEstimateCopy.js), which in turn follows the terminal. WebParityTest holds the two together:
 * change the website's file and this one in the same piece of work.
 */
object WaitEstimateCopy {
    const val LONG_WAIT_MINUTES = 120
    const val LONG_WAIT_TEXT = "2 小时以上"
    const val NEW_REGISTRATION_WAIT_LABEL = "新登记预计等待"
    const val CLOSING_WARNING_TITLE = "可能无法在闭店前游玩"
    const val CLOSING_WARNING_CONFIRM = "加入排队"

    /**
     * Below an hour in minutes (约 45 分钟), from an hour on in hours and minutes without a zero
     * (约 1 小时 15 分钟), above two hours 2 小时以上 without 约 or 最快.
     */
    fun formatWaitAmount(minutes: Int, earliest: Boolean = false): String {
        if (minutes > LONG_WAIT_MINUTES) return LONG_WAIT_TEXT
        val amount = if (minutes >= 60) {
            val hours = minutes / 60
            val rest = minutes % 60
            if (rest == 0) "$hours 小时" else "$hours 小时 $rest 分钟"
        } else {
            "$minutes 分钟"
        }
        return if (earliest) "最快约 $amount" else "约 $amount"
    }

    /** [amount] after a word in Chinese: a space before a leading number, as 这份登记 2 小时以上. */
    private fun afterWord(amount: String): String =
        if (amount.firstOrNull()?.let { it in '0'..'9' } == true) " $amount" else amount

    /** The earlier wait when online registrations ahead do not check in; [subject] is 这份登记 or 这个位置. */
    fun onlineMissingWaitNote(subject: String, minutes: Int?): String? {
        if (minutes == null) return null
        return if (minutes <= 0) {
            "前方的线上登记未按时签到时，${subject}可能很快可以游玩。"
        } else {
            "前方的线上登记未按时签到时，$subject${afterWord(formatWaitAmount(minutes, true))}后游玩。"
        }
    }

    /** The wait if the system arranges nobody between the two machines, on its own line. */
    fun noArrangementWaitNote(subject: String, minutes: Int?): String? {
        if (minutes == null) return null
        return "系统未在两台机台之间安排登记时，$subject${afterWord(formatWaitAmount(minutes))}后游玩。"
    }

    /** The value under 新登记预计等待 or 转入后预计等待. */
    fun newRegistrationWaitText(minutes: Int?): String {
        if (minutes == null) return "暂时无法估算"
        return if (minutes <= 0) "很快可以游玩" else formatWaitAmount(minutes)
    }

    /** The same while joining with the tick box for the two machines on. */
    fun newRegistrationWaitTextWithPaired(minutes: Int?, pairedEarliestMinutes: Int?): String {
        if (pairedEarliestMinutes == null || (minutes != null && pairedEarliestMinutes >= minutes)) {
            return newRegistrationWaitText(minutes)
        }
        return if (pairedEarliestMinutes <= 0) "可能很快可以游玩" else formatWaitAmount(pairedEarliestMinutes, true)
    }

    /** What waits at a machine; the count of waiting positions is left out where it is unknown. */
    fun machineQueueSummary(registrationCount: Int, waitingPositionCount: Int?, emptyText: String): String {
        if (registrationCount == 0) return emptyText
        if (waitingPositionCount == null) return "$registrationCount 份登记"
        return "$waitingPositionCount 个等待位置·$registrationCount 份登记"
    }

    /** Whether a new registration's wait, counted from now, ends after closing time. */
    fun waitExtendsPastClosing(minutes: Int?, closesAtMillis: Long?, nowMillis: Long): Boolean {
        if (closesAtMillis == null) return false
        if (minutes == null || minutes < 0) return false
        return nowMillis + minutes * 60_000L > closesAtMillis
    }

    /** 可能晚于 HH:mm 闭店, on a machine whose wait ends after closing time (the terminal's and the website's words); else null. */
    fun lateForClosing(minutes: Int?, closesAtMillis: Long?, nowMillis: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String? =
        if (closesAtMillis == null || !waitExtendsPastClosing(minutes, closesAtMillis, nowMillis)) null
        else "可能晚于 ${PairedQueueCopy.clockTime(closesAtMillis, zone)} 闭店"

    /** The sentence of the closing-time warning; [closingTime] is HH:mm or null. */
    fun closingWarningText(
        machineName: String,
        minutes: Int?,
        closingTime: String?,
        alternativeMachineNames: List<String> = emptyList(),
        submitting: Boolean = true
    ): String = buildString {
        val closing = if (closingTime.isNullOrEmpty()) "闭店前" else " $closingTime 闭店前"
        append("在 $machineName 排队，")
        if (minutes != null) {
            // 2 小时以上 starts with a digit and takes a space after 等待.
            val amount = formatWaitAmount(minutes)
            append(if (amount.first().isDigit()) "预计需要等待 $amount，" else "预计需要等待$amount，")
        }
        append("可能无法在${closing}游玩。")
        if (alternativeMachineNames.isNotEmpty()) {
            append("也可以改选 ${alternativeMachineNames.joinToString("、")}。")
        }
        if (submitting) append("是否仍要加入排队？")
    }
}

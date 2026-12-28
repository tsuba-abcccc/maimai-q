package com.abcccc.maimaiqueue.player

import org.json.JSONObject

// 终端操作前扫码认证 (1.4.0; contract docs/plans/remote-player-operations-contract-2026-12.md 十一,
// 十二; mockup docs/mockups/scan-check-in-mockup.html part 三): a player who turned 允许现场终端操作
// 登记 off scans the terminal's code and confirms, on this page, the one operation shown there. The
// website's OperationConfirmationPage.vue has the same rows and sentences.

/** GET /api/player-account/operation-confirmations/{token}. */
data class OperationConfirmationRequest(
    /** PENDING, CONFIRMED, EXPIRED or CANCELLED. */
    val status: String,
    /**
     * CHANGE_PREFERENCE, TRANSFER, POSTPONE or LEAVE_QUEUE; 退出排队 is drawn red. From 1.4.2 also
     * EDIT_PROFILE (允许现场终端编辑资料 off), whose rows name the profile and the terminal.
     */
    val operation: String,
    val operationLabel: String,
    val displayName: String,
    val positionLabel: String,
    val expiresAtMillis: Long?,
    val canConfirm: Boolean,
    /** Why this account cannot confirm (“这项操作须由这份登记的玩家本人确认。”). */
    val refusal: String?
) {
    val pending: Boolean get() = status == "PENDING"

    /** The names of the first two rows: 登记 and 位置, or for 编辑玩家资料 玩家资料 and 终端. */
    val subjectRowName: String get() = if (operation == EDIT_PROFILE) "玩家资料" else "登记"
    val placeRowName: String get() = if (operation == EDIT_PROFILE) "终端" else "位置"

    companion object {
        const val TITLE = "确认在现场终端操作"
        const val NOTE = "确认后，请在现场终端继续操作。只对这一次操作有效。"
        const val CONFIRMED_TITLE = "已确认"
        const val CONFIRMED_TEXT = "请在现场终端继续操作。"
        const val EXPIRED_TEXT = "二维码已过期，请在现场终端上重新操作。"
        const val READ_FAILED = "暂时无法读取这项操作，请稍后重试。"
        const val CONFIRM_FAILED = "暂时无法确认这项操作，请稍后重试。"
        const val NOT_FOUND_TEXT = "二维码无效或已过期，请在现场终端上重新操作。"
        const val REFUSAL_TEXT = "这项操作须由这份登记的玩家本人确认。"
        const val SIGN_IN_TEXT = "请先登录玩家账户。"
        const val LEAVE_QUEUE = "LEAVE_QUEUE"
        const val EDIT_PROFILE = "EDIT_PROFILE"

        fun fromJson(source: JSONObject): OperationConfirmationRequest = OperationConfirmationRequest(
            status = source.string("status")?.uppercase().orEmpty(),
            operation = source.string("operation")?.uppercase().orEmpty(),
            operationLabel = source.string("operation_label").orEmpty(),
            displayName = source.string("display_name").orEmpty(),
            positionLabel = source.string("position_label").orEmpty(),
            expiresAtMillis = source.long("expires_at"),
            // Always sent (contract 十一 4). Left out, it reads as OperationConfirmationPage.vue reads
            // it (`!== false`): the confirmation itself still refuses anyone but the player (403).
            canConfirm = source.notFalse("can_confirm"),
            refusal = source.string("refusal")?.takeIf { it.isNotEmpty() }
        )
    }
}

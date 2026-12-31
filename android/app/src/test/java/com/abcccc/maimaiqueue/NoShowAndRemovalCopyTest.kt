package com.abcccc.maimaiqueue

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The no-show cards' “适用” lines, and the reminder and 未到场 button on removing a registration
 * (maintainer, 2026-12-13/14).
 */
class NoShowAndRemovalCopyTest {
    @Test
    fun firstNoShowMovesAnUncertainPlayerToTheEnd() {
        assertEquals("玩家会稍晚回来，或无法确认是否回来。", noShowMoveToTailFits("玩家", repeated = false))
        assertEquals("已确认玩家不会回来。", noShowRemoveFits("玩家", broad = false))
        assertEquals("这组玩家会稍晚回来，或无法确认是否回来。", noShowMoveToTailFits("这组玩家", repeated = false))
        assertEquals("已确认这组玩家不会回来。", noShowRemoveFits("这组玩家", broad = false))
    }

    @Test
    fun repeatedNoShowRemovesAnUncertainPlayer() {
        assertEquals("玩家会回来，但需要一些时间。", noShowMoveToTailFits("玩家", repeated = true))
        assertEquals("玩家不会回来，或无法确认是否回来。", noShowRemoveFits("玩家", broad = true))
        assertEquals("这组玩家会回来，但需要一些时间。", noShowMoveToTailFits("这组玩家", repeated = true))
        assertEquals("这组玩家不会回来，或无法确认是否回来。", noShowRemoveFits("这组玩家", broad = true))
    }

    @Test
    fun removalReminderIsOneSentenceBesideTheNoShowButton() {
        assertEquals(
            "除非已确认这名玩家不会回来，或现场有明确要求，否则不应移除他人的登记。",
            removalReminder(group = false)
        )
        assertEquals(
            "除非已确认这组玩家不会回来，或现场有明确要求，否则不应移除他人的登记。",
            removalReminder(group = true)
        )
        assertEquals(
            "应记录这名玩家未到场，并选择如何处理这份登记。",
            removalNoShowExplanation(group = false)
        )
        assertEquals(
            "应记录这组玩家未到场，并选择如何处理这组登记。",
            removalNoShowExplanation(group = true)
        )
    }

    private fun registration(
        key: Int,
        absence: QueueAbsenceStatus = QueueAbsenceStatus.NONE,
        checkIn: Boolean = false
    ) = Registration(
        key = key,
        displayId = "玩家-$key",
        preference = PlayPreference.OPEN_TO_JOIN,
        absenceStatus = absence,
        requiresOnSiteCheckIn = checkIn
    )

    @Test
    fun noShowButtonIsGreyWithTheReasonOfThePositionMenu() {
        val one = listOf(registration(1))
        val two = listOf(registration(1), registration(2))
        // Usable: no reason, the button shows its explanation.
        assertEquals(null, noShowUnavailableReason(true, one, canReportNoShow = true))
        assertEquals(
            "当前机台已停止使用，暂不能执行这项操作。",
            noShowUnavailableReason(false, one, canReportNoShow = true)
        )
        assertEquals(
            "现在还未轮到这名玩家游玩，不能记录为未到场。",
            noShowUnavailableReason(true, one, canReportNoShow = false)
        )
        assertEquals(
            "现在还未轮到这个位置中的玩家游玩，不能记录为未到场。",
            noShowUnavailableReason(true, two, canReportNoShow = false)
        )
        assertEquals(
            "这份登记将暂缓一次，本次机会会被跳过，不能记录为未到场。",
            noShowUnavailableReason(
                true,
                listOf(registration(1, absence = QueueAbsenceStatus.DEFER_ONE_ROUND)),
                canReportNoShow = false
            )
        )
        assertEquals(
            "这份线上登记尚未完成现场签到，不会进入游玩位置，不能记录为未到场。",
            noShowUnavailableReason(true, listOf(registration(1, checkIn = true)), canReportNoShow = false)
        )
    }
}

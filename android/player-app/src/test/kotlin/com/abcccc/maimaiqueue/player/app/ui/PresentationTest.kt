package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.QueueTextSize
import com.abcccc.maimaiqueue.player.*
import org.junit.Assert.*
import org.junit.Test

class PresentationTest {
    private val rule = OnlineCheckInRule(45, 1, scan = true)
    private val registration = QueueRegistration(
        displayId = "小林", registrationId = "a", preference = "SOLO",
        temporaryAwaySkippedTurns = 1, onlineRegistrationPendingCheckIn = true,
        createdAt = 1_700_000_000_000L,
    )

    @Test fun keptProfileAndSkippedTurnAreIndependent() {
        val facts = checkInPresentation(rule, registration, operational = true, kept = true)
        assertTrue(facts.notice.contains(OnlineCheckInCopy.KEPT_PROFILE_CHECK_IN_TITLE))
        assertTrue(facts.notice.contains(OnlineCheckInCopy.turnNotice(rule, 1)))
        assertTrue(facts.rules.contains(OnlineCheckInCopy.KEPT_PROFILE_CHECK_IN_STEPS))
        assertTrue(facts.rules.contains(AFTER_CHECK_IN))
    }

    @Test fun noMadeUpDeadlineWhenPausedOrMissingClock() {
        val paused = checkInPresentation(rule, registration, false, false, deadline = 1L)
        assertTrue(paused.notice.contains("暂停"))
        assertFalse(paused.heading.contains("前签到"))
        val unknown = checkInPresentation(rule, null, true, false)
        assertEquals("签到时限为 45 分钟", unknown.heading)
        assertFalse(unknown.rules.contains("创建线上登记后"))
    }

    @Test fun resumedClockStartsAtTheNewOrigin() {
        val restart = registration.createdAt!! + 600_000L
        val current = registration.copy(onlineCheckInStartedAt = restart)
        val facts = checkInPresentation(rule, current, true, false)
        assertEquals("${PairedQueueCopy.clockTime(restart + rule.millis)} 前签到", facts.heading)
        assertTrue(facts.notice.contains("重新开始"))
        assertFalse(facts.notice.contains("绑定玩家账户"))
    }

    @Test fun theSheetSaysUntilWhenAndWhatHappensAtTheTurn() {
        val first = registration.copy(temporaryAwaySkippedTurns = 0)
        val due = PairedQueueCopy.clockTime(first.createdAt!! + rule.millis)
        assertEquals("须在 $due 前完成签到。" + OnlineCheckInCopy.turnNotice(rule), pendingCheckInNote(rule, first, true))
        val restart = first.createdAt!! + 600_000L
        val again = pendingCheckInNote(rule, first.copy(onlineCheckInStartedAt = restart), true, deadline = 1L)
        assertTrue("the restarted clock comes first", again.startsWith("须在 ${PairedQueueCopy.clockTime(restart + rule.millis)} 前"))
        assertTrue(pendingCheckInNote(rule, registration, true).endsWith(OnlineCheckInCopy.turnNotice(rule, 1)))
        // Neither a stopped clock nor an unknown one has a time to name.
        assertEquals(checkInPresentation(rule, first, false, false).notice, pendingCheckInNote(rule, first, false))
        assertTrue(pendingCheckInNote(rule, first.copy(createdAt = null), true).startsWith("超过 45 分钟仍未签到"))
    }

    @Test fun missingIdentifierDoesNotPromiseAnActiveRegistration() {
        assertEquals("线上登记处理结果", onlineResultTitle(null))
        assertEquals("线上登记处理结果", onlineResultTitle(" "))
        assertEquals("已加入排队", onlineResultTitle("a"))
    }

    private val tile = LogLayoutTile("a", "小林", "", "NORMAL", true)
    private val subjects = listOf(LogSubject(listOf("a"), listOf("小林"), "NEW"))
    private fun layout(vararg tiles: LogLayoutTile) = LogLayout(listOf(
        LogLayoutMachine("A", "机台 A", listOf(
            LogLayoutPosition("A1", false, false, null, tiles.toList())
        ))
    ))

    @Test fun onlyLinkUniquelyIdentifiedParticipants() {
        val ids = listOf("a")
        assertEquals(listOf(LogTarget("a", "小林")), registrationLinks(subjects, ids, layout(tile)))
        assertTrue(registrationLinks(subjects, ids, null).isEmpty())
        assertTrue(registrationLinks(subjects, emptyList(), layout(tile)).isEmpty())
        assertTrue(registrationLinks(subjects, ids, layout(tile, tile.copy(registrationId = "b"))).isEmpty())
        assertTrue(registrationLinks(subjects, ids, layout(tile.copy(involved = false))).isEmpty())
        assertTrue(registrationLinks(subjects, ids, layout(tile.copy(name = "单人游玩"))).isEmpty())
        assertTrue(registrationLinks(subjects, ids, layout(tile.copy(registrationId = "b"))).isEmpty())
        assertTrue(registrationLinks(emptyList(), ids, layout(tile)).isEmpty())
    }

    @Test fun sheetBackGoesOneStepAtATime() {
        val actions = OwnActions({ null }, { null })
        actions.sheet = OwnSheet.Log
        assertEquals(OwnSheet.Menu, actions.backTarget())
        actions.openFriendPair("a")
        assertEquals(OwnSheet.Preference, actions.backTarget())
        actions.sheet = OwnSheet.Preference
        assertNull(actions.backTarget())
        actions.sheet = OwnSheet.Menu
        assertNull(actions.backTarget())
    }

    @Test fun mobileTypographyUsesSharedRoles() {
        with(playerTextStyles) {
            assertEquals(QueueTextSize.PageTitle, title1.fontSize)
            assertEquals(QueueTextSize.DialogTitle, title3.fontSize)
            assertEquals(QueueTextSize.SectionTitle, title2.fontSize)
            assertEquals(QueueTextSize.CardTitle, title4.fontSize)
            assertEquals(QueueTextSize.Control, button.fontSize)
            assertEquals(QueueTextSize.Control, headline1.fontSize)
            assertEquals(QueueTextSize.Body, body1.fontSize)
            assertEquals(QueueTextSize.Body, main.fontSize)
            assertEquals(QueueTextSize.Caption, body2.fontSize)
            assertEquals(QueueTextSize.Caption, subtitle.fontSize)
            assertEquals(QueueTextSize.Label, footnote2.fontSize)
        }
    }
}

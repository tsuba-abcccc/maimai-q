package com.abcccc.maimaiqueue.player.app.ui

import org.junit.Assert.*
import org.junit.Test

class PlayerNavigationTest {
    @Test
    fun otherPlayerLookupKeepsPersonalJoinEntry() {
        val nav = PlayerNavigation()
        nav.show(Screen.OnlineJoin, true)
        val personal = nav.top
        nav.show(Screen.OtherOnlineJoin, true)
        assertEquals(3, nav.stack.size)
        assertSame(personal, nav.stack[1])
        nav.show(Screen.OnlineJoin, true)
        assertSame(personal, nav.top)
    }

    @Test
    fun scanReturnsToItsActualCaller() {
        val scan = Screen.Scan(Screen.Login)
        assertEquals(listOf(Screen.Welcome, Screen.Login, scan), destinations(scan, false))
        assertEquals(listOf(Screen.Main, Screen.Login, scan), destinations(scan, true))
    }

    @Test
    fun themeKeepsTheOriginalHomeEntry() {
        val nav = PlayerNavigation()
        nav.show(Screen.Main, true)
        val home = nav.top
        nav.show(Screen.Theme, true)
        nav.show(Screen.Theme, true)
        assertEquals(2, nav.stack.size)
        nav.show(Screen.Main, true)
        assertSame(home, nav.top)
        assertEquals(1, nav.stack.size)
    }

    @Test
    fun completingScanDoesNotReopenCameraOnBack() {
        val nav = PlayerNavigation()
        nav.show(Screen.Scan(Screen.Main), true)
        nav.show(Screen.ScanJoin, true)
        assertEquals(
            listOf(Screen.Main, Screen.ScanJoin),
            nav.stack.map { (it as PlayerEntry).screen },
        )
    }

    @Test
    fun addressHasOneReturnTarget() {
        assertEquals(
            listOf(Screen.Welcome, Screen.VenueAddress()),
            destinations(Screen.VenueAddress(), false),
        )
        assertEquals(
            listOf(Screen.Main, Screen.VenueAddress()),
            destinations(Screen.VenueAddress(), true),
        )
    }

    @Test
    fun addingVenueIsPushedOverCurrentVenue() {
        val address = Screen.VenueAddress(fromVenueSystem = true)
        assertEquals(
            listOf(Screen.Main, Screen.VenueSystem, address),
            destinations(address, true),
        )
    }
}

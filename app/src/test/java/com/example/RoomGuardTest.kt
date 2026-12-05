package com.example

import com.example.data.ExitGuard
import com.example.data.NoteGuardResult
import com.example.data.RoomClockHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomGuardTest {

    @Test
    fun `exit guard blocks phone numbers social handles and links`() {
        assertTrue(ExitGuard.inspectNote("Call me on 024 555 0194") is NoteGuardResult.BlockedContactOrLink)
        assertTrue(ExitGuard.inspectNote("Reach me +233241234567") is NoteGuardResult.BlockedContactOrLink)
        assertTrue(ExitGuard.inspectNote("Add me @efua.accra") is NoteGuardResult.BlockedContactOrLink)
        assertTrue(ExitGuard.inspectNote("Find me on Instagram") is NoteGuardResult.BlockedContactOrLink)
        assertTrue(ExitGuard.inspectNote("Check https://wa.me/233245550194") is NoteGuardResult.BlockedContactOrLink)
        assertTrue(ExitGuard.inspectNote("Visit my site example.com") is NoteGuardResult.BlockedContactOrLink)
    }

    @Test
    fun `exit guard flags money and momo requests`() {
        assertTrue(ExitGuard.inspectNote("Can you send me momo for transport?") is NoteGuardResult.FlaggedMoneyRequest)
        assertTrue(ExitGuard.inspectNote("Please help with GHS 200") is NoteGuardResult.FlaggedMoneyRequest)
        assertTrue(ExitGuard.inspectNote("Can you buy me airtime?") is NoteGuardResult.FlaggedMoneyRequest)
    }

    @Test
    fun `exit guard allows clean thoughtful notes`() {
        assertEquals(
            NoteGuardResult.Allowed,
            ExitGuard.inspectNote("My Sundays start with morning service, then quiet time and family lunch.")
        )
    }

    @Test
    fun `room clock computes day labels and expiry accurately`() {
        val start = 1_000_000_000L
        assertEquals("Day 1 of 10", RoomClockHelper.clockLabel(start, 10, 0, start))
        assertEquals("Day 3 of 10", RoomClockHelper.clockLabel(start, 10, 0, start + 2 * RoomClockHelper.DAY_MILLIS))
        assertFalse(RoomClockHelper.isExpired(start, 10, 0, start + 9 * RoomClockHelper.DAY_MILLIS))
        assertTrue(RoomClockHelper.isExpired(start, 10, 0, start + 10 * RoomClockHelper.DAY_MILLIS))
        assertFalse(RoomClockHelper.isExpired(start, 13, 0, start + 10 * RoomClockHelper.DAY_MILLIS))
    }
}

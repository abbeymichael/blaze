package com.example

import com.example.data.RoomClockHelper
import com.example.notifications.MatchLockNotifier
import com.example.notifications.NotificationDestination
import com.example.notifications.NotificationPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationConfigTest {

    @Test
    fun `notification preferences default to all four channels enabled`() {
        val prefs = NotificationPreferences()
        assertTrue(prefs.matchesEnabled)
        assertTrue(prefs.roomActivityEnabled)
        assertTrue(prefs.interestsAndBatchesEnabled)
        assertTrue(prefs.roomClockEnabled)
    }

    @Test
    fun `notification channel identifiers are distinct and stable`() {
        val channels = setOf(
            MatchLockNotifier.CHANNEL_MATCHES_ROOMS,
            MatchLockNotifier.CHANNEL_ROOM_ACTIVITY,
            MatchLockNotifier.CHANNEL_INTERESTS_BATCHES,
            MatchLockNotifier.CHANNEL_ROOM_CLOCK
        )
        assertEquals(4, channels.size)
        assertNotEquals(MatchLockNotifier.EXTRA_NAV_TAB, MatchLockNotifier.EXTRA_MATCH_ID)
    }

    @Test
    fun `destinationFromIntent returns null for null intent`() {
        assertNull(MatchLockNotifier.destinationFromIntent(null))
    }

    @Test
    fun `cooling off day reaches reminder threshold on day 6`() {
        val start = 2_000_000_000L
        assertEquals(1, RoomClockHelper.coolingOffDay(start, start))
        assertEquals(5, RoomClockHelper.coolingOffDay(start, start + 4 * RoomClockHelper.DAY_MILLIS))
        assertEquals(6, RoomClockHelper.coolingOffDay(start, start + 5 * RoomClockHelper.DAY_MILLIS))
        assertEquals(7, RoomClockHelper.coolingOffDay(start, start + 6 * RoomClockHelper.DAY_MILLIS))
    }

    @Test
    fun `notification destination preserves tab and match routing`() {
        val dest = NotificationDestination(tabName = "MATCHES", matchId = "usr_1_match_kwame")
        assertEquals("MATCHES", dest.tabName)
        assertEquals("usr_1_match_kwame", dest.matchId)
        assertFalse(dest.matchId.isNullOrBlank())
    }
}

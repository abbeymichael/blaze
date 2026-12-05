package com.example.data

import com.example.platform.PlatformClock

sealed interface NoteGuardResult {
    data object Allowed : NoteGuardResult
    data class BlockedContactOrLink(val reason: String) : NoteGuardResult
    data class FlaggedMoneyRequest(val reason: String) : NoteGuardResult
}

/**
 * Section 9.5 Guarding the exit:
 * Catches phone numbers, social handles, URLs/links, and money requests before sending.
 * Pure Kotlin for KMP `commonMain`.
 */
object ExitGuard {

    private val urlRegex = Regex(
        pattern = """(?i)(https?://\S+|www\.\S+|\b[a-z0-9-]+\.(com|net|org|gh|io|co|me|ly|app|ng|uk)\b(/\S*)?)"""
    )

    private val handleRegex = Regex(
        pattern = """(?i)(^|\s)@[a-z0-9._]{2,30}\b"""
    )

    private val socialKeywordRegex = Regex(
        pattern = """(?i)\b(instagram|insta|ig\s*:|snapchat|snap\s*:|tiktok|telegram|t\.me|wa\.me|whatsapp|whats\s*app|facebook|fb\s*:|twitter|x\.com)\b"""
    )

    private val phoneCandidateRegex = Regex(
        pattern = """(\+?\d[\d\s\-().]{6,}\d)"""
    )

    private val moneyRequestRegex = Regex(
        pattern = """(?i)\b(momo|mobile\s*money|send\s*(me\s*)?(money|cash|funds|cedis|ghs)|vodafone\s*cash|telecel\s*cash|mtn\s*momo|airtime|data\s*bundle|transport\s*fare|tnt\s*money|bank\s*account|account\s*number|cashapp|paypal|zelle|gh₵|₵\s*\d+|ghs\s*\d+)\b"""
    )

    fun inspectNote(rawBody: String): NoteGuardResult {
        val text = rawBody.trim()

        if (moneyRequestRegex.containsMatchIn(text)) {
            return NoteGuardResult.FlaggedMoneyRequest(
                "Requests for money, MoMo, or financial help are not permitted here. You can report pressure anytime."
            )
        }

        if (urlRegex.containsMatchIn(text)) {
            return NoteGuardResult.BlockedContactOrLink(
                "Links are paused in the Introduction Room. You can share contact details once you both choose Ready to connect."
            )
        }

        if (handleRegex.containsMatchIn(text) || socialKeywordRegex.containsMatchIn(text)) {
            return NoteGuardResult.BlockedContactOrLink(
                "Social handles and off-app invites stay private until you both decide you are ready to connect."
            )
        }

        val phoneMatches = phoneCandidateRegex.findAll(text)
        for (match in phoneMatches) {
            val digitsOnly = match.value.count { it.isDigit() }
            if (digitsOnly >= 7) {
                return NoteGuardResult.BlockedContactOrLink(
                    "Phone numbers cannot be sent inside the room. You can connect outside MatchLock once you both choose Ready to connect."
                )
            }
        }

        return NoteGuardResult.Allowed
    }
}

object RoomClockHelper {
    const val DAY_MILLIS = 24L * 60L * 60L * 1000L

    fun currentDay(
        roomCreatedAtMillis: Long,
        simulatedDayOffset: Int,
        nowMillis: Long = PlatformClock.nowMillis()
    ): Int {
        val elapsedDays = ((nowMillis - roomCreatedAtMillis).coerceAtLeast(0L) / DAY_MILLIS).toInt()
        return (1 + elapsedDays + simulatedDayOffset).coerceAtLeast(1)
    }

    fun isExpired(
        roomCreatedAtMillis: Long,
        roomTotalDays: Int,
        simulatedDayOffset: Int,
        nowMillis: Long = PlatformClock.nowMillis()
    ): Boolean {
        return currentDay(roomCreatedAtMillis, simulatedDayOffset, nowMillis) > roomTotalDays
    }

    fun clockLabel(
        roomCreatedAtMillis: Long,
        roomTotalDays: Int,
        simulatedDayOffset: Int,
        nowMillis: Long = PlatformClock.nowMillis()
    ): String {
        val day = currentDay(roomCreatedAtMillis, simulatedDayOffset, nowMillis).coerceAtMost(roomTotalDays)
        return "Day $day of $roomTotalDays"
    }

    fun coolingOffDay(startedAtMillis: Long, nowMillis: Long = PlatformClock.nowMillis()): Int {
        val elapsed = ((nowMillis - startedAtMillis).coerceAtLeast(0L) / DAY_MILLIS).toInt()
        return (1 + elapsed).coerceIn(1, FieldLibrary.COOLING_OFF_DAYS)
    }
}

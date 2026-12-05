package com.example

import com.example.data.ChatMessage
import com.example.data.ExitGuard
import com.example.data.MatchRecord
import com.example.data.NoteGuardResult
import com.example.data.RoomClockHelper
import com.example.data.SelfieValidationRules
import com.example.data.SelfieValidationStatus
import com.example.platform.EncodedImage
import com.example.platform.PlatformClock
import com.example.ui.OpenedPhotoPayload
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KmpBoundaryTest {

    @AfterTest
    fun resetClock() {
        PlatformClock.nowMillisProvider = { 0L }
    }

    @Test
    fun platformClockDrivesRoomClockAndMatchDefaultsDeterministically() {
        val fixedNow = 1_750_000_000_000L
        PlatformClock.nowMillisProvider = { fixedNow }

        val match = MatchRecord(id = "m_1", displayName = "Abena")
        assertEquals(fixedNow, match.roomCreatedAtMillis)
        assertEquals("Day 1 of 10", RoomClockHelper.clockLabel(match.roomCreatedAtMillis, 10, 0, fixedNow))

        val future = fixedNow + 2 * RoomClockHelper.DAY_MILLIS
        assertEquals("Day 3 of 10", RoomClockHelper.clockLabel(match.roomCreatedAtMillis, 10, 0, future))
    }

    @Test
    fun encodedImageImplementsContentEqualityAndEmptinessHelpers() {
        val a = EncodedImage(byteArrayOf(1, 2, 3), mimeType = "image/jpeg", fileName = "selfie.jpg")
        val b = EncodedImage(byteArrayOf(1, 2, 3), mimeType = "image/jpeg", fileName = "selfie.jpg")
        val c = EncodedImage(byteArrayOf(4, 5, 6), mimeType = "image/jpeg", fileName = "selfie.jpg")
        val empty = EncodedImage(ByteArray(0))

        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, c)
        assertFalse(a.isEmpty)
        assertEquals(3, a.sizeBytes)
        assertTrue(empty.isEmpty)
    }

    @Test
    fun openedPhotoPayloadStoresPlatformNeutralEncodedImage() {
        val image = EncodedImage(byteArrayOf(0xFF.toByte(), 0xD8.toByte()), fileName = "view_once.jpg")
        val payload = OpenedPhotoPayload(
            card = ChatMessage(id = "c1", matchId = "m1"),
            image = image,
            senderName = "Kofi",
            snipPreviewUrl = ""
        )

        assertEquals(image, payload.image)
        assertEquals("Kofi", payload.senderName)
    }

    @Test
    fun pureKotlinSelfieValidationRulesEvaluateLumaStatsAndFaceMetrics() {
        val blockedLens = SelfieValidationRules.evaluateLumaStats(
            sampleCount = 100,
            meanLuma = 20f,
            stdDevLuma = 2f
        )
        assertEquals(SelfieValidationStatus.POOR_LIGHTING, blockedLens?.status)

        val dimFrame = SelfieValidationRules.evaluateLumaStats(
            sampleCount = 100,
            meanLuma = 24f,
            stdDevLuma = 18f
        )
        assertEquals(SelfieValidationStatus.POOR_LIGHTING, dimFrame?.status)

        val goodLighting = SelfieValidationRules.evaluateLumaStats(
            sampleCount = 100,
            meanLuma = 132f,
            stdDevLuma = 36f
        )
        assertNull(goodLighting)

        val readyFace = SelfieValidationRules.evaluateFaceMetrics(
            faceCount = 1,
            frameWidth = 1080,
            frameHeight = 1920,
            faceWidthPx = 460f,
            faceHeightPx = 620f,
            faceCenterX = 540f,
            faceCenterY = 900f,
            headEulerAngleX = 2f,
            headEulerAngleY = -3f,
            headEulerAngleZ = 1f,
            leftEyeOpenProbability = 0.92f,
            rightEyeOpenProbability = 0.89f
        )
        assertTrue(readyFace.isValid)
        assertEquals(NoteGuardResult.Allowed, ExitGuard.inspectNote("Looking forward to Sunday"))
    }
}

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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KmpBoundaryTest {

    @After
    fun resetClock() {
        PlatformClock.nowMillisProvider = { System.currentTimeMillis() }
    }

    @Test
    fun `platform clock drives room clock and match defaults deterministically`() {
        val fixedNow = 1_750_000_000_000L
        PlatformClock.nowMillisProvider = { fixedNow }

        val match = MatchRecord(id = "m_1", displayName = "Abena")
        assertEquals(fixedNow, match.roomCreatedAtMillis)
        assertEquals("Day 1 of 10", RoomClockHelper.clockLabel(match.roomCreatedAtMillis, 10, 0))

        PlatformClock.nowMillisProvider = { fixedNow + 2 * RoomClockHelper.DAY_MILLIS }
        assertEquals("Day 3 of 10", RoomClockHelper.clockLabel(match.roomCreatedAtMillis, 10, 0))
    }

    @Test
    fun `encoded image implements content equality and emptiness helpers`() {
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
    fun `opened photo payload stores platform-neutral encoded image`() {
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
    fun `pure kotlin selfie validation rules evaluate luma stats and face metrics`() {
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

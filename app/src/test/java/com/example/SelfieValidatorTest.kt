package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.SelfieFaceValidator
import com.example.data.SelfieValidationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SelfieValidatorTest {

    @Test
    fun `rejects when zero faces detected`() {
        val result = SelfieFaceValidator.evaluateFaceMetrics(
            faceCount = 0,
            frameWidth = 1000,
            frameHeight = 1400,
            faceWidthPx = 0f,
            faceHeightPx = 0f,
            faceCenterX = 0f,
            faceCenterY = 0f,
            headEulerAngleX = 0f,
            headEulerAngleY = 0f,
            headEulerAngleZ = 0f,
            leftEyeOpenProbability = 0.9f,
            rightEyeOpenProbability = 0.9f
        )

        assertFalse(result.isValid)
        assertEquals(SelfieValidationStatus.NO_FACE, result.status)
    }

    @Test
    fun `rejects when multiple faces detected`() {
        val result = SelfieFaceValidator.evaluateFaceMetrics(
            faceCount = 2,
            frameWidth = 1000,
            frameHeight = 1400,
            faceWidthPx = 400f,
            faceHeightPx = 500f,
            faceCenterX = 500f,
            faceCenterY = 700f,
            headEulerAngleX = 0f,
            headEulerAngleY = 0f,
            headEulerAngleZ = 0f,
            leftEyeOpenProbability = 0.9f,
            rightEyeOpenProbability = 0.9f
        )

        assertFalse(result.isValid)
        assertEquals(SelfieValidationStatus.MULTIPLE_FACES, result.status)
    }

    @Test
    fun `rejects when face is too far from camera`() {
        val result = SelfieFaceValidator.evaluateFaceMetrics(
            faceCount = 1,
            frameWidth = 1000,
            frameHeight = 1400,
            faceWidthPx = 120f,
            faceHeightPx = 160f,
            faceCenterX = 500f,
            faceCenterY = 700f,
            headEulerAngleX = 0f,
            headEulerAngleY = 0f,
            headEulerAngleZ = 0f,
            leftEyeOpenProbability = 0.95f,
            rightEyeOpenProbability = 0.95f
        )

        assertFalse(result.isValid)
        assertEquals(SelfieValidationStatus.TOO_FAR, result.status)
    }

    @Test
    fun `rejects when face is too close to camera`() {
        val result = SelfieFaceValidator.evaluateFaceMetrics(
            faceCount = 1,
            frameWidth = 1000,
            frameHeight = 1400,
            faceWidthPx = 920f,
            faceHeightPx = 1200f,
            faceCenterX = 500f,
            faceCenterY = 700f,
            headEulerAngleX = 0f,
            headEulerAngleY = 0f,
            headEulerAngleZ = 0f,
            leftEyeOpenProbability = 0.95f,
            rightEyeOpenProbability = 0.95f
        )

        assertFalse(result.isValid)
        assertEquals(SelfieValidationStatus.TOO_CLOSE, result.status)
    }

    @Test
    fun `rejects off-center face`() {
        val result = SelfieFaceValidator.evaluateFaceMetrics(
            faceCount = 1,
            frameWidth = 1000,
            frameHeight = 1400,
            faceWidthPx = 420f,
            faceHeightPx = 560f,
            faceCenterX = 110f,
            faceCenterY = 700f,
            headEulerAngleX = 0f,
            headEulerAngleY = 0f,
            headEulerAngleZ = 0f,
            leftEyeOpenProbability = 0.92f,
            rightEyeOpenProbability = 0.92f
        )

        assertFalse(result.isValid)
        assertEquals(SelfieValidationStatus.OFF_CENTER, result.status)
    }

    @Test
    fun `rejects turned or tilted head`() {
        val result = SelfieFaceValidator.evaluateFaceMetrics(
            faceCount = 1,
            frameWidth = 1000,
            frameHeight = 1400,
            faceWidthPx = 420f,
            faceHeightPx = 560f,
            faceCenterX = 500f,
            faceCenterY = 650f,
            headEulerAngleX = 4f,
            headEulerAngleY = 34f,
            headEulerAngleZ = 2f,
            leftEyeOpenProbability = 0.9f,
            rightEyeOpenProbability = 0.9f
        )

        assertFalse(result.isValid)
        assertEquals(SelfieValidationStatus.LOOK_STRAIGHT, result.status)
    }

    @Test
    fun `rejects closed eyes`() {
        val result = SelfieFaceValidator.evaluateFaceMetrics(
            faceCount = 1,
            frameWidth = 1000,
            frameHeight = 1400,
            faceWidthPx = 420f,
            faceHeightPx = 560f,
            faceCenterX = 500f,
            faceCenterY = 650f,
            headEulerAngleX = 2f,
            headEulerAngleY = -3f,
            headEulerAngleZ = 1f,
            leftEyeOpenProbability = 0.12f,
            rightEyeOpenProbability = 0.88f
        )

        assertFalse(result.isValid)
        assertEquals(SelfieValidationStatus.EYES_CLOSED, result.status)
    }

    @Test
    fun `accepts centered front-facing selfie with open eyes`() {
        val result = SelfieFaceValidator.evaluateFaceMetrics(
            faceCount = 1,
            frameWidth = 1000,
            frameHeight = 1400,
            faceWidthPx = 440f,
            faceHeightPx = 580f,
            faceCenterX = 500f,
            faceCenterY = 640f,
            headEulerAngleX = 3f,
            headEulerAngleY = -5f,
            headEulerAngleZ = 2f,
            leftEyeOpenProbability = 0.94f,
            rightEyeOpenProbability = 0.91f
        )

        assertTrue(result.isValid)
        assertEquals(SelfieValidationStatus.READY, result.status)
    }

    @Test
    fun `bitmap lighting rejects covered flat black frame`() {
        val flatBitmap = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888)
        flatBitmap.eraseColor(Color.rgb(12, 12, 12))

        val rejection = SelfieFaceValidator.evaluateBitmapLighting(flatBitmap)
        assertNotNull(rejection)
        assertEquals(SelfieValidationStatus.POOR_LIGHTING, rejection?.status)
    }

    @Test
    fun `bitmap lighting rejects dim low-contrast image`() {
        val dimBitmap = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888)
        for (y in 0 until dimBitmap.height) {
            for (x in 0 until dimBitmap.width) {
                val shade = if ((x + y) % 2 == 0) 8 else 32
                dimBitmap.setPixel(x, y, Color.rgb(shade, shade, shade))
            }
        }

        val rejection = SelfieFaceValidator.evaluateBitmapLighting(dimBitmap)
        assertNotNull(rejection)
        assertEquals(SelfieValidationStatus.POOR_LIGHTING, rejection?.status)
    }

    @Test
    fun `bitmap lighting accepts well-lit varied frame`() {
        val litBitmap = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888)
        for (y in 0 until litBitmap.height) {
            for (x in 0 until litBitmap.width) {
                val r = if (x < 160) 190 else 85
                val g = if (y < 160) 150 else 75
                val b = 110
                litBitmap.setPixel(x, y, Color.rgb(r, g, b))
            }
        }

        val rejection = SelfieFaceValidator.evaluateBitmapLighting(litBitmap)
        assertNull(rejection)
    }
}

package com.example

import com.example.data.SelfieValidationRules
import com.example.data.SelfieValidationStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SelfieRulesTest {

    @Test
    fun rejectsWhenZeroFacesDetected() {
        val result = SelfieValidationRules.evaluateFaceMetrics(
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
    fun rejectsWhenMultipleFacesDetected() {
        val result = SelfieValidationRules.evaluateFaceMetrics(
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
    fun rejectsWhenFaceIsTooFarFromCamera() {
        val result = SelfieValidationRules.evaluateFaceMetrics(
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
    fun rejectsWhenFaceIsTooCloseToCamera() {
        val result = SelfieValidationRules.evaluateFaceMetrics(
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
    fun acceptsCenteredFrontFacingSelfieWithOpenEyes() {
        val result = SelfieValidationRules.evaluateFaceMetrics(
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
    fun evaluateLumaStatsAcceptsWellLitFrame() {
        val rejection = SelfieValidationRules.evaluateLumaStats(
            sampleCount = 100,
            meanLuma = 120f,
            stdDevLuma = 30f
        )
        assertNull(rejection)
    }
}

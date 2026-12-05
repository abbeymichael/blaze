package com.example.data

import kotlin.math.abs

enum class SelfieValidationStatus {
    DETECTING,
    NO_FACE,
    MULTIPLE_FACES,
    TOO_FAR,
    TOO_CLOSE,
    OFF_CENTER,
    LOOK_STRAIGHT,
    EYES_CLOSED,
    POOR_LIGHTING,
    READY
}

data class SelfieValidationResult(
    val status: SelfieValidationStatus,
    val message: String,
    val faceCount: Int = 0
) {
    val isValid: Boolean
        get() = status == SelfieValidationStatus.READY
}

/**
 * Pure Kotlin selfie validation rules (zero Android/ML Kit imports).
 * Shared directly when migrating to KMP `commonMain` alongside platform detectors
 * (ML Kit on Android, Apple Vision on iOS).
 */
object SelfieValidationRules {

    const val MIN_FACE_WIDTH_RATIO = 0.20f
    const val MAX_FACE_WIDTH_RATIO = 0.85f
    const val MIN_FACE_HEIGHT_RATIO = 0.16f
    const val MAX_FACE_HEIGHT_RATIO = 0.90f
    const val MIN_CENTER_X = 0.20f
    const val MAX_CENTER_X = 0.80f
    const val MIN_CENTER_Y = 0.16f
    const val MAX_CENTER_Y = 0.84f
    const val MAX_YAW_DEGREES = 22f
    const val MAX_ROLL_DEGREES = 20f
    const val MAX_PITCH_DEGREES = 22f
    const val MIN_EYE_OPEN_PROBABILITY = 0.45f
    const val MIN_BITMAP_DIMENSION_PX = 160
    const val MIN_MEAN_LUMA = 38f
    const val MAX_MEAN_LUMA = 248f
    const val MIN_LUMA_STD_DEV = 10f

    fun evaluateFaceMetrics(
        faceCount: Int,
        frameWidth: Int,
        frameHeight: Int,
        faceWidthPx: Float,
        faceHeightPx: Float,
        faceCenterX: Float,
        faceCenterY: Float,
        headEulerAngleX: Float,
        headEulerAngleY: Float,
        headEulerAngleZ: Float,
        leftEyeOpenProbability: Float,
        rightEyeOpenProbability: Float
    ): SelfieValidationResult {
        if (faceCount <= 0) {
            return SelfieValidationResult(
                status = SelfieValidationStatus.NO_FACE,
                message = "Position your face inside the oval",
                faceCount = 0
            )
        }
        if (faceCount > 1) {
            return SelfieValidationResult(
                status = SelfieValidationStatus.MULTIPLE_FACES,
                message = "Only your face should be in the frame",
                faceCount = faceCount
            )
        }
        if (frameWidth <= 0 || frameHeight <= 0) {
            return SelfieValidationResult(
                status = SelfieValidationStatus.DETECTING,
                message = "Aligning camera frame...",
                faceCount = faceCount
            )
        }

        val widthRatio = faceWidthPx / frameWidth.toFloat()
        val heightRatio = faceHeightPx / frameHeight.toFloat()
        if (widthRatio < MIN_FACE_WIDTH_RATIO || heightRatio < MIN_FACE_HEIGHT_RATIO) {
            return SelfieValidationResult(
                status = SelfieValidationStatus.TOO_FAR,
                message = "Move a little closer to the camera",
                faceCount = 1
            )
        }
        if (widthRatio > MAX_FACE_WIDTH_RATIO || heightRatio > MAX_FACE_HEIGHT_RATIO) {
            return SelfieValidationResult(
                status = SelfieValidationStatus.TOO_CLOSE,
                message = "Hold the phone slightly further back",
                faceCount = 1
            )
        }

        val centerXNorm = faceCenterX / frameWidth.toFloat()
        val centerYNorm = faceCenterY / frameHeight.toFloat()
        if (centerXNorm !in MIN_CENTER_X..MAX_CENTER_X || centerYNorm !in MIN_CENTER_Y..MAX_CENTER_Y) {
            return SelfieValidationResult(
                status = SelfieValidationStatus.OFF_CENTER,
                message = "Center your face inside the oval",
                faceCount = 1
            )
        }

        if (abs(headEulerAngleY) > MAX_YAW_DEGREES ||
            abs(headEulerAngleZ) > MAX_ROLL_DEGREES ||
            abs(headEulerAngleX) > MAX_PITCH_DEGREES
        ) {
            return SelfieValidationResult(
                status = SelfieValidationStatus.LOOK_STRAIGHT,
                message = "Look straight at the camera",
                faceCount = 1
            )
        }

        val leftClosed = leftEyeOpenProbability >= 0f && leftEyeOpenProbability < MIN_EYE_OPEN_PROBABILITY
        val rightClosed = rightEyeOpenProbability >= 0f && rightEyeOpenProbability < MIN_EYE_OPEN_PROBABILITY
        if (leftClosed || rightClosed) {
            return SelfieValidationResult(
                status = SelfieValidationStatus.EYES_CLOSED,
                message = "Keep both eyes open without sunglasses",
                faceCount = 1
            )
        }

        return SelfieValidationResult(
            status = SelfieValidationStatus.READY,
            message = "Hold steady — selfie ready",
            faceCount = 1
        )
    }

    fun evaluateLumaStats(
        sampleCount: Int,
        meanLuma: Float,
        stdDevLuma: Float
    ): SelfieValidationResult? {
        if (sampleCount <= 0) {
            return SelfieValidationResult(
                status = SelfieValidationStatus.POOR_LIGHTING,
                message = "Could not inspect photo lighting. Please retake.",
                faceCount = 0
            )
        }
        if (stdDevLuma < MIN_LUMA_STD_DEV) {
            return SelfieValidationResult(
                status = SelfieValidationStatus.POOR_LIGHTING,
                message = "Camera view looks blocked or blank — uncover the front lens",
                faceCount = 0
            )
        }
        if (meanLuma < MIN_MEAN_LUMA) {
            return SelfieValidationResult(
                status = SelfieValidationStatus.POOR_LIGHTING,
                message = "Lighting is too dim — face a bright light or window",
                faceCount = 0
            )
        }
        if (meanLuma > MAX_MEAN_LUMA) {
            return SelfieValidationResult(
                status = SelfieValidationStatus.POOR_LIGHTING,
                message = "Image is overexposed — avoid bright glare behind you",
                faceCount = 0
            )
        }
        return null
    }
}

package com.example.data

import android.graphics.Bitmap
import android.graphics.Color
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.sqrt

object SelfieFaceValidator {

    fun createLiveFaceDetector(): FaceDetector {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
            .setMinFaceSize(0.18f)
            .build()
        return FaceDetection.getClient(options)
    }

    fun createAccurateFaceDetector(): FaceDetector {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
            .setMinFaceSize(0.18f)
            .build()
        return FaceDetection.getClient(options)
    }

    fun evaluateFaces(
        faces: List<Face>,
        frameWidth: Int,
        frameHeight: Int
    ): SelfieValidationResult {
        if (faces.isEmpty()) {
            return SelfieValidationRules.evaluateFaceMetrics(
                faceCount = 0,
                frameWidth = frameWidth,
                frameHeight = frameHeight,
                faceWidthPx = 0f,
                faceHeightPx = 0f,
                faceCenterX = 0f,
                faceCenterY = 0f,
                headEulerAngleX = 0f,
                headEulerAngleY = 0f,
                headEulerAngleZ = 0f,
                leftEyeOpenProbability = -1f,
                rightEyeOpenProbability = -1f
            )
        }
        if (faces.size > 1) {
            return SelfieValidationRules.evaluateFaceMetrics(
                faceCount = faces.size,
                frameWidth = frameWidth,
                frameHeight = frameHeight,
                faceWidthPx = 0f,
                faceHeightPx = 0f,
                faceCenterX = 0f,
                faceCenterY = 0f,
                headEulerAngleX = 0f,
                headEulerAngleY = 0f,
                headEulerAngleZ = 0f,
                leftEyeOpenProbability = -1f,
                rightEyeOpenProbability = -1f
            )
        }
        val face = faces.first()
        val box = face.boundingBox
        return SelfieValidationRules.evaluateFaceMetrics(
            faceCount = faces.size,
            frameWidth = frameWidth,
            frameHeight = frameHeight,
            faceWidthPx = box.width().toFloat(),
            faceHeightPx = box.height().toFloat(),
            faceCenterX = box.exactCenterX(),
            faceCenterY = box.exactCenterY(),
            headEulerAngleX = face.headEulerAngleX,
            headEulerAngleY = face.headEulerAngleY,
            headEulerAngleZ = face.headEulerAngleZ,
            leftEyeOpenProbability = face.leftEyeOpenProbability ?: -1f,
            rightEyeOpenProbability = face.rightEyeOpenProbability ?: -1f
        )
    }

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
    ): SelfieValidationResult = SelfieValidationRules.evaluateFaceMetrics(
        faceCount = faceCount,
        frameWidth = frameWidth,
        frameHeight = frameHeight,
        faceWidthPx = faceWidthPx,
        faceHeightPx = faceHeightPx,
        faceCenterX = faceCenterX,
        faceCenterY = faceCenterY,
        headEulerAngleX = headEulerAngleX,
        headEulerAngleY = headEulerAngleY,
        headEulerAngleZ = headEulerAngleZ,
        leftEyeOpenProbability = leftEyeOpenProbability,
        rightEyeOpenProbability = rightEyeOpenProbability
    )

    fun evaluateBitmapLighting(bitmap: Bitmap): SelfieValidationResult? {
        if (bitmap.isRecycled ||
            bitmap.width < SelfieValidationRules.MIN_BITMAP_DIMENSION_PX ||
            bitmap.height < SelfieValidationRules.MIN_BITMAP_DIMENSION_PX
        ) {
            return SelfieValidationResult(
                status = SelfieValidationStatus.POOR_LIGHTING,
                message = "Selfie resolution is too small. Please retake using the front camera.",
                faceCount = 0
            )
        }

        val readableBitmap = if (bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            bitmap
        }

        val gridSteps = 24
        val stepX = (readableBitmap.width / gridSteps).coerceAtLeast(1)
        val stepY = (readableBitmap.height / gridSteps).coerceAtLeast(1)

        var count = 0
        var sum = 0.0
        var sumSq = 0.0

        var y = stepY / 2
        while (y < readableBitmap.height) {
            var x = stepX / 2
            while (x < readableBitmap.width) {
                val pixel = readableBitmap.getPixel(x, y)
                val luma = 0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel)
                sum += luma
                sumSq += luma * luma
                count++
                x += stepX
            }
            y += stepY
        }

        if (readableBitmap !== bitmap) {
            readableBitmap.recycle()
        }

        val mean = if (count > 0) (sum / count).toFloat() else 0f
        val variance = if (count > 0) ((sumSq / count) - (mean * mean)).coerceAtLeast(0.0) else 0.0
        val stdDev = sqrt(variance).toFloat()
        return SelfieValidationRules.evaluateLumaStats(
            sampleCount = count,
            meanLuma = mean,
            stdDevLuma = stdDev
        )
    }

    suspend fun validateCapturedSelfieBitmap(bitmap: Bitmap): SelfieValidationResult {
        evaluateBitmapLighting(bitmap)?.let { return it }

        val processBitmap = if (bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            bitmap
        }

        val detector = createAccurateFaceDetector()
        return suspendCancellableCoroutine { cont ->
            val inputImage = InputImage.fromBitmap(processBitmap, 0)
            detector.process(inputImage)
                .addOnSuccessListener { faces ->
                    runCatching { detector.close() }
                    if (processBitmap !== bitmap) {
                        processBitmap.recycle()
                    }
                    if (cont.isActive) {
                        cont.resume(evaluateFaces(faces, processBitmap.width, processBitmap.height))
                    }
                }
                .addOnFailureListener {
                    runCatching { detector.close() }
                    if (processBitmap !== bitmap) {
                        processBitmap.recycle()
                    }
                    if (cont.isActive) {
                        cont.resume(
                            SelfieValidationResult(
                                status = SelfieValidationStatus.NO_FACE,
                                message = "Could not verify a clear face in this photo. Please take another live selfie.",
                                faceCount = 0
                            )
                        )
                    }
                }
            cont.invokeOnCancellation {
                runCatching { detector.close() }
                if (processBitmap !== bitmap && !processBitmap.isRecycled) {
                    processBitmap.recycle()
                }
            }
        }
    }
}

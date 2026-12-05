package com.example.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.data.SelfieFaceValidator
import com.example.data.SelfieValidationResult
import com.example.data.SelfieValidationStatus
import java.io.ByteArrayOutputStream

/**
 * Android platform adapters bridging `android.graphics.Bitmap` and Compose UI
 * to pure Kotlin [EncodedImage] and [SelfieImageVerifier] contracts.
 */
object AndroidImageCodec {

    fun bitmapToEncodedImage(
        bitmap: Bitmap,
        fileName: String = "photo.jpg",
        maxBytes: Int = 4 * 1024 * 1024
    ): EncodedImage {
        var quality = 90
        var bytes: ByteArray
        do {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            bytes = stream.toByteArray()
            quality -= 10
        } while (bytes.size > maxBytes && quality >= 40)

        return EncodedImage(
            bytes = bytes,
            mimeType = "image/jpeg",
            fileName = fileName
        )
    }

    fun decodeToBitmap(bytes: ByteArray): Bitmap? {
        if (bytes.isEmpty()) return null
        return runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    fun decodeToImageBitmap(bytes: ByteArray): ImageBitmap? {
        return decodeToBitmap(bytes)?.asImageBitmap()
    }
}

class AndroidSelfieImageVerifier : SelfieImageVerifier {
    override suspend fun verify(image: EncodedImage): SelfieValidationResult {
        val bitmap = AndroidImageCodec.decodeToBitmap(image.bytes)
            ?: return SelfieValidationResult(
                status = SelfieValidationStatus.NO_FACE,
                message = "Could not read captured selfie image. Please retake a live selfie.",
                faceCount = 0
            )
        return try {
            SelfieFaceValidator.validateCapturedSelfieBitmap(bitmap)
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }
}

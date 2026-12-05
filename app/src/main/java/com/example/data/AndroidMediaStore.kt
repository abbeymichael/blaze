package com.example.data

import android.graphics.Bitmap
import android.graphics.Color
import java.io.File
import java.io.FileOutputStream

/**
 * Android-specific ephemeral local media storage and pixel heuristic helper.
 * Kept separate from pure Kotlin `RoomGuard.kt` for KMP `androidMain` isolation.
 */
object EphemeralPhotoStore {

    fun saveBitmap(filesDir: File, messageId: String, bitmap: Bitmap): String {
        val dir = File(filesDir, "ephemeral_photos").apply { mkdirs() }
        val file = File(dir, "$messageId.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        return file.absolutePath
    }

    fun deleteFileIfExists(path: String) {
        if (path.isBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists()) file.delete()
        }
    }

    /**
     * Heuristic explicit-content safety check: flags images with unusually high warm-skin saturation
     * across the majority of pixels so viewers receive automatic blur protection with one-tap report.
     */
    fun shouldAutoBlurExplicit(bitmap: Bitmap): Boolean {
        val scaled = Bitmap.createScaledBitmap(bitmap, 32, 32, true)
        var skinTonePixels = 0
        val total = 32 * 32
        for (y in 0 until 32) {
            for (x in 0 until 32) {
                val pixel = scaled.getPixel(x, y)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                if (r > 95 && g > 40 && b > 20 && (r - g) > 15 && r > b && (maxOf(r, g, b) - minOf(r, g, b)) > 15) {
                    skinTonePixels++
                }
            }
        }
        val ratio = skinTonePixels.toFloat() / total.toFloat()
        return ratio >= 0.78f
    }
}

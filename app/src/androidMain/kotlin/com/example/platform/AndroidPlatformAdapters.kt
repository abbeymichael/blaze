package com.example.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.data.AndroidDatabaseProvider
import com.example.data.EphemeralPhotoStore
import com.example.data.MatchLockDataSource
import com.example.data.MatchLockRepository
import com.example.data.SelfieFaceValidator
import com.example.data.SelfieValidationResult
import com.example.data.SelfieValidationStatus
import com.example.data.createDataStore
import com.example.data.remote.FirebaseRelayManager
import com.example.notifications.MatchLockNotifier
import com.example.notifications.NotificationPreferencesStore
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

actual fun getCurrentTimeMillis(): Long = System.currentTimeMillis()
actual fun randomUuidString(): String = UUID.randomUUID().toString()

actual fun formatShortTime(millis: Long): String {
    if (millis <= 0L) return ""
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
}

actual fun getDeviceName(): String = AndroidImageCodec.deviceName()
actual fun supportsBlurEffect(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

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

    fun uriToEncodedImage(
        context: Context,
        uriString: String,
        fileName: String = "hidden_portrait",
        maxBytes: Int = 8 * 1024 * 1024
    ): EncodedImage {
        val uri = Uri.parse(uriString)
        val mime = context.contentResolver.getType(uri)
            ?.takeIf { it == "image/jpeg" || it == "image/png" }
            ?: "image/jpeg"
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("Could not read selected image file.")

        if (rawBytes.size <= maxBytes && (mime == "image/jpeg" || mime == "image/png")) {
            val ext = if (mime == "image/png") "png" else "jpg"
            val finalName = "${fileName.substringBeforeLast('.')}.$ext"
            return EncodedImage(
                bytes = rawBytes,
                mimeType = mime,
                fileName = finalName
            )
        }

        val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            ?: throw IllegalArgumentException("Unsupported image format. Please choose a JPEG or PNG photo.")
        return try {
            bitmapToEncodedImage(
                bitmap = bitmap,
                fileName = "${fileName.substringBeforeLast('.')}.jpg",
                maxBytes = maxBytes
            )
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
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

    fun deviceName(): String {
        val manufacturer = Build.MANUFACTURER?.takeIf { it.isNotBlank() } ?: "Android"
        val model = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Phone"
        return "$manufacturer $model".trim().take(60)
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

actual object PlatformAppServices {
    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var repositoryInstance: MatchLockDataSource? = null

    @Volatile
    private var notifierInstance: PlatformNotifier? = null

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    private fun requireContext(): Context =
        appContext ?: error("PlatformAppServices.init(context) must be called before accessing services.")

    actual fun getRepository(): MatchLockDataSource {
        return repositoryInstance ?: synchronized(this) {
            repositoryInstance ?: run {
                val ctx = requireContext()
                val dao = AndroidDatabaseProvider.getInstance(ctx).matchLockDao()
                val sessionStore = createDataStore {
                    ctx.filesDir.resolve("datastore/matchlock_session.preferences_pb").absolutePath
                }
                val prefsStore = NotificationPreferencesStore(ctx)
                val notifier = getNotifier()
                val relay = FirebaseRelayManager(ctx)
                MatchLockRepository(
                    dao = dao,
                    sessionDataStore = sessionStore,
                    notificationPrefsStore = prefsStore,
                    notifier = notifier,
                    firebaseRelay = relay,
                    selfieVerifier = AndroidSelfieImageVerifier()
                ).also { repositoryInstance = it }
            }
        }
    }

    actual fun getNotifier(): PlatformNotifier {
        return notifierInstance ?: synchronized(this) {
            notifierInstance ?: MatchLockNotifier(requireContext()).also { notifierInstance = it }
        }
    }

    actual fun deleteLocalFile(path: String) {
        EphemeralPhotoStore.deleteFileIfExists(path)
    }
}

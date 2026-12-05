package com.example.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import com.example.platform.EncodedImage
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

object ApiDefaults {
    const val LIVE_BASE_URL = "https://match.exchosoft.com"

    fun normalizeBaseUrl(raw: String = LIVE_BASE_URL): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return "$LIVE_BASE_URL/"
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return "$withScheme/"
    }

    fun deviceName(): String {
        val manufacturer = Build.MANUFACTURER?.takeIf { it.isNotBlank() } ?: "Android"
        val model = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Phone"
        return "$manufacturer $model".trim().take(60)
    }
}

class ApiClientFactory(
    private val tokenProvider: () -> String?
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val authInterceptor = Interceptor { chain ->
        val original = chain.request()
        val builder = original.newBuilder()
            .header("Accept", "application/json")
        val token = tokenProvider()?.trim()
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        chain.proceed(builder.build())
    }

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BASIC
        redactHeader("Authorization")
    }

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(authInterceptor)
        .addInterceptor(loggingInterceptor)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedBaseUrl: String = ""

    @Volatile
    private var cachedService: MatchLockApiService? = null

    fun serviceFor(rawBaseUrl: String): MatchLockApiService? {
        val normalized = ApiDefaults.normalizeBaseUrl(rawBaseUrl)
        if (normalized.isBlank()) return null

        val current = cachedService
        if (current != null && cachedBaseUrl == normalized) {
            return current
        }
        return synchronized(this) {
            if (cachedService != null && cachedBaseUrl == normalized) {
                cachedService
            } else {
                val retrofit = Retrofit.Builder()
                    .baseUrl(normalized)
                    .client(okHttpClient)
                    .addConverterFactory(MoshiConverterFactory.create(moshi))
                    .build()
                retrofit.create(MatchLockApiService::class.java).also {
                    cachedBaseUrl = normalized
                    cachedService = it
                }
            }
        }
    }
}

object MultipartImageHelper {
    fun bitmapToJpegPart(
        fieldName: String,
        bitmap: Bitmap,
        fileName: String,
        maxBytes: Int
    ): MultipartBody.Part {
        var quality = 90
        var bytes: ByteArray
        do {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            bytes = stream.toByteArray()
            quality -= 10
        } while (bytes.size > maxBytes && quality >= 40)

        val requestBody = bytes.toRequestBody("image/jpeg".toMediaType())
        return MultipartBody.Part.createFormData(fieldName, fileName, requestBody)
    }

    fun encodedImageToPart(
        fieldName: String,
        image: EncodedImage,
        maxBytes: Int
    ): MultipartBody.Part {
        val supportedDirectMime = image.mimeType == "image/jpeg" || image.mimeType == "image/png"
        if (supportedDirectMime && image.sizeBytes in 1..maxBytes) {
            return MultipartBody.Part.createFormData(
                fieldName,
                image.fileName.ifBlank { "photo.jpg" },
                image.bytes.toRequestBody(image.mimeType.toMediaType())
            )
        }
        val bitmap = android.graphics.BitmapFactory.decodeByteArray(image.bytes, 0, image.bytes.size)
            ?: throw IllegalArgumentException("Could not prepare image for upload.")
        return try {
            bitmapToJpegPart(
                fieldName = fieldName,
                bitmap = bitmap,
                fileName = image.fileName.ifBlank { "photo.jpg" },
                maxBytes = maxBytes
            )
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    fun uriToImagePart(
        context: Context,
        uriString: String,
        fieldName: String,
        fileName: String,
        maxBytes: Int
    ): MultipartBody.Part {
        val uri = Uri.parse(uriString)
        val mime = context.contentResolver.getType(uri)
            ?.takeIf { it == "image/jpeg" || it == "image/png" }
            ?: "image/jpeg"
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("Could not read selected image file.")

        if (rawBytes.size <= maxBytes && (mime == "image/jpeg" || mime == "image/png")) {
            val ext = if (mime == "image/png") "png" else "jpg"
            val finalName = "${fileName.substringBeforeLast('.')}.$ext"
            return MultipartBody.Part.createFormData(
                fieldName,
                finalName,
                rawBytes.toRequestBody(mime.toMediaType())
            )
        }

        val bitmap = android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            ?: throw IllegalArgumentException("Unsupported image format. Please choose a JPEG or PNG photo.")
        return bitmapToJpegPart(fieldName, bitmap, "$fileName.jpg", maxBytes)
    }
}

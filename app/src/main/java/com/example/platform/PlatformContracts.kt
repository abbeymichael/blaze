package com.example.platform

import com.example.data.SelfieValidationResult
import com.example.data.remote.RelayEventEnvelope
import kotlinx.coroutines.flow.Flow
import kotlin.concurrent.Volatile

/**
 * Pure Kotlin platform abstraction boundaries ready for KMP (`commonMain` / `expect`–`actual`).
 * Avoids leaking Android SDK types (`Bitmap`, `Context`, `File`, `System.currentTimeMillis`)
 * into shared domain, repository, and ViewModel layers.
 */
object PlatformClock {
    @Volatile
    var nowMillisProvider: () -> Long = { System.currentTimeMillis() }

    fun nowMillis(): Long = nowMillisProvider()
}

data class NotificationPreferences(
    val matchesEnabled: Boolean = true,
    val roomActivityEnabled: Boolean = true,
    val interestsAndBatchesEnabled: Boolean = true,
    val roomClockEnabled: Boolean = true
)

class EncodedImage(
    val bytes: ByteArray,
    val mimeType: String = "image/jpeg",
    val fileName: String = "image.jpg"
) {
    val sizeBytes: Int get() = bytes.size
    val isEmpty: Boolean get() = bytes.isEmpty()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EncodedImage) return false
        return mimeType == other.mimeType &&
            fileName == other.fileName &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + fileName.hashCode()
        return result
    }
}

interface SelfieImageVerifier {
    suspend fun verify(image: EncodedImage): SelfieValidationResult
}

interface PlatformNotifier {
    fun hasSystemPermission(): Boolean
    fun sendSampleTestNotification(): Boolean
    suspend fun notifyNewCuratedBatch(count: Int, cohortName: String)
    suspend fun notifyMutualMatch(matchId: String, partnerName: String)
    fun cancelRoomNotifications(matchId: String)
    suspend fun notifyRoomMilestone(matchId: String, title: String, body: String)
    suspend fun notifyCoolingOffDaySix()
}

interface NotificationSettingsSource {
    val preferencesFlow: Flow<NotificationPreferences>
    suspend fun current(): NotificationPreferences
    suspend fun update(transform: (NotificationPreferences) -> NotificationPreferences)
    suspend fun getSavedFcmToken(): String?
    suspend fun saveFcmToken(token: String)
}

interface RealtimeRelayClient {
    suspend fun ensureSignedIn(customToken: String, expectedUid: String): Boolean
    suspend fun fetchFcmToken(): String?
    fun syncRoomListeners(
        firebaseUid: String,
        activeRoomIds: Set<String>,
        onRelayEvent: (RelayEventEnvelope) -> Unit
    )
    fun stopAll(signOutAuth: Boolean = false)
}

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import com.example.data.AppDatabase
import com.example.data.MATCHLOCK_SETTINGS_PREFS_NAME
import com.example.data.MatchLockDataSource
import com.example.data.MatchLockRepository
import com.example.data.SelfieValidationResult
import com.example.data.SelfieValidationRules
import com.example.data.SelfieValidationStatus
import com.example.data.createDataStore
import com.example.data.getRoomDatabase
import com.example.data.remote.RelayEventEnvelope
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.jetbrains.skia.Image
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSFileManager
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSUUID
import platform.Foundation.dataWithBytes
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIDevice
import platform.UIKit.UIImage
import platform.UIKit.UIScreen
import platform.UIKit.UIScreenCapturedDidChangeNotification
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.Vision.VNDetectFaceRectanglesRequest
import platform.Vision.VNFaceObservation
import platform.Vision.VNImageRequestHandler
import platform.posix.memcpy
import kotlin.math.PI

actual fun getCurrentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

actual fun randomUuidString(): String = NSUUID().UUIDString()

actual fun formatShortTime(millis: Long): String {
    if (millis <= 0L) return ""
    val formatter = NSDateFormatter().apply {
        dateFormat = "h:mm a"
    }
    return formatter.stringFromDate(NSDate.dateWithTimeIntervalSince1970(millis.toDouble() / 1000.0))
}

actual fun getDeviceName(): String {
    val dev = UIDevice.currentDevice
    return "${dev.systemName} ${dev.model}".trim().take(60).ifBlank { "iOS Device" }
}

actual fun supportsBlurEffect(): Boolean = true

object IosImageCodec {
    fun decodeToImageBitmap(bytes: ByteArray): ImageBitmap? {
        if (bytes.isEmpty()) return null
        return runCatching {
            Image.makeFromEncoded(bytes).toComposeImageBitmap()
        }.getOrNull()
    }

    fun byteArrayToNSData(bytes: ByteArray): NSData {
        if (bytes.isEmpty()) return NSData()
        return bytes.usePinned { pinned ->
            NSData.dataWithBytes(
                bytes = pinned.addressOf(0),
                length = bytes.size.toULong()
            )
        }
    }

    fun nsDataToByteArray(data: NSData): ByteArray {
        val len = data.length.toInt()
        if (len <= 0) return ByteArray(0)
        return ByteArray(len).apply {
            usePinned { pinned ->
                memcpy(pinned.addressOf(0), data.bytes, data.length)
            }
        }
    }
}

object IosDatabaseProvider {
    private var instance: AppDatabase? = null

    fun getInstance(): AppDatabase {
        return instance ?: run {
            val dbPath = NSHomeDirectory() + "/Documents/matchlock_db"
            val builder = Room.databaseBuilder<AppDatabase>(name = dbPath)
            getRoomDatabase(builder).also { instance = it }
        }
    }
}

class IosNotificationPreferencesStore : NotificationSettingsSource {
    private val store = createDataStore {
        NSHomeDirectory() + "/Documents/matchlock_notifications.preferences_pb"
    }
    private val matchesKey = booleanPreferencesKey("notif_matches")
    private val roomActivityKey = booleanPreferencesKey("notif_room_activity")
    private val interestsBatchesKey = booleanPreferencesKey("notif_interests_batches")
    private val roomClockKey = booleanPreferencesKey("notif_room_clock")
    private val fcmTokenKey = stringPreferencesKey("fcm_token")

    override val preferencesFlow: Flow<NotificationPreferences> = store.data.map { prefs ->
        NotificationPreferences(
            matchesEnabled = prefs[matchesKey] ?: true,
            roomActivityEnabled = prefs[roomActivityKey] ?: true,
            interestsAndBatchesEnabled = prefs[interestsBatchesKey] ?: true,
            roomClockEnabled = prefs[roomClockKey] ?: true
        )
    }

    override suspend fun current(): NotificationPreferences = preferencesFlow.first()

    override suspend fun update(transform: (NotificationPreferences) -> NotificationPreferences) {
        store.edit { prefs ->
            val current = NotificationPreferences(
                matchesEnabled = prefs[matchesKey] ?: true,
                roomActivityEnabled = prefs[roomActivityKey] ?: true,
                interestsAndBatchesEnabled = prefs[interestsBatchesKey] ?: true,
                roomClockEnabled = prefs[roomClockKey] ?: true
            )
            val updated = transform(current)
            prefs[matchesKey] = updated.matchesEnabled
            prefs[roomActivityKey] = updated.roomActivityEnabled
            prefs[interestsBatchesKey] = updated.interestsAndBatchesEnabled
            prefs[roomClockKey] = updated.roomClockEnabled
        }
    }

    override suspend fun getSavedFcmToken(): String? =
        store.data.first()[fcmTokenKey]?.takeIf { it.isNotBlank() }

    override suspend fun saveFcmToken(token: String) {
        if (token.isBlank()) return
        store.edit { prefs -> prefs[fcmTokenKey] = token }
    }
}

class IosPlatformNotifier : PlatformNotifier {
    private val center = UNUserNotificationCenter.currentNotificationCenter()

    fun requestSystemPermission(onResult: (Boolean) -> Unit = {}) {
        center.requestAuthorizationWithOptions(
            options = UNAuthorizationOptionAlert or UNAuthorizationOptionBadge or UNAuthorizationOptionSound
        ) { granted, _ ->
            onResult(granted)
        }
    }

    override fun hasSystemPermission(): Boolean = true

    override fun sendSampleTestNotification(): Boolean {
        val content = UNMutableNotificationContent().apply {
            setTitle("MatchLock Alert")
            setBody("Notifications are configured and ready.")
            setSound(UNNotificationSound.defaultSound())
        }
        val request = UNNotificationRequest.requestWithIdentifier(
            identifier = "sample_test",
            content = content,
            trigger = null
        )
        center.addNotificationRequest(request, withCompletionHandler = null)
        return true
    }

    override suspend fun notifyNewCuratedBatch(count: Int, cohortName: String) {
        val content = UNMutableNotificationContent().apply {
            setTitle("New Curated Batch Ready")
            setBody("$count new profile matches are ready in $cohortName.")
            setSound(UNNotificationSound.defaultSound())
        }
        val request = UNNotificationRequest.requestWithIdentifier(
            identifier = "batch_${getCurrentTimeMillis()}",
            content = content,
            trigger = null
        )
        center.addNotificationRequest(request, withCompletionHandler = null)
    }

    override suspend fun notifyMutualMatch(matchId: String, partnerName: String) {
        val content = UNMutableNotificationContent().apply {
            setTitle("It's a Mutual Match!")
            setBody("An Introduction Room has opened with $partnerName.")
            setSound(UNNotificationSound.defaultSound())
        }
        val request = UNNotificationRequest.requestWithIdentifier(
            identifier = "match_$matchId",
            content = content,
            trigger = null
        )
        center.addNotificationRequest(request, withCompletionHandler = null)
    }

    override fun cancelRoomNotifications(matchId: String) {
        center.removePendingNotificationRequestsWithIdentifiers(listOf("match_$matchId"))
    }

    override suspend fun notifyRoomMilestone(matchId: String, title: String, body: String) {
        val content = UNMutableNotificationContent().apply {
            setTitle(title)
            setBody(body)
            setSound(UNNotificationSound.defaultSound())
        }
        val request = UNNotificationRequest.requestWithIdentifier(
            identifier = "milestone_${matchId}_${getCurrentTimeMillis()}",
            content = content,
            trigger = null
        )
        center.addNotificationRequest(request, withCompletionHandler = null)
    }

    override suspend fun notifyCoolingOffDaySix() {
        val content = UNMutableNotificationContent().apply {
            setTitle("Account Deletion Warning")
            setBody("Your cooling-off period ends tomorrow. Sign in to retain your account.")
            setSound(UNNotificationSound.defaultSound())
        }
        val request = UNNotificationRequest.requestWithIdentifier(
            identifier = "cooling_off_day_6",
            content = content,
            trigger = null
        )
        center.addNotificationRequest(request, withCompletionHandler = null)
    }
}

/**
 * Allows Swift/Firebase iOS SDK to optionally plug in native RTDB/Auth/FCM support at runtime,
 * while compiling and running cleanly without native Firebase CocoaPods/SPM dependencies.
 */
object IosFirebaseBridge {
    var delegate: RealtimeRelayClient? = null
}

class IosRealtimeRelayClient : RealtimeRelayClient {
    override suspend fun ensureSignedIn(customToken: String, expectedUid: String): Boolean {
        return IosFirebaseBridge.delegate?.ensureSignedIn(customToken, expectedUid) ?: false
    }

    override suspend fun fetchFcmToken(): String? {
        return IosFirebaseBridge.delegate?.fetchFcmToken()
    }

    override fun syncRoomListeners(
        firebaseUid: String,
        activeRoomIds: Set<String>,
        onRelayEvent: (RelayEventEnvelope) -> Unit
    ) {
        IosFirebaseBridge.delegate?.syncRoomListeners(firebaseUid, activeRoomIds, onRelayEvent)
    }

    override fun stopAll(signOutAuth: Boolean) {
        IosFirebaseBridge.delegate?.stopAll(signOutAuth)
    }
}

class IosSelfieImageVerifier : SelfieImageVerifier {
    override suspend fun verify(image: EncodedImage): SelfieValidationResult {
        if (image.bytes.isEmpty()) {
            return SelfieValidationResult(
                status = SelfieValidationStatus.NO_FACE,
                message = "Could not read captured selfie image. Please retake a live selfie.",
                faceCount = 0
            )
        }
        val nsData = IosImageCodec.byteArrayToNSData(image.bytes)
        val uiImage = UIImage.imageWithData(nsData)
        val cgImage = uiImage?.CGImage
            ?: return SelfieValidationResult(
                status = SelfieValidationStatus.NO_FACE,
                message = "Could not decode selfie image. Please retake a live selfie.",
                faceCount = 0
            )

        val frameWidth = CGImageGetWidth(cgImage).toInt().coerceAtLeast(1)
        val frameHeight = CGImageGetHeight(cgImage).toInt().coerceAtLeast(1)

        val request = VNDetectFaceRectanglesRequest(completionHandler = null)
        val handler = VNImageRequestHandler(cGImage = cgImage, options = emptyMap<Any?, Any?>())
        val ok = runCatching {
            handler.performRequests(listOf(request), error = null)
        }.getOrDefault(false)

        if (!ok) {
            return SelfieValidationResult(
                status = SelfieValidationStatus.NO_FACE,
                message = "Could not analyze face in selfie. Please retake in good lighting.",
                faceCount = 0
            )
        }

        val faces = request.results?.filterIsInstance<VNFaceObservation>().orEmpty()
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
        var normW = 0f
        var normH = 0f
        var normCx = 0.5f
        var normCy = 0.5f
        face.boundingBox.useContents {
            normW = size.width.toFloat()
            normH = size.height.toFloat()
            normCx = (origin.x + size.width / 2.0).toFloat()
            normCy = (origin.y + size.height / 2.0).toFloat()
        }
        val radToDeg = 180f / PI.toFloat()
        val yawDeg = (face.yaw?.floatValue ?: 0f) * radToDeg
        val rollDeg = (face.roll?.floatValue ?: 0f) * radToDeg

        return SelfieValidationRules.evaluateFaceMetrics(
            faceCount = 1,
            frameWidth = frameWidth,
            frameHeight = frameHeight,
            faceWidthPx = normW * frameWidth,
            faceHeightPx = normH * frameHeight,
            faceCenterX = normCx * frameWidth,
            faceCenterY = (1f - normCy) * frameHeight,
            headEulerAngleX = 0f,
            headEulerAngleY = yawDeg,
            headEulerAngleZ = rollDeg,
            leftEyeOpenProbability = 0.95f,
            rightEyeOpenProbability = 0.95f
        )
    }
}

class IosScreenSecurityManager(
    private val onScreenCaptureChanged: (Boolean) -> Unit
) {
    private var observer: Any? = null

    fun start() {
        onScreenCaptureChanged(UIScreen.mainScreen.captured)
        observer = NSNotificationCenter.defaultCenter.addObserverForName(
            name = UIScreenCapturedDidChangeNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue
        ) { _ ->
            onScreenCaptureChanged(UIScreen.mainScreen.captured)
        }
    }

    fun stop() {
        observer?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        observer = null
    }
}

actual object PlatformAppServices {
    private var repositoryInstance: MatchLockDataSource? = null
    private var notifierInstance: IosPlatformNotifier? = null

    actual fun getRepository(): MatchLockDataSource {
        return repositoryInstance ?: run {
            val dao = IosDatabaseProvider.getInstance().matchLockDao()
            val sessionStore = createDataStore {
                NSHomeDirectory() + "/Documents/$MATCHLOCK_SETTINGS_PREFS_NAME"
            }
            val prefsStore = IosNotificationPreferencesStore()
            val notifier = getNotifier()
            MatchLockRepository(
                dao = dao,
                sessionDataStore = sessionStore,
                notificationPrefsStore = prefsStore,
                notifier = notifier,
                firebaseRelay = IosRealtimeRelayClient(),
                selfieVerifier = IosSelfieImageVerifier()
            ).also { repositoryInstance = it }
        }
    }

    actual fun getNotifier(): PlatformNotifier {
        return notifierInstance ?: IosPlatformNotifier().also { notifierInstance = it }
    }

    actual fun deleteLocalFile(path: String) {
        if (path.isBlank()) return
        runCatching {
            NSFileManager.defaultManager.removeItemAtPath(path, error = null)
        }
    }
}

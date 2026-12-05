package com.example.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.MainActivity
import com.example.R
import com.example.platform.NotificationSettingsSource
import com.example.platform.PlatformClock
import com.example.platform.PlatformNotifier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.notificationPrefsStore by preferencesDataStore(name = "matchlock_notifications")

typealias NotificationPreferences = com.example.platform.NotificationPreferences

data class NotificationDestination(
    val tabName: String? = null,
    val matchId: String? = null
)

class NotificationPreferencesStore(context: Context) : NotificationSettingsSource {
    private val appContext = context.applicationContext

    private val matchesKey = booleanPreferencesKey("notif_matches")
    private val roomActivityKey = booleanPreferencesKey("notif_room_activity")
    private val interestsBatchesKey = booleanPreferencesKey("notif_interests_batches")
    private val roomClockKey = booleanPreferencesKey("notif_room_clock")
    private val fcmTokenKey = stringPreferencesKey("fcm_token")

    override val preferencesFlow: Flow<NotificationPreferences> =
        appContext.notificationPrefsStore.data.map { prefs ->
            NotificationPreferences(
                matchesEnabled = prefs[matchesKey] ?: true,
                roomActivityEnabled = prefs[roomActivityKey] ?: true,
                interestsAndBatchesEnabled = prefs[interestsBatchesKey] ?: true,
                roomClockEnabled = prefs[roomClockKey] ?: true
            )
        }

    override suspend fun current(): NotificationPreferences = preferencesFlow.first()

    override suspend fun update(transform: (NotificationPreferences) -> NotificationPreferences) {
        appContext.notificationPrefsStore.edit { prefs ->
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
        appContext.notificationPrefsStore.data.first()[fcmTokenKey]?.takeIf { it.isNotBlank() }

    override suspend fun saveFcmToken(token: String) {
        if (token.isBlank()) return
        appContext.notificationPrefsStore.edit { prefs ->
            prefs[fcmTokenKey] = token
        }
    }
}

class MatchLockNotifier(
    context: Context,
    private val prefsStore: NotificationSettingsSource = NotificationPreferencesStore(context)
) : PlatformNotifier {
    private val appContext = context.applicationContext
    private val manager: NotificationManagerCompat? by lazy {
        try {
            NotificationManagerCompat.from(appContext)
        } catch (_: Throwable) {
            null
        }
    }

    init {
        try {
            ensureChannels()
        } catch (_: Throwable) {
            // Guard against ServiceNotFoundException (e.g. persistent_data_block) or missing system service
        }
    }

    override fun hasSystemPermission(): Boolean {
        return try {
            val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
            val enabled = manager?.areNotificationsEnabled() ?: false
            runtimeGranted && enabled
        } catch (_: Throwable) {
            false
        }
    }

    override suspend fun notifyNewCuratedBatch(count: Int, cohortName: String) {
        val prefs = prefsStore.current()
        if (!prefs.interestsAndBatchesEnabled) return
        val body = if (count > 0) {
            "$count curated values-first profiles are ready in $cohortName."
        } else {
            "Your profile is locked in $cohortName. We'll notify you as compatible members join."
        }
        postNotification(
            id = NOTIF_ID_BATCH,
            channelId = CHANNEL_INTERESTS_BATCHES,
            title = "Your curated batch is ready",
            body = body,
            publicText = "New curated batch activity in MatchLock",
            tabName = "BATCH"
        )
    }

    suspend fun notifyPrivateInterestReceived() {
        val prefs = prefsStore.current()
        if (!prefs.interestsAndBatchesEnabled) return
        postNotification(
            id = NOTIF_ID_INTEREST,
            channelId = CHANNEL_INTERESTS_BATCHES,
            title = "New interest in your cohort",
            body = "Someone in your curated batch expressed interest. Choices stay private until mutual.",
            publicText = "New private activity in MatchLock",
            tabName = "BATCH"
        )
    }

    override suspend fun notifyMutualMatch(matchId: String, partnerName: String) {
        val prefs = prefsStore.current()
        if (!prefs.matchesEnabled) return
        postNotification(
            id = roomNotifId(matchId, 1),
            channelId = CHANNEL_MATCHES_ROOMS,
            title = "Mutual match with $partnerName",
            body = "Both profiles revealed together. Your 10-day Introduction Room is now open.",
            publicText = "You have a new mutual match in MatchLock",
            tabName = "MATCHES",
            matchId = matchId
        )
    }

    suspend fun notifyNewRoomNote(matchId: String, partnerName: String, notePreview: String) {
        val prefs = prefsStore.current()
        if (!prefs.roomActivityEnabled) return
        postNotification(
            id = roomNotifId(matchId, 2),
            channelId = CHANNEL_ROOM_ACTIVITY,
            title = "$partnerName sent a short note",
            body = notePreview.take(120),
            publicText = "New short note in your Introduction Room",
            tabName = "MATCHES",
            matchId = matchId
        )
    }

    suspend fun notifyRoomCard(matchId: String, partnerName: String, title: String, body: String) {
        val prefs = prefsStore.current()
        if (!prefs.roomActivityEnabled) return
        postNotification(
            id = roomNotifId(matchId, 3),
            channelId = CHANNEL_ROOM_ACTIVITY,
            title = title,
            body = body,
            publicText = "New guided card in your Introduction Room",
            tabName = "MATCHES",
            matchId = matchId
        )
    }

    suspend fun notifyMutualReadyForHandover(matchId: String, partnerName: String) {
        val prefs = prefsStore.current()
        if (!prefs.matchesEnabled) return
        postNotification(
            id = roomNotifId(matchId, 4),
            channelId = CHANNEL_MATCHES_ROOMS,
            title = "Both ready to connect",
            body = "You and $partnerName both chose Ready to connect. Confirm your WhatsApp contact to complete handover.",
            publicText = "A mutual decision is ready in MatchLock",
            tabName = "MATCHES",
            matchId = matchId
        )
    }

    override suspend fun notifyRoomMilestone(matchId: String, title: String, body: String) {
        val prefs = prefsStore.current()
        if (!prefs.roomClockEnabled) return
        postNotification(
            id = roomNotifId(matchId, 5),
            channelId = CHANNEL_ROOM_CLOCK,
            title = title,
            body = body,
            publicText = "Introduction Room reminder in MatchLock",
            tabName = "MATCHES",
            matchId = matchId
        )
    }

    override suspend fun notifyCoolingOffDaySix() {
        val prefs = prefsStore.current()
        if (!prefs.roomClockEnabled) return
        postNotification(
            id = NOTIF_ID_COOLING_OFF,
            channelId = CHANNEL_MATCHES_ROOMS,
            title = "Day 6 of 7 · Cooling-off week",
            body = "Your account closes permanently tomorrow unless you choose Restore my account.",
            publicText = "Cooling-off reminder in MatchLock",
            tabName = "SANCTUARY"
        )
    }

    override fun sendSampleTestNotification(): Boolean {
        if (!hasSystemPermission()) return false
        postNotification(
            id = NOTIF_ID_TEST,
            channelId = CHANNEL_MATCHES_ROOMS,
            title = "MatchLock notifications active",
            body = "You'll be alerted calmly for new batches, private interest updates, mutual matches, and room cards.",
            publicText = "MatchLock notifications are active",
            tabName = "SANCTUARY"
        )
        return true
    }

    override fun cancelRoomNotifications(matchId: String) {
        try {
            val mgr = manager ?: return
            (1..5).forEach { slot ->
                mgr.cancel(roomNotifId(matchId, slot))
            }
        } catch (_: Throwable) {
            // Guard against system service failure
        }
    }

    suspend fun notifyFromFcmPayload(data: Map<String, String>) {
        if (data.isEmpty()) return
        val eventType = data["event_type"].orEmpty()
        val prefs = prefsStore.current()
        val allowed = when (eventType) {
            "batch_ready", "private_interest_received" -> prefs.interestsAndBatchesEnabled
            "mutual_match", "mutual_ready_handover" -> prefs.matchesEnabled
            "room_note", "room_card" -> prefs.roomActivityEnabled
            "room_milestone", "cooling_off_day_six" -> prefs.roomClockEnabled
            else -> true
        }
        if (!allowed) return

        val matchId = data["match_id"]?.takeIf { it.isNotBlank() }
        val channelId = data["channel_id"]?.takeIf { it.isNotBlank() } ?: when (eventType) {
            "batch_ready", "private_interest_received" -> CHANNEL_INTERESTS_BATCHES
            "room_note", "room_card" -> CHANNEL_ROOM_ACTIVITY
            "room_milestone" -> CHANNEL_ROOM_CLOCK
            else -> CHANNEL_MATCHES_ROOMS
        }
        val tabName = data["nav_tab"]?.takeIf { it.isNotBlank() } ?: when (eventType) {
            "batch_ready", "private_interest_received" -> "BATCH"
            "cooling_off_day_six" -> "SANCTUARY"
            else -> "MATCHES"
        }
        val title = data["title"]?.takeIf { it.isNotBlank() } ?: "MatchLock"
        val body = data["body"]?.takeIf { it.isNotBlank() } ?: "You have a new update in MatchLock."
        val publicText = data["public_text"]?.takeIf { it.isNotBlank() } ?: "New activity in MatchLock"

        val notifId = when (eventType) {
            "batch_ready" -> NOTIF_ID_BATCH
            "private_interest_received" -> NOTIF_ID_INTEREST
            "cooling_off_day_six" -> NOTIF_ID_COOLING_OFF
            "mutual_match" -> if (matchId != null) roomNotifId(matchId, 1) else NOTIF_ID_TEST
            "room_note" -> if (matchId != null) roomNotifId(matchId, 2) else NOTIF_ID_TEST
            "room_card" -> if (matchId != null) roomNotifId(matchId, 3) else NOTIF_ID_TEST
            "mutual_ready_handover" -> if (matchId != null) roomNotifId(matchId, 4) else NOTIF_ID_TEST
            "room_milestone" -> if (matchId != null) roomNotifId(matchId, 5) else NOTIF_ID_TEST
            else -> ((PlatformClock.nowMillis() and 0x7FFF).toInt() + 2000)
        }

        postNotification(
            id = notifId,
            channelId = channelId,
            title = title,
            body = body,
            publicText = publicText,
            tabName = tabName,
            matchId = matchId
        )
    }

    @SuppressLint("MissingPermission")
    private fun postNotification(
        id: Int,
        channelId: String,
        title: String,
        body: String,
        publicText: String,
        tabName: String? = null,
        matchId: String? = null
    ) {
        if (!hasSystemPermission()) return
        val mgr = manager ?: return

        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!tabName.isNullOrBlank()) putExtra(EXTRA_NAV_TAB, tabName)
            if (!matchId.isNullOrBlank()) putExtra(EXTRA_MATCH_ID, matchId)
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicFallback = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.drawable.ic_notification_matchlock)
            .setContentTitle("MatchLock")
            .setContentText(publicText)
            .setColor(BRAND_PLUM_INT)
            .build()

        val notification = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.drawable.ic_notification_matchlock)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setColor(BRAND_PLUM_INT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicFallback)
            .setPriority(
                if (channelId == CHANNEL_MATCHES_ROOMS) {
                    NotificationCompat.PRIORITY_HIGH
                } else {
                    NotificationCompat.PRIORITY_DEFAULT
                }
            )
            .build()

        try {
            mgr.notify(id, notification)
        } catch (_: Throwable) {
            // Permission revoked concurrently or system service unavailable
        }
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val systemManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return

            val channels = listOf(
                NotificationChannel(
                    CHANNEL_MATCHES_ROOMS,
                    "Matches & Handover",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts when a mutual match opens an Introduction Room or both are ready to connect."
                },
                NotificationChannel(
                    CHANNEL_ROOM_ACTIVITY,
                    "Introduction Room Notes & Cards",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Short notes, values questions, photo requests, and one-time photos inside your room."
                },
                NotificationChannel(
                    CHANNEL_INTERESTS_BATCHES,
                    "Curated Batches & Interests",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Privacy-preserving alerts when a new batch is ready or someone expresses interest."
                },
                NotificationChannel(
                    CHANNEL_ROOM_CLOCK,
                    "Room Clock & Milestones",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Calm halfway reminders, 2-days-left nudges, and kind room closures."
                }
            )
            systemManager.createNotificationChannels(channels)
        } catch (_: Throwable) {
            // Guard against ServiceNotFoundException (e.g. persistent_data_block) or missing system service
        }
    }

    private fun roomNotifId(matchId: String, slot: Int): Int {
        return 10_000 + ((matchId.hashCode() and 0x0FFF) * 10) + slot
    }

    companion object {
        const val EXTRA_NAV_TAB = "extra_matchlock_nav_tab"
        const val EXTRA_MATCH_ID = "extra_matchlock_match_id"

        const val CHANNEL_MATCHES_ROOMS = "matchlock_matches_rooms"
        const val CHANNEL_ROOM_ACTIVITY = "matchlock_room_activity"
        const val CHANNEL_INTERESTS_BATCHES = "matchlock_interests_batches"
        const val CHANNEL_ROOM_CLOCK = "matchlock_room_clock"

        private const val BRAND_PLUM_INT = 0xFF410355.toInt()
        private const val NOTIF_ID_BATCH = 1001
        private const val NOTIF_ID_INTEREST = 1002
        private const val NOTIF_ID_COOLING_OFF = 1003
        private const val NOTIF_ID_TEST = 1099

        fun destinationFromIntent(intent: Intent?): NotificationDestination? {
            if (intent == null) return null
            val tab = intent.getStringExtra(EXTRA_NAV_TAB)
            val matchId = intent.getStringExtra(EXTRA_MATCH_ID)
            if (tab.isNullOrBlank() && matchId.isNullOrBlank()) return null
            return NotificationDestination(tabName = tab, matchId = matchId)
        }
    }
}

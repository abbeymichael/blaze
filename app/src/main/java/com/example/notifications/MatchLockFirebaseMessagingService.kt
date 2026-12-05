package com.example.notifications

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MatchLockFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val appCtx = applicationContext
        serviceScope.launch {
            NotificationPreferencesStore(appCtx).saveFcmToken(token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val appCtx = applicationContext
        val dataPayload = buildMap {
            putAll(message.data)
            val notif = message.notification
            if (notif != null) {
                if (!containsKey("title") && !notif.title.isNullOrBlank()) {
                    put("title", notif.title!!)
                }
                if (!containsKey("body") && !notif.body.isNullOrBlank()) {
                    put("body", notif.body!!)
                }
            }
        }
        if (dataPayload.isEmpty()) return

        serviceScope.launch {
            val prefsStore = NotificationPreferencesStore(appCtx)
            MatchLockNotifier(appCtx, prefsStore).notifyFromFcmPayload(dataPayload)
        }
    }
}

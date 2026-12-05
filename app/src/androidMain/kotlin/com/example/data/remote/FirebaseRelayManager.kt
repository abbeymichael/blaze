package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.platform.RealtimeRelayClient
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.coroutines.resumeWithException

class FirebaseRelayManager(context: Context) : RealtimeRelayClient {

    private val appContext = context.applicationContext
    private val activeListeners = mutableMapOf<String, Pair<DatabaseReference, ChildEventListener>>()
    private var boundUid: String = ""

    fun isFirebaseConfigured(): Boolean {
        return runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }
            .getOrDefault(false)
    }

    override suspend fun ensureSignedIn(customToken: String, expectedUid: String): Boolean {
        if (!isFirebaseConfigured() || customToken.isBlank()) return false
        return runCatching {
            val auth = FirebaseAuth.getInstance()
            val current = auth.currentUser
            if (current != null && (expectedUid.isBlank() || current.uid == expectedUid)) {
                return@runCatching true
            }
            auth.signInWithCustomToken(customToken).awaitResult()
            true
        }.onFailure { err ->
            Log.w(TAG, "Firebase custom token sign-in failed: ${err.message}")
        }.getOrDefault(false)
    }

    override suspend fun fetchFcmToken(): String? {
        if (!isFirebaseConfigured()) return null
        return runCatching {
            FirebaseMessaging.getInstance().token.awaitResult()
                ?.takeIf { it.isNotBlank() }
        }.onFailure { err ->
            Log.w(TAG, "Could not fetch FCM token: ${err.message}")
        }.getOrNull()
    }

    @Synchronized
    override fun syncRoomListeners(
        firebaseUid: String,
        activeRoomIds: Set<String>,
        onRelayEvent: (RelayEventEnvelope) -> Unit
    ) {
        if (!isFirebaseConfigured() || firebaseUid.isBlank()) {
            detachAllInternal()
            return
        }

        if (boundUid != firebaseUid) {
            detachAllInternal()
            boundUid = firebaseUid
        }

        val toRemove = activeListeners.keys.filter { it !in activeRoomIds }
        toRemove.forEach { roomId ->
            activeListeners.remove(roomId)?.let { (ref, listener) ->
                ref.removeEventListener(listener)
            }
        }

        val db = runCatching { FirebaseDatabase.getInstance() }.getOrNull() ?: return
        activeRoomIds.forEach { roomId ->
            if (roomId.isBlank() || activeListeners.containsKey(roomId)) return@forEach
            val ref = db.reference
                .child("room_relays")
                .child(roomId)
                .child("inbox")
                .child(firebaseUid)

            val listener = object : ChildEventListener {
                override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                    handleSnapshot(snapshot, onRelayEvent)
                }

                override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                    handleSnapshot(snapshot, onRelayEvent)
                }

                override fun onChildRemoved(snapshot: DataSnapshot) = Unit

                override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "RTDB listener cancelled for $roomId: ${error.message}")
                }
            }
            ref.addChildEventListener(listener)
            activeListeners[roomId] = ref to listener
        }
    }

    @Synchronized
    override fun stopAll(signOutAuth: Boolean) {
        detachAllInternal()
        boundUid = ""
        if (signOutAuth && isFirebaseConfigured()) {
            runCatching { FirebaseAuth.getInstance().signOut() }
        }
    }

    private fun detachAllInternal() {
        activeListeners.values.forEach { (ref, listener) ->
            runCatching { ref.removeEventListener(listener) }
        }
        activeListeners.clear()
    }

    private fun handleSnapshot(
        snapshot: DataSnapshot,
        onRelayEvent: (RelayEventEnvelope) -> Unit
    ) {
        val rawValue = snapshot.value ?: return
        val jsonObj = toJsonObject(rawValue) ?: return
        val ktxJson = runCatching { Json.parseToJsonElement(jsonObj.toString()).jsonObject }.getOrNull() ?: return
        val key = snapshot.key.orEmpty()
        val parsed = MatchLockApiMapper.parseRelayEventJson(ktxJson, fallbackEventId = key) ?: return
        onRelayEvent(parsed)
    }

    private fun toJsonObject(value: Any?): JSONObject? {
        return when (value) {
            is JSONObject -> value
            is Map<*, *> -> {
                val obj = JSONObject()
                value.forEach { (k, v) ->
                    val keyStr = k?.toString() ?: return@forEach
                    obj.put(keyStr, wrapJsonValue(v))
                }
                obj
            }
            is String -> runCatching { JSONObject(value) }.getOrNull()
            else -> null
        }
    }

    private fun wrapJsonValue(value: Any?): Any? {
        return when (value) {
            null -> JSONObject.NULL
            is Map<*, *> -> toJsonObject(value)
            is List<*> -> JSONArray().apply {
                value.forEach { put(wrapJsonValue(it)) }
            }
            else -> value
        }
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnCompleteListener { task ->
            if (task.isSuccessful) {
                cont.resume(task.result)
            } else {
                cont.resumeWithException(
                    task.exception ?: IllegalStateException("Firebase task failed")
                )
            }
        }
    }

    companion object {
        private const val TAG = "FirebaseRelayManager"
    }
}

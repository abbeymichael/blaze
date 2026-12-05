package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.notifications.MatchLockNotifier
import com.example.platform.NotificationDestination
import com.example.platform.PlatformAppServices
import com.example.ui.AppContent
import com.example.ui.theme.MatchLockTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val pendingDestination = MutableStateFlow<NotificationDestination?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PlatformAppServices.init(applicationContext)
        pendingDestination.value = MatchLockNotifier.destinationFromIntent(intent)
        enableEdgeToEdge()
        setContent {
            val destination by pendingDestination.collectAsStateWithLifecycle()
            MatchLockTheme {
                AppContent(
                    pendingDestination = destination,
                    onDestinationConsumed = { pendingDestination.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDestination.value = MatchLockNotifier.destinationFromIntent(intent)
    }
}

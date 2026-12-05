package com.example.platform

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.SelfieValidationResult
import com.example.ui.screens.LiveSelfieCaptureDialog

actual fun decodeEncodedImageBitmap(bytes: ByteArray): ImageBitmap? =
    AndroidImageCodec.decodeToImageBitmap(bytes)

@Composable
actual fun rememberEnsurePlatformInitialized() {
    val context = LocalContext.current
    remember(context) {
        PlatformAppServices.init(context.applicationContext)
        true
    }
}

@Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit
) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun PlatformScreenCaptureGuard(
    enabled: Boolean,
    onCaptureChanged: (Boolean) -> Unit
) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        val window = (view.context as? Activity)?.window
        if (enabled) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (enabled) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
}

@Composable
actual fun rememberPhotoPickerLauncher(
    onImagePicked: (EncodedImage?) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val currentCallback by rememberUpdatedState(onImagePicked)
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val encoded = runCatching {
                AndroidImageCodec.uriToEncodedImage(
                    context = context,
                    uriString = uri.toString(),
                    fileName = "hidden_portrait.jpg",
                    maxBytes = 8 * 1024 * 1024
                )
            }.getOrNull()
            currentCallback(encoded)
        } else {
            currentCallback(null)
        }
    }
    return remember(launcher) {
        {
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
}

@Composable
actual fun rememberLivePhotoCaptureLauncher(
    onCaptured: (EncodedImage) -> Unit,
    onError: (String) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val currentOnCaptured by rememberUpdatedState(onCaptured)
    val currentOnError by rememberUpdatedState(onError)

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val encoded = AndroidImageCodec.bitmapToEncodedImage(
                bitmap = bitmap,
                fileName = "live_photo.jpg",
                maxBytes = 4 * 1024 * 1024
            )
            currentOnCaptured(encoded)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            try {
                cameraLauncher.launch(null)
            } catch (_: Exception) {
                currentOnError("Live camera unavailable on this device.")
            }
        } else {
            currentOnError("Camera permission is required to take a live one-time photo.")
        }
    }

    return remember(context, cameraLauncher, permissionLauncher) {
        {
            val hasCamera = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            if (hasCamera) {
                try {
                    cameraLauncher.launch(null)
                } catch (_: Exception) {
                    currentOnError("Live camera unavailable on this device.")
                }
            } else {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }
}

@Composable
actual fun rememberCameraPermissionLauncher(
    onGranted: () -> Unit,
    onDenied: () -> Unit
): () -> Unit {
    val context = LocalContext.current
    val currentGranted by rememberUpdatedState(onGranted)
    val currentDenied by rememberUpdatedState(onDenied)
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) currentGranted() else currentDenied()
    }
    return remember(context, launcher) {
        {
            val hasCam = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            if (hasCam) {
                currentGranted()
            } else {
                launcher.launch(Manifest.permission.CAMERA)
            }
        }
    }
}

@Composable
actual fun PlatformLiveSelfieCaptureDialog(
    onDismiss: () -> Unit,
    onSelfieCaptured: (EncodedImage, SelfieValidationResult) -> Unit
) {
    LiveSelfieCaptureDialog(
        onDismiss = onDismiss,
        onSelfieCaptured = { bitmap, result ->
            val encoded = AndroidImageCodec.bitmapToEncodedImage(
                bitmap = bitmap,
                fileName = "selfie.jpg",
                maxBytes = 5 * 1024 * 1024
            )
            onSelfieCaptured(encoded, result)
        }
    )
}

@Composable
actual fun rememberPlatformNotificationHelper(
    notifier: PlatformNotifier,
    onPermissionResult: (Boolean) -> Unit
): PlatformNotificationHelper {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onPermissionResult)
    var hasPrompted by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        currentOnResult(granted && notifier.hasSystemPermission())
    }

    return remember(context, notifier, launcher) {
        object : PlatformNotificationHelper {
            override fun hasPermission(): Boolean = notifier.hasSystemPermission()

            override fun openSettings() {
                try {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                    } else {
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                    }
                    context.startActivity(intent)
                } catch (_: Throwable) {
                }
            }

            override fun requestOrOpenSettings() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPrompted) {
                    hasPrompted = true
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifier.hasSystemPermission()) {
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openSettings()
                }
            }

            override fun requestIfNeededOnLock() {
                if (!hasPrompted) {
                    hasPrompted = true
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifier.hasSystemPermission()) {
                        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
        }
    }
}

@Composable
actual fun PlatformOnResumeEffect(
    onResume: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnResume by rememberUpdatedState(onResume)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentOnResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

package com.example.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import com.example.data.SelfieValidationResult

expect fun decodeEncodedImageBitmap(bytes: ByteArray): ImageBitmap?

@Composable
expect fun rememberEnsurePlatformInitialized()

@Composable
expect fun PlatformBackHandler(
    enabled: Boolean = true,
    onBack: () -> Unit
)

@Composable
expect fun PlatformScreenCaptureGuard(
    enabled: Boolean,
    onCaptureChanged: (Boolean) -> Unit = {}
)

@Composable
expect fun rememberPhotoPickerLauncher(
    onImagePicked: (EncodedImage?) -> Unit
): () -> Unit

@Composable
expect fun rememberLivePhotoCaptureLauncher(
    onCaptured: (EncodedImage) -> Unit,
    onError: (String) -> Unit
): () -> Unit

@Composable
expect fun rememberCameraPermissionLauncher(
    onGranted: () -> Unit,
    onDenied: () -> Unit
): () -> Unit

@Composable
expect fun PlatformLiveSelfieCaptureDialog(
    onDismiss: () -> Unit,
    onSelfieCaptured: (EncodedImage, SelfieValidationResult) -> Unit
)

interface PlatformNotificationHelper {
    fun hasPermission(): Boolean
    fun requestOrOpenSettings()
    fun openSettings()
    fun requestIfNeededOnLock()
}

@Composable
expect fun rememberPlatformNotificationHelper(
    notifier: PlatformNotifier,
    onPermissionResult: (Boolean) -> Unit
): PlatformNotificationHelper

@Composable
expect fun PlatformOnResumeEffect(
    onResume: () -> Unit
)

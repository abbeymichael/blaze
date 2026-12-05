@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.SelfieValidationResult
import kotlinx.coroutines.launch
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerCameraDevice
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

actual fun decodeEncodedImageBitmap(bytes: ByteArray): ImageBitmap? =
    IosImageCodec.decodeToImageBitmap(bytes)

@Composable
actual fun rememberEnsurePlatformInitialized() {
    // No initialization context needed on iOS.
}

@Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit
) {
    // iOS uses top-bar back actions and edge gestures.
}

@Composable
actual fun PlatformScreenCaptureGuard(
    enabled: Boolean,
    onCaptureChanged: (Boolean) -> Unit
) {
    val currentCallback by rememberUpdatedState(onCaptureChanged)
    DisposableEffect(enabled) {
        val manager = if (enabled) {
            IosScreenSecurityManager { captured -> currentCallback(captured) }.apply { start() }
        } else {
            null
        }
        onDispose {
            manager?.stop()
        }
    }
}

private class IosImagePickerDelegate(
    private val fileName: String,
    private val onResult: (EncodedImage?) -> Unit
) : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {

    override fun imagePickerController(
        picker: UIImagePickerController,
        didFinishPickingMediaWithInfo: Map<Any?, *>
    ) {
        val uiImage = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
        val jpegData = uiImage?.let { UIImageJPEGRepresentation(it, 0.85) }
        val encoded = jpegData?.let { data ->
            val bytes = IosImageCodec.nsDataToByteArray(data)
            if (bytes.isNotEmpty()) {
                EncodedImage(bytes = bytes, mimeType = "image/jpeg", fileName = fileName)
            } else {
                null
            }
        }
        picker.dismissViewControllerAnimated(true) {
            onResult(encoded)
        }
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true) {
            onResult(null)
        }
    }
}

private var activePickerDelegate: IosImagePickerDelegate? = null

private fun topMostViewController(): UIViewController? {
    val keyWindow = UIApplication.sharedApplication.connectedScenes
        .filterIsInstance<UIWindowScene>()
        .flatMap { it.windows.filterIsInstance<UIWindow>() }
        .firstOrNull { it.isKeyWindow() }
        ?: UIApplication.sharedApplication.keyWindow
    var vc = keyWindow?.rootViewController
    while (vc?.presentedViewController != null) {
        vc = vc.presentedViewController
    }
    return vc
}

private fun presentIosImagePicker(
    preferCamera: Boolean,
    frontCamera: Boolean,
    fileName: String,
    onResult: (EncodedImage?) -> Unit
) {
    val presenter = topMostViewController()
    if (presenter == null) {
        onResult(null)
        return
    }
    val cameraAvailable = UIImagePickerController.isSourceTypeAvailable(
        UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
    )
    val picker = UIImagePickerController().apply {
        sourceType = if (preferCamera && cameraAvailable) {
            UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
        } else {
            UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary
        }
        if (preferCamera && cameraAvailable && frontCamera) {
            cameraDevice = UIImagePickerControllerCameraDevice.UIImagePickerControllerCameraDeviceFront
        }
        allowsEditing = false
    }
    val delegate = IosImagePickerDelegate(fileName) { encoded ->
        activePickerDelegate = null
        onResult(encoded)
    }
    activePickerDelegate = delegate
    picker.delegate = delegate
    presenter.presentViewController(picker, animated = true, completion = null)
}

@Composable
actual fun rememberPhotoPickerLauncher(
    onImagePicked: (EncodedImage?) -> Unit
): () -> Unit {
    val currentCallback by rememberUpdatedState(onImagePicked)
    return remember {
        {
            presentIosImagePicker(
                preferCamera = false,
                frontCamera = false,
                fileName = "hidden_portrait.jpg",
                onResult = { encoded -> currentCallback(encoded) }
            )
        }
    }
}

@Composable
actual fun rememberLivePhotoCaptureLauncher(
    onCaptured: (EncodedImage) -> Unit,
    onError: (String) -> Unit
): () -> Unit {
    val currentCaptured by rememberUpdatedState(onCaptured)
    val currentError by rememberUpdatedState(onError)
    val launchCamera = rememberCameraPermissionLauncher(
        onGranted = {
            presentIosImagePicker(
                preferCamera = true,
                frontCamera = false,
                fileName = "live_photo.jpg",
                onResult = { encoded ->
                    if (encoded != null) {
                        currentCaptured(encoded)
                    }
                }
            )
        },
        onDenied = {
            currentError("Camera permission is required to take a live one-time photo.")
        }
    )
    return launchCamera
}

@Composable
actual fun rememberCameraPermissionLauncher(
    onGranted: () -> Unit,
    onDenied: () -> Unit
): () -> Unit {
    val currentGranted by rememberUpdatedState(onGranted)
    val currentDenied by rememberUpdatedState(onDenied)
    return remember {
        {
            val status = AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)
            when (status) {
                AVAuthorizationStatusAuthorized -> currentGranted()
                AVAuthorizationStatusNotDetermined -> {
                    AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted ->
                        dispatch_async(dispatch_get_main_queue()) {
                            if (granted) currentGranted() else currentDenied()
                        }
                    }
                }
                else -> currentDenied()
            }
        }
    }
}

@Composable
actual fun PlatformLiveSelfieCaptureDialog(
    onDismiss: () -> Unit,
    onSelfieCaptured: (EncodedImage, SelfieValidationResult) -> Unit
) {
    val scope = rememberCoroutineScope()
    val verifier = remember { IosSelfieImageVerifier() }
    var statusMessage by remember { mutableStateOf("Ready to capture a clear front-facing selfie.") }
    var isProcessing by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Live Selfie Check",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    enabled = !isProcessing,
                    onClick = {
                        presentIosImagePicker(
                            preferCamera = true,
                            frontCamera = true,
                            fileName = "selfie.jpg"
                        ) { encoded ->
                            if (encoded == null) {
                                statusMessage = "Capture cancelled. Try again when ready."
                                return@presentIosImagePicker
                            }
                            isProcessing = true
                            statusMessage = "Verifying selfie on device..."
                            scope.launch {
                                val result = verifier.verify(encoded)
                                isProcessing = false
                                onSelfieCaptured(encoded, result)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isProcessing) "Checking..." else "Open Front Camera")
                }
                OutlinedButton(
                    enabled = !isProcessing,
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
actual fun rememberPlatformNotificationHelper(
    notifier: PlatformNotifier,
    onPermissionResult: (Boolean) -> Unit
): PlatformNotificationHelper {
    val currentOnResult by rememberUpdatedState(onPermissionResult)
    var hasGranted by remember { mutableStateOf(true) }
    var hasPrompted by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        UNUserNotificationCenter.currentNotificationCenter().getNotificationSettingsWithCompletionHandler { settings ->
            dispatch_async(dispatch_get_main_queue()) {
                hasGranted = settings?.authorizationStatus == UNAuthorizationStatusAuthorized
            }
        }
        onDispose {}
    }

    return remember(notifier) {
        object : PlatformNotificationHelper {
            override fun hasPermission(): Boolean = hasGranted

            override fun openSettings() {
                val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
                UIApplication.sharedApplication.openURL(url)
            }

            override fun requestOrOpenSettings() {
                if (!hasPrompted) {
                    hasPrompted = true
                    (notifier as? IosPlatformNotifier)?.requestSystemPermission { granted ->
                        dispatch_async(dispatch_get_main_queue()) {
                            hasGranted = granted
                            currentOnResult(granted)
                        }
                    } ?: openSettings()
                } else {
                    openSettings()
                }
            }

            override fun requestIfNeededOnLock() {
                if (!hasPrompted) {
                    hasPrompted = true
                    (notifier as? IosPlatformNotifier)?.requestSystemPermission { granted ->
                        dispatch_async(dispatch_get_main_queue()) {
                            hasGranted = granted
                        }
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
    val currentOnResume by rememberUpdatedState(onResume)
    DisposableEffect(Unit) {
        val observer = NSNotificationCenter.defaultCenter.addObserverForName(
            name = UIApplicationDidBecomeActiveNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue
        ) { _ ->
            currentOnResume()
        }
        onDispose {
            NSNotificationCenter.defaultCenter.removeObserver(observer)
        }
    }
}

package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.blaze.app.R
import com.example.data.SelfieFaceValidator
import com.example.data.SelfieValidationResult
import com.example.data.SelfieValidationStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LiveSelfieCaptureDialog(
    onDismiss: () -> Unit,
    onSelfieCaptured: (Bitmap, SelfieValidationResult) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

    var liveValidation by remember {
        mutableStateOf(
            SelfieValidationResult(
                status = SelfieValidationStatus.DETECTING,
                message = "Position your face inside the oval"
            )
        )
    }
    var captureFeedbackMessage by remember { mutableStateOf<String?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var isCapturing by remember { mutableStateOf(false) }

    val liveDetector = remember { SelfieFaceValidator.createLiveFaceDetector() }
    val cameraController = remember(context) {
        LifecycleCameraController(context).apply {
            cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
            setEnabledUseCases(
                CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS
            )
        }
    }

    LaunchedEffect(captureFeedbackMessage) {
        if (captureFeedbackMessage != null) {
            delay(3000)
            captureFeedbackMessage = null
        }
    }

    DisposableEffect(lifecycleOwner, cameraController) {
        cameraController.initializationFuture.addListener(
            {
                runCatching {
                    if (!cameraController.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                        cameraError = "A front-facing camera is required for live selfie verification on this device."
                    }
                }.onFailure { err ->
                    cameraError = err.localizedMessage ?: "Unable to initialize front camera."
                }
            },
            mainExecutor
        )
        runCatching {
            cameraController.bindToLifecycle(lifecycleOwner)
        }.onFailure { err ->
            cameraError = err.localizedMessage ?: "Unable to start front camera."
        }
        onDispose {
            runCatching { cameraController.clearImageAnalysisAnalyzer() }
            runCatching { cameraController.unbind() }
            runCatching { liveDetector.close() }
        }
    }

    val activeBannerMessage = captureFeedbackMessage ?: liveValidation.message
    val targetFrameColor = when {
        cameraError != null || captureFeedbackMessage != null -> MaterialTheme.colorScheme.error
        liveValidation.isValid -> Color(0xFF2E9E6B)
        liveValidation.status == SelfieValidationStatus.MULTIPLE_FACES ||
            liveValidation.status == SelfieValidationStatus.NO_FACE ||
            liveValidation.status == SelfieValidationStatus.POOR_LIGHTING -> Color(0xFFE07A5F)
        else -> Color(0xFFE9C46A)
    }
    val animatedFrameColor by animateColorAsState(
        targetValue = targetFrameColor,
        label = "selfie_oval_color"
    )

    Dialog(
        onDismissRequest = { if (!isCapturing) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isCapturing,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0E1114))
        ) {
            if (cameraError == null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            controller = cameraController
                            cameraController.setImageAnalysisAnalyzer(
                                mainExecutor,
                                MlKitAnalyzer(
                                    listOf(liveDetector),
                                    CameraController.COORDINATE_SYSTEM_VIEW_REFERENCED,
                                    mainExecutor
                                ) { result ->
                                    if (width <= 0 || height <= 0) return@MlKitAnalyzer
                                    val analyzerError = result.getThrowable(liveDetector)
                                    if (analyzerError != null) {
                                        liveValidation = SelfieValidationResult(
                                            status = SelfieValidationStatus.DETECTING,
                                            message = "Preparing on-device face check..."
                                        )
                                        return@MlKitAnalyzer
                                    }
                                    val faces = result.getValue(liveDetector).orEmpty()
                                    liveValidation = SelfieFaceValidator.evaluateFaces(faces, width, height)
                                }
                            )
                        }
                    }
                )

                // Dimmed scrim with transparent oval guide cutout
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                ) {
                    drawRect(color = Color.Black.copy(alpha = 0.56f))

                    val ovalWidth = (size.width * 0.72f).coerceAtMost(size.height * 0.44f)
                    val ovalHeight = ovalWidth * 1.32f
                    val topLeft = Offset(
                        x = (size.width - ovalWidth) / 2f,
                        y = (size.height - ovalHeight) * 0.42f
                    )
                    val ovalSize = Size(ovalWidth, ovalHeight)

                    drawOval(
                        color = Color.Transparent,
                        topLeft = topLeft,
                        size = ovalSize,
                        blendMode = BlendMode.Clear
                    )
                    drawOval(
                        color = animatedFrameColor,
                        topLeft = topLeft,
                        size = ovalSize,
                        style = Stroke(width = 3.5.dp.toPx())
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.widthIn(max = 420.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Front camera unavailable",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = cameraError.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text("Go back")
                            }
                        }
                    }
                }
            }

            // Top bar overlay
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.52f)
                ) {
                    IconButton(
                        onClick = { if (!isCapturing) onDismiss() },
                        enabled = !isCapturing,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_live_selfie_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.live_selfie_close_cd),
                            tint = Color.White
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.live_selfie_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.live_selfie_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.82f)
                    )
                }
            }

            // Bottom live guidance & shutter button
            if (cameraError == null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (liveValidation.isValid && captureFeedbackMessage == null) {
                            Color(0xFF1F6F4A).copy(alpha = 0.92f)
                        } else {
                            Color.Black.copy(alpha = 0.72f)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (liveValidation.isValid && captureFeedbackMessage == null) {
                                    Icons.Rounded.CheckCircle
                                } else {
                                    Icons.Rounded.Face
                                },
                                contentDescription = null,
                                tint = if (liveValidation.isValid && captureFeedbackMessage == null) {
                                    Color(0xFFB7F0D3)
                                } else {
                                    animatedFrameColor
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = activeBannerMessage,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }

                    Text(
                        text = "Single person · Front camera · Eyes open",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center
                    )

                    val canCapture = liveValidation.isValid && !isCapturing
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .border(
                                width = 3.dp,
                                color = if (canCapture) Color.White else Color.White.copy(alpha = 0.35f),
                                shape = CircleShape
                            )
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (canCapture) Color(0xFF2E9E6B) else Color.White.copy(alpha = 0.25f)
                            )
                            .clickable(
                                enabled = canCapture,
                                role = Role.Button,
                                onClickLabel = stringResource(R.string.live_selfie_capture_cd)
                            ) {
                                isCapturing = true
                                captureFeedbackMessage = null
                                cameraController.takePicture(
                                    mainExecutor,
                                    object : ImageCapture.OnImageCapturedCallback() {
                                        override fun onCaptureSuccess(image: ImageProxy) {
                                            val rawBitmap: Bitmap
                                            val rotationDegrees: Int
                                            try {
                                                rawBitmap = image.toBitmap()
                                                rotationDegrees = image.imageInfo.rotationDegrees
                                            } catch (_: Exception) {
                                                image.close()
                                                captureFeedbackMessage = "Could not process camera frame. Please try again."
                                                isCapturing = false
                                                return
                                            }
                                            image.close()

                                            coroutineScope.launch {
                                                val uprightBitmap = withContext(Dispatchers.Default) {
                                                    normalizeCapturedSelfie(rawBitmap, rotationDegrees)
                                                }
                                                val verified = SelfieFaceValidator.validateCapturedSelfieBitmap(uprightBitmap)
                                                if (verified.isValid) {
                                                    isCapturing = false
                                                    onSelfieCaptured(uprightBitmap, verified)
                                                } else {
                                                    uprightBitmap.recycle()
                                                    captureFeedbackMessage = verified.message
                                                    isCapturing = false
                                                }
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            captureFeedbackMessage = exception.localizedMessage
                                                ?: "Capture failed. Hold steady and try again."
                                            isCapturing = false
                                        }
                                    }
                                )
                            }
                            .testTag("capture_live_selfie_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isCapturing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                color = Color.White,
                                strokeWidth = 2.5.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = stringResource(R.string.live_selfie_capture_cd),
                                tint = if (canCapture) Color.White else Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}

private fun normalizeCapturedSelfie(bitmap: Bitmap, rotationDegrees: Int): Bitmap {
    val maxSide = 1280
    val longest = maxOf(bitmap.width, bitmap.height)
    val scale = if (longest > maxSide) maxSide.toFloat() / longest.toFloat() else 1f
    if (rotationDegrees == 0 && scale == 1f) {
        return bitmap
    }
    val matrix = Matrix().apply {
        if (rotationDegrees != 0) {
            postRotate(rotationDegrees.toFloat())
        }
        if (scale != 1f) {
            postScale(scale, scale)
        }
    }
    val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (transformed !== bitmap) {
        bitmap.recycle()
    }
    return transformed
}

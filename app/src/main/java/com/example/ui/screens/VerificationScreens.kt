package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.SelfieValidationResult
import com.example.data.SelfieStatus
import com.example.data.UserAccount
import com.example.data.remote.PhoneOtpChallenge
import com.example.platform.AndroidImageCodec
import com.example.platform.EncodedImage
import com.example.ui.components.MatchLockTopBar
import com.example.ui.components.SoftElevatedCard
import com.example.ui.components.TopBarPillAction
import com.example.ui.components.matchLockCanvasBrush
import com.example.ui.components.matchLockTextFieldColors
import com.example.ui.components.softAmbientShadow

@Composable
fun PhoneAndAgeGateScreen(
    isBusy: Boolean,
    onVerifyPhoneAndAdult: (phone: String, otpCode: String) -> Unit,
    onBlockUnderage: (phone: String, otpCode: String) -> Unit,
    onSignOut: () -> Unit,
    onRequestOtp: (phone: String, onOtpReady: (PhoneOtpChallenge) -> Unit, onError: (String) -> Unit) -> Unit,
    onBackToHub: (() -> Unit)? = null
) {
    if (onBackToHub != null) {
        BackHandler { onBackToHub() }
    }

    var phoneInput by rememberSaveable { mutableStateOf("") }
    var isAdultConfirmed by rememberSaveable { mutableStateOf(false) }
    var smsSent by rememberSaveable { mutableStateOf(false) }
    var codeInput by rememberSaveable { mutableStateOf("") }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }
    var normalizedServerPhone by rememberSaveable { mutableStateOf("") }

    val fieldShape = RoundedCornerShape(16.dp)
    val fieldColors = matchLockTextFieldColors()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(matchLockCanvasBrush())
            .navigationBarsPadding()
    ) {
        MatchLockTopBar(
            title = "Phone & 18+ Check",
            subtitle = "Step 1 of 3 · Identity",
            onBack = onBackToHub,
            actions = {
                TopBarPillAction(
                    label = "Sign out",
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    onClick = onSignOut
                )
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text(
                    text = if (!smsSent) "Welcome into a calmer room." else "Check your SMS messages.",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Text(
                    text = if (!smsSent) {
                        "Every MatchLock account is tied to one verified Ghanaian mobile number and reserved strictly for adults 18 and older."
                    } else {
                        "We sent a 6-digit verification code to ${formatGhanaNumber(phoneInput)}. Enter it below to anchor your account."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!smsSent) {
                    SoftElevatedCard(
                        shape = RoundedCornerShape(24.dp),
                        shadowElevation = 12.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = {
                                    phoneInput = it
                                    localError = null
                                },
                                label = { Text("Ghana mobile number (MTN, Telecel, AT)") },
                                placeholder = { Text("e.g. 024 555 0194 or +233245550194") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.PhoneAndroid, contentDescription = null)
                                },
                                singleLine = true,
                                shape = fieldShape,
                                colors = fieldColors,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("phone_input")
                            )

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.background,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        isAdultConfirmed = !isAdultConfirmed
                                        localError = null
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Checkbox(
                                        checked = isAdultConfirmed,
                                        onCheckedChange = {
                                            isAdultConfirmed = it
                                            localError = null
                                        },
                                        modifier = Modifier.testTag("age_confirm_checkbox")
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "I confirm I am 18 years or older",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = "Your phone number is never shown to matches unless you choose to share it.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (localError != null) {
                        Text(
                            text = localError ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Button(
                        onClick = {
                            val normalized = formatGhanaNumber(phoneInput)
                            if (normalized.length < 12) {
                                localError = "Please enter a valid 10-digit Ghana mobile number."
                            } else if (!isAdultConfirmed) {
                                localError = "Please confirm that you are 18 or older to continue."
                            } else {
                                localError = null
                                onRequestOtp(
                                    phoneInput.trim(),
                                    { challenge ->
                                        normalizedServerPhone = challenge.normalizedPhone.ifBlank { normalized }
                                        smsSent = true
                                        localError = null
                                    },
                                    { errMsg ->
                                        localError = errMsg
                                    }
                                )
                            }
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .softAmbientShadow(elevation = 10.dp, shape = RoundedCornerShape(16.dp))
                            .testTag("send_sms_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Send SMS verification code")
                        }
                    }

                    TextButton(
                        onClick = {
                            onBlockUnderage(formatGhanaNumber(phoneInput).ifBlank { "+233000000000" }, codeInput)
                        },
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .testTag("under_18_button")
                    ) {
                        Text(
                            text = "I am under 18",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .softAmbientShadow(elevation = 6.dp, shape = RoundedCornerShape(16.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "6-digit OTP requested for ${normalizedServerPhone.ifBlank { formatGhanaNumber(phoneInput) }} (valid for 5 min).",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    SoftElevatedCard(
                        shape = RoundedCornerShape(22.dp),
                        shadowElevation = 12.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            OutlinedTextField(
                                value = codeInput,
                                onValueChange = {
                                    if (it.length <= 6) {
                                        codeInput = it.filter { ch -> ch.isDigit() }
                                        localError = null
                                    }
                                },
                                label = { Text("6-digit SMS code") },
                                placeholder = { Text("Enter 6-digit code") },
                                singleLine = true,
                                shape = fieldShape,
                                colors = fieldColors,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("otp_code_input")
                            )

                            if (localError != null) {
                                Text(
                                    text = localError ?: "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            Button(
                                onClick = {
                                    val targetPhone = normalizedServerPhone.ifBlank { formatGhanaNumber(phoneInput) }
                                    if (codeInput.length < 6) {
                                        localError = "Enter the 6-digit code sent to your phone."
                                    } else {
                                        onVerifyPhoneAndAdult(targetPhone, codeInput)
                                    }
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .softAmbientShadow(elevation = 10.dp, shape = RoundedCornerShape(16.dp))
                                    .testTag("verify_otp_button")
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text("Verify number & continue")
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(
                            onClick = { smsSent = false; codeInput = ""; localError = null }
                        ) {
                            Text("Change phone number")
                        }
                        TextButton(
                            enabled = !isBusy,
                            onClick = {
                                onRequestOtp(
                                    phoneInput.trim(),
                                    { challenge ->
                                        normalizedServerPhone = challenge.normalizedPhone.ifBlank { formatGhanaNumber(phoneInput) }
                                        localError = null
                                    },
                                    { errMsg ->
                                        localError = errMsg
                                    }
                                )
                            },
                            modifier = Modifier.testTag("resend_otp_button")
                        ) {
                            Text("Resend code")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UnderageBlockedScreen(
    onSignOut: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(matchLockCanvasBrush())
            .navigationBarsPadding()
    ) {
        MatchLockTopBar(
            title = "Age Requirement",
            subtitle = "18+ community policy",
            actions = {
                TopBarPillAction(
                    label = "Sign out",
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    onClick = onSignOut
                )
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            SoftElevatedCard(
                modifier = Modifier.widthIn(max = 480.dp),
                shape = RoundedCornerShape(26.dp),
                shadowElevation = 16.dp
            ) {
                Column(
                    modifier = Modifier.padding(26.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .padding(16.dp)
                                .size(32.dp)
                        )
                    }
                    Text(
                        text = "MatchLock is strictly for adults 18+",
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "To protect every young person in our community, accounts flagged as under 18 are permanently closed and cannot retry with this number.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    FilledTonalButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Sign out")
                    }
                }
            }
        }
    }
}

@Composable
fun SelfieCheckScreen(
    account: UserAccount,
    isBusy: Boolean,
    onSubmitSelfie: (EncodedImage?) -> Unit,
    onSignOut: () -> Unit,
    onRefreshStatus: () -> Unit = {},
    onBackToHub: (() -> Unit)? = null
) {
    if (onBackToHub != null) {
        BackHandler { onBackToHub() }
    }

    val context = LocalContext.current
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var validationResult by remember { mutableStateOf<SelfieValidationResult?>(null) }
    var showLiveCamera by remember { mutableStateOf(false) }
    var permissionDeniedNote by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedNote = null
            showLiveCamera = true
        } else {
            permissionDeniedNote = "Camera permission is required to capture a live verification selfie."
        }
    }

    if (showLiveCamera) {
        LiveSelfieCaptureDialog(
            onDismiss = { showLiveCamera = false },
            onSelfieCaptured = { bitmap, result ->
                capturedBitmap = bitmap
                validationResult = result
                permissionDeniedNote = null
                showLiveCamera = false
            }
        )
    }

    val status = account.resolvedSelfieStatus()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(matchLockCanvasBrush())
            .navigationBarsPadding()
    ) {
        MatchLockTopBar(
            title = "Live Selfie Check",
            subtitle = "Step 2 of 3 · Private verification",
            onBack = onBackToHub,
            actions = {
                TopBarPillAction(
                    label = "Sign out",
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    onClick = onSignOut
                )
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text(
                    text = if (status == SelfieStatus.PENDING_REVIEW) {
                        "Checking your selfie quietly."
                    } else {
                        "One quick check that you are you."
                    },
                    style = MaterialTheme.typography.displaySmall
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.softAmbientShadow(elevation = 6.dp, shape = RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "Nobody on MatchLock will ever see this selfie. It is held only for verification so you know everyone you meet is real.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                if (status == SelfieStatus.REJECTED) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Text(
                                text = account.selfieRejectionReason.ifBlank {
                                    "Lighting was too dim to verify clearly. Please take another selfie in daylight."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                if (status == SelfieStatus.PENDING_REVIEW) {
                    SoftElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        shadowElevation = 14.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                            Icon(
                                imageVector = Icons.Rounded.HourglassTop,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "Selfie pending review",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Your selfie has been received and is awaiting verification review. Tap below to check your status.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            FilledTonalButton(
                                onClick = onRefreshStatus,
                                enabled = !isBusy,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("refresh_selfie_status_button")
                            ) {
                                Text("Refresh verification status")
                            }
                        }
                    }
                } else {
                    SoftElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        shadowElevation = 14.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (capturedBitmap != null) {
                                Image(
                                    bitmap = capturedBitmap!!.asImageBitmap(),
                                    contentDescription = "Captured verification selfie",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(144.dp)
                                        .softAmbientShadow(elevation = 12.dp, shape = CircleShape)
                                        .clip(CircleShape)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (validationResult?.isValid == true) {
                                            stringResource(R.string.live_selfie_validated_badge)
                                        } else {
                                            validationResult?.message ?: "Please retake a clear live selfie."
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (validationResult?.isValid == true) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .size(96.dp)
                                        .softAmbientShadow(elevation = 8.dp, shape = CircleShape)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.CameraAlt,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(38.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Find calm natural light",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Our front-camera check verifies one clear face with open eyes right on your phone before uploading.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }

                            FilledTonalButton(
                                onClick = {
                                    val hasCam = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasCam) {
                                        permissionDeniedNote = null
                                        showLiveCamera = true
                                    } else {
                                        permissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("take_selfie_button")
                            ) {
                                Text(if (capturedBitmap == null) "Take live selfie" else "Retake selfie")
                            }
                        }
                    }

                    if (permissionDeniedNote != null) {
                        Text(
                            text = permissionDeniedNote ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = {
                            val encoded = capturedBitmap?.let {
                                AndroidImageCodec.bitmapToEncodedImage(
                                    bitmap = it,
                                    fileName = "selfie.jpg",
                                    maxBytes = 5 * 1024 * 1024
                                )
                            }
                            onSubmitSelfie(encoded)
                        },
                        enabled = !isBusy && capturedBitmap != null && validationResult?.isValid == true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .softAmbientShadow(elevation = 10.dp, shape = RoundedCornerShape(16.dp))
                            .testTag("submit_selfie_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text("Submit selfie for verification")
                    }
                }
            }
        }
    }
}

private fun formatGhanaNumber(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    return when {
        digits.startsWith("233") && digits.length >= 12 -> "+$digits"
        digits.startsWith("0") && digits.length >= 10 -> "+233${digits.drop(1)}"
        digits.length >= 9 -> "+233$digits"
        else -> raw.trim()
    }
}

package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.ChatMessage
import com.example.data.FieldLibrary
import com.example.data.MatchRecord
import com.example.data.MatchStatus
import com.example.data.PrivateStandChoice
import com.example.data.RoomCardType
import com.example.data.RoomClockHelper
import com.example.data.UserAccount
import com.example.data.remote.QuestionPromptItem
import com.example.platform.AndroidImageCodec
import com.example.platform.EncodedImage
import com.example.platform.PlatformClock
import com.example.ui.OpenedPhotoPayload
import com.example.ui.RoomGuardAlert
import com.example.ui.UiState
import com.example.ui.components.MatchLockTopBar
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.SoftElevatedCard
import com.example.ui.components.TopBarIconAction
import com.example.ui.components.matchLockCanvasBrush
import com.example.ui.components.softAmbientShadow
import com.example.ui.theme.BrandPlum
import kotlinx.coroutines.delay

@Composable
fun IntroductionRoomScreen(
    account: UserAccount,
    match: MatchRecord,
    messagesState: UiState<List<ChatMessage>>,
    questionPrompts: List<QuestionPromptItem> = emptyList(),
    isBusy: Boolean,
    guardAlert: RoomGuardAlert?,
    openedPhotoPayload: OpenedPhotoPayload?,
    onBack: () -> Unit,
    onRefreshRoom: () -> Unit = {},
    onEvaluateClock: () -> Unit,
    onRevealAcknowledged: () -> Unit,
    onSendShortNote: (String, () -> Unit) -> Unit,
    onSendQuestion: (String, String) -> Unit,
    onAskForPhoto: () -> Unit,
    onRespondPhotoRequest: (String, String) -> Unit,
    onSendOneTimePhoto: (EncodedImage) -> Unit,
    onOpenViewOncePhoto: (ChatMessage) -> Unit,
    onDismissViewOncePhoto: () -> Unit,
    onAskForMoreTime: () -> Unit,
    onRespondTimeExtension: (String, Boolean) -> Unit,
    onUpdatePrivateStand: (PrivateStandChoice) -> Unit,
    onConfirmHandover: (String) -> Unit,
    onDismissGuardAlert: () -> Unit,
    onReport: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var noteInput by rememberSaveable(match.id) { mutableStateOf("") }
    var showQuestionSheet by remember { mutableStateOf(false) }
    var showWhereIStandSheet by remember { mutableStateOf(false) }
    var cameraNotice by remember { mutableStateOf<String?>(null) }
    var revealVisible by remember(match.id) { mutableStateOf(match.revealSeen) }

    val listState = rememberLazyListState()
    val messages = (messagesState as? UiState.Success)?.data ?: emptyList()

    LaunchedEffect(match.id) {
        onEvaluateClock()
    }

    LaunchedEffect(match.id, match.revealSeen) {
        if (!match.revealSeen) {
            delay(350L)
            revealVisible = true
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem((messages.size - 1).coerceAtLeast(0))
        }
    }

    // Live camera only (no gallery) per Section 9.4
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            cameraNotice = null
            val encoded = AndroidImageCodec.bitmapToEncodedImage(
                bitmap = bitmap,
                fileName = "live_photo.jpg",
                maxBytes = 4 * 1024 * 1024
            )
            onSendOneTimePhoto(encoded)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            try {
                cameraLauncher.launch(null)
            } catch (_: Exception) {
                cameraNotice = "Live camera unavailable on this device."
            }
        } else {
            cameraNotice = "Camera permission is required to take a live one-time photo."
        }
    }

    val status = match.resolvedStatus()
    val clockSubtitle = if (status == MatchStatus.CLOSED) {
        "Room closed"
    } else {
        RoomClockHelper.clockLabel(
            roomCreatedAtMillis = match.roomCreatedAtMillis,
            roomTotalDays = match.roomTotalDays,
            simulatedDayOffset = match.simulatedDayOffset
        )
    }

    val hasOpenMyQuestion = messages.any {
        it.senderRole == "ME" &&
            it.resolvedType() == RoomCardType.QUESTION_CARD &&
            it.cardStatus == "WAITING"
    }
    val hasOpenPhotoRequest = messages.any {
        it.resolvedType() == RoomCardType.PHOTO_REQUEST_CARD &&
            it.cardStatus == "WAITING"
    }
    val photoRequestCooldownActive = match.lastPhotoNoThanksAtMillis > 0L &&
        (PlatformClock.nowMillis() - match.lastPhotoNoThanksAtMillis) < FieldLibrary.PHOTO_REQUEST_COOLDOWN_MS
    val canSendOneTimePhoto = match.photoRequestAcceptedByMe || match.photoRequestAcceptedByPartner
    val canAskMoreTime = !match.extensionUsed && messages.none { it.resolvedType() == RoomCardType.TIME_EXTENSION_CARD }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(matchLockCanvasBrush())
            .navigationBarsPadding()
            .imePadding()
    ) {
        MatchLockTopBar(
            title = if (match.age > 0L) "${match.displayName}, ${match.age}" else match.displayName,
            subtitle = clockSubtitle,
            avatarUrl = match.displayPortraitUrl(),
            avatarName = match.displayName,
            onBack = onBack,
            actions = {
                TopBarIconAction(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "Refresh room",
                    onClick = { if (!isBusy) onRefreshRoom() },
                    modifier = Modifier.testTag("refresh_room_button")
                )
                // Guarding the exit (Section 9.5): No call button and no share-number button in the room!
                TopBarIconAction(
                    icon = Icons.Outlined.Flag,
                    contentDescription = "Report ${match.displayName}",
                    onClick = onReport,
                    modifier = Modifier.testTag("report_chat_button")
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
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
            ) {
                when {
                    status == MatchStatus.CLOSED -> {
                        RoomClosedPane(
                            tip = match.closureTipMessage,
                            onBack = onBack
                        )
                    }

                    !match.revealSeen -> {
                        MutualRevealPane(
                            match = match,
                            revealVisible = revealVisible,
                            onAcknowledge = onRevealAcknowledged
                        )
                    }

                    match.bothReadyToConnect() -> {
                        MutualHandoverPane(
                            account = account,
                            match = match,
                            isBusy = isBusy,
                            onConfirmHandover = onConfirmHandover,
                            onRefreshRoom = onRefreshRoom
                        )
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                RoomThreadItem(
                                    msg = msg,
                                    match = match,
                                    isBusy = isBusy,
                                    onRespondPhotoRequest = onRespondPhotoRequest,
                                    onOpenViewOncePhoto = onOpenViewOncePhoto,
                                    onRespondTimeExtension = onRespondTimeExtension
                                )
                            }
                        }

                        if (cameraNotice != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = cameraNotice ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }

                        // Guided Tool Tray & Short Note Composer matching the attached mockup
                        RoomBottomToolTray(
                            noteInput = noteInput,
                            onNoteChange = {
                                if (it.length <= FieldLibrary.MAX_SHORT_NOTE_LENGTH) {
                                    noteInput = it
                                }
                            },
                            isBusy = isBusy,
                            canAskQuestion = !hasOpenMyQuestion,
                            canAskPhoto = !hasOpenPhotoRequest && !photoRequestCooldownActive,
                            canSendOneTimePhoto = canSendOneTimePhoto,
                            canAskMoreTime = canAskMoreTime,
                            currentStand = match.resolvedMyStand(),
                            onAskQuestion = { showQuestionSheet = true },
                            onAskPhoto = onAskForPhoto,
                            onSendOneTimePhoto = {
                                val hasCam = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasCam) {
                                    try {
                                        cameraLauncher.launch(null)
                                    } catch (_: Exception) {
                                        cameraNotice = "Live camera unavailable on this device."
                                    }
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            onAskMoreTime = onAskForMoreTime,
                            onOpenWhereIStand = { showWhereIStandSheet = true },
                            onSendNote = {
                                val trimmed = noteInput.trim()
                                if (trimmed.isNotEmpty()) {
                                    onSendShortNote(trimmed) {
                                        noteInput = ""
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showQuestionSheet) {
        QuestionPickerSheet(
            partnerName = match.displayName,
            prompts = questionPrompts,
            onDismiss = { showQuestionSheet = false },
            onSelectPrompt = { item ->
                showQuestionSheet = false
                onSendQuestion(item.code, item.promptText)
            }
        )
    }

    if (showWhereIStandSheet) {
        WhereIStandSheet(
            partnerName = match.displayName,
            currentStand = match.resolvedMyStand(),
            isBusy = isBusy,
            onDismiss = { showWhereIStandSheet = false },
            onSelectStand = { choice ->
                showWhereIStandSheet = false
                onUpdatePrivateStand(choice)
            }
        )
    }

    if (guardAlert != null) {
        RoomGuardAlertDialog(
            alert = guardAlert,
            onDismiss = onDismissGuardAlert,
            onReport = onReport
        )
    }

    if (openedPhotoPayload != null) {
        ViewOncePhotoDialog(
            payload = openedPhotoPayload,
            onClose = onDismissViewOncePhoto,
            onReport = onReport
        )
    }
}

@Composable
private fun RoomBottomToolTray(
    noteInput: String,
    onNoteChange: (String) -> Unit,
    isBusy: Boolean,
    canAskQuestion: Boolean,
    canAskPhoto: Boolean,
    canSendOneTimePhoto: Boolean,
    canAskMoreTime: Boolean,
    currentStand: PrivateStandChoice,
    onAskQuestion: () -> Unit,
    onAskPhoto: () -> Unit,
    onSendOneTimePhoto: () -> Unit,
    onAskMoreTime: () -> Unit,
    onOpenWhereIStand: () -> Unit,
    onSendNote: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .softAmbientShadow(
                elevation = 14.dp,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // 2x2 Guided Tool Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ToolTrayPillButton(
                    icon = Icons.Rounded.QuestionAnswer,
                    label = "Ask a question",
                    enabled = canAskQuestion && !isBusy,
                    onClick = onAskQuestion,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tool_ask_question")
                )
                ToolTrayPillButton(
                    icon = Icons.Rounded.PhotoCamera,
                    label = "Ask for a photo",
                    enabled = canAskPhoto && !isBusy,
                    onClick = onAskPhoto,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tool_ask_photo")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ToolTrayPillButton(
                    icon = Icons.Rounded.CameraAlt,
                    label = "Send one-time photo",
                    enabled = canSendOneTimePhoto && !isBusy,
                    onClick = onSendOneTimePhoto,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tool_send_one_time_photo")
                )
                ToolTrayPillButton(
                    icon = Icons.Rounded.HourglassBottom,
                    label = "Ask for more time",
                    enabled = canAskMoreTime && !isBusy,
                    onClick = onAskMoreTime,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tool_more_time")
                )
            }

            // Full-width Deep Plum "Where I stand" button
            Surface(
                shape = RoundedCornerShape(50.dp),
                color = BrandPlum,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .softAmbientShadow(elevation = 6.dp, shape = RoundedCornerShape(50.dp))
                    .clip(RoundedCornerShape(50.dp))
                    .clickable(enabled = !isBusy, onClick = onOpenWhereIStand)
                    .testTag("tool_where_i_stand")
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (currentStand == PrivateStandChoice.READY_TO_CONNECT) {
                            "Where I stand · Ready (waiting)"
                        } else {
                            "Where I stand"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }

            // Bottom Row: Write a short note (0 / 300) + Send button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = onNoteChange,
                    placeholder = { Text("Write a short note") },
                    trailingIcon = {
                        Text(
                            text = "${noteInput.length} / ${FieldLibrary.MAX_SHORT_NOTE_LENGTH}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 10.dp)
                        )
                    },
                    maxLines = 3,
                    shape = RoundedCornerShape(50.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        focusedBorderColor = BrandPlum.copy(alpha = 0.45f),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input")
                )

                Surface(
                    shape = CircleShape,
                    color = if (noteInput.isNotBlank() && !isBusy) {
                        BrandPlum
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = onSendNote,
                        enabled = noteInput.isNotBlank() && !isBusy,
                        modifier = Modifier.testTag("send_message_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send short note",
                            tint = if (noteInput.isNotBlank() && !isBusy) {
                                Color.White
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolTrayPillButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (enabled) {
            MaterialTheme.colorScheme.surfaceContainerLowest
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.48f)
        },
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) BrandPlum else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RoomClosedPane(tip: String, onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        SoftElevatedCard(shape = RoundedCornerShape(26.dp), shadowElevation = 16.dp) {
            Column(
                modifier = Modifier.padding(26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(60.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                Text(
                    text = "Introduction room closed kindly",
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = tip.ifBlank {
                        "All notes and photos have been permanently deleted. Wishing you clarity and peace ahead — meet only in public places and trust your instincts."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                FilledTonalButton(onClick = onBack, shape = RoundedCornerShape(14.dp)) {
                    Text("Return to matches")
                }
            }
        }
    }
}

@Composable
private fun MutualRevealPane(
    match: MatchRecord,
    revealVisible: Boolean,
    onAcknowledge: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            AnimatedVisibility(
                visible = revealVisible,
                enter = fadeIn(tween(750)) + scaleIn(tween(750), initialScale = 0.92f)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    MonogramAvatar(
                        name = match.displayName,
                        imageUrl = match.displayPortraitUrl(),
                        size = 172.dp,
                        modifier = Modifier.softAmbientShadow(elevation = 18.dp, shape = CircleShape)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Mutual match with ${match.displayName}",
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                    Text(
                        text = "Both profiles revealed together. Enter your ${match.roomTotalDays}-day guided Introduction Room to decide with clarity.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    SoftElevatedCard(
                        shape = RoundedCornerShape(22.dp),
                        shadowElevation = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Common ground you share",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = match.sharedGround,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    Button(
                        onClick = onAcknowledge,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .softAmbientShadow(elevation = 12.dp, shape = RoundedCornerShape(16.dp))
                            .testTag("start_chat_after_reveal_button")
                    ) {
                        Text("Enter ${match.roomTotalDays}-day introduction room")
                    }
                }
            }
        }
    }
}

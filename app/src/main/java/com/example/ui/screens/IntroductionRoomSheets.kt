package com.example.ui.screens

import android.app.Activity
import android.os.Build
import android.view.WindowManager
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.FieldLibrary
import com.example.data.PrivateStandChoice
import com.example.data.remote.QuestionPromptItem
import com.example.platform.AndroidImageCodec
import com.example.ui.OpenedPhotoPayload
import com.example.ui.RoomGuardAlert
import com.example.ui.components.softAmbientShadow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionPickerSheet(
    partnerName: String,
    prompts: List<QuestionPromptItem> = emptyList(),
    onDismiss: () -> Unit,
    onSelectPrompt: (QuestionPromptItem) -> Unit
) {
    val resolvedPrompts = remember(prompts) {
        if (prompts.isNotEmpty()) {
            prompts
        } else {
            FieldLibrary.roomQuestionPrompts.mapIndexed { idx, text ->
                QuestionPromptItem(code = "prompt_${idx + 1}", promptText = text)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.QuestionAnswer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = "Ask $partnerName a gentle question",
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            Text(
                text = "One open question at a time. Choose a values-based prompt from the curated library.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            resolvedPrompts.forEachIndexed { index, prompt ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier
                        .fillMaxWidth()
                        .softAmbientShadow(elevation = 4.dp, shape = RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectPrompt(prompt) }
                        .testTag("question_prompt_$index")
                ) {
                    Text(
                        text = prompt.promptText,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhereIStandSheet(
    partnerName: String,
    currentStand: PrivateStandChoice,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSelectStand: (PrivateStandChoice) -> Unit
) {
    var pendingChoice by remember(currentStand) { mutableStateOf(currentStand) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Where I stand",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Your choice is completely private. Nothing appears in the thread, and $partnerName never sees your choice unless both of you choose Ready to connect.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            PrivateStandChoice.entries.forEach { choice ->
                val selected = pendingChoice == choice
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.background
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { pendingChoice = choice }
                        .testTag("stand_option_${choice.name}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { pendingChoice = choice }
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = choice.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (choice == PrivateStandChoice.NOT_WORKING) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = choice.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = { onSelectStand(pendingChoice) },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (pendingChoice == PrivateStandChoice.NOT_WORKING) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("confirm_stand_button")
                ) {
                    Text(
                        when (pendingChoice) {
                            PrivateStandChoice.KEEP_TALKING -> "Keep talking"
                            PrivateStandChoice.NOT_WORKING -> "Close room kindly"
                            PrivateStandChoice.READY_TO_CONNECT -> "Lock Ready to connect"
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun ViewOncePhotoDialog(
    payload: OpenedPhotoPayload,
    onClose: () -> Unit,
    onReport: () -> Unit
) {
    val view = LocalView.current
    var unblurred by remember(payload.card.id) { mutableStateOf(!payload.card.flaggedExplicit) }
    val decodedImage = remember(payload.image) {
        payload.image?.let { AndroidImageCodec.decodeToImageBitmap(it.bytes) }
    }

    // Block screenshots wherever Android allows it (Section 9.4)
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF190322))
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Color(0xFFFF86C3),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${payload.senderName}'s one-time photo",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                    }
                    TextButton(onClick = onReport) {
                        Icon(
                            imageVector = Icons.Outlined.Flag,
                            contentDescription = "Report photo",
                            tint = Color(0xFFFF86C3),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Report", color = Color(0xFFFF86C3))
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF280636)),
                    contentAlignment = Alignment.Center
                ) {
                    val blurMod = if (!unblurred && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(26.dp)
                    } else {
                        Modifier
                    }

                    if (decodedImage != null) {
                        Image(
                            bitmap = decodedImage,
                            contentDescription = "One-time live photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(blurMod)
                        )
                    } else {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = Color(0xFFFF86C3),
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "One-time photo already opened or unavailable",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    if (decodedImage != null && !unblurred) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xCC280136),
                            modifier = Modifier.padding(20.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = Color(0xFFFF86C3)
                                )
                                Text(
                                    text = "Blurred automatically for safety",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(onClick = { unblurred = true }) {
                                        Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Reveal")
                                    }
                                    Button(
                                        onClick = onReport,
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Text("Report")
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.08f)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = Color(0xFFFF86C3),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Screenshots are blocked here, though a second phone pointing at a screen cannot be stopped. Once closed, this photo is gone forever.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }

                Button(
                    onClick = onClose,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("close_view_once_photo_button")
                ) {
                    Text("Done · Delete photo now")
                }
            }
        }
    }
}

@Composable
fun RoomGuardAlertDialog(
    alert: RoomGuardAlert,
    onDismiss: () -> Unit,
    onReport: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (alert.isMoneyFlag) Icons.Rounded.WarningAmber else Icons.Rounded.Shield,
                contentDescription = null,
                tint = if (alert.isMoneyFlag) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
            )
        },
        title = {
            Text(
                if (alert.isMoneyFlag) "Money request blocked" else "Guarding the room"
            )
        },
        text = { Text(alert.message) },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Edit note")
            }
        },
        dismissButton = {
            if (alert.isMoneyFlag) {
                TextButton(onClick = {
                    onDismiss()
                    onReport()
                }) {
                    Text("Report instead", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    )
}

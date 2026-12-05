package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ChatMessage
import com.example.data.MatchRecord
import com.example.data.RoomCardType
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.softAmbientShadow
import com.example.ui.theme.BrandMagenta
import com.example.ui.theme.BrandPlum
import com.example.ui.theme.PlayfairDisplayFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RoomThreadItem(
    msg: ChatMessage,
    match: MatchRecord,
    isBusy: Boolean,
    onRespondPhotoRequest: (String, String) -> Unit,
    onOpenViewOncePhoto: (ChatMessage) -> Unit,
    onRespondTimeExtension: (String, Boolean) -> Unit
) {
    when (msg.resolvedType()) {
        RoomCardType.SYSTEM_SHARED_GROUND,
        RoomCardType.SYSTEM_DAY_MARKER -> SystemGuidancePill(msg)

        RoomCardType.SHORT_NOTE -> ShortNoteBubble(
            msg = msg,
            partnerName = match.displayName,
            partnerAvatarUrl = match.displayPortraitUrl()
        )

        RoomCardType.QUESTION_CARD -> QuestionBubbleExchange(
            msg = msg,
            partnerName = match.displayName,
            partnerAvatarUrl = match.displayPortraitUrl()
        )

        RoomCardType.PHOTO_REQUEST_CARD -> PhotoRequestBubble(
            msg = msg,
            partnerName = match.displayName,
            partnerAvatarUrl = match.displayPortraitUrl(),
            isBusy = isBusy,
            onRespond = { choice -> onRespondPhotoRequest(msg.id, choice) }
        )

        RoomCardType.VIEW_ONCE_PHOTO_CARD -> ViewOncePhotoBubble(
            msg = msg,
            partnerName = match.displayName,
            partnerAvatarUrl = match.displayPortraitUrl(),
            isBusy = isBusy,
            onOpen = { onOpenViewOncePhoto(msg) }
        )

        RoomCardType.TIME_EXTENSION_CARD -> TimeExtensionBubble(
            msg = msg,
            partnerName = match.displayName,
            partnerAvatarUrl = match.displayPortraitUrl(),
            isBusy = isBusy,
            onRespond = { agree -> onRespondTimeExtension(msg.id, agree) }
        )
    }
}

@Composable
private fun SystemGuidancePill(msg: ChatMessage) {
    val isDayMarker = msg.resolvedType() == RoomCardType.SYSTEM_DAY_MARKER
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, BrandMagenta.copy(alpha = 0.14f)),
            modifier = Modifier
                .fillMaxWidth()
                .softAmbientShadow(elevation = 3.dp, shape = RoundedCornerShape(26.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = if (isDayMarker) Icons.Rounded.Schedule else Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = BrandMagenta,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(16.dp)
                )
                Text(
                    text = msg.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ShortNoteBubble(
    msg: ChatMessage,
    partnerName: String,
    partnerAvatarUrl: String
) {
    val isMe = msg.senderRole == "ME"
    val timeLabel = remember(msg.createdAtMillis) { formatBubbleTime(msg.createdAtMillis) }

    DirectionalBubbleRow(
        isMe = isMe,
        partnerName = partnerName,
        partnerAvatarUrl = partnerAvatarUrl
    ) {
        SpeechBubbleSurface(
            isMe = isMe,
            containerColor = if (isMe) BrandPlum else MaterialTheme.colorScheme.surfaceContainerLowest,
            border = null,
            modifier = Modifier.widthIn(min = 76.dp, max = 285.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = msg.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isMe) Color.White else MaterialTheme.colorScheme.onSurface
                )
                if (timeLabel.isNotBlank()) {
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isMe) {
                            Color.White.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        },
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuestionBubbleExchange(
    msg: ChatMessage,
    partnerName: String,
    partnerAvatarUrl: String
) {
    val isMe = msg.senderRole == "ME"
    val answered = msg.cardStatus == "ANSWERED" && msg.secondaryText.isNotBlank()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DirectionalBubbleRow(
            isMe = isMe,
            partnerName = partnerName,
            partnerAvatarUrl = partnerAvatarUrl
        ) {
            SpeechBubbleSurface(
                isMe = isMe,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = null,
                modifier = Modifier.widthIn(max = 300.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = BrandMagenta.copy(alpha = 0.10f)
                    ) {
                        Text(
                            text = if (isMe) "You asked a question" else "$partnerName asked a question",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = BrandMagenta,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = msg.body,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = PlayfairDisplayFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!answered) {
                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            Text(
                                text = if (isMe) "Waiting" else "Reply with a short note below",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        if (answered) {
            val replyIsMe = !isMe
            DirectionalBubbleRow(
                isMe = replyIsMe,
                partnerName = partnerName,
                partnerAvatarUrl = partnerAvatarUrl
            ) {
                SpeechBubbleSurface(
                    isMe = replyIsMe,
                    containerColor = if (replyIsMe) BrandPlum else MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = null,
                    modifier = Modifier.widthIn(min = 84.dp, max = 285.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = if (replyIsMe) "Your reply" else "$partnerName replied",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (replyIsMe) Color(0xFFFFB4DC) else BrandMagenta
                        )
                        Text(
                            text = msg.secondaryText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (replyIsMe) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoRequestBubble(
    msg: ChatMessage,
    partnerName: String,
    partnerAvatarUrl: String,
    isBusy: Boolean,
    onRespond: (String) -> Unit
) {
    val isMe = msg.senderRole == "ME"
    val waiting = msg.cardStatus == "WAITING"

    DirectionalBubbleRow(
        isMe = isMe,
        partnerName = partnerName,
        partnerAvatarUrl = partnerAvatarUrl
    ) {
        SpeechBubbleSurface(
            isMe = isMe,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = null,
            modifier = Modifier.widthIn(max = 312.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isMe) "You asked for a photo" else "$partnerName asked for a photo",
                    style = MaterialTheme.typography.labelMedium,
                    color = BrandMagenta
                )
                Text(
                    text = if (isMe) {
                        "Requested a live photo from $partnerName. It opens once, then it is gone."
                    } else {
                        "$partnerName would like to see a photo of you. It opens once, then it is gone."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (!isMe && waiting) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = { onRespond("ACCEPTED") },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPlum),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1.25f)
                                .height(40.dp)
                                .testTag("photo_req_yes_button")
                        ) {
                            Text(
                                text = "Yes, take one",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                        FilledTonalButton(
                            onClick = { onRespond("NOT_NOW") },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(50.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .height(40.dp)
                                .testTag("photo_req_not_now_button")
                        ) {
                            Text("Not now", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = { onRespond("NO_THANKS") },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(50.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(0.95f)
                                .height(40.dp)
                                .testTag("photo_req_no_thanks_button")
                        ) {
                            Text("No thanks", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                } else {
                    val statusLabel = when (msg.cardStatus) {
                        "ACCEPTED" -> "Accepted · Live camera unlocked"
                        "NOT_NOW" -> "Answered: Not now"
                        "NO_THANKS" -> "Answered: No thanks"
                        else -> "Waiting"
                    }
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewOncePhotoBubble(
    msg: ChatMessage,
    partnerName: String,
    partnerAvatarUrl: String,
    isBusy: Boolean,
    onOpen: () -> Unit
) {
    val isMe = msg.senderRole == "ME"
    val opened = msg.cardStatus == "OPENED"

    DirectionalBubbleRow(
        isMe = isMe,
        partnerName = partnerName,
        partnerAvatarUrl = partnerAvatarUrl
    ) {
        SpeechBubbleSurface(
            isMe = isMe,
            containerColor = if (isMe) BrandPlum else MaterialTheme.colorScheme.surfaceContainerLowest,
            border = null,
            modifier = Modifier.widthIn(max = 304.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isMe) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                opened -> Icons.Rounded.CheckCircle
                                isMe -> Icons.Rounded.CameraAlt
                                else -> Icons.Rounded.Lock
                            },
                            contentDescription = null,
                            tint = when {
                                isMe -> Color.White
                                opened -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> BrandMagenta
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isMe) "Your one-time live photo" else "$partnerName's one-time photo",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isMe) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            opened -> "Opened · Photo permanently deleted"
                            isMe -> "Waiting"
                            else -> "Opens once, then it is gone"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isMe) {
                            Color.White.copy(alpha = 0.78f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                if (!isMe && !opened) {
                    Button(
                        onClick = onOpen,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPlum),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("open_view_once_button")
                    ) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Open", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeExtensionBubble(
    msg: ChatMessage,
    partnerName: String,
    partnerAvatarUrl: String,
    isBusy: Boolean,
    onRespond: (Boolean) -> Unit
) {
    val isMe = msg.senderRole == "ME"
    val waiting = msg.cardStatus == "WAITING"

    DirectionalBubbleRow(
        isMe = isMe,
        partnerName = partnerName,
        partnerAvatarUrl = partnerAvatarUrl
    ) {
        SpeechBubbleSurface(
            isMe = isMe,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = null,
            modifier = Modifier.widthIn(max = 304.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HourglassBottom,
                        contentDescription = null,
                        tint = BrandMagenta,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isMe) "You asked for more time" else "$partnerName asked for more time",
                        style = MaterialTheme.typography.labelMedium,
                        color = BrandMagenta
                    )
                }
                Text(
                    text = "Proposes adding 3 days to this introduction room.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!isMe && waiting) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onRespond(true) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPlum),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Agree (+3d)")
                        }
                        FilledTonalButton(
                            onClick = { onRespond(false) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Not needed")
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Text(
                            text = when (msg.cardStatus) {
                                "AGREED" -> "Agreed · 3 days added"
                                "NOT_NEEDED" -> "Answered: Not needed"
                                else -> "Waiting"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectionalBubbleRow(
    isMe: Boolean,
    partnerName: String,
    partnerAvatarUrl: String,
    content: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (isMe) 44.dp else 0.dp,
                end = if (isMe) 0.dp else 32.dp
            ),
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!isMe) {
            MonogramAvatar(
                name = partnerName,
                imageUrl = partnerAvatarUrl,
                size = 26.dp
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        content()
    }
}

@Composable
private fun SpeechBubbleSurface(
    isMe: Boolean,
    containerColor: Color,
    border: BorderStroke?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val bubbleShape = RoundedCornerShape(
        topStart = 24.dp,
        topEnd = 24.dp,
        bottomStart = if (isMe) 24.dp else 5.dp,
        bottomEnd = if (isMe) 5.dp else 24.dp
    )

    Box(modifier = modifier) {
        // Curved speech-bubble tail anchored smoothly at the sender's bottom corner
        Canvas(
            modifier = Modifier
                .align(if (isMe) Alignment.BottomEnd else Alignment.BottomStart)
                .offset(x = if (isMe) 6.dp else (-6).dp, y = 0.dp)
                .size(width = 12.dp, height = 14.dp)
        ) {
            val w = size.width
            val h = size.height
            val tailPath = Path().apply {
                if (isMe) {
                    moveTo(0f, 0f)
                    lineTo(0f, h * 0.88f)
                    quadraticTo(w * 0.45f, h, w, h)
                    quadraticTo(w * 0.35f, h * 0.48f, 0f, 0f)
                } else {
                    moveTo(w, 0f)
                    lineTo(w, h * 0.88f)
                    quadraticTo(w * 0.55f, h, 0f, h)
                    quadraticTo(w * 0.65f, h * 0.48f, w, 0f)
                }
                close()
            }
            drawPath(path = tailPath, color = containerColor)
        }

        Surface(
            shape = bubbleShape,
            color = containerColor,
            border = border,
            modifier = Modifier.softAmbientShadow(
                elevation = if (isMe) 6.dp else 4.dp,
                shape = bubbleShape
            )
        ) {
            content()
        }
    }
}

private fun formatBubbleTime(createdAtMillis: Long): String {
    if (createdAtMillis <= 0L) return ""
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(createdAtMillis))
}

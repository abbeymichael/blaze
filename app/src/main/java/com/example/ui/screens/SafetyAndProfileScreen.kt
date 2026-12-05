package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.ReportCategory
import com.example.data.SafetyReport
import com.example.data.UserAccount
import com.example.data.remote.ReportCategoryItem
import com.example.notifications.NotificationPreferences
import com.example.ui.ReportTarget
import com.example.ui.components.MatchLockTopBar
import com.example.ui.components.SoftElevatedCard
import com.example.ui.components.matchLockCanvasBrush
import com.example.ui.components.matchLockTextFieldColors

@Composable
fun SafetyAndProfileScreen(
    account: UserAccount,
    reports: List<SafetyReport>,
    isBusy: Boolean,
    notificationPrefs: NotificationPreferences,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onUpdateNotificationPrefs: ((NotificationPreferences) -> NotificationPreferences) -> Unit,
    onSendSampleNotification: () -> Unit,
    onUpdateHiddenPhoto: (String) -> Unit,
    onLifetimeReset: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
    onRefreshFirebaseToken: () -> Unit = {},
    onContinueSetup: () -> Unit = {}
) {
    var showResetDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUpdateHiddenPhoto(uri.toString())
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(matchLockCanvasBrush())
    ) {
        MatchLockTopBar(
            title = "Sanctuary",
            subtitle = if (account.profileLocked) {
                "${account.cohortName.ifBlank { "MatchLock Member" }} · Verified 18+"
            } else {
                "Account & Safety · Setup in progress"
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 18.dp,
                    bottom = bottomPadding + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Profile Overview (or Readiness Summary before locking)
                item {
                    if (!account.profileLocked) {
                        val readiness = computeOnboardingReadiness(account)
                        SoftElevatedCard(
                            shape = RoundedCornerShape(26.dp),
                            shadowElevation = 14.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Matching Pool Readiness",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = "${readiness.completedSteps} of ${readiness.totalSteps} milestones complete. Finish your setup on the Batch tab to join your curated cohort.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = onContinueSetup,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("sanctuary_continue_setup_button")
                                ) {
                                    Text(readiness.primaryActionLabel)
                                }
                            }
                        }
                    } else {
                    SoftElevatedCard(
                        shape = RoundedCornerShape(26.dp),
                        shadowElevation = 14.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Lock,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = "${account.displayName}, ${account.age}",
                                            style = MaterialTheme.typography.titleLarge
                                        )
                                        Text(
                                            text = "${account.neighborhood} · ${account.phoneNumber}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = "Locked",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ProfileDetailTile(
                                        "Faith",
                                        account.faithPractice,
                                        Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    )
                                    ProfileDetailTile(
                                        "Body Type",
                                        account.bodyTypeText,
                                        Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    )
                                }
                                ProfileDetailTile(
                                    "Family & Children",
                                    "${account.childrenView} · ${account.familyInvolvement}",
                                    Modifier.fillMaxWidth()
                                )
                                ProfileDetailTile("5-Year Direction", account.fiveYearGoal, Modifier.fillMaxWidth())
                                ProfileDetailTile(
                                    "Lifestyle & Habits",
                                    "${account.lifestyleRhythm} · ${account.habits}",
                                    Modifier.fillMaxWidth()
                                )
                                ProfileDetailTile("Expectation", account.relationshipExpectation, Modifier.fillMaxWidth())
                            }

                            // Hidden Photo Row
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.background,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val photoModel = account.snipPreviewUrl.ifBlank { account.hiddenPhotoUri }
                                    if (photoModel.isNotBlank()) {
                                        AsyncImage(
                                            model = photoModel,
                                            contentDescription = "Your hidden reveal photo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                        )
                                    } else {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PhotoLibrary,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.secondary
                                                )
                                            }
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Hidden reveal photo", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = if (account.snipPreviewStatus.isNotBlank()) {
                                                "Snip preview ${account.snipPreviewStatus.lowercase()} · full photo unlocks on mutual match."
                                            } else {
                                                "Hidden from batches; unlocked only on mutual match."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            photoPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.testTag("update_hidden_photo_button")
                                    ) {
                                        Text(if (photoModel.isBlank()) "Add" else "Update")
                                    }
                                }
                            }
                        }
                    }
                    }
                }

                // Privacy-Preserving Notifications Card
                item {
                    SoftElevatedCard(
                        shape = RoundedCornerShape(24.dp),
                        shadowElevation = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (hasNotificationPermission) {
                                            Icons.Rounded.NotificationsActive
                                        } else {
                                            Icons.Rounded.NotificationsOff
                                        },
                                        contentDescription = null,
                                        tint = if (hasNotificationPermission) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        }
                                    )
                                    Text(
                                        text = "Notifications",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (hasNotificationPermission) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.errorContainer
                                    }
                                ) {
                                    Text(
                                        text = if (hasNotificationPermission) "Active" else "Off in Android",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hasNotificationPermission) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            Text(
                                text = "Lockscreen alerts never reveal hidden photos, who expressed interest before a match, or private room decisions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (!hasNotificationPermission) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = onRequestNotificationPermission,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("enable_notifications_button")
                                    ) {
                                        Text("Enable alerts")
                                    }
                                    OutlinedButton(
                                        onClick = onOpenNotificationSettings,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("notification_settings_button")
                                    ) {
                                        Text("Settings")
                                    }
                                }
                            }

                            NotificationToggleRow(
                                title = "Matches & handover",
                                subtitle = "Mutual matches, room openings, and when both are ready to connect.",
                                checked = notificationPrefs.matchesEnabled,
                                testTag = "notif_switch_matches",
                                onCheckedChange = { enabled ->
                                    onUpdateNotificationPrefs { it.copy(matchesEnabled = enabled) }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            NotificationToggleRow(
                                title = "Room notes & cards",
                                subtitle = "Short notes, questions, photo requests, and one-time photos.",
                                checked = notificationPrefs.roomActivityEnabled,
                                testTag = "notif_switch_room_activity",
                                onCheckedChange = { enabled ->
                                    onUpdateNotificationPrefs { it.copy(roomActivityEnabled = enabled) }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            NotificationToggleRow(
                                title = "Curated batch & interests",
                                subtitle = "New batch arrivals and private interest alerts without revealing names.",
                                checked = notificationPrefs.interestsAndBatchesEnabled,
                                testTag = "notif_switch_batches",
                                onCheckedChange = { enabled ->
                                    onUpdateNotificationPrefs { it.copy(interestsAndBatchesEnabled = enabled) }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            NotificationToggleRow(
                                title = "Room clock & Day 6 reminders",
                                subtitle = "Halfway check-ins, 2-days-left nudges, closures, and cooling-off alerts.",
                                checked = notificationPrefs.roomClockEnabled,
                                testTag = "notif_switch_clock",
                                onCheckedChange = { enabled ->
                                    onUpdateNotificationPrefs { it.copy(roomClockEnabled = enabled) }
                                }
                            )

                            FilledTonalButton(
                                onClick = onSendSampleNotification,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("send_sample_notification_button")
                            ) {
                                Text("Send sample notification")
                            }
                        }
                    }
                }

                // One Lifetime Reset Card (shown once profile is locked)
                if (account.profileLocked) {
                item {
                    SoftElevatedCard(
                        shape = RoundedCornerShape(24.dp),
                        shadowElevation = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "One lifetime reset",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Text(
                                text = if (account.lifetimeResetUsed) {
                                    "Your one lifetime reset has been used. Your profile stays locked to preserve trust across your cohort."
                                } else {
                                    "You have 1 lifetime reset available. Using it clears your current batch and lets you re-answer the onboarding questions once."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(
                                onClick = { showResetDialog = true },
                                enabled = !account.lifetimeResetUsed && !isBusy,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("lifetime_reset_button")
                            ) {
                                Text(
                                    if (account.lifetimeResetUsed) "Lifetime reset used" else "Use one-time lifetime reset"
                                )
                            }
                        }
                    }
                }
                }

                // Safety, Trust & Reports Log
                item {
                    SoftElevatedCard(
                        shape = RoundedCornerShape(24.dp),
                        shadowElevation = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Text("Safety & Trust Guarantee", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "• Reporting takes at most 3 taps from any profile, match, or chat.\n• Threats, hate speech, or underage concerns trigger automatic suspension.\n• Safety features and reporting are always free.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (reports.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Your safety reports", style = MaterialTheme.typography.titleSmall)
                                reports.take(3).forEach { report ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.background
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${report.targetDisplayName} · ${report.category.lowercase().replace('_', ' ')}",
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = if (report.zeroToleranceTriggered) "Auto-suspended" else "In review",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }



                // Sign Out & Account Deletion
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Sign out")
                        }

                        TextButton(
                            onClick = { showDeleteAccountDialog = true },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("delete_account_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteForever,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = "Delete my account permanently",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            icon = { Icon(Icons.Rounded.VerifiedUser, contentDescription = null) },
            title = { Text("Use your one lifetime reset?") },
            text = {
                Text("This clears your current curated batch and unlocks the onboarding wizard once. After you re-lock, your profile can never be reset again.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        onLifetimeReset()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Reset my profile once")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            icon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null) },
            title = { Text("Delete your account permanently?") },
            text = {
                Text("Any open introduction rooms will close kindly as a no, and all messages, photos, and personal profile data will be permanently deleted.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) {
                    Text("Delete account")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) {
                    Text("Keep account")
                }
            }
        )
    }
}

@Composable
private fun NotificationToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun ProfileDetailTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportModalSheet(
    target: ReportTarget,
    categories: List<ReportCategoryItem> = emptyList(),
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (categoryCode: String, categoryLabel: String, zeroTolerance: Boolean, details: String) -> Unit
) {
    val resolvedCategories = remember(categories) {
        if (categories.isNotEmpty()) {
            categories
        } else {
            ReportCategory.entries.map {
                ReportCategoryItem(
                    code = it.name,
                    label = it.title,
                    subtitle = it.subtitle,
                    zeroTolerance = it.zeroTolerance
                )
            }
        }
    }
    val defaultCode = remember(resolvedCategories) {
        resolvedCategories.firstOrNull { it.code == "HARASSMENT" }?.code
            ?: resolvedCategories.first().code
    }
    var selectedCode by remember(defaultCode) { mutableStateOf(defaultCode) }
    var details by remember { mutableStateOf("") }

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
                text = "Report ${target.targetDisplayName}",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "Your identity is never shared with the reported user. Severe categories trigger automatic suspension.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                resolvedCategories.forEach { category ->
                    val selected = selectedCode == category.code
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.background
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { selectedCode = category.code }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { selectedCode = category.code }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = category.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (category.zeroTolerance) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                )
                                if (category.subtitle.isNotBlank()) {
                                    Text(
                                        text = category.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = details,
                onValueChange = { if (it.length <= 400) details = it },
                label = { Text("Optional context") },
                maxLines = 3,
                shape = RoundedCornerShape(16.dp),
                colors = matchLockTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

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
                    onClick = {
                        val chosen = resolvedCategories.firstOrNull { it.code == selectedCode }
                            ?: resolvedCategories.first()
                        onSubmit(chosen.code, chosen.label, chosen.zeroTolerance, details)
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("submit_report_button")
                ) {
                    Text("Submit report")
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.SelfieStatus
import com.example.data.UserAccount
import com.example.ui.components.MatchLockTopBar
import com.example.ui.components.SoftElevatedCard
import com.example.ui.components.matchLockCanvasBrush
import com.example.ui.components.softAmbientShadow
import com.example.ui.theme.BrandBerry
import com.example.ui.theme.BrandMagenta
import com.example.ui.theme.BrandPlum
import com.example.ui.theme.BrandPlumDeep

data class OnboardingReadinessSummary(
    val phoneDone: Boolean,
    val selfieDone: Boolean,
    val selfiePendingReview: Boolean,
    val selfieRejected: Boolean,
    val profileDone: Boolean,
    val completedSteps: Int,
    val totalSteps: Int,
    val progressFraction: Float,
    val primaryActionLabel: String
)

fun computeOnboardingReadiness(account: UserAccount): OnboardingReadinessSummary {
    val phoneDone = account.phoneVerified && account.ageConfirmed
    val selfieStatus = account.resolvedSelfieStatus()
    val selfieDone = selfieStatus == SelfieStatus.APPROVED
    val selfiePending = selfieStatus == SelfieStatus.PENDING_REVIEW
    val selfieRejected = selfieStatus == SelfieStatus.REJECTED
    val profileDone = account.profileLocked

    val completed = listOf(phoneDone, selfieDone, profileDone).count { it }
    val wizardProgress = if (selfieDone && !profileDone) {
        (account.wizardStep.coerceIn(0L, 7L) / 7f) * 0.30f
    } else {
        0f
    }
    val progress = ((completed / 3f) + wizardProgress).coerceIn(0.08f, 1f)

    val ctaLabel = when {
        !phoneDone -> "Start Step 1: Verify Phone & 18+"
        selfiePending -> "Check selfie review status"
        selfieRejected -> "Retake live verification selfie"
        !selfieDone -> "Start Step 2: Live Selfie Check"
        account.wizardStep > 0L -> "Continue profile (${account.wizardStep}/7)"
        else -> "Complete profile & join pool"
    }

    return OnboardingReadinessSummary(
        phoneDone = phoneDone,
        selfieDone = selfieDone,
        selfiePendingReview = selfiePending,
        selfieRejected = selfieRejected,
        profileDone = profileDone,
        completedSteps = completed,
        totalSteps = 3,
        progressFraction = progress,
        primaryActionLabel = ctaLabel
    )
}

@Composable
fun OnboardingHubScreen(
    account: UserAccount,
    isBusy: Boolean,
    onStartPhoneStep: () -> Unit,
    onStartSelfieStep: () -> Unit,
    onRefreshSelfieStatus: () -> Unit,
    onStartProfileWizard: () -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp
) {
    val summary = computeOnboardingReadiness(account)
    val animatedProgress by animateFloatAsState(
        targetValue = summary.progressFraction,
        animationSpec = tween(420),
        label = "hubProgress"
    )
    val firstName = account.displayName.trim().substringBefore(" ").ifBlank { "there" }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(matchLockCanvasBrush())
    ) {
        MatchLockTopBar(
            title = "MatchLock",
            badgeText = "${summary.completedSteps}/3 Ready",
            subtitle = "Complete your profile to enter the matching pool"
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
                    bottom = bottomPadding + 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Hero Readiness Card
                item {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = BrandPlum,
                        modifier = Modifier
                            .fillMaxWidth()
                            .softAmbientShadow(elevation = 16.dp, shape = RoundedCornerShape(28.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(BrandPlumDeep, BrandPlum, BrandBerry)
                                    )
                                )
                                .padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = BrandMagenta
                                ) {
                                    Text(
                                        text = "Matching Pool Checklist",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = "${(animatedProgress * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color(0xFFFFB5D8)
                                )
                            }

                            Text(
                                text = "Akwaaba, $firstName",
                                style = MaterialTheme.typography.headlineLarge,
                                color = Color.White
                            )

                            Text(
                                text = when {
                                    !summary.phoneDone ->
                                        "You're in! Take 3 calm steps so everyone in your Ghana cohort is verified and values-matched."
                                    summary.selfiePendingReview ->
                                        "Your live selfie is in quick review. Once approved, complete your values profile to unlock batches."
                                    !summary.selfieDone ->
                                        "Mobile verified. Next, complete a 5-second front-camera selfie check so matches know you're real."
                                    else ->
                                        "Identity verified! Answer 7 thoughtful prompts and add a hidden photo to enter the matching pool."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.88f)
                            )

                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = BrandMagenta,
                                trackColor = Color.White.copy(alpha = 0.22f),
                                strokeCap = StrokeCap.Round
                            )

                            Button(
                                onClick = {
                                    when {
                                        !summary.phoneDone -> onStartPhoneStep()
                                        summary.selfiePendingReview -> onRefreshSelfieStatus()
                                        !summary.selfieDone -> onStartSelfieStep()
                                        else -> onStartProfileWizard()
                                    }
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = BrandPlumDeep
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("hub_primary_cta")
                            ) {
                                Text(
                                    text = summary.primaryActionLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Step-by-step Milestones
                item {
                    Text(
                        text = "Your 3 steps into the pool",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ReadinessMilestoneCard(
                            stepNumber = "1",
                            title = "Phone & 18+ Verification",
                            subtitle = if (summary.phoneDone) {
                                "Verified · ${account.phoneNumber}"
                            } else {
                                "Tie your account to one Ghanaian mobile number"
                            },
                            icon = Icons.Rounded.PhoneAndroid,
                            isDone = summary.phoneDone,
                            isActive = !summary.phoneDone,
                            statusLabel = if (summary.phoneDone) "Done" else "Up next",
                            onClick = { if (!summary.phoneDone) onStartPhoneStep() },
                            modifier = Modifier.testTag("hub_step_phone")
                        )

                        ReadinessMilestoneCard(
                            stepNumber = "2",
                            title = "Live Front-Camera Selfie",
                            subtitle = when {
                                summary.selfieDone -> "Approved · Verified real adult"
                                summary.selfiePendingReview -> "Received and awaiting quick verification review"
                                summary.selfieRejected -> account.selfieRejectionReason.ifBlank {
                                    "Lighting was dim — tap to take a fresh live selfie"
                                }
                                summary.phoneDone -> "On-device check ensures one live face with open eyes"
                                else -> "Unlocks right after phone verification"
                            },
                            icon = if (summary.selfiePendingReview) Icons.Rounded.HourglassTop else Icons.Rounded.Face,
                            isDone = summary.selfieDone,
                            isActive = summary.phoneDone && !summary.selfieDone,
                            statusLabel = when {
                                summary.selfieDone -> "Approved"
                                summary.selfiePendingReview -> "Pending"
                                summary.selfieRejected -> "Retake"
                                summary.phoneDone -> "Ready"
                                else -> "Locked"
                            },
                            onClick = {
                                when {
                                    summary.selfieDone -> Unit
                                    !summary.phoneDone -> onStartPhoneStep()
                                    else -> onStartSelfieStep()
                                }
                            },
                            extraAction = if (summary.selfiePendingReview) {
                                {
                                    FilledTonalButton(
                                        onClick = onRefreshSelfieStatus,
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("hub_refresh_selfie_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text("Check review status")
                                    }
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.testTag("hub_step_selfie")
                        )

                        ReadinessMilestoneCard(
                            stepNumber = "3",
                            title = "Values Profile & Hidden Photo",
                            subtitle = when {
                                !summary.selfieDone -> "Unlocks once your selfie is verified"
                                account.wizardStep > 0L ->
                                    "Draft saved · Question ${(account.wizardStep + 1).coerceAtMost(7)} of 7"
                                else ->
                                    "Pick your Ghana region & district, share your values, and lock in"
                            },
                            icon = Icons.Rounded.EditNote,
                            isDone = summary.profileDone,
                            isActive = summary.phoneDone && summary.selfieDone && !summary.profileDone,
                            statusLabel = when {
                                summary.profileDone -> "Locked"
                                summary.selfieDone -> if (account.wizardStep > 0L) "In progress" else "Ready"
                                else -> "Locked"
                            },
                            onClick = {
                                when {
                                    !summary.phoneDone -> onStartPhoneStep()
                                    !summary.selfieDone -> onStartSelfieStep()
                                    else -> onStartProfileWizard()
                                }
                            },
                            modifier = Modifier.testTag("hub_step_wizard")
                        )
                    }
                }

                // Preview of what awaits inside the Matching Pool
                item {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "What awaits in the matching pool",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PoolPreviewCard(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "Curated Finite Batches",
                            body = "No endless swiping. Receive thoughtful introductions matched to your faith, region, and 5-year direction."
                        )
                        PoolPreviewCard(
                            icon = Icons.Rounded.Visibility,
                            title = "Snip Previews -> Mutual Reveal",
                            body = "Your portrait stays softened before a mutual match — shared values speak first."
                        )
                        PoolPreviewCard(
                            icon = Icons.Rounded.Favorite,
                            title = "Guided 7-Day Introduction Rooms",
                            body = "When both say yes, open a calm private room with prompt cards and safe contact handover."
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessMilestoneCard(
    stepNumber: String,
    title: String,
    subtitle: String,
    icon: ImageVector,
    isDone: Boolean,
    isActive: Boolean,
    statusLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    extraAction: (@Composable () -> Unit)? = null
) {
    val shape = RoundedCornerShape(22.dp)
    val container = when {
        isActive -> MaterialTheme.colorScheme.surfaceContainerLowest
        isDone -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        shape = shape,
        color = container,
        modifier = modifier
            .fillMaxWidth()
            .softAmbientShadow(elevation = if (isActive) 12.dp else 5.dp, shape = shape)
            .clip(shape)
            .clickable(enabled = !isDone, onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = when {
                        isDone -> MaterialTheme.colorScheme.secondary
                        isActive -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                isDone -> Icons.Rounded.CheckCircle
                                !isActive -> Icons.Rounded.Lock
                                else -> icon
                            },
                            contentDescription = null,
                            tint = when {
                                isDone -> Color.White
                                isActive -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$stepNumber · $title",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        isDone -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                        isActive -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = when {
                            isDone -> MaterialTheme.colorScheme.secondary
                            isActive -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            if (extraAction != null) {
                extraAction()
            }
        }
    }
}

@Composable
private fun PoolPreviewCard(
    icon: ImageVector,
    title: String,
    body: String
) {
    SoftElevatedCard(
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

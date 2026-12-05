package com.example.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.BatchDecision
import com.example.data.BatchProfile
import com.example.data.FieldLibrary
import com.example.data.ReportSurface
import com.example.data.UserAccount
import com.example.ui.ReportTarget
import com.example.ui.components.MatchLockTopBar
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.SoftElevatedCard
import com.example.ui.components.TopBarIconAction
import com.example.ui.components.matchLockCanvasBrush
import com.example.ui.components.softAmbientShadow
import kotlinx.coroutines.launch

@Composable
fun BatchScreen(
    account: UserAccount,
    batchProfiles: List<BatchProfile>,
    isBusy: Boolean,
    onExpressInterest: (BatchProfile) -> Unit,
    onPassCandidate: (BatchProfile) -> Unit,
    onReportCandidate: (ReportTarget) -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
    onRefreshBatch: () -> Unit = {}
) {
    val pending = batchProfiles.filter { it.resolvedDecision() == BatchDecision.PENDING }
    val interestedCount = batchProfiles.count { it.resolvedDecision() == BatchDecision.INTERESTED }
    val totalBatchCount = batchProfiles.size
    val cohortLabel = account.cohortName.ifBlank { "Curated cohort" }

    var snipPreviewCandidate by remember { mutableStateOf<BatchProfile?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(matchLockCanvasBrush())
    ) {
        MatchLockTopBar(
            title = "Curated Batch",
            badgeText = "Snip & Values",
            subtitle = if (pending.isNotEmpty()) {
                "${pending.size} of $totalBatchCount remaining · $cohortLabel"
            } else {
                "$cohortLabel · Batch complete"
            },
            actions = {
                TopBarIconAction(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "Refresh curated batch",
                    onClick = onRefreshBatch,
                    modifier = Modifier.testTag("top_refresh_batch_button")
                )
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (pending.isEmpty()) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = 18.dp,
                            bottom = bottomPadding + 24.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    BatchStatusStrip(
                        remainingCount = 0,
                        totalCount = totalBatchCount,
                        interestedCount = interestedCount,
                        maxInterests = FieldLibrary.MAX_ACTIVE_INTERESTS
                    )
                    FiniteBatchCompleteCard(
                        waitlisted = account.cohortWaitlisted,
                        interestedCount = interestedCount,
                        cohortName = cohortLabel,
                        isBusy = isBusy,
                        onRefreshBatch = onRefreshBatch
                    )
                }
            } else {
                val pagerState = rememberPagerState(pageCount = { pending.size })
                val scope = rememberCoroutineScope()

                LaunchedEffect(pending.size) {
                    if (pagerState.currentPage >= pending.size) {
                        pagerState.scrollToPage((pending.size - 1).coerceAtLeast(0))
                    }
                }

                Column(
                    modifier = Modifier
                        .widthIn(max = 620.dp)
                        .fillMaxSize()
                ) {
                    // Top Pager Bar: Position, Dots, Prev/Next Arrows, & Interest Quota
                    PagerControlHeader(
                        currentPage = pagerState.currentPage,
                        totalPages = pending.size,
                        interestedCount = interestedCount,
                        maxInterests = FieldLibrary.MAX_ACTIVE_INTERESTS,
                        onPrev = {
                            if (pagerState.currentPage > 0) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                            }
                        },
                        onNext = {
                            if (pagerState.currentPage < pending.size - 1) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                            }
                        }
                    )

                    // 1 Rated Profile Per Page with Horizontal Scroll
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        pageSpacing = 14.dp,
                        key = { index -> pending[index].id },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) { pageIndex ->
                        val candidate = pending[pageIndex]
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(top = 4.dp, bottom = bottomPadding + 24.dp)
                        ) {
                            BatchSingleProfilePage(
                                account = account,
                                candidate = candidate,
                                indexLabel = "${pageIndex + 1} of ${pending.size}",
                                isBusy = isBusy,
                                interestCapReached = interestedCount >= FieldLibrary.MAX_ACTIVE_INTERESTS,
                                onOpenSnipPic = { snipPreviewCandidate = candidate },
                                onExpressInterest = { onExpressInterest(candidate) },
                                onPass = { onPassCandidate(candidate) },
                                onReport = {
                                    onReportCandidate(
                                        ReportTarget(
                                            targetCode = candidate.candidateCode,
                                            targetDisplayName = candidate.displayName,
                                            surface = ReportSurface.BATCH_PROFILE,
                                            batchCandidateId = candidate.id
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    val previewTarget = snipPreviewCandidate
    if (previewTarget != null) {
        SnipPicPreviewDialog(
            candidate = previewTarget,
            isBusy = isBusy,
            interestCapReached = interestedCount >= FieldLibrary.MAX_ACTIVE_INTERESTS,
            onDismiss = { snipPreviewCandidate = null },
            onExpressInterest = {
                snipPreviewCandidate = null
                onExpressInterest(previewTarget)
            }
        )
    }
}

@Composable
private fun PagerControlHeader(
    currentPage: Int,
    totalPages: Int,
    interestedCount: Int,
    maxInterests: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    SoftElevatedCard(
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onPrev,
                    enabled = currentPage > 0,
                    modifier = Modifier.size(48.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (currentPage > 0) {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Previous profile",
                                tint = if (currentPage > 0) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(totalPages) { idx ->
                        val active = idx == currentPage
                        Box(
                            modifier = Modifier
                                .height(7.dp)
                                .width(if (active) 18.dp else 7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    }
                                )
                        )
                    }
                }

                IconButton(
                    onClick = onNext,
                    enabled = currentPage < totalPages - 1,
                    modifier = Modifier.size(48.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (currentPage < totalPages - 1) {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Next profile",
                                tint = if (currentPage < totalPages - 1) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                }
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Interests",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                repeat(maxInterests) { idx ->
                    val filled = idx < interestedCount
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(
                                if (filled) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                }
                            )
                    )
                }
                Text(
                    text = "$interestedCount/$maxInterests",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun BatchStatusStrip(
    remainingCount: Int,
    totalCount: Int,
    interestedCount: Int,
    maxInterests: Int
) {
    SoftElevatedCard(
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (remainingCount > 0) "Considered pacing" else "Weekly room rested",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (remainingCount > 0) {
                        "$remainingCount of $totalCount profiles left to read"
                    } else {
                        "Next curated batch arrives Wednesday at 7:00 AM"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "$interestedCount/$maxInterests",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun BatchSingleProfilePage(
    account: UserAccount,
    candidate: BatchProfile,
    indexLabel: String,
    isBusy: Boolean,
    interestCapReached: Boolean,
    onOpenSnipPic: () -> Unit,
    onExpressInterest: () -> Unit,
    onPass: () -> Unit,
    onReport: () -> Unit
) {
    var selectedSection by rememberSaveable(candidate.id) { mutableIntStateOf(0) } // 0=Values, 1=Direction, 2=Lifestyle & Snip

    SoftElevatedCard(
        shape = RoundedCornerShape(26.dp),
        shadowElevation = 16.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("batch_card_${candidate.candidateCode}")
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Hero Header: Snip Pic Thumbnail + Identity + Fit Score + Report
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SnipPicThumbnail(
                    snipPreviewUrl = candidate.snipPreviewUrl,
                    displayName = candidate.displayName,
                    onClick = onOpenSnipPic,
                    modifier = Modifier.testTag("snip_pic_thumb_${candidate.candidateCode}")
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "${candidate.displayName}, ${candidate.age}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = "Selfie and phone verified",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "${candidate.neighborhood} · $indexLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "${candidate.compatibilityScore}% fit",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onOpenSnipPic)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Visibility,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Snip pic",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onReport,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("report_batch_${candidate.candidateCode}")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Flag,
                                contentDescription = "Report ${candidate.displayName}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // 2. Editorial Fit Reason Callout
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.background
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .fillMaxHeight()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.secondary
                                    )
                                )
                            )
                    )
                    Text(
                        text = candidate.fitReason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
            }

            // 3. Interactive Profile Explorer Tabs (Organized Layers — Not Dumped All At Once)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ProfileSectionPill(
                        label = "Values",
                        selected = selectedSection == 0,
                        onClick = { selectedSection = 0 },
                        modifier = Modifier.weight(1f)
                    )
                    ProfileSectionPill(
                        label = "Direction",
                        selected = selectedSection == 1,
                        onClick = { selectedSection = 1 },
                        modifier = Modifier.weight(1f)
                    )
                    ProfileSectionPill(
                        label = "Lifestyle & Snip",
                        selected = selectedSection == 2,
                        onClick = { selectedSection = 2 },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            AnimatedContent(
                targetState = selectedSection,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "profileSectionContent"
            ) { section ->
                when (section) {
                    0 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AttributeMiniTile(
                                    label = "Faith & Practice",
                                    value = candidate.faithPractice,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                                AttributeMiniTile(
                                    label = "Children",
                                    value = candidate.childrenView,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                            AttributeMiniTile(
                                label = "Family Involvement",
                                value = candidate.familyInvolvement,
                                modifier = Modifier.fillMaxWidth()
                            )
                            CompatibilityBreakdownTile(
                                account = account,
                                candidate = candidate
                            )
                        }
                    }

                    1 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            AttributeMiniTile(
                                label = "5-Year Direction",
                                value = candidate.fiveYearGoal,
                                modifier = Modifier.fillMaxWidth()
                            )
                            AttributeMiniTile(
                                label = "Relationship Pace",
                                value = candidate.relationshipExpectation,
                                modifier = Modifier.fillMaxWidth()
                            )
                            AttributeMiniTile(
                                label = "Shared Ground Prompt",
                                value = candidate.sharedGround,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AttributeMiniTile(
                                    label = "Day-to-Day Habits",
                                    value = candidate.habits,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                                AttributeMiniTile(
                                    label = "Body Type (text)",
                                    value = candidate.bodyTypeText,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                            AttributeMiniTile(
                                label = "Weekend Rhythm",
                                value = candidate.lifestyleRhythm,
                                modifier = Modifier.fillMaxWidth()
                            )

                            // Snip Pic Interactive Card
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(onClick = onOpenSnipPic)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SnipPicThumbnail(
                                        snipPreviewUrl = candidate.snipPreviewUrl,
                                        displayName = candidate.displayName,
                                        size = 54.dp,
                                        onClick = onOpenSnipPic
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Peek ${candidate.displayName}'s snip pic",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "A softened snip preview before deciding. Full portrait unlocks on mutual match.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoCamera,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Decision Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onPass,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(0.95f)
                        .height(50.dp)
                        .testTag("pass_button_${candidate.candidateCode}")
                ) {
                    Text("Pass calmly")
                }

                Button(
                    onClick = onExpressInterest,
                    enabled = !isBusy && !interestCapReached,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1.35f)
                        .height(50.dp)
                        .softAmbientShadow(elevation = 10.dp, shape = RoundedCornerShape(16.dp))
                        .testTag("interest_button_${candidate.candidateCode}"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (interestCapReached) "Limit reached" else "Express interest")
                }
            }
        }
    }
}

@Composable
private fun SnipPicThumbnail(
    snipPreviewUrl: String = "",
    displayName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 74.dp
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier
            .size(size)
            .softAmbientShadow(elevation = 8.dp, shape = RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            MonogramAvatar(
                name = displayName,
                imageUrl = "",
                size = size,
                shape = RoundedCornerShape(20.dp)
            )
            if (snipPreviewUrl.isNotBlank()) {
                AsyncImage(
                    model = snipPreviewUrl,
                    contentDescription = "Snip photo preview of $displayName",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .let {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                it.blur(2.dp)
                            } else {
                                it
                            }
                        }
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            )
                        )
                    )
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
                modifier = Modifier
                    .padding(5.dp)
                    .size(22.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SnipPicPreviewDialog(
    candidate: BatchProfile,
    isBusy: Boolean,
    interestCapReached: Boolean,
    onDismiss: () -> Unit,
    onExpressInterest: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        title = {
            Text(
                text = "${candidate.displayName}'s Snip Pic",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                        .softAmbientShadow(elevation = 12.dp, shape = RoundedCornerShape(22.dp))
                ) {
                    Box(contentAlignment = Alignment.BottomCenter) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            MonogramAvatar(
                                name = candidate.displayName,
                                imageUrl = "",
                                size = 96.dp
                            )
                        }
                        if (candidate.snipPreviewUrl.isNotBlank()) {
                            AsyncImage(
                                model = candidate.snipPreviewUrl,
                                contentDescription = "Snip preview for ${candidate.displayName}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.82f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Snip preview · ${candidate.neighborhood.ifBlank { "Ghana" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 12.dp)
                            )
                        }
                    }
                }
                Text(
                    text = if (candidate.snipPreviewUrl.isNotBlank()) {
                        "A glimpse before deciding. Full uncropped reveal & chat unlock together when mutual interest is shared."
                    } else {
                        "Snip photo preview is not available yet. Full portrait unlocks when mutual interest is shared."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onExpressInterest,
                enabled = !isBusy && !interestCapReached,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (interestCapReached) "Interest limit reached" else "Express interest")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Back to profile")
            }
        }
    )
}

@Composable
private fun ProfileSectionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surfaceContainerLowest else Color.Transparent,
        animationSpec = tween(180),
        label = "profilePillBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(180),
        label = "profilePillFg"
    )
    val shape = RoundedCornerShape(11.dp)

    Surface(
        shape = shape,
        color = bg,
        modifier = modifier
            .let { if (selected) it.softAmbientShadow(elevation = 4.dp, shape = shape) else it }
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CompatibilityBreakdownTile(
    account: UserAccount,
    candidate: BatchProfile
) {
    val faithAlign = if (account.faithPractice == candidate.faithPractice) 1.0f
    else if (account.faithPractice.substringBefore("—") == candidate.faithPractice.substringBefore("—")) 0.8f else 0.45f
    val familyAlign = if (account.childrenView == candidate.childrenView) 1.0f else 0.72f
    val paceAlign = if (account.relationshipExpectation == candidate.relationshipExpectation) 1.0f else 0.62f

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Compatibility signals",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            SignalBarRow("Faith alignment", faithAlign)
            SignalBarRow("Family outlook", familyAlign)
            SignalBarRow("Courtship pace", paceAlign)
        }
    }
}

@Composable
private fun SignalBarRow(label: String, progress: Float) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = "${(progress * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = MaterialTheme.colorScheme.secondary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerLowest
        )
    }
}

@Composable
private fun AttributeMiniTile(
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
            verticalArrangement = Arrangement.spacedBy(3.dp)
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

@Composable
private fun FiniteBatchCompleteCard(
    waitlisted: Boolean,
    interestedCount: Int,
    cohortName: String,
    isBusy: Boolean = false,
    onRefreshBatch: () -> Unit = {}
) {
    SoftElevatedCard(
        shape = RoundedCornerShape(26.dp),
        shadowElevation = 14.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("batch_complete_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .size(68.dp)
                    .softAmbientShadow(elevation = 8.dp, shape = CircleShape)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircleOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Text(
                text = if (waitlisted) {
                    "Your $cohortName cohort is balancing."
                } else {
                    "You've seen everyone for now."
                },
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )

            Text(
                text = if (waitlisted) {
                    "To keep compatibility scores meaningful and gender balance fair, we wait until enough aligned members are verified in your area before releasing your first batch."
                } else {
                    "You expressed private interest in $interestedCount ${if (interestedCount == 1) "person" else "people"}. Nobody is notified unless it's mutual. Put the phone down — your next batch arrives Wednesday at 7:00 AM."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            FilledTonalButton(
                onClick = onRefreshBatch,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("refresh_batch_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Refresh curated batch")
            }
        }
    }
}

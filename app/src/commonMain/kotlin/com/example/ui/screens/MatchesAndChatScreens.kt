package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import blaze.app.generated.resources.Res
import blaze.app.generated.resources.logo_brand
import com.example.data.FieldLibrary
import com.example.data.MatchRecord
import com.example.data.MatchStatus
import com.example.data.ReportSurface
import com.example.data.RoomClockHelper
import com.example.ui.ReportTarget
import com.example.ui.components.MatchLockTopBar
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.SoftElevatedCard
import com.example.ui.components.TopBarIconAction
import com.example.ui.components.matchLockCanvasBrush
import com.example.ui.components.softAmbientShadow

@Composable
fun MatchesListScreen(
    matches: List<MatchRecord>,
    isBusy: Boolean = false,
    onOpenMatch: (MatchRecord) -> Unit,
    onReportMatch: (ReportTarget) -> Unit,
    onRefreshRooms: () -> Unit = {},
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
    isProfileLocked: Boolean = true,
    onGoToSetup: () -> Unit = {}
) {
    val activeMatches = matches.filter { it.resolvedStatus() != MatchStatus.CLOSED }
    val closedMatches = matches.filter { it.resolvedStatus() == MatchStatus.CLOSED }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(matchLockCanvasBrush())
    ) {
        MatchLockTopBar(
            title = "Rooms",
            subtitle = "${activeMatches.size} of ${FieldLibrary.MAX_ACTIVE_MATCHES} introduction rooms active",
            actions = {
                TopBarIconAction(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "Refresh introduction rooms",
                    onClick = { if (!isBusy) onRefreshRooms() },
                    modifier = Modifier.testTag("refresh_rooms_button")
                )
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
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (activeMatches.isEmpty() && closedMatches.isEmpty()) {
                    item {
                        SoftElevatedCard(
                            shape = RoundedCornerShape(26.dp),
                            shadowElevation = 14.dp,
                            modifier = Modifier.fillMaxWidth()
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
                                    color = MaterialTheme.colorScheme.background,
                                    modifier = Modifier
                                        .size(86.dp)
                                        .softAmbientShadow(elevation = 10.dp, shape = CircleShape)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(14.dp)) {
                                        Image(
                                            painter = painterResource(Res.drawable.logo_brand),
                                            contentDescription = "MatchLock emblem",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Text(
                                    text = if (isProfileLocked) {
                                        "No introduction rooms yet."
                                    } else {
                                        "Your introduction rooms unlock soon."
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (isProfileLocked) {
                                        "When both you and someone in your curated batch express interest, photos and a 10-day guided room open here at the same moment."
                                    } else {
                                        "Complete your verification and values profile to enter the matching pool and meet mutual matches."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                if (!isProfileLocked) {
                                    Button(
                                        onClick = onGoToSetup,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("rooms_go_to_setup_button")
                                    ) {
                                        Text("Go to profile setup")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(activeMatches, key = { it.id }) { match ->
                        MatchSummaryCard(
                            match = match,
                            onOpen = { onOpenMatch(match) },
                            onReport = {
                                onReportMatch(
                                    ReportTarget(
                                        targetCode = match.candidateCode,
                                        targetDisplayName = match.displayName,
                                        surface = ReportSurface.MATCH,
                                        matchId = match.id
                                    )
                                )
                            }
                        )
                    }

                    if (closedMatches.isNotEmpty()) {
                        item {
                            Text(
                                text = "Closed rooms",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                            )
                        }
                        items(closedMatches, key = { it.id }) { match ->
                            ClosedMatchSummaryCard(match = match, onOpen = { onOpenMatch(match) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchSummaryCard(
    match: MatchRecord,
    onOpen: () -> Unit,
    onReport: () -> Unit
) {
    val clockLabel = RoomClockHelper.clockLabel(
        roomCreatedAtMillis = match.roomCreatedAtMillis,
        roomTotalDays = match.roomTotalDays,
        simulatedDayOffset = match.simulatedDayOffset
    )
    SoftElevatedCard(
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 12.dp,
        onClick = onOpen,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("match_card_${match.candidateCode}")
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            MonogramAvatar(
                name = match.displayName,
                imageUrl = match.displayPortraitUrl(),
                size = 66.dp,
                modifier = Modifier.softAmbientShadow(elevation = 8.dp, shape = CircleShape)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${match.displayName}, ${match.age}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = if (!match.revealSeen) "New reveal" else clockLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "${match.neighborhood} · ${match.compatibilityScore}% fit",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = match.sharedGround,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.size(38.dp)
            ) {
                IconButton(onClick = onReport) {
                    Icon(
                        imageVector = Icons.Outlined.Flag,
                        contentDescription = "Report ${match.displayName}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ClosedMatchSummaryCard(match: MatchRecord, onOpen: () -> Unit) {
    SoftElevatedCard(
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f),
        shadowElevation = 6.dp,
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${match.displayName} · Closed kindly",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "Notes, cards, and photos permanently deleted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

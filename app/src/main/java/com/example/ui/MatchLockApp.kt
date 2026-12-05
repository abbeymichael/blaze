package com.example.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.BatchProfile
import com.example.data.ChatMessage
import com.example.data.MatchLockRepository
import com.example.data.MatchRecord
import com.example.data.MatchStatus
import com.example.data.ReportSurface
import com.example.data.SafetyReport
import com.example.data.SelfieStatus
import com.example.data.UserAccount
import com.example.data.remote.CityItem
import com.example.data.remote.LookupCatalogState
import com.example.notifications.MatchLockNotifier
import com.example.notifications.NotificationDestination
import com.example.notifications.NotificationPreferences
import com.example.ui.auth.AuthScreen
import com.example.ui.components.MatchLockSplashScreen
import com.example.ui.components.matchLockCanvasBrush
import com.example.ui.components.softAmbientShadow
import com.example.ui.screens.BatchScreen
import com.example.ui.screens.CoolingOffWeekScreen
import com.example.ui.screens.IntroductionRoomScreen
import com.example.ui.screens.MatchesListScreen
import com.example.ui.screens.OnboardingHubScreen
import com.example.ui.screens.OnboardingWizardScreen
import com.example.ui.screens.PhoneAndAgeGateScreen
import com.example.ui.screens.ReportModalSheet
import com.example.ui.screens.SafetyAndProfileScreen
import com.example.ui.screens.SelfieCheckScreen
import com.example.ui.screens.UnderageBlockedScreen
import com.example.ui.theme.BrandMagenta
import com.example.ui.theme.BrandMagentaBright
import com.example.ui.theme.BrandPlum
import com.example.ui.theme.BrandPlumDeep
import kotlin.math.roundToInt

enum class MainTab(val label: String) {
    BATCH("Batch"),
    MATCHES("Rooms"),
    SANCTUARY("Sanctuary")
}

private enum class OnboardingFlowStep {
    NONE,
    PHONE,
    SELFIE,
    WIZARD
}

private sealed interface AuthSessionState {
    data object Loading : AuthSessionState
    data object SignedOut : AuthSessionState
    data class SignedIn(val userId: String) : AuthSessionState
}

@Composable
fun AppContent(
    pendingDestination: NotificationDestination? = null,
    onDestinationConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val repository = remember(context) { MatchLockRepository(context.applicationContext) }
    var showSplash by rememberSaveable { mutableStateOf(true) }

    val sessionState by produceState<AuthSessionState>(
        initialValue = AuthSessionState.Loading,
        key1 = repository
    ) {
        repository.activeUserIdFlow.collect { uid ->
            value = if (uid.isNullOrBlank()) {
                AuthSessionState.SignedOut
            } else {
                AuthSessionState.SignedIn(uid)
            }
        }
    }

    val topLevelStage = if (showSplash) {
        "SPLASH"
    } else when (sessionState) {
        AuthSessionState.Loading -> "LOADING"
        AuthSessionState.SignedOut -> "AUTH"
        is AuthSessionState.SignedIn -> "APP_${(sessionState as AuthSessionState.SignedIn).userId}"
    }

    AnimatedContent(
        targetState = topLevelStage,
        transitionSpec = {
            (fadeIn(tween(300, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.96f, animationSpec = tween(300, easing = FastOutSlowInEasing))) togetherWith
                fadeOut(tween(220, easing = FastOutSlowInEasing))
        },
        label = "appRootTransition"
    ) { stage ->
        when {
            stage == "SPLASH" -> {
                MatchLockSplashScreen(onFinished = { showSplash = false })
            }

            stage == "LOADING" -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(matchLockCanvasBrush()),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            stage == "AUTH" -> {
                AuthScreen(
                    onSignIn = { email, password -> repository.signInWithEmail(email, password) },
                    onCreateAccount = { name, email, password ->
                        repository.signUpWithEmail(name, email, password)
                    }
                )
            }

            else -> {
                val uid = stage.removePrefix("APP_")
                key(uid) {
                    MatchLockAuthenticatedApp(
                        repository = repository,
                        currentUserId = uid,
                        pendingDestination = pendingDestination,
                        onDestinationConsumed = onDestinationConsumed
                    )
                }
            }
        }
    }
}

@Composable
private fun MatchLockAuthenticatedApp(
    repository: MatchLockRepository,
    currentUserId: String,
    pendingDestination: NotificationDestination?,
    onDestinationConsumed: () -> Unit
) {
    val viewModel: MatchLockViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                MatchLockViewModel(repository, currentUserId)
            }
        }
    )

    val userState by viewModel.userState.collectAsStateWithLifecycle()
    val batchState by viewModel.batchState.collectAsStateWithLifecycle()
    val matchesState by viewModel.matchesState.collectAsStateWithLifecycle()
    val messagesState by viewModel.activeChatMessages.collectAsStateWithLifecycle()
    val reportsState by viewModel.myReportsState.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val selectedMatchId by viewModel.selectedMatchId.collectAsStateWithLifecycle()
    val reportTarget by viewModel.reportTarget.collectAsStateWithLifecycle()
    val roomGuardAlert by viewModel.roomGuardAlert.collectAsStateWithLifecycle()
    val openedPhotoPayload by viewModel.openedPhotoPayload.collectAsStateWithLifecycle()
    val notificationPrefs by viewModel.notificationPrefs.collectAsStateWithLifecycle()
    val lookupCatalog by viewModel.lookupCatalog.collectAsStateWithLifecycle()
    val citiesInDistrict by viewModel.citiesInDistrict.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val notifier = remember(context) { MatchLockNotifier(context) }
    var hasNotificationPermission by remember { mutableStateOf(notifier.hasSystemPermission()) }
    var hasPromptedNotificationPermission by rememberSaveable(currentUserId) { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted && notifier.hasSystemPermission()
        if (granted) {
            viewModel.showBanner("Notifications enabled for batches, mutual matches, and rooms.")
        } else {
            viewModel.showBanner("Notifications paused. You can enable them anytime in Sanctuary.")
        }
    }

    DisposableEffect(lifecycleOwner, notifier) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = notifier.hasSystemPermission()
                viewModel.refreshOnResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val openSystemNotificationSettings: () -> Unit = {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
            }
            context.startActivity(intent)
        } catch (_: Throwable) {
            // Guard against ActivityNotFoundException, SecurityException, or ServiceNotFoundException on emulators/devices
        }
    }

    val requestOrOpenNotificationPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPromptedNotificationPermission) {
            hasPromptedNotificationPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openSystemNotificationSettings()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    var activeTab by rememberSaveable(currentUserId) { mutableStateOf(MainTab.BATCH) }

    val loadedAccount = (userState as? UiState.Success)?.data
    val loadedMatches = (matchesState as? UiState.Success)?.data ?: emptyList()

    LaunchedEffect(loadedAccount?.profileLocked, loadedAccount?.coolingOffActive) {
        val acc = loadedAccount ?: return@LaunchedEffect
        if (acc.profileLocked && !acc.coolingOffActive && !hasPromptedNotificationPermission) {
            hasPromptedNotificationPermission = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifier.hasSystemPermission()) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (acc.coolingOffActive) {
            viewModel.checkCoolingOffReminder(acc)
        }
    }

    LaunchedEffect(activeTab, loadedAccount?.profileLocked) {
        if (activeTab == MainTab.MATCHES && loadedAccount?.profileLocked == true) {
            viewModel.refreshRooms()
        }
    }

    LaunchedEffect(pendingDestination, loadedAccount?.profileLocked, loadedAccount?.coolingOffActive, loadedMatches) {
        val dest = pendingDestination ?: return@LaunchedEffect
        val acc = loadedAccount ?: return@LaunchedEffect
        if (!acc.profileLocked) return@LaunchedEffect

        if (!acc.coolingOffActive) {
            when (dest.tabName) {
                "BATCH" -> {
                    viewModel.closeMatchChat()
                    activeTab = MainTab.BATCH
                }
                "MATCHES" -> activeTab = MainTab.MATCHES
                "SANCTUARY" -> {
                    viewModel.closeMatchChat()
                    activeTab = MainTab.SANCTUARY
                }
            }
            val targetMatchId = dest.matchId
            if (!targetMatchId.isNullOrBlank()) {
                if (loadedMatches.any { it.id == targetMatchId }) {
                    activeTab = MainTab.MATCHES
                    viewModel.openMatchChat(targetMatchId)
                    onDestinationConsumed()
                }
            } else {
                onDestinationConsumed()
            }
        } else {
            onDestinationConsumed()
        }
    }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val performSignOut: () -> Unit = {
        viewModel.signOut()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp)
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (val state = userState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(matchLockCanvasBrush()),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }

                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(matchLockCanvasBrush())
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                            FilledTonalButton(onClick = performSignOut) {
                                Text("Sign out")
                            }
                        }
                    }
                }

                is UiState.Success -> {
                    val account = state.data
                    if (account == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(matchLockCanvasBrush()),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    } else {
                        JourneyRouter(
                            account = account,
                            batchProfiles = (batchState as? UiState.Success)?.data ?: emptyList(),
                            matches = (matchesState as? UiState.Success)?.data ?: emptyList(),
                            messagesState = messagesState,
                            reports = (reportsState as? UiState.Success)?.data ?: emptyList(),
                            isBusy = isBusy,
                            activeTab = activeTab,
                            selectedMatchId = selectedMatchId,
                            roomGuardAlert = roomGuardAlert,
                            openedPhotoPayload = openedPhotoPayload,
                            onSelectTab = { activeTab = it },
                            notificationPrefs = notificationPrefs,
                            hasNotificationPermission = hasNotificationPermission,
                            onRequestNotificationPermission = requestOrOpenNotificationPermission,
                            onOpenNotificationSettings = openSystemNotificationSettings,
                            onUpdateNotificationPrefs = { transform -> viewModel.updateNotificationPrefs(transform) },
                            onSendSampleNotification = { viewModel.sendSampleNotification() },
                            lookupCatalog = lookupCatalog,
                            citiesInDistrict = citiesInDistrict,
                            viewModel = viewModel,
                            onSignOut = performSignOut
                        )
                    }
                }
            }
        }
    }

    val activeReportTarget = reportTarget
    if (activeReportTarget != null) {
        ReportModalSheet(
            target = activeReportTarget,
            categories = lookupCatalog.reportCategories,
            isBusy = isBusy,
            onDismiss = { viewModel.dismissReportSheet() },
            onSubmit = { code, label, zeroTolerance, details ->
                viewModel.submitReport(code, label, zeroTolerance, details)
            }
        )
    }
}

@Composable
private fun JourneyRouter(
    account: UserAccount,
    batchProfiles: List<BatchProfile>,
    matches: List<MatchRecord>,
    messagesState: UiState<List<ChatMessage>>,
    reports: List<SafetyReport>,
    isBusy: Boolean,
    activeTab: MainTab,
    selectedMatchId: String?,
    roomGuardAlert: RoomGuardAlert?,
    openedPhotoPayload: OpenedPhotoPayload?,
    onSelectTab: (MainTab) -> Unit,
    notificationPrefs: NotificationPreferences,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onUpdateNotificationPrefs: ((NotificationPreferences) -> NotificationPreferences) -> Unit,
    onSendSampleNotification: () -> Unit,
    lookupCatalog: LookupCatalogState,
    citiesInDistrict: List<CityItem>,
    viewModel: MatchLockViewModel,
    onSignOut: () -> Unit
) {
    val selectedMatch = matches.firstOrNull { it.id == selectedMatchId }
    val activeMatchesCount = matches.count { it.resolvedStatus() != MatchStatus.CLOSED }
    val hasUnseenReveal = matches.any { it.resolvedStatus() != MatchStatus.CLOSED && !it.revealSeen }

    var activeOnboardingStep by rememberSaveable(account.userId) {
        mutableStateOf(OnboardingFlowStep.NONE)
    }

    LaunchedEffect(
        account.phoneVerified,
        account.ageConfirmed,
        account.selfieStatus,
        account.profileLocked
    ) {
        if (account.profileLocked) {
            activeOnboardingStep = OnboardingFlowStep.NONE
        } else if (activeOnboardingStep == OnboardingFlowStep.PHONE &&
            account.phoneVerified && account.ageConfirmed
        ) {
            activeOnboardingStep = OnboardingFlowStep.NONE
            viewModel.showBanner("Phone & 18+ verified! Next up: Live Selfie Check.")
        } else if (activeOnboardingStep == OnboardingFlowStep.SELFIE &&
            account.resolvedSelfieStatus() == SelfieStatus.APPROVED
        ) {
            activeOnboardingStep = OnboardingFlowStep.NONE
            viewModel.showBanner("Selfie approved! Complete your profile to enter the matching pool.")
        }
    }

    val routeKey = when {
        account.underageBlocked -> "UNDERAGE"
        account.coolingOffActive -> "COOLING_OFF"
        !account.profileLocked && activeOnboardingStep == OnboardingFlowStep.PHONE -> "PHONE"
        !account.profileLocked && activeOnboardingStep == OnboardingFlowStep.SELFIE -> "SELFIE"
        !account.profileLocked && activeOnboardingStep == OnboardingFlowStep.WIZARD -> "WIZARD"
        selectedMatch != null -> "CHAT_${selectedMatch.id}"
        else -> "MAIN"
    }

    AnimatedContent(
    var showDelaySpinner by remember { mutableStateOf(false) }
    LaunchedEffect(isBusy) {
        if (isBusy) {
            delay(150)
            showDelaySpinner = true
        } else {
            showDelaySpinner = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = routeKey,
        transitionSpec = {
            val isSubRoute: (String) -> Boolean = {
                it == "PHONE" || it == "SELFIE" || it == "WIZARD" || it.startsWith("CHAT_")
            }
            val enteringSub = isSubRoute(targetState) && !isSubRoute(initialState)
            val leavingSub = !isSubRoute(targetState) && isSubRoute(initialState)
            when {
                enteringSub -> {
                    (slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 4 } +
                        fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 6 } +
                            fadeOut(tween(200)))
                }
                leavingSub -> {
                    (slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 6 } +
                        fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 4 } +
                            fadeOut(tween(200)))
                }
                else -> {
                    (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.97f, animationSpec = tween(260))) togetherWith
                        fadeOut(tween(180))
                }
            }
        },
        label = "journeyRouter"
    ) { key ->
        when {
            key == "UNDERAGE" -> {
                UnderageBlockedScreen(onSignOut = onSignOut)
            }

            key == "PHONE" -> {
                PhoneAndAgeGateScreen(
                    isBusy = isBusy,
                    onVerifyPhoneAndAdult = { phone, otpCode -> viewModel.verifyPhoneAndAdult(phone, otpCode) },
                    onBlockUnderage = { phone, otpCode -> viewModel.blockUnderageUser(phone, otpCode) },
                    onSignOut = onSignOut,
                    onRequestOtp = { phone, onOtpReady, onError ->
                        viewModel.requestPhoneOtp(phone, onOtpReady, onError)
                    },
                    onBackToHub = { activeOnboardingStep = OnboardingFlowStep.NONE }
                )
            }

            key == "SELFIE" -> {
                SelfieCheckScreen(
                    account = account,
                    isBusy = isBusy,
                    onSubmitSelfie = { image -> viewModel.submitSelfie(image) },
                    onSignOut = onSignOut,
                    onRefreshStatus = { viewModel.refreshVerificationStatus() },
                    onBackToHub = { activeOnboardingStep = OnboardingFlowStep.NONE }
                )
            }

            key == "WIZARD" -> {
                OnboardingWizardScreen(
                    account = account,
                    isBusy = isBusy,
                    onSaveDraft = { draft -> viewModel.saveWizardDraft(draft) },
                    onLockProfile = { finalAccount -> viewModel.lockProfile(finalAccount) },
                    onSignOut = onSignOut,
                    onBackToHub = { activeOnboardingStep = OnboardingFlowStep.NONE },
                    lookupCatalog = lookupCatalog,
                    citiesInDistrict = citiesInDistrict,
                    onRefreshLookups = { viewModel.refreshLookups() },
                    onLoadDistricts = { regionCode -> viewModel.loadDistricts(regionCode) },
                    onSearchCities = { districtCode, query -> viewModel.searchCities(districtCode, query) },
                    onUploadHiddenPhoto = { uri -> viewModel.updateHiddenPhoto(uri) }
                )
            }

            key == "COOLING_OFF" -> {
                CoolingOffWeekScreen(
                    account = account,
                    isBusy = isBusy,
                    onRestoreAccount = { viewModel.restoreFromCoolingOff() },
                    onDeleteAccountNow = { viewModel.deleteAccountPermanently() },
                    onSignOut = onSignOut
                )
            }

            key.startsWith("CHAT_") && selectedMatch != null -> {
                IntroductionRoomScreen(
                    account = account,
                    match = selectedMatch,
                    messagesState = messagesState,
                    questionPrompts = lookupCatalog.roomQuestionPrompts,
                    isBusy = isBusy,
                    guardAlert = roomGuardAlert,
                    openedPhotoPayload = openedPhotoPayload,
                    onBack = { viewModel.closeMatchChat() },
                    onRefreshRoom = { viewModel.refreshRoom(selectedMatch.id) },
                    onEvaluateClock = { viewModel.evaluateRoomClock(selectedMatch) },
                    onRevealAcknowledged = { viewModel.markRevealSeen(selectedMatch.id) },
                    onSendShortNote = { text, onAccepted ->
                        viewModel.sendShortNote(selectedMatch, text, onAccepted)
                    },
                    onSendQuestion = { code, text ->
                        viewModel.sendQuestionCard(selectedMatch, code, text)
                    },
                    onAskForPhoto = { viewModel.sendPhotoRequestCard(selectedMatch) },
                    onRespondPhotoRequest = { cardId, choice ->
                        viewModel.respondToPhotoRequest(selectedMatch, cardId, choice)
                    },
                    onSendOneTimePhoto = { image -> viewModel.sendOneTimePhoto(selectedMatch, image) },
                    onOpenViewOncePhoto = { card -> viewModel.openOneTimePhoto(card, selectedMatch) },
                    onDismissViewOncePhoto = { viewModel.dismissOpenedPhoto() },
                    onAskForMoreTime = { viewModel.requestMoreTime(selectedMatch) },
                    onRespondTimeExtension = { cardId, agree ->
                        viewModel.respondToTimeExtension(selectedMatch, cardId, agree)
                    },
                    onUpdatePrivateStand = { choice ->
                        viewModel.updatePrivateStand(selectedMatch, choice)
                    },
                    onConfirmHandover = { contact ->
                        viewModel.confirmHandover(selectedMatch, contact)
                    },
                    onDismissGuardAlert = { viewModel.clearRoomGuardAlert() },
                    onReport = {
                        viewModel.openReportSheet(
                            ReportTarget(
                                targetCode = selectedMatch.candidateCode,
                                targetDisplayName = selectedMatch.displayName,
                                surface = ReportSurface.CHAT,
                                matchId = selectedMatch.id
                            )
                        )
                    }
                )
            }

            else -> {
                AdaptiveMainShell(
                    activeTab = activeTab,
                    matchesBadgeCount = activeMatchesCount,
                    hasUnseenReveal = hasUnseenReveal,
                    onSelectTab = onSelectTab,
                    content = { modifier, bottomPadding ->
                        AnimatedContent(
                            targetState = activeTab,
                            transitionSpec = {
                                val forward = MainTab.entries.indexOf(targetState) >= MainTab.entries.indexOf(initialState)
                                val offsetSign = if (forward) 1 else -1
                                (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { offsetSign * (it / 10) } +
                                    fadeIn(tween(220))) togetherWith
                                    (slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -offsetSign * (it / 10) } +
                                        fadeOut(tween(160)))
                            },
                            label = "mainTabCrossfade",
                            modifier = modifier
                        ) { tab ->
                            when (tab) {
                                MainTab.BATCH -> if (!account.profileLocked) {
                                    OnboardingHubScreen(
                                        account = account,
                                        isBusy = isBusy,
                                        onStartPhoneStep = { activeOnboardingStep = OnboardingFlowStep.PHONE },
                                        onStartSelfieStep = { activeOnboardingStep = OnboardingFlowStep.SELFIE },
                                        onRefreshSelfieStatus = { viewModel.refreshVerificationStatus() },
                                        onStartProfileWizard = { activeOnboardingStep = OnboardingFlowStep.WIZARD },
                                        bottomPadding = bottomPadding
                                    )
                                } else {
                                    BatchScreen(
                                        account = account,
                                        batchProfiles = batchProfiles,
                                        isBusy = isBusy,
                                        onExpressInterest = { cand ->
                                            viewModel.decideOnCandidate(
                                                candidate = cand,
                                                interested = true,
                                                currentBatch = batchProfiles,
                                                currentMatches = matches,
                                                onMutualMatchCreated = { newMatchId ->
                                                    onSelectTab(MainTab.MATCHES)
                                                    viewModel.openMatchChat(newMatchId)
                                                }
                                            )
                                        },
                                        onPassCandidate = { cand ->
                                            viewModel.decideOnCandidate(
                                                candidate = cand,
                                                interested = false,
                                                currentBatch = batchProfiles,
                                                currentMatches = matches,
                                                onMutualMatchCreated = {}
                                            )
                                        },
                                        onReportCandidate = { target -> viewModel.openReportSheet(target) },
                                        bottomPadding = bottomPadding,
                                        onRefreshBatch = { viewModel.refreshBatch() }
                                    )
                                }

                                MainTab.MATCHES -> MatchesListScreen(
                                    matches = matches,
                                    isBusy = isBusy,
                                    onOpenMatch = { match -> viewModel.openMatchChat(match.id) },
                                    onReportMatch = { target -> viewModel.openReportSheet(target) },
                                    onRefreshRooms = { viewModel.refreshRooms() },
                                    bottomPadding = bottomPadding,
                                    isProfileLocked = account.profileLocked,
                                    onGoToSetup = { onSelectTab(MainTab.BATCH) }
                                )

                                MainTab.SANCTUARY -> SafetyAndProfileScreen(
                                    account = account,
                                    reports = reports,
                                    isBusy = isBusy,
                                    notificationPrefs = notificationPrefs,
                                    hasNotificationPermission = hasNotificationPermission,
                                    onRequestNotificationPermission = onRequestNotificationPermission,
                                    onOpenNotificationSettings = onOpenNotificationSettings,
                                    onUpdateNotificationPrefs = onUpdateNotificationPrefs,
                                    onSendSampleNotification = onSendSampleNotification,
                                    onUpdateHiddenPhoto = { uri -> viewModel.updateHiddenPhoto(uri) },
                                    onLifetimeReset = { viewModel.performLifetimeReset() },
                                    onSignOut = onSignOut,
                                    onDeleteAccount = { viewModel.deleteAccountPermanently() },
                                    bottomPadding = bottomPadding,
                                    onRefreshFirebaseToken = { viewModel.refreshFirebaseCustomToken() },
                                    onContinueSetup = { onSelectTab(MainTab.BATCH) }
                                )
                            }
                        }
                    }
                )
            }
        }
    }

        AnimatedVisibility(
            visible = showDelaySpinner,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.9f, animationSpec = tween(180)),
            exit = fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                tonalElevation = 6.dp,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Loading...",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
                                )
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun AdaptiveMainShell(
    activeTab: MainTab,
    matchesBadgeCount: Int,
    hasUnseenReveal: Boolean,
    onSelectTab: (MainTab) -> Unit,
    content: @Composable (Modifier, Dp) -> Unit
) {
    val railItemColors = NavigationRailItemDefaults.colors(
        selectedIconColor = BrandMagentaBright,
        selectedTextColor = BrandMagentaBright,
        indicatorColor = BrandMagenta,
        unselectedIconColor = Color(0xFFE0CBE8),
        unselectedTextColor = Color(0xFFCBB2D6)
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = BrandPlum,
                    modifier = Modifier.softAmbientShadow(
                        elevation = 12.dp,
                        shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)
                    )
                ) {
                    MainTab.entries.forEach { tab ->
                        val selected = tab == activeTab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { onSelectTab(tab) },
                            icon = {
                                TabIconWithBadge(
                                    icon = tabIcon(tab, selected),
                                    contentDescription = tab.label,
                                    tint = if (selected) Color.White else Color(0xFFE0CBE8),
                                    showDot = tab == MainTab.MATCHES && (hasUnseenReveal || matchesBadgeCount > 0)
                                )
                            },
                            label = { Text(tab.label) },
                            colors = railItemColors
                        )
                    }
                }
                content(Modifier.weight(1f), 0.dp)
            }
        } else {
            val navBarInsetBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val listClearance = 88.dp + navBarInsetBottom

            Box(modifier = Modifier.fillMaxSize()) {
                content(Modifier.fillMaxSize(), listClearance)

                FluidCurvedBottomBar(
                    activeTab = activeTab,
                    matchesBadgeCount = matchesBadgeCount,
                    hasUnseenReveal = hasUnseenReveal,
                    onSelectTab = onSelectTab,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

/**
 * Fluid curved-notch navigation bar matching a rich deep-plum anchored bar
 * with an animated concave cradle and floating vibrant magenta medallion orb.
 */
@Composable
private fun FluidCurvedBottomBar(
    activeTab: MainTab,
    matchesBadgeCount: Int,
    hasUnseenReveal: Boolean,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = MainTab.entries
    val activeIndex = tabs.indexOf(activeTab).coerceAtLeast(0)
    val animatedIndex by animateFloatAsState(
        targetValue = activeIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "curvedNavPosition"
    )

    val overhangDp = 26.dp
    val orbSizeDp = 52.dp
    val barContentHeightDp = 64.dp
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth()
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val itemWidthPx = totalWidthPx / tabs.size.toFloat()
        val notchCenterX = itemWidthPx * (animatedIndex + 0.5f)
        val orbSizePx = with(density) { orbSizeDp.toPx() }
        val overhangPx = with(density) { overhangDp.toPx() }
        val notchDepthPx = with(density) { 33.dp.toPx() }
        val shoulderWidthPx = with(density) { 48.dp.toPx() }
        val valleyCtrlPx = with(density) { 27.dp.toPx() }

        Box(modifier = Modifier.fillMaxWidth()) {
            // Deep Royal Plum Curved Bar Surface extending behind system gesture bar
            Canvas(
                modifier = Modifier
                    .matchParentSize()
            ) {
                val barTop = overhangPx
                val path = Path().apply {
                    moveTo(0f, barTop)
                    lineTo((notchCenterX - shoulderWidthPx).coerceAtLeast(0f), barTop)
                    cubicTo(
                        x1 = notchCenterX - shoulderWidthPx * 0.45f,
                        y1 = barTop,
                        x2 = notchCenterX - valleyCtrlPx,
                        y2 = barTop + notchDepthPx,
                        x3 = notchCenterX,
                        y3 = barTop + notchDepthPx
                    )
                    cubicTo(
                        x1 = notchCenterX + valleyCtrlPx,
                        y1 = barTop + notchDepthPx,
                        x2 = notchCenterX + shoulderWidthPx * 0.45f,
                        y2 = barTop,
                        x3 = (notchCenterX + shoulderWidthPx).coerceAtMost(size.width),
                        y3 = barTop
                    )
                    lineTo(size.width, barTop)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }

                // Soft upward ambient rim shadow along the curved top edge
                val edgePath = Path().apply {
                    moveTo(0f, barTop)
                    lineTo((notchCenterX - shoulderWidthPx).coerceAtLeast(0f), barTop)
                    cubicTo(
                        x1 = notchCenterX - shoulderWidthPx * 0.45f,
                        y1 = barTop,
                        x2 = notchCenterX - valleyCtrlPx,
                        y2 = barTop + notchDepthPx,
                        x3 = notchCenterX,
                        y3 = barTop + notchDepthPx
                    )
                    cubicTo(
                        x1 = notchCenterX + valleyCtrlPx,
                        y1 = barTop + notchDepthPx,
                        x2 = notchCenterX + shoulderWidthPx * 0.45f,
                        y2 = barTop,
                        x3 = (notchCenterX + shoulderWidthPx).coerceAtMost(size.width),
                        y3 = barTop
                    )
                    lineTo(size.width, barTop)
                }
                drawPath(
                    path = edgePath,
                    color = BrandPlumDeep.copy(alpha = 0.14f),
                    style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                )
                drawPath(
                    path = path,
                    color = BrandPlum
                )
            }

            // Floating Vibrant Magenta Medallion Orb hovering cleanly inside the curved cradle
            Surface(
                shape = CircleShape,
                color = BrandMagenta,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (notchCenterX - orbSizePx / 2f).roundToInt(),
                            y = with(density) { 2.dp.roundToPx() }
                        )
                    }
                    .size(orbSizeDp)
                    .shadow(
                        elevation = 12.dp,
                        shape = CircleShape,
                        ambientColor = BrandPlumDeep.copy(alpha = 0.4f),
                        spotColor = BrandMagenta.copy(alpha = 0.5f)
                    )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    TabIconWithBadge(
                        icon = tabIcon(activeTab, selected = true),
                        contentDescription = activeTab.label,
                        tint = Color.White,
                        showDot = activeTab == MainTab.MATCHES && (hasUnseenReveal || matchesBadgeCount > 0),
                        dotColor = Color.White
                    )
                }
            }

            // Tab Labels & Inactive Icons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = overhangDp)
                    .navigationBarsPadding()
                    .height(barContentHeightDp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val selected = tab == activeTab
                    val labelColor by animateColorAsState(
                        targetValue = if (selected) BrandMagentaBright else Color(0xFFD5BEDD),
                        animationSpec = tween(200),
                        label = "barLabelColor"
                    )
                    val interactionSource = remember { MutableInteractionSource() }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(barContentHeightDp)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null
                            ) { onSelectTab(tab) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier.height(26.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!selected) {
                                TabIconWithBadge(
                                    icon = tabIcon(tab, selected = false),
                                    contentDescription = tab.label,
                                    tint = Color(0xFFEBDCF0),
                                    showDot = tab == MainTab.MATCHES && (hasUnseenReveal || matchesBadgeCount > 0),
                                    dotColor = BrandMagentaBright
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = labelColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: MainTab, selected: Boolean): ImageVector = when (tab) {
    MainTab.BATCH -> if (selected) Icons.Rounded.LocalFireDepartment else Icons.Outlined.LocalFireDepartment
    MainTab.MATCHES -> if (selected) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder
    MainTab.SANCTUARY -> if (selected) Icons.Rounded.Shield else Icons.Outlined.Shield
}

@Composable
private fun TabIconWithBadge(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    showDot: Boolean,
    dotColor: Color = BrandMagentaBright
) {
    Box(contentAlignment = Alignment.TopEnd) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(23.dp)
        )
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
    }
}

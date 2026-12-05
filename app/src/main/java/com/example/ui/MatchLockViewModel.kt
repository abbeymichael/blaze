package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BatchProfile
import com.example.data.ChatMessage
import com.example.data.FieldLibrary
import com.example.data.MatchLockDataSource
import com.example.data.MatchRecord
import com.example.data.MatchStatus
import com.example.data.NoteGuardResult
import com.example.data.PrivateStandChoice
import com.example.data.ReportCategory
import com.example.data.ReportSurface
import com.example.data.SafetyReport
import com.example.data.UserAccount
import com.example.data.remote.ApiException
import com.example.data.remote.CityItem
import com.example.data.remote.DistrictItem
import com.example.data.remote.LookupCatalogState
import com.example.data.remote.PhoneOtpChallenge
import com.example.platform.EncodedImage
import com.example.platform.NotificationPreferences
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class ReportTarget(
    val targetCode: String,
    val targetDisplayName: String,
    val surface: ReportSurface,
    val batchCandidateId: String? = null,
    val matchId: String? = null
)

data class RoomGuardAlert(
    val message: String,
    val isMoneyFlag: Boolean
)

data class OpenedPhotoPayload(
    val card: ChatMessage,
    val image: EncodedImage?,
    val senderName: String,
    val snipPreviewUrl: String
)

class MatchLockViewModel(
    private val repository: MatchLockDataSource,
    val currentUserId: String
) : ViewModel() {

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _selectedMatchId = MutableStateFlow<String?>(null)
    val selectedMatchId: StateFlow<String?> = _selectedMatchId.asStateFlow()

    private val _reportTarget = MutableStateFlow<ReportTarget?>(null)
    val reportTarget: StateFlow<ReportTarget?> = _reportTarget.asStateFlow()

    private val _roomGuardAlert = MutableStateFlow<RoomGuardAlert?>(null)
    val roomGuardAlert: StateFlow<RoomGuardAlert?> = _roomGuardAlert.asStateFlow()

    private val _openedPhotoPayload = MutableStateFlow<OpenedPhotoPayload?>(null)
    val openedPhotoPayload: StateFlow<OpenedPhotoPayload?> = _openedPhotoPayload.asStateFlow()

    val userState: StateFlow<UiState<UserAccount?>> = repository.observeUserAccount(currentUserId)
        .map<UserAccount?, UiState<UserAccount?>> { UiState.Success(it) }
        .catch { error -> emit(UiState.Error(error.localizedMessage ?: "Failed to load account")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val batchState: StateFlow<UiState<List<BatchProfile>>> = repository.observeBatchProfiles(currentUserId)
        .map<List<BatchProfile>, UiState<List<BatchProfile>>> { UiState.Success(it) }
        .catch { error -> emit(UiState.Error(error.localizedMessage ?: "Failed to load batch")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val matchesState: StateFlow<UiState<List<MatchRecord>>> = repository.observeMatches(currentUserId)
        .map<List<MatchRecord>, UiState<List<MatchRecord>>> { UiState.Success(it) }
        .catch { error -> emit(UiState.Error(error.localizedMessage ?: "Failed to load matches")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeChatMessages: StateFlow<UiState<List<ChatMessage>>> = _selectedMatchId
        .flatMapLatest { matchId ->
            if (matchId.isNullOrBlank()) {
                flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(currentUserId, matchId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { error -> emit(UiState.Error(error.localizedMessage ?: "Failed to load room cards")) }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Success(emptyList())
        )

    val myReportsState: StateFlow<UiState<List<SafetyReport>>> = repository.observeMyReports(currentUserId)
        .map<List<SafetyReport>, UiState<List<SafetyReport>>> { UiState.Success(it) }
        .catch { error -> emit(UiState.Error(error.localizedMessage ?: "Failed to load reports")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val notificationPrefs: StateFlow<NotificationPreferences> = repository.notificationPrefsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = NotificationPreferences()
        )

    val lookupCatalog: StateFlow<LookupCatalogState> = repository.lookupCatalogFlow

    private val _citiesInDistrict = MutableStateFlow<List<CityItem>>(emptyList())
    val citiesInDistrict: StateFlow<List<CityItem>> = _citiesInDistrict.asStateFlow()

    init {
        viewModelScope.launch {
            repository.refreshLookups()
            val meResult = repository.refreshUserProfile(currentUserId)
            val apiErr = meResult.exceptionOrNull() as? ApiException
            if (apiErr?.errorCode == "COOLING_OFF_EXPIRED") {
                _bannerMessage.value = apiErr.message
                repository.signOut()
                return@launch
            }
            val account = meResult.getOrNull()
            runCatching { repository.refreshMyReports(currentUserId) }
            if (account?.profileLocked == true) {
                runCatching { repository.refreshRooms(currentUserId) }
                if (!account.coolingOffActive) {
                    runCatching { repository.refreshBatch(currentUserId) }
                }
            }
            runCatching { repository.syncRealtimeAndDevice(currentUserId) }
        }
    }

    fun refreshOnResume() {
        viewModelScope.launch {
            val meResult = repository.refreshUserProfile(currentUserId)
            val apiErr = meResult.exceptionOrNull() as? ApiException
            if (apiErr?.errorCode == "COOLING_OFF_EXPIRED") {
                _bannerMessage.value = apiErr.message
                repository.signOut()
                return@launch
            }
            val account = meResult.getOrNull()
            if (account?.profileLocked == true) {
                runCatching { repository.refreshRooms(currentUserId) }
            }
            runCatching { repository.syncRealtimeAndDevice(currentUserId) }
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun showBanner(message: String) {
        _bannerMessage.value = message
    }

    fun updateNotificationPrefs(transform: (NotificationPreferences) -> NotificationPreferences) {
        viewModelScope.launch {
            repository.updateNotificationPreferences(transform)
                .onFailure { _bannerMessage.value = "Could not save notification preference." }
        }
    }

    fun sendSampleNotification(): Boolean {
        val sent = repository.sendSampleNotification()
        _bannerMessage.value = if (sent) {
            "Sample notification sent. Tap it to test deep linking."
        } else {
            "Enable Android notifications first to preview alerts."
        }
        return sent
    }

    fun checkCoolingOffReminder(account: UserAccount) {
        viewModelScope.launch {
            repository.checkCoolingOffDaySixReminder(account)
        }
    }

    fun clearRoomGuardAlert() {
        _roomGuardAlert.value = null
    }

    fun dismissOpenedPhoto() {
        _openedPhotoPayload.value = null
    }

    fun openMatchChat(matchId: String) {
        _selectedMatchId.value = matchId
    }

    fun closeMatchChat() {
        _selectedMatchId.value = null
        _roomGuardAlert.value = null
        _openedPhotoPayload.value = null
    }

    fun openReportSheet(target: ReportTarget) {
        _reportTarget.value = target
    }

    fun dismissReportSheet() {
        _reportTarget.value = null
    }

    fun signOut() {
        viewModelScope.launch {
            repository.signOut()
        }
    }

    fun refreshLookups() {
        viewModelScope.launch {
            repository.refreshLookups()
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Failed to load lookups" }
        }
    }

    fun loadDistricts(regionCode: String) {
        viewModelScope.launch {
            repository.loadDistrictsForRegion(regionCode)
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Failed to load districts" }
        }
    }

    fun searchCities(districtCode: String, query: String) {
        viewModelScope.launch {
            repository.searchCitiesInDistrict(districtCode, query)
                .onSuccess { _citiesInDistrict.value = it }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Failed to load cities" }
        }
    }

    fun submitMissingCity(districtCode: String, name: String, onCreated: (CityItem) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.submitMissingCity(districtCode, name)
                .onSuccess { city ->
                    _bannerMessage.value = if (city.status == "PENDING_REVIEW") {
                        "${city.name} submitted for review and selected."
                    } else {
                        "${city.name} matched an existing town and was selected."
                    }
                    searchCities(districtCode, "")
                    onCreated(city)
                }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Could not submit city."
                }
            _isBusy.value = false
        }
    }

    fun requestPhoneOtp(
        phoneNumber: String,
        onOtpReady: (PhoneOtpChallenge) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.requestPhoneOtp(currentUserId, phoneNumber)
                .onSuccess { challenge -> onOtpReady(challenge) }
                .onFailure { err ->
                    onError(err.localizedMessage ?: "Could not send verification SMS.")
                }
            _isBusy.value = false
        }
    }

    fun verifyPhoneAndAdult(phoneNumber: String, otpCode: String = "") {
        runMutation("Could not verify phone") {
            repository.verifyPhoneAndConfirmAdult(currentUserId, phoneNumber, otpCode)
        }
    }

    fun blockUnderageUser(phoneNumber: String, otpCode: String = "") {
        runMutation("Could not record age check") {
            repository.blockUnderageAccount(currentUserId, phoneNumber, otpCode)
        }
    }

    fun submitSelfie(image: EncodedImage? = null) {
        runMutation("Selfie upload failed") {
            repository.submitSelfieForVerification(currentUserId, image)
        }
    }

    fun refreshVerificationStatus() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.refreshVerificationStatus(currentUserId)
                .onSuccess { status ->
                    _bannerMessage.value = when (status) {
                        com.example.data.SelfieStatus.APPROVED -> "Selfie approved! Moving to your profile."
                        com.example.data.SelfieStatus.PENDING_REVIEW -> "Still pending review."
                        com.example.data.SelfieStatus.REJECTED -> "Selfie needs a retake."
                        com.example.data.SelfieStatus.NOT_SUBMITTED -> "No selfie submitted yet."
                    }
                }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Could not check verification status"
                }
            _isBusy.value = false
        }
    }

    fun refreshFirebaseCustomToken() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.refreshFirebaseCustomToken(currentUserId)
                .onSuccess {
                    _bannerMessage.value = "Firebase custom token refreshed."
                }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Could not mint Firebase custom token"
                }
            _isBusy.value = false
        }
    }

    fun refreshBatch() {
        runMutation("Could not refresh batch") {
            repository.refreshBatch(currentUserId)
        }
    }

    fun refreshRooms() {
        runMutation("Could not refresh rooms") {
            repository.refreshRooms(currentUserId)
        }
    }

    fun refreshRoom(roomId: String) {
        runMutation("Could not refresh room") {
            repository.refreshRoom(currentUserId, roomId)
        }
    }

    fun saveWizardDraft(account: UserAccount) {
        viewModelScope.launch {
            repository.saveWizardDraft(account)
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Could not save draft" }
        }
    }

    fun lockProfile(account: UserAccount) {
        runMutation("Could not lock profile") {
            repository.lockProfileAndGenerateBatch(account)
        }
    }

    fun performLifetimeReset() {
        runMutation("Could not reset profile") {
            repository.performLifetimeReset(currentUserId)
        }
    }

    fun updateHiddenPhoto(uriString: String) {
        runMutation("Could not upload hidden photo") {
            repository.updateHiddenPhotoUri(currentUserId, uriString)
        }
    }

    fun decideOnCandidate(
        candidate: BatchProfile,
        interested: Boolean,
        currentBatch: List<BatchProfile>,
        currentMatches: List<MatchRecord>,
        onMutualMatchCreated: (String) -> Unit
    ) {
        val activeInterestCount = currentBatch.count { it.decision == "INTERESTED" }
        val activeMatchCount = currentMatches.count { it.resolvedStatus() != MatchStatus.CLOSED }

        if (interested && activeInterestCount >= FieldLibrary.MAX_ACTIVE_INTERESTS) {
            _bannerMessage.value = "You've reached ${FieldLibrary.MAX_ACTIVE_INTERESTS} active interests for this batch."
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            repository.decideOnCandidate(currentUserId, candidate, interested, activeInterestCount, activeMatchCount)
                .onSuccess { matchId ->
                    if (!matchId.isNullOrBlank()) {
                        _bannerMessage.value = "Mutual match with ${candidate.displayName}! Guided room opened."
                        onMutualMatchCreated(matchId)
                    } else if (interested) {
                        _bannerMessage.value = "Interest noted privately. Nothing is sent unless it's mutual."
                    }
                }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Action failed"
                }
            _isBusy.value = false
        }
    }

    fun markRevealSeen(matchId: String) {
        viewModelScope.launch {
            repository.markMatchRevealSeen(currentUserId, matchId)
        }
    }

    fun evaluateRoomClock(match: MatchRecord) {
        viewModelScope.launch {
            repository.evaluateRoomClock(currentUserId, match)
        }
    }

    fun sendShortNote(match: MatchRecord, text: String, onAccepted: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.sendShortNote(currentUserId, match, text)
                .onSuccess { guardResult ->
                    when (guardResult) {
                        NoteGuardResult.Allowed -> {
                            _roomGuardAlert.value = null
                            onAccepted()
                        }
                        is NoteGuardResult.BlockedContactOrLink -> {
                            _roomGuardAlert.value = RoomGuardAlert(guardResult.reason, isMoneyFlag = false)
                        }
                        is NoteGuardResult.FlaggedMoneyRequest -> {
                            _roomGuardAlert.value = RoomGuardAlert(guardResult.reason, isMoneyFlag = true)
                        }
                    }
                }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Note failed to send"
                }
            _isBusy.value = false
        }
    }

    fun sendQuestionCard(match: MatchRecord, promptCode: String, promptText: String) {
        runMutation("Could not send question") {
            repository.sendQuestionCard(currentUserId, match, promptCode, promptText)
        }
    }

    fun sendPhotoRequestCard(match: MatchRecord) {
        runMutation("Could not send photo request") {
            repository.sendPhotoRequestCard(currentUserId, match)
        }
    }

    fun respondToPhotoRequest(match: MatchRecord, cardId: String, response: String) {
        runMutation("Could not update photo request") {
            repository.respondToPhotoRequest(currentUserId, match, cardId, response)
        }
    }

    fun sendOneTimePhoto(match: MatchRecord, image: EncodedImage) {
        runMutation("Could not send one-time photo") {
            repository.sendOneTimePhoto(currentUserId, match, image)
        }
    }

    fun openOneTimePhoto(card: ChatMessage, match: MatchRecord) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.openOneTimePhoto(currentUserId, card)
                .onSuccess { encodedImage ->
                    _openedPhotoPayload.value = OpenedPhotoPayload(
                        card = card,
                        image = encodedImage,
                        senderName = match.displayName,
                        snipPreviewUrl = match.displayPortraitUrl()
                    )
                }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Photo unavailable"
                }
            _isBusy.value = false
        }
    }

    fun requestMoreTime(match: MatchRecord) {
        runMutation("Could not propose more time") {
            repository.requestMoreTime(currentUserId, match)
        }
    }

    fun respondToTimeExtension(match: MatchRecord, cardId: String, agree: Boolean) {
        runMutation("Could not respond to time proposal") {
            repository.respondToTimeExtension(currentUserId, match, cardId, agree)
        }
    }

    fun updatePrivateStand(match: MatchRecord, choice: PrivateStandChoice) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updatePrivateStand(currentUserId, match, choice)
                .onSuccess {
                    when (choice) {
                        PrivateStandChoice.KEEP_TALKING -> {
                            _bannerMessage.value = "Set privately to Keep talking."
                        }
                        PrivateStandChoice.NOT_WORKING -> {
                            _bannerMessage.value = "Room closed kindly. All messages and photos deleted."
                        }
                        PrivateStandChoice.READY_TO_CONNECT -> {
                            _bannerMessage.value = "Ready to connect noted privately. Waiting quietly for ${match.displayName}."
                        }
                    }
                }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Could not save choice"
                }
            _isBusy.value = false
        }
    }

    fun confirmHandover(match: MatchRecord, contactToShare: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.confirmHandover(currentUserId, match, contactToShare)
                .onSuccess {
                    _bannerMessage.value = "WhatsApp contact confirmed."
                }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Handover failed"
                }
            _isBusy.value = false
        }
    }

    fun restoreFromCoolingOff() {
        runMutation("Could not restore account") {
            repository.restoreFromCoolingOff(currentUserId)
        }
    }

    fun deleteAccountPermanently() {
        runMutation("Could not delete account") {
            repository.deleteAccountPermanently(currentUserId)
        }
    }

    fun submitReport(
        categoryCode: String,
        categoryLabel: String,
        zeroTolerance: Boolean,
        details: String
    ) {
        val target = _reportTarget.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.submitSafetyReport(
                userId = currentUserId,
                targetCode = target.targetCode,
                targetDisplayName = target.targetDisplayName,
                surface = target.surface,
                categoryCode = categoryCode,
                categoryLabel = categoryLabel,
                zeroTolerance = zeroTolerance,
                details = details,
                batchCandidateId = target.batchCandidateId,
                matchId = target.matchId
            ).onSuccess { triggered ->
                _reportTarget.value = null
                _openedPhotoPayload.value = null
                if (target.matchId != null && _selectedMatchId.value == target.matchId) {
                    _selectedMatchId.value = null
                }
                _bannerMessage.value = if (triggered) {
                    "Report submitted. Account automatically suspended pending safety review."
                } else {
                    "Report received quietly. Room closed and recent context preserved for moderators."
                }
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Report failed"
            }
            _isBusy.value = false
        }
    }

    private fun runMutation(fallbackError: String, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _isBusy.value = true
            block().onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: fallbackError
            }
            _isBusy.value = false
        }
    }
}

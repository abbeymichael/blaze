package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.remote.ApiDefaults
import com.example.data.remote.ApiException
import com.example.data.remote.CityItem
import com.example.data.remote.CreateReportRequest
import com.example.data.remote.DistrictItem
import com.example.data.remote.FirebaseRelayManager
import com.example.data.remote.FirebaseTokenPayload
import com.example.data.remote.LookupCatalogState
import com.example.data.remote.MatchLockApiMapper
import com.example.data.remote.PhoneOtpChallenge
import com.example.data.remote.RelayEventEnvelope
import com.example.data.remote.RemoteSyncDelegate
import com.example.data.remote.ReportContextItem
import com.example.notifications.MatchLockNotifier
import com.example.notifications.NotificationPreferencesStore
import com.example.platform.AndroidSelfieImageVerifier
import com.example.platform.EncodedImage
import com.example.platform.NotificationPreferences
import com.example.platform.NotificationSettingsSource
import com.example.platform.PlatformClock
import com.example.platform.PlatformNotifier
import com.example.platform.RealtimeRelayClient
import com.example.platform.SelfieImageVerifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private val Context.sessionDataStore by preferencesDataStore(name = "matchlock_session")

interface MatchLockDataSource {
    val activeUserIdFlow: Flow<String?>
    val lookupCatalogFlow: StateFlow<LookupCatalogState>
    val notificationPrefsFlow: Flow<NotificationPreferences>

    suspend fun refreshLookups(): Result<LookupCatalogState>
    suspend fun loadDistrictsForRegion(regionCode: String): Result<List<DistrictItem>>
    suspend fun searchCitiesInDistrict(districtCode: String, query: String): Result<List<CityItem>>
    suspend fun submitMissingCity(districtCode: String, name: String): Result<CityItem>

    suspend fun updateNotificationPreferences(
        transform: (NotificationPreferences) -> NotificationPreferences
    ): Result<Unit>
    fun sendSampleNotification(): Boolean

    suspend fun signUpWithEmail(displayName: String, email: String, password: String): Result<String>
    suspend fun signInWithEmail(email: String, password: String): Result<String>
    suspend fun signOut(): Result<Unit>
    suspend fun refreshUserProfile(userId: String): Result<UserAccount>
    suspend fun refreshFirebaseCustomToken(userId: String): Result<FirebaseTokenPayload>
    suspend fun refreshBatch(userId: String): Result<Unit>
    suspend fun refreshRooms(userId: String): Result<Unit>
    suspend fun refreshRoom(userId: String, roomId: String): Result<Unit>
    suspend fun refreshMyReports(userId: String): Result<Unit>
    suspend fun syncRealtimeAndDevice(userId: String): Result<Unit>

    fun observeUserAccount(userId: String): Flow<UserAccount?>
    fun observeBatchProfiles(userId: String): Flow<List<BatchProfile>>
    fun observeMatches(userId: String): Flow<List<MatchRecord>>
    fun observeMessages(userId: String, matchId: String): Flow<List<ChatMessage>>
    fun observeMyReports(userId: String): Flow<List<SafetyReport>>

    suspend fun requestPhoneOtp(userId: String, phoneNumber: String): Result<PhoneOtpChallenge>
    suspend fun verifyPhoneAndConfirmAdult(
        userId: String,
        phoneNumber: String,
        otpCode: String
    ): Result<Unit>
    suspend fun blockUnderageAccount(
        userId: String,
        phoneNumber: String,
        otpCode: String = ""
    ): Result<Unit>
    suspend fun submitSelfieForVerification(userId: String, image: EncodedImage?): Result<Unit>
    suspend fun refreshVerificationStatus(userId: String): Result<SelfieStatus>
    suspend fun saveWizardDraft(account: UserAccount): Result<Unit>
    suspend fun lockProfileAndGenerateBatch(account: UserAccount): Result<Unit>
    suspend fun performLifetimeReset(userId: String): Result<Unit>
    suspend fun updateHiddenPhotoUri(userId: String, photoUri: String): Result<Unit>
    suspend fun decideOnCandidate(
        userId: String,
        candidate: BatchProfile,
        interested: Boolean,
        activeInterestCount: Int,
        activeMatchCount: Int
    ): Result<String?>

    suspend fun markMatchRevealSeen(userId: String, matchId: String): Result<Unit>

    // Introduction Room tools (Section 9)
    suspend fun sendShortNote(userId: String, match: MatchRecord, body: String): Result<NoteGuardResult>
    suspend fun sendQuestionCard(
        userId: String,
        match: MatchRecord,
        promptCode: String,
        promptText: String
    ): Result<Unit>
    suspend fun sendPhotoRequestCard(userId: String, match: MatchRecord): Result<Unit>
    suspend fun respondToPhotoRequest(
        userId: String,
        match: MatchRecord,
        cardId: String,
        response: String
    ): Result<Unit>
    suspend fun sendOneTimePhoto(userId: String, match: MatchRecord, image: EncodedImage): Result<Unit>
    suspend fun openOneTimePhoto(userId: String, card: ChatMessage): Result<EncodedImage?>
    suspend fun requestMoreTime(userId: String, match: MatchRecord): Result<Unit>
    suspend fun respondToTimeExtension(
        userId: String,
        match: MatchRecord,
        cardId: String,
        agree: Boolean
    ): Result<Unit>

    // Private Stand, Handover, Cooling-off & Deletion (Section 10)
    suspend fun updatePrivateStand(
        userId: String,
        match: MatchRecord,
        choice: PrivateStandChoice
    ): Result<Unit>
    suspend fun confirmHandover(
        userId: String,
        match: MatchRecord,
        contactToShare: String
    ): Result<Unit>
    suspend fun restoreFromCoolingOff(userId: String): Result<Unit>
    suspend fun deleteAccountPermanently(userId: String): Result<Unit>
    suspend fun evaluateRoomClock(userId: String, match: MatchRecord): Result<Unit>
    suspend fun checkCoolingOffDaySixReminder(account: UserAccount)

    suspend fun submitSafetyReport(
        userId: String,
        targetCode: String,
        targetDisplayName: String,
        surface: ReportSurface,
        categoryCode: String,
        categoryLabel: String,
        zeroTolerance: Boolean,
        details: String,
        batchCandidateId: String? = null,
        matchId: String? = null
    ): Result<Boolean>
}

class MatchLockRepository(
    context: Context,
    private val dao: MatchLockDao = AppDatabase.getInstance(context).matchLockDao(),
    private val notificationPrefsStore: NotificationSettingsSource = NotificationPreferencesStore(context),
    private val notifier: PlatformNotifier = MatchLockNotifier(context, notificationPrefsStore),
    private val firebaseRelay: RealtimeRelayClient = FirebaseRelayManager(context.applicationContext),
    private val selfieVerifier: SelfieImageVerifier = AndroidSelfieImageVerifier()
) : MatchLockDataSource {

    private val appContext = context.applicationContext
    private val activeUidKey = stringPreferencesKey("active_user_id")
    private val sanctumTokenKey = stringPreferencesKey("sanctum_token")
    private val relayScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val processedRelayEvents = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var configInitialized: Boolean = false

    private val remote = RemoteSyncDelegate(
        appContext = appContext,
        baseUrlProvider = { ApiDefaults.LIVE_BASE_URL },
        tokenProvider = {
            ensureConfigLoaded()
            cachedToken
        }
    )

    private fun ensureConfigLoaded() {
        if (!configInitialized) {
            runBlocking {
                val prefs = appContext.sessionDataStore.data.first()
                cachedToken = prefs[sanctumTokenKey]?.takeIf { it.isNotBlank() }
                configInitialized = true
            }
        }
    }

    override val activeUserIdFlow: Flow<String?> =
        appContext.sessionDataStore.data.map { prefs -> prefs[activeUidKey]?.takeIf { it.isNotBlank() } }

    override val lookupCatalogFlow: StateFlow<LookupCatalogState> = remote.lookupCatalog

    override val notificationPrefsFlow: Flow<NotificationPreferences> =
        notificationPrefsStore.preferencesFlow

    override suspend fun refreshLookups(): Result<LookupCatalogState> {
        ensureConfigLoaded()
        return remote.refreshLookups()
    }

    override suspend fun loadDistrictsForRegion(regionCode: String): Result<List<DistrictItem>> {
        ensureConfigLoaded()
        return remote.loadDistricts(regionCode)
    }

    override suspend fun searchCitiesInDistrict(districtCode: String, query: String): Result<List<CityItem>> {
        ensureConfigLoaded()
        return remote.searchCities(districtCode, query)
    }

    override suspend fun submitMissingCity(districtCode: String, name: String): Result<CityItem> {
        ensureConfigLoaded()
        return remote.submitMissingCity(districtCode, name)
    }

    override suspend fun updateNotificationPreferences(
        transform: (NotificationPreferences) -> NotificationPreferences
    ): Result<Unit> = runCatching {
        ensureConfigLoaded()
        notificationPrefsStore.update(transform)
        val prefs = notificationPrefsStore.current()
        val fcmToken = notificationPrefsStore.getSavedFcmToken() ?: firebaseRelay.fetchFcmToken()
        if (!cachedToken.isNullOrBlank() && !fcmToken.isNullOrBlank()) {
            notificationPrefsStore.saveFcmToken(fcmToken)
            remote.registerDevice(
                fcmToken = fcmToken,
                matchesEnabled = prefs.matchesEnabled,
                roomActivityEnabled = prefs.roomActivityEnabled,
                interestsAndBatchesEnabled = prefs.interestsAndBatchesEnabled,
                roomClockEnabled = prefs.roomClockEnabled
            )
        }
    }

    override fun sendSampleNotification(): Boolean = notifier.sendSampleTestNotification()

    override suspend fun signUpWithEmail(
        displayName: String,
        email: String,
        password: String
    ): Result<String> = runCatching {
        ensureConfigLoaded()
        val cleanName = displayName.trim()
        val cleanEmail = email.trim().lowercase()
        require(cleanName.length >= 2) { "Please enter your name (at least 2 characters)." }
        require(cleanEmail.contains("@") && cleanEmail.contains(".")) { "Please enter a valid email address." }
        require(password.length >= 6) { "Password must be at least 6 characters." }

        remote.refreshLookups()
        val (auth, entity) = remote.register(cleanName, cleanEmail, password).getOrThrow()
        cachedToken = auth.token
        dao.upsertUser(entity)
        appContext.sessionDataStore.edit {
            it[activeUidKey] = entity.userId
            it[sanctumTokenKey] = auth.token
        }
        relayScope.launch {
            runCatching { syncRealtimeAndDevice(entity.userId) }
        }
        entity.userId
    }

    override suspend fun signInWithEmail(email: String, password: String): Result<String> = runCatching {
        ensureConfigLoaded()
        val cleanEmail = email.trim().lowercase()
        require(cleanEmail.isNotBlank()) { "Please enter your email address." }
        require(password.isNotBlank()) { "Please enter your password." }

        remote.refreshLookups()
        val (auth, entity) = remote.login(cleanEmail, password).getOrThrow()
        cachedToken = auth.token
        dao.upsertUser(entity)
        appContext.sessionDataStore.edit {
            it[activeUidKey] = entity.userId
            it[sanctumTokenKey] = auth.token
        }
        if (entity.profileLocked) {
            runCatching { refreshBatch(entity.userId) }
            runCatching { refreshRooms(entity.userId) }
        }
        runCatching { refreshMyReports(entity.userId) }
        relayScope.launch {
            runCatching { syncRealtimeAndDevice(entity.userId) }
        }
        entity.userId
    }

    override suspend fun signOut(): Result<Unit> = runCatching {
        ensureConfigLoaded()
        firebaseRelay.stopAll(signOutAuth = true)
        processedRelayEvents.clear()
        remote.logoutBestEffort()
        cachedToken = null
        appContext.sessionDataStore.edit {
            it.remove(activeUidKey)
            it.remove(sanctumTokenKey)
        }
    }

    override suspend fun refreshUserProfile(userId: String): Result<UserAccount> = runCatching {
        ensureConfigLoaded()
        val existing = dao.getUserById(userId)
        val merged = remote.fetchMe(existing).getOrThrow()
        dao.upsertUser(merged)
        merged.toDomain()
    }

    override suspend fun refreshFirebaseCustomToken(userId: String): Result<FirebaseTokenPayload> = runCatching {
        ensureConfigLoaded()
        val payload = remote.refreshFirebaseToken().getOrThrow()
        val existing = dao.getUserById(userId)
        val resolvedUid = payload.firebaseUid.ifBlank {
            MatchLockApiMapper.extractUidFromCustomToken(payload.customToken)
                ?: existing?.firebaseUid
                ?: ""
        }
        if (existing != null && payload.customToken.isNotBlank()) {
            dao.upsertUser(
                existing.copy(
                    firebaseCustomToken = payload.customToken,
                    firebaseUid = resolvedUid,
                    updatedAtMillis = PlatformClock.nowMillis()
                )
            )
        }
        if (payload.customToken.isNotBlank()) {
            firebaseRelay.ensureSignedIn(payload.customToken, resolvedUid)
            syncRoomListenersForCurrentUser(userId)
        }
        payload
    }

    override suspend fun refreshBatch(userId: String): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val profiles = remote.fetchBatch(userId).getOrThrow()
        dao.clearBatchProfiles(userId)
        dao.insertBatchProfiles(profiles)
    }

    override suspend fun refreshRooms(userId: String): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val existingById = dao.getMatchesForUser(userId).associateBy { it.id }
        val serverRooms = remote.fetchRooms(userId, existingById).getOrThrow()
        serverRooms.forEach { room ->
            dao.upsertMatch(room)
            if (room.status == MatchStatus.CLOSED.name) {
                wipeMatchMessagesAndPhotos(userId, room.id)
            } else {
                ensureInitialRoomGuidance(userId, room)
            }
        }
        syncRoomListenersForCurrentUser(userId)
    }

    override suspend fun refreshRoom(userId: String, roomId: String): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val existing = dao.getMatchById(roomId, userId)
        val updated = remote.fetchRoom(userId, roomId, existing).getOrThrow()
        dao.upsertMatch(updated)
        if (updated.status == MatchStatus.CLOSED.name) {
            wipeMatchMessagesAndPhotos(userId, updated.id)
        } else {
            ensureInitialRoomGuidance(userId, updated)
        }
        syncRoomListenersForCurrentUser(userId)
    }

    override suspend fun refreshMyReports(userId: String): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val serverReports = remote.fetchMyReports(userId).getOrThrow()
        dao.clearReports(userId)
        if (serverReports.isNotEmpty()) {
            dao.insertReports(serverReports)
        }
    }

    override suspend fun syncRealtimeAndDevice(userId: String): Result<Unit> = runCatching {
        ensureConfigLoaded()
        if (cachedToken.isNullOrBlank()) return@runCatching
        var user = dao.getUserById(userId) ?: return@runCatching
        if (user.firebaseCustomToken.isBlank() || user.firebaseUid.isBlank()) {
            runCatching { refreshFirebaseCustomToken(userId) }
            user = dao.getUserById(userId) ?: user
        }
        val signedIn = firebaseRelay.ensureSignedIn(user.firebaseCustomToken, user.firebaseUid)
        if (signedIn) {
            syncRoomListenersForCurrentUser(userId)
        }
        val fcmToken = firebaseRelay.fetchFcmToken()
            ?: notificationPrefsStore.getSavedFcmToken()
        if (!fcmToken.isNullOrBlank()) {
            notificationPrefsStore.saveFcmToken(fcmToken)
            val prefs = notificationPrefsStore.current()
            remote.registerDevice(
                fcmToken = fcmToken,
                matchesEnabled = prefs.matchesEnabled,
                roomActivityEnabled = prefs.roomActivityEnabled,
                interestsAndBatchesEnabled = prefs.interestsAndBatchesEnabled,
                roomClockEnabled = prefs.roomClockEnabled
            )
        }
    }

    override fun observeUserAccount(userId: String): Flow<UserAccount?> =
        dao.observeUserAccount(userId).map { it?.toDomain() }

    override fun observeBatchProfiles(userId: String): Flow<List<BatchProfile>> =
        dao.observeBatchProfiles(userId).map { list -> list.map { it.toDomain() } }

    override fun observeMatches(userId: String): Flow<List<MatchRecord>> =
        dao.observeMatches(userId).map { list -> list.map { it.toDomain() } }

    override fun observeMessages(userId: String, matchId: String): Flow<List<ChatMessage>> =
        dao.observeMessages(userId, matchId).map { list -> list.map { it.toDomain() } }

    override fun observeMyReports(userId: String): Flow<List<SafetyReport>> =
        dao.observeReports(userId).map { list -> list.map { it.toDomain() } }

    override suspend fun requestPhoneOtp(userId: String, phoneNumber: String): Result<PhoneOtpChallenge> = runCatching {
        ensureConfigLoaded()
        val trimmed = phoneNumber.trim()
        require(trimmed.length in 9..24) { "Enter a valid Ghana mobile number." }
        remote.requestPhoneOtp(trimmed).getOrThrow()
    }

    override suspend fun verifyPhoneAndConfirmAdult(
        userId: String,
        phoneNumber: String,
        otpCode: String
    ): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val user = dao.getUserById(userId) ?: error("Account not found")
        val trimmed = phoneNumber.trim()
        val cleanOtp = otpCode.trim()
        require(trimmed.length in 9..24) { "Enter a valid Ghana mobile number." }
        require(cleanOtp.length >= 6) { "Enter the 6-digit verification code sent to your phone." }

        val result = remote.verifyPhone(user, trimmed, cleanOtp, ageConfirmed = true)
        result.onFailure { err ->
            if (err is ApiException && err.errorCode == "AGE_BLOCKED") {
                dao.upsertUser(
                    user.copy(
                        underageBlocked = true,
                        ageConfirmed = false,
                        updatedAtMillis = PlatformClock.nowMillis()
                    )
                )
            }
        }
        val updated = result.getOrThrow()
        dao.upsertUser(updated.copy(phoneNumber = trimmed, phoneVerified = true, ageConfirmed = true))
    }

    override suspend fun blockUnderageAccount(
        userId: String,
        phoneNumber: String,
        otpCode: String
    ): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val user = dao.getUserById(userId) ?: error("Account not found")
        if (otpCode.isNotBlank()) {
            runCatching {
                remote.verifyPhone(user, phoneNumber.trim(), otpCode, ageConfirmed = false)
            }
        }
        dao.upsertUser(
            user.copy(
                phoneNumber = phoneNumber.trim().take(24),
                ageConfirmed = false,
                underageBlocked = true,
                updatedAtMillis = PlatformClock.nowMillis()
            )
        )
    }

    override suspend fun submitSelfieForVerification(userId: String, image: EncodedImage?): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val user = dao.getUserById(userId) ?: error("Account not found")
        require(image != null && !image.isEmpty) { "Please capture a live selfie photo before submitting." }
        val localCheck = selfieVerifier.verify(image)
        require(localCheck.isValid) { localCheck.message }
        val updated = remote.uploadSelfie(user, image).getOrThrow()
        dao.upsertUser(updated)
    }

    override suspend fun refreshVerificationStatus(userId: String): Result<SelfieStatus> = runCatching {
        ensureConfigLoaded()
        val user = dao.getUserById(userId) ?: error("Account not found")
        val updated = remote.fetchVerificationStatus(user).getOrThrow()
        dao.upsertUser(updated)
        val status = SelfieStatus.safeValueOf(updated.selfieStatus)
        if (status == SelfieStatus.APPROVED) {
            remote.fetchMe(updated).onSuccess { dao.upsertUser(it) }
        }
        status
    }

    override suspend fun saveWizardDraft(account: UserAccount): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val existing = dao.getUserById(account.userId) ?: error("Account not found")
        val updatedLocal = existing.copy(
            wizardStep = account.wizardStep.coerceIn(0L, 10L),
            displayName = account.displayName.trim().take(40),
            age = account.age.coerceIn(0L, 100L),
            gender = account.gender,
            interestedIn = account.interestedIn,
            neighborhood = account.neighborhood.take(80),
            regionCode = account.regionCode.take(60),
            regionName = account.regionName.take(80),
            districtCode = account.districtCode.take(60),
            districtName = account.districtName.take(80),
            cityId = account.cityId,
            cityName = account.cityName.take(80),
            cityStatus = account.cityStatus.take(30),
            faithPractice = account.faithPractice.take(80),
            faithHardFilter = account.faithHardFilter,
            childrenView = account.childrenView.take(80),
            childrenHardFilter = account.childrenHardFilter,
            familyInvolvement = account.familyInvolvement.take(80),
            fiveYearGoal = account.fiveYearGoal.take(120),
            lifestyleRhythm = account.lifestyleRhythm.take(120),
            habits = account.habits.take(80),
            relationshipExpectation = account.relationshipExpectation.take(120),
            dealbreaker = account.dealbreaker.take(180),
            bodyTypeText = account.bodyTypeText.take(60),
            priorityTopicsSerialized = account.priorityTopics.take(2).joinToString("|"),
            hiddenPhotoUri = account.hiddenPhotoUri.take(500),
            updatedAtMillis = PlatformClock.nowMillis()
        )
        dao.upsertUser(updatedLocal)

        val remoteSynced = remote.saveWizardDraft(updatedLocal, account).getOrThrow()
        dao.upsertUser(remoteSynced)
    }

    override suspend fun lockProfileAndGenerateBatch(account: UserAccount): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val existing = dao.getUserById(account.userId) ?: error("Account not found")
        require(account.displayName.isNotBlank()) { "Please enter your name before locking." }
        require(account.age >= 18L) { "Must be 18 or older." }

        val draftEntity = existing.copy(
            wizardStep = 7L,
            displayName = account.displayName.trim().take(40),
            age = account.age.coerceIn(18L, 100L),
            gender = account.gender,
            interestedIn = account.interestedIn,
            neighborhood = account.neighborhood.take(80),
            regionCode = account.regionCode,
            regionName = account.regionName,
            districtCode = account.districtCode,
            districtName = account.districtName,
            cityId = account.cityId,
            cityName = account.cityName,
            cityStatus = account.cityStatus,
            faithPractice = account.faithPractice,
            faithHardFilter = account.faithHardFilter,
            childrenView = account.childrenView,
            childrenHardFilter = account.childrenHardFilter,
            familyInvolvement = account.familyInvolvement,
            fiveYearGoal = account.fiveYearGoal,
            lifestyleRhythm = account.lifestyleRhythm,
            habits = account.habits,
            relationshipExpectation = account.relationshipExpectation,
            dealbreaker = account.dealbreaker,
            bodyTypeText = account.bodyTypeText,
            priorityTopicsSerialized = account.priorityTopics.take(2).joinToString("|"),
            hiddenPhotoUri = account.hiddenPhotoUri.take(500),
            updatedAtMillis = PlatformClock.nowMillis()
        )
        val afterDraft = remote.saveWizardDraft(draftEntity, account).getOrThrow()
        val afterPhoto = if (
            afterDraft.snipPreviewStatus != "READY" &&
            account.hiddenPhotoUri.startsWith("content://")
        ) {
            remote.uploadHiddenPhoto(afterDraft, account.hiddenPhotoUri).getOrThrow().first
        } else {
            afterDraft
        }
        val lockedRemote = remote.lockProfile(afterPhoto).getOrThrow()
        val remoteBatch = remote.fetchBatch(lockedRemote.userId).getOrThrow()
        dao.upsertUser(lockedRemote.copy(cohortWaitlisted = remoteBatch.isEmpty()))
        dao.clearBatchProfiles(lockedRemote.userId)
        dao.insertBatchProfiles(remoteBatch)
        notifier.notifyNewCuratedBatch(remoteBatch.size, lockedRemote.cohortName)
    }

    override suspend fun performLifetimeReset(userId: String): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val existing = dao.getUserById(userId) ?: error("Account not found")
        require(!existing.lifetimeResetUsed) { "Lifetime reset has already been used." }

        val resetRemote = remote.lifetimeReset(existing).getOrThrow()
        dao.clearBatchProfiles(userId)
        dao.upsertUser(resetRemote)
    }

    override suspend fun updateHiddenPhotoUri(userId: String, photoUri: String): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val existing = dao.getUserById(userId) ?: error("Account not found")
        val (updated, _) = remote.uploadHiddenPhoto(existing, photoUri).getOrThrow()
        dao.upsertUser(updated)
    }

    override suspend fun decideOnCandidate(
        userId: String,
        candidate: BatchProfile,
        interested: Boolean,
        activeInterestCount: Int,
        activeMatchCount: Int
    ): Result<String?> = runCatching {
        ensureConfigLoaded()
        if (interested && activeInterestCount >= FieldLibrary.MAX_ACTIVE_INTERESTS) {
            throw IllegalStateException(
                "You have ${FieldLibrary.MAX_ACTIVE_INTERESTS} active interests in this batch. Keep choices considered."
            )
        }
        val decisionStr = if (interested) BatchDecision.INTERESTED.name else BatchDecision.PASSED.name

        val apiResult = remote.decideOnBatch(candidate.id, interested).getOrThrow()
        dao.updateBatchDecision(candidate.id, userId, decisionStr)
        if (apiResult.matched) {
            val now = PlatformClock.nowMillis()
            val matchId = apiResult.matchId ?: "${userId}_match_${candidate.candidateCode}"
            val roomEntity = MatchRecordEntity(
                id = matchId,
                userId = userId,
                candidateCode = apiResult.candidateCode ?: candidate.candidateCode,
                displayName = apiResult.roomPartnerName ?: candidate.displayName,
                age = apiResult.age ?: candidate.age,
                neighborhood = apiResult.neighborhood ?: candidate.neighborhood,
                snipPreviewUrl = candidate.snipPreviewUrl,
                revealPhotoUrl = apiResult.revealPhotoUrl.orEmpty(),
                compatibilityScore = apiResult.compatibilityScore ?: candidate.compatibilityScore,
                sharedGround = apiResult.sharedGround ?: candidate.sharedGround,
                status = MatchStatus.ACTIVE.name,
                contactSharedByMe = false,
                sharedPhoneNumber = "",
                theirSharedPhone = "",
                revealSeen = false,
                closureTipMessage = "",
                updatedAtMillis = now,
                roomCreatedAtMillis = apiResult.roomCreatedAtMs ?: now,
                roomTotalDays = apiResult.roomTotalDays ?: FieldLibrary.DEFAULT_ROOM_DAYS,
                simulatedDayOffset = 0,
                extensionUsed = false,
                myStand = PrivateStandChoice.KEEP_TALKING.name,
                partnerStand = PrivateStandChoice.KEEP_TALKING.name,
                bothReadyToConnect = false,
                photoRequestAcceptedByPartner = false,
                photoRequestAcceptedByMe = false,
                lastPhotoNoThanksAtMillis = 0L,
                handoverConfirmedByMe = false,
                handoverContactToShare = "",
                partnerHandoverContact = "",
                closureReason = ""
            )
            dao.upsertMatch(roomEntity)
            ensureInitialRoomGuidance(userId, roomEntity)
            runCatching { refreshRoom(userId, matchId) }
            syncRoomListenersForCurrentUser(userId)
            notifier.notifyMutualMatch(matchId, roomEntity.displayName)
            matchId
        } else {
            null
        }
    }

    private suspend fun ensureInitialRoomGuidance(
        userId: String,
        room: MatchRecordEntity
    ) {
        if (dao.getMessagesForMatch(userId, room.id).isNotEmpty()) return
        val baseTime = room.roomCreatedAtMillis.takeIf { it > 0L } ?: PlatformClock.nowMillis()
        val groundPrefix = room.sharedGround.takeIf { it.isNotBlank() }?.let { "$it " } ?: ""
        dao.insertMessage(
            ChatMessageEntity(
                id = "sys_ground_${room.id}",
                userId = userId,
                matchId = room.id,
                senderRole = "SYSTEM",
                body = "${groundPrefix}Keep conversations here until you both decide. Never share contact details early or send money.",
                createdAtMillis = baseTime,
                type = RoomCardType.SYSTEM_SHARED_GROUND.name
            )
        )
        dao.insertMessage(
            ChatMessageEntity(
                id = "sys_day1_${room.id}",
                userId = userId,
                matchId = room.id,
                senderRole = "SYSTEM",
                body = "Day 1 of ${room.roomTotalDays} · Guided Introduction Room opened. Both profiles and photos revealed together.",
                createdAtMillis = baseTime + 10L,
                type = RoomCardType.SYSTEM_DAY_MARKER.name
            )
        )
    }

    override suspend fun markMatchRevealSeen(userId: String, matchId: String): Result<Unit> = runCatching {
        ensureConfigLoaded()
        remote.markRevealSeen(matchId).getOrThrow()
        dao.markMatchRevealSeen(matchId, userId, PlatformClock.nowMillis())
    }

    override suspend fun sendShortNote(
        userId: String,
        match: MatchRecord,
        body: String
    ): Result<NoteGuardResult> = runCatching {
        ensureConfigLoaded()
        require(match.resolvedStatus() != MatchStatus.CLOSED) { "This room has already closed." }
        val trimmed = body.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= FieldLibrary.MAX_SHORT_NOTE_LENGTH) {
            "Short notes must be 1 to ${FieldLibrary.MAX_SHORT_NOTE_LENGTH} characters."
        }

        val guardResult = ExitGuard.inspectNote(trimmed)
        if (guardResult != NoteGuardResult.Allowed) {
            return@runCatching guardResult
        }

        val apiResult = remote.sendShortNote(match.id, trimmed)
        val err = apiResult.exceptionOrNull()
        if (err is ApiException) {
            when (err.errorCode) {
                "EXIT_GUARD_CONTACT_BLOCKED" -> return@runCatching NoteGuardResult.BlockedContactOrLink(err.message)
                "EXIT_GUARD_MONEY_FLAGGED" -> return@runCatching NoteGuardResult.FlaggedMoneyRequest(err.message)
            }
        }
        val mutation = apiResult.getOrThrow()
        val createdAt = mutation.createdAtMs
        dao.insertMessage(
            ChatMessageEntity(
                id = mutation.cardId.ifBlank { "msg_${shortId()}" },
                userId = userId,
                matchId = match.id,
                senderRole = "ME",
                body = trimmed,
                createdAtMillis = createdAt,
                type = RoomCardType.SHORT_NOTE.name
            )
        )

        val answeredId = mutation.answeredQuestionId
        if (!answeredId.isNullOrBlank()) {
            val existingQ = dao.getMessageById(answeredId, userId)
            if (existingQ != null) {
                dao.updateMessageCardState(
                    messageId = existingQ.id,
                    userId = userId,
                    cardStatus = "ANSWERED",
                    secondaryText = trimmed,
                    photoPath = ""
                )
            }
        } else {
            val openPartnerQuestion = dao.getMessagesForMatch(userId, match.id).lastOrNull {
                it.senderRole == "PARTNER" &&
                    it.type == RoomCardType.QUESTION_CARD.name &&
                    it.cardStatus == "WAITING"
            }
            if (openPartnerQuestion != null) {
                dao.updateMessageCardState(
                    messageId = openPartnerQuestion.id,
                    userId = userId,
                    cardStatus = "ANSWERED",
                    secondaryText = trimmed,
                    photoPath = ""
                )
            }
        }

        dao.updateMatchStatus(match.id, userId, match.status, createdAt)
        NoteGuardResult.Allowed
    }

    override suspend fun sendQuestionCard(
        userId: String,
        match: MatchRecord,
        promptCode: String,
        promptText: String
    ): Result<Unit> = runCatching {
        ensureConfigLoaded()
        require(match.resolvedStatus() != MatchStatus.CLOSED) { "This room is closed." }
        val existing = dao.getMessagesForMatch(userId, match.id)
        val hasOpenQuestion = existing.any {
            it.senderRole == "ME" &&
                it.type == RoomCardType.QUESTION_CARD.name &&
                it.cardStatus == "WAITING"
        }
        require(!hasOpenQuestion) {
            "You already have an open question waiting for ${match.displayName}'s reply."
        }

        val mutation = remote.sendQuestionCard(match.id, promptCode).getOrThrow()
        dao.insertMessage(
            ChatMessageEntity(
                id = mutation.cardId.ifBlank { "msg_${shortId()}" },
                userId = userId,
                matchId = match.id,
                senderRole = "ME",
                body = mutation.promptText.ifBlank { promptText },
                createdAtMillis = mutation.createdAtMs,
                type = RoomCardType.QUESTION_CARD.name,
                cardStatus = mutation.cardStatus.ifBlank { "WAITING" }
            )
        )
    }

    override suspend fun sendPhotoRequestCard(userId: String, match: MatchRecord): Result<Unit> = runCatching {
        ensureConfigLoaded()
        require(match.resolvedStatus() != MatchStatus.CLOSED) { "This room is closed." }
        val now = PlatformClock.nowMillis()
        val existing = dao.getMessagesForMatch(userId, match.id)
        val hasOpenRequest = existing.any {
            it.type == RoomCardType.PHOTO_REQUEST_CARD.name && it.cardStatus == "WAITING"
        }
        require(!hasOpenRequest) { "There is already an open photo request in this room." }

        if (match.lastPhotoNoThanksAtMillis > 0L &&
            (now - match.lastPhotoNoThanksAtMillis) < FieldLibrary.PHOTO_REQUEST_COOLDOWN_MS
        ) {
            throw IllegalStateException("After \"No thanks\", a photo request cannot be sent again for 24 hours.")
        }

        val mutation = remote.sendPhotoRequest(match.id).getOrThrow()
        dao.insertMessage(
            ChatMessageEntity(
                id = mutation.cardId.ifBlank { "msg_${shortId()}" },
                userId = userId,
                matchId = match.id,
                senderRole = "ME",
                body = "Asked ${match.displayName} for a live one-time photo.",
                createdAtMillis = mutation.createdAtMs,
                type = RoomCardType.PHOTO_REQUEST_CARD.name,
                cardStatus = mutation.cardStatus.ifBlank { "WAITING" }
            )
        )
    }

    override suspend fun respondToPhotoRequest(
        userId: String,
        match: MatchRecord,
        cardId: String,
        response: String
    ): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val current = dao.getMatchById(match.id, userId) ?: error("Match not found")
        val mutation = remote.respondToPhotoRequest(match.id, cardId, response).getOrThrow()
        val resolvedStatus = mutation.cardStatus.ifBlank { response }
        val now = PlatformClock.nowMillis()
        when (resolvedStatus) {
            "ACCEPTED" -> {
                dao.updateMessageCardState(cardId, userId, "ACCEPTED", "Yes, take one", "")
                dao.upsertMatch(current.copy(photoRequestAcceptedByMe = true, updatedAtMillis = now))
            }
            "NOT_NOW" -> {
                dao.updateMessageCardState(cardId, userId, "NOT_NOW", "Not now", "")
            }
            "NO_THANKS" -> {
                dao.updateMessageCardState(cardId, userId, "NO_THANKS", "No thanks", "")
                dao.upsertMatch(current.copy(lastPhotoNoThanksAtMillis = now, updatedAtMillis = now))
            }
        }
    }

    override suspend fun sendOneTimePhoto(
        userId: String,
        match: MatchRecord,
        image: EncodedImage
    ): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val current = dao.getMatchById(match.id, userId) ?: error("Match not found")
        require(current.status != MatchStatus.CLOSED.name) { "This room is closed." }
        require(current.photoRequestAcceptedByMe || current.photoRequestAcceptedByPartner) {
            "One-time photos can only be sent after a photo request is accepted."
        }

        val uploaded = remote.uploadOneTimePhoto(match.id, image).getOrThrow()
        dao.insertMessage(
            ChatMessageEntity(
                id = uploaded.cardId.ifBlank { "msg_${shortId()}" },
                userId = userId,
                matchId = match.id,
                senderRole = "ME",
                body = "One-time live photo",
                createdAtMillis = uploaded.createdAtMs,
                type = RoomCardType.VIEW_ONCE_PHOTO_CARD.name,
                cardStatus = uploaded.cardStatus.ifBlank { "UNOPENED" },
                secondaryText = if (uploaded.flaggedExplicit) "Auto-protected" else "",
                photoPath = "",
                photoId = uploaded.photoId,
                flaggedExplicit = uploaded.flaggedExplicit
            )
        )

        dao.upsertMatch(
            current.copy(
                photoRequestAcceptedByMe = false,
                photoRequestAcceptedByPartner = false,
                updatedAtMillis = uploaded.createdAtMs
            )
        )
    }

    override suspend fun openOneTimePhoto(userId: String, card: ChatMessage): Result<EncodedImage?> = runCatching {
        ensureConfigLoaded()
        require(card.cardStatus != "OPENED") { "This one-time photo has already been opened and deleted." }
        val photoId = card.photoId.ifBlank { card.id }
        val openResult = remote.openOneTimePhoto(card.matchId, photoId)
        val err = openResult.exceptionOrNull()
        if (err is ApiException && err.errorCode == "ONE_TIME_PHOTO_CONSUMED") {
            dao.updateMessageCardState(card.id, userId, "OPENED", "Opened · Photo deleted", "")
        }
        val payload = openResult.getOrThrow()
        val encodedImage = if (payload.jpegBytes.isNotEmpty()) {
            EncodedImage(
                bytes = payload.jpegBytes,
                mimeType = "image/jpeg",
                fileName = "view_once_${photoId}.jpg"
            )
        } else {
            null
        }
        dao.updateMessageCardState(card.id, userId, "OPENED", "Opened · Photo deleted", "")
        encodedImage
    }

    override suspend fun requestMoreTime(userId: String, match: MatchRecord): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val current = dao.getMatchById(match.id, userId) ?: error("Match not found")
        require(!current.extensionUsed) { "Only one 3-day extension can be requested per room." }
        val existing = dao.getMessagesForMatch(userId, match.id)
        require(existing.none { it.type == RoomCardType.TIME_EXTENSION_CARD.name }) {
            "A time extension request was already made in this room."
        }

        val mutation = remote.requestTimeExtension(match.id).getOrThrow()
        dao.insertMessage(
            ChatMessageEntity(
                id = mutation.cardId.ifBlank { "msg_${shortId()}" },
                userId = userId,
                matchId = match.id,
                senderRole = "ME",
                body = "Proposed adding ${FieldLibrary.EXTENSION_DAYS} days to this room.",
                createdAtMillis = mutation.createdAtMs,
                type = RoomCardType.TIME_EXTENSION_CARD.name,
                cardStatus = mutation.cardStatus.ifBlank { "WAITING" }
            )
        )
        dao.upsertMatch(current.copy(extensionUsed = true, updatedAtMillis = mutation.createdAtMs))
    }

    override suspend fun respondToTimeExtension(
        userId: String,
        match: MatchRecord,
        cardId: String,
        agree: Boolean
    ): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val current = dao.getMatchById(match.id, userId) ?: error("Match not found")
        val result = remote.respondToTimeExtension(match.id, cardId, agree).getOrThrow()
        val now = PlatformClock.nowMillis()
        if (agree || result.cardStatus == "AGREED") {
            dao.updateMessageCardState(cardId, userId, "AGREED", "Agreed · +3 days added", "")
            dao.upsertMatch(
                current.copy(
                    roomTotalDays = result.roomTotalDays.coerceAtLeast(FieldLibrary.DEFAULT_ROOM_DAYS + FieldLibrary.EXTENSION_DAYS),
                    extensionUsed = true,
                    updatedAtMillis = now
                )
            )
        } else {
            dao.updateMessageCardState(cardId, userId, "NOT_NEEDED", "Not needed", "")
            dao.upsertMatch(current.copy(extensionUsed = true, updatedAtMillis = now))
        }
    }

    override suspend fun updatePrivateStand(
        userId: String,
        match: MatchRecord,
        choice: PrivateStandChoice
    ): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val current = dao.getMatchById(match.id, userId) ?: error("Match not found")
        val result = remote.updatePrivateStand(match.id, choice.name).getOrThrow()
        val now = PlatformClock.nowMillis()

        if (choice == PrivateStandChoice.NOT_WORKING || result.roomStatus == MatchStatus.CLOSED.name) {
            closeRoomKindly(
                userId = userId,
                match = current,
                reason = "NOT_WORKING",
                tip = "This introduction room has closed kindly. All messages and photos have been permanently deleted. You remain active and can return to your batches right away."
            )
            syncRoomListenersForCurrentUser(userId)
            notifier.cancelRoomNotifications(current.id)
            notifier.notifyRoomMilestone(
                matchId = current.id,
                title = "Introduction room closed",
                body = "Your room with ${current.displayName} closed kindly. All notes and photos were deleted."
            )
        } else {
            val updated = current.copy(
                myStand = result.myStand.ifBlank { choice.name },
                bothReadyToConnect = result.bothReadyToConnect,
                partnerStand = if (result.bothReadyToConnect) {
                    PrivateStandChoice.READY_TO_CONNECT.name
                } else {
                    current.partnerStand
                },
                updatedAtMillis = now
            )
            dao.upsertMatch(updated)
        }
    }

    override suspend fun confirmHandover(
        userId: String,
        match: MatchRecord,
        contactToShare: String
    ): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val cleaned = contactToShare.trim()
        require(cleaned.length >= 6) { "Enter a valid WhatsApp number or wa.me link to share." }
        val current = dao.getMatchById(match.id, userId) ?: error("Match not found")
        val user = dao.getUserById(userId) ?: error("Account not found")
        val now = PlatformClock.nowMillis()

        val result = remote.submitHandover(match.id, cleaned).getOrThrow()
        val myShared = result.myContact.ifBlank { cleaned }

        if (!result.handoverCompleted) {
            dao.upsertMatch(
                current.copy(
                    handoverConfirmedByMe = true,
                    handoverContactToShare = myShared,
                    contactSharedByMe = true,
                    sharedPhoneNumber = myShared,
                    bothReadyToConnect = true,
                    updatedAtMillis = now
                )
            )
            return@runCatching
        }

        val partnerContact = result.partnerContact
        wipeMatchMessagesAndPhotos(userId, match.id)

        dao.upsertMatch(
            current.copy(
                status = MatchStatus.CLOSED.name,
                handoverConfirmedByMe = true,
                handoverContactToShare = myShared,
                partnerHandoverContact = partnerContact,
                theirSharedPhone = partnerContact,
                closureReason = "HANDOVER_COMPLETE",
                closureTipMessage = "Both of you chose Ready to connect. Your room messages and photos were permanently deleted upon handover.",
                updatedAtMillis = now
            )
        )

        val excluded = (user.excludedCandidateCodesSerialized.split("|").filter { it.isNotBlank() } + current.candidateCode).distinct()
        val endsAt = if (result.coolingOffEndsAtMs > 0L) {
            result.coolingOffEndsAtMs
        } else {
            now + FieldLibrary.COOLING_OFF_DAYS * RoomClockHelper.DAY_MILLIS
        }
        dao.upsertUser(
            user.copy(
                coolingOffActive = true,
                coolingOffStartedAtMillis = now,
                coolingOffEndsAtMillis = endsAt,
                handoverPartnerName = result.partnerName.ifBlank { current.displayName },
                handoverPartnerContact = partnerContact,
                handoverMyContact = myShared,
                excludedCandidateCodesSerialized = excluded.joinToString("|"),
                updatedAtMillis = now
            )
        )
        syncRoomListenersForCurrentUser(userId)
        notifier.cancelRoomNotifications(match.id)
        notifier.notifyRoomMilestone(
            matchId = match.id,
            title = "Handover complete",
            body = "Room notes and photos with ${match.displayName} were permanently deleted."
        )
    }

    override suspend fun restoreFromCoolingOff(userId: String): Result<Unit> = runCatching {
        ensureConfigLoaded()
        val user = dao.getUserById(userId) ?: error("Account not found")
        val (restored, _) = remote.restoreCoolingOff(user).getOrThrow()
        dao.upsertUser(restored)
        runCatching { refreshBatch(userId) }
        runCatching { refreshRooms(userId) }
        relayScope.launch {
            runCatching { syncRealtimeAndDevice(userId) }
        }
    }

    override suspend fun deleteAccountPermanently(userId: String): Result<Unit> = runCatching {
        ensureConfigLoaded()
        remote.deleteAccount().getOrThrow()
        firebaseRelay.stopAll(signOutAuth = true)
        processedRelayEvents.clear()
        wipeUserAccountCompletely(userId)
        cachedToken = null
        appContext.sessionDataStore.edit {
            it.remove(activeUidKey)
            it.remove(sanctumTokenKey)
        }
    }

    override suspend fun evaluateRoomClock(userId: String, match: MatchRecord): Result<Unit> = runCatching {
        ensureConfigLoaded()
        runCatching { refreshRoom(userId, match.id) }
        val current = dao.getMatchById(match.id, userId) ?: return@runCatching
        if (current.status == MatchStatus.CLOSED.name) return@runCatching

        val currentDay = RoomClockHelper.currentDay(current.roomCreatedAtMillis, current.simulatedDayOffset)
        val existing = dao.getMessagesForMatch(userId, match.id)
        val halfwayDay = (current.roomTotalDays + 1) / 2
        val twoDaysLeftDay = (current.roomTotalDays - 2).coerceAtLeast(1)

        if (currentDay >= halfwayDay && existing.none { it.body.contains("Halfway through") }) {
            dao.insertMessage(
                ChatMessageEntity(
                    id = "sys_halfway_${current.id}",
                    userId = userId,
                    matchId = match.id,
                    senderRole = "SYSTEM",
                    body = "Halfway through your room (Day $currentDay of ${current.roomTotalDays}). Use \"Where I stand\" privately whenever you feel clear.",
                    createdAtMillis = PlatformClock.nowMillis(),
                    type = RoomCardType.SYSTEM_DAY_MARKER.name
                )
            )
            notifier.notifyRoomMilestone(
                matchId = current.id,
                title = "Halfway through your room",
                body = "Day $currentDay of ${current.roomTotalDays} with ${current.displayName}. Use Where I stand whenever you feel clear."
            )
        }
        if (currentDay >= twoDaysLeftDay && existing.none { it.body.contains("Two days left") }) {
            dao.insertMessage(
                ChatMessageEntity(
                    id = "sys_2days_${current.id}",
                    userId = userId,
                    matchId = match.id,
                    senderRole = "SYSTEM",
                    body = "Two days left in your room. Near the end, both people decide — if nobody decides, the room closes kindly on its own.",
                    createdAtMillis = PlatformClock.nowMillis() + 5L,
                    type = RoomCardType.SYSTEM_DAY_MARKER.name
                )
            )
            notifier.notifyRoomMilestone(
                matchId = current.id,
                title = "Two days left with ${current.displayName}",
                body = "Near the end, both decide — if nobody decides, the room closes kindly on its own."
            )
        }
    }

    override suspend fun checkCoolingOffDaySixReminder(account: UserAccount) {
        if (account.coolingOffActive && account.coolingOffStartedAtMillis > 0L &&
            RoomClockHelper.coolingOffDay(account.coolingOffStartedAtMillis) >= 6
        ) {
            notifier.notifyCoolingOffDaySix()
        }
    }

    override suspend fun submitSafetyReport(
        userId: String,
        targetCode: String,
        targetDisplayName: String,
        surface: ReportSurface,
        categoryCode: String,
        categoryLabel: String,
        zeroTolerance: Boolean,
        details: String,
        batchCandidateId: String?,
        matchId: String?
    ): Result<Boolean> = runCatching {
        ensureConfigLoaded()
        val recentMsgs = if (!matchId.isNullOrBlank()) {
            dao.getMessagesForMatch(userId, matchId).takeLast(10)
        } else {
            emptyList()
        }
        val recentContext = recentMsgs.map { msg ->
            ReportContextItem(
                senderRole = msg.senderRole,
                cardType = msg.type,
                body = msg.body.take(300),
                createdAtMs = msg.createdAtMillis
            )
        }
        val request = CreateReportRequest(
            targetCode = targetCode.ifBlank { "unknown_target" }.take(64),
            surface = surface.name,
            categoryCode = categoryCode,
            details = details.trim().take(400).takeIf { it.isNotEmpty() },
            batchCandidateId = batchCandidateId,
            roomId = matchId,
            recentContext = recentContext.takeIf { it.isNotEmpty() }
        )
        val serverResult = remote.submitReport(request).getOrThrow()
        val triggered = serverResult.zeroToleranceTriggered || zeroTolerance
        val moderationStatus = serverResult.moderationStatus.ifBlank {
            if (triggered) "AUTO_SUSPENDED_PENDING_REVIEW" else "QUEUED_FOR_REVIEW"
        }

        val evidence = recentMsgs
            .joinToString("\n") { "[${it.senderRole}/${it.type}] ${it.body}" }
            .take(1500)

        dao.insertReport(
            SafetyReportEntity(
                id = serverResult.reportId.ifBlank { "rep_${shortId()}" },
                reporterUid = userId,
                targetCode = targetCode.ifBlank { "unknown_target" }.take(64),
                targetDisplayName = targetDisplayName.ifBlank { "Member" }.take(60),
                surface = surface.name,
                category = categoryLabel.ifBlank { categoryCode },
                details = details.trim().take(400),
                zeroToleranceTriggered = triggered,
                moderationStatus = moderationStatus,
                createdAtMillis = PlatformClock.nowMillis(),
                evidenceSnapshot = evidence
            )
        )
        if (!batchCandidateId.isNullOrBlank()) {
            dao.updateBatchDecision(batchCandidateId, userId, BatchDecision.PASSED.name)
        }
        if (!matchId.isNullOrBlank()) {
            val match = dao.getMatchById(matchId, userId)
            if (match != null) {
                closeRoomKindly(
                    userId = userId,
                    match = match,
                    reason = "REPORTED",
                    tip = "This room was closed following a safety report. Moderation evidence is retained separately from user chat data."
                )
            }
            syncRoomListenersForCurrentUser(userId)
            notifier.cancelRoomNotifications(matchId)
        }
        runCatching { refreshMyReports(userId) }
        triggered
    }

    private suspend fun syncRoomListenersForCurrentUser(userId: String) {
        val user = dao.getUserById(userId) ?: return
        val firebaseUid = user.firebaseUid.ifBlank {
            MatchLockApiMapper.extractUidFromCustomToken(user.firebaseCustomToken).orEmpty()
        }
        if (firebaseUid.isBlank()) return
        val activeRoomIds = dao.getMatchesForUser(userId)
            .filter { it.status != MatchStatus.CLOSED.name }
            .map { it.id }
            .toSet()

        firebaseRelay.syncRoomListeners(firebaseUid, activeRoomIds) { envelope ->
            relayScope.launch {
                runCatching {
                    onIncomingRelayEvent(userId, firebaseUid, envelope)
                }
            }
        }
    }

    private suspend fun onIncomingRelayEvent(
        userId: String,
        myFirebaseUid: String,
        event: RelayEventEnvelope
    ) {
        val dedupeKey = "${event.roomId}:${event.eventId}"
        val isFirstTime = processedRelayEvents.add(dedupeKey)
        if (!isFirstTime) {
            remote.ackRelayEvents(event.roomId, listOf(event.eventId))
            return
        }

        val senderRole = when {
            event.senderUid.equals("SYSTEM", ignoreCase = true) ||
                event.cardType.startsWith("SYSTEM_") -> "SYSTEM"
            event.senderUid.isNotBlank() &&
                (event.senderUid == myFirebaseUid || event.senderUid == userId) -> "ME"
            else -> "PARTNER"
        }

        val match = dao.getMatchById(event.roomId, userId)
        val patch = event.roomPatch
        val now = PlatformClock.nowMillis()

        if (event.eventKind == "ROOM_CLOSED" || patch?.status == MatchStatus.CLOSED.name) {
            val reason = patch?.closureReason ?: "CLOSED"
            val tip = patch?.closureTipMessage?.takeIf { it.isNotBlank() }
                ?: event.body.ifBlank {
                    "This introduction room has closed. All messages and photos have been permanently deleted."
                }
            if (match != null) {
                wipeMatchMessagesAndPhotos(userId, match.id)
                val partnerContact = patch?.handoverPartnerContact.orEmpty()
                if (reason == "HANDOVER_COMPLETE" || partnerContact.isNotBlank()) {
                    dao.upsertMatch(
                        match.copy(
                            status = MatchStatus.CLOSED.name,
                            handoverConfirmedByMe = true,
                            partnerHandoverContact = partnerContact.ifBlank { match.partnerHandoverContact },
                            theirSharedPhone = partnerContact.ifBlank { match.theirSharedPhone },
                            closureReason = "HANDOVER_COMPLETE",
                            closureTipMessage = tip,
                            updatedAtMillis = now
                        )
                    )
                    runCatching { refreshUserProfile(userId) }
                } else {
                    closeRoomKindly(
                        userId = userId,
                        match = match,
                        reason = reason,
                        tip = tip
                    )
                }
            }
            notifier.cancelRoomNotifications(event.roomId)
            syncRoomListenersForCurrentUser(userId)
            remote.ackRelayEvents(event.roomId, listOf(event.eventId))
            return
        }

        when (event.eventKind) {
            "CARD_UPDATE" -> {
                val existingMsg = dao.getMessageById(event.cardId, userId)
                if (existingMsg != null) {
                    val nextStatus = event.cardStatus.ifBlank { existingMsg.cardStatus }
                    val nextSecondary = event.secondaryText.ifBlank { existingMsg.secondaryText }
                    dao.updateMessageCardState(
                        messageId = existingMsg.id,
                        userId = userId,
                        cardStatus = nextStatus,
                        secondaryText = nextSecondary,
                        photoPath = if (nextStatus == "OPENED") "" else existingMsg.photoPath
                    )
                } else if (event.cardId.isNotBlank() && event.body.isNotBlank()) {
                    dao.insertMessage(
                        ChatMessageEntity(
                            id = event.cardId,
                            userId = userId,
                            matchId = event.roomId,
                            senderRole = senderRole,
                            body = event.body,
                            createdAtMillis = event.createdAtMs,
                            type = RoomCardType.safeValueOf(event.cardType).name,
                            cardStatus = event.cardStatus,
                            secondaryText = event.secondaryText,
                            photoPath = "",
                            photoId = event.photoId.orEmpty(),
                            flaggedExplicit = event.flaggedExplicit
                        )
                    )
                }
            }

            "NEW_CARD" -> {
                if (event.cardId.isNotBlank()) {
                    dao.insertMessage(
                        ChatMessageEntity(
                            id = event.cardId,
                            userId = userId,
                            matchId = event.roomId,
                            senderRole = senderRole,
                            body = event.body,
                            createdAtMillis = event.createdAtMs,
                            type = RoomCardType.safeValueOf(event.cardType).name,
                            cardStatus = event.cardStatus,
                            secondaryText = event.secondaryText,
                            photoPath = "",
                            photoId = event.photoId.orEmpty(),
                            flaggedExplicit = event.flaggedExplicit
                        )
                    )
                }
            }
        }

        if (patch != null) {
            if (!patch.answeredQuestionId.isNullOrBlank()) {
                val questionMsg = dao.getMessageById(patch.answeredQuestionId, userId)
                if (questionMsg != null) {
                    dao.updateMessageCardState(
                        messageId = questionMsg.id,
                        userId = userId,
                        cardStatus = "ANSWERED",
                        secondaryText = event.body.ifBlank { questionMsg.secondaryText },
                        photoPath = ""
                    )
                }
            }
            if (match != null) {
                val nextDays = patch.roomTotalDays ?: match.roomTotalDays
                val nextBothReady = patch.bothReadyToConnect ?: match.bothReadyToConnect
                val nextConsent = patch.photoConsentGranted ?: match.photoRequestAcceptedByPartner
                val nextExtensionUsed = match.extensionUsed || nextDays > FieldLibrary.DEFAULT_ROOM_DAYS
                val nextStatus = patch.status?.let { MatchStatus.safeValueOf(it).name } ?: match.status
                dao.upsertMatch(
                    match.copy(
                        status = nextStatus,
                        roomTotalDays = nextDays,
                        extensionUsed = nextExtensionUsed,
                        bothReadyToConnect = nextBothReady,
                        partnerStand = if (nextBothReady) {
                            PrivateStandChoice.READY_TO_CONNECT.name
                        } else {
                            match.partnerStand
                        },
                        photoRequestAcceptedByPartner = nextConsent,
                        partnerHandoverContact = patch.handoverPartnerContact
                            ?: match.partnerHandoverContact,
                        closureReason = patch.closureReason ?: match.closureReason,
                        closureTipMessage = patch.closureTipMessage ?: match.closureTipMessage,
                        updatedAtMillis = now
                    )
                )
            }
        }

        remote.ackRelayEvents(event.roomId, listOf(event.eventId))
    }

    private suspend fun closeRoomKindly(
        userId: String,
        match: MatchRecordEntity,
        reason: String,
        tip: String
    ) {
        wipeMatchMessagesAndPhotos(userId, match.id)
        dao.closeMatchAndClearContact(
            matchId = match.id,
            userId = userId,
            tip = tip,
            reason = reason,
            now = PlatformClock.nowMillis()
        )
        val user = dao.getUserById(userId)
        if (user != null) {
            val excluded = (user.excludedCandidateCodesSerialized.split("|").filter { it.isNotBlank() } + match.candidateCode).distinct()
            dao.upsertUser(
                user.copy(
                    excludedCandidateCodesSerialized = excluded.joinToString("|"),
                    updatedAtMillis = PlatformClock.nowMillis()
                )
            )
        }
    }

    private suspend fun wipeMatchMessagesAndPhotos(userId: String, matchId: String) {
        val msgs = dao.getMessagesForMatch(userId, matchId)
        msgs.forEach { msg ->
            if (msg.photoPath.isNotBlank()) {
                EphemeralPhotoStore.deleteFileIfExists(msg.photoPath)
            }
        }
        dao.deleteMessagesForMatch(userId, matchId)
    }

    private suspend fun wipeUserAccountCompletely(userId: String) {
        dao.getMatchesForUser(userId).forEach { match ->
            notifier.cancelRoomNotifications(match.id)
        }
        val allMsgs = dao.getAllMessagesForUser(userId)
        allMsgs.forEach { EphemeralPhotoStore.deleteFileIfExists(it.photoPath) }
        dao.deleteAllMessagesForUser(userId)
        dao.clearMatches(userId)
        dao.clearBatchProfiles(userId)
        dao.clearReports(userId)
        dao.deleteUserById(userId)
    }

    private fun shortId(): String = UUID.randomUUID().toString().replace("-", "").take(16)
}

private fun UserAccountEntity.toDomain() = UserAccount(
    userId = userId,
    email = email,
    phoneNumber = phoneNumber,
    phoneVerified = phoneVerified,
    ageConfirmed = ageConfirmed,
    underageBlocked = underageBlocked,
    selfieStatus = selfieStatus,
    selfieRejectionReason = selfieRejectionReason,
    profileLocked = profileLocked,
    lifetimeResetUsed = lifetimeResetUsed,
    suspended = suspended,
    suspensionReason = suspensionReason,
    wizardStep = wizardStep,
    displayName = displayName,
    age = age,
    gender = gender,
    interestedIn = interestedIn,
    neighborhood = neighborhood,
    regionCode = regionCode,
    regionName = regionName,
    districtCode = districtCode,
    districtName = districtName,
    cityId = cityId,
    cityName = cityName,
    cityStatus = cityStatus,
    faithPractice = faithPractice,
    faithHardFilter = faithHardFilter,
    childrenView = childrenView,
    childrenHardFilter = childrenHardFilter,
    familyInvolvement = familyInvolvement,
    fiveYearGoal = fiveYearGoal,
    lifestyleRhythm = lifestyleRhythm,
    habits = habits,
    relationshipExpectation = relationshipExpectation,
    dealbreaker = dealbreaker,
    bodyTypeText = bodyTypeText,
    priorityTopics = priorityTopicsSerialized.split("|").filter { it.isNotBlank() },
    hiddenPhotoUri = hiddenPhotoUri,
    snipPreviewUrl = snipPreviewUrl,
    snipPreviewStatus = snipPreviewStatus,
    cohortName = cohortName,
    cohortWaitlisted = cohortWaitlisted,
    coolingOffActive = coolingOffActive,
    coolingOffStartedAtMillis = coolingOffStartedAtMillis,
    coolingOffEndsAtMillis = coolingOffEndsAtMillis,
    handoverPartnerName = handoverPartnerName,
    handoverPartnerContact = handoverPartnerContact,
    handoverMyContact = handoverMyContact,
    excludedCandidateCodes = excludedCandidateCodesSerialized.split("|").filter { it.isNotBlank() },
    firebaseCustomToken = firebaseCustomToken,
    firebaseUid = firebaseUid,
    remoteSynced = remoteSynced
)

private fun BatchProfileEntity.toDomain() = BatchProfile(
    id = id,
    userId = userId,
    candidateCode = candidateCode,
    displayName = displayName,
    age = age,
    gender = gender,
    neighborhood = neighborhood,
    faithPractice = faithPractice,
    childrenView = childrenView,
    familyInvolvement = familyInvolvement,
    fiveYearGoal = fiveYearGoal,
    lifestyleRhythm = lifestyleRhythm,
    habits = habits,
    relationshipExpectation = relationshipExpectation,
    bodyTypeText = bodyTypeText,
    fitReason = fitReason,
    compatibilityScore = compatibilityScore,
    batchCycle = batchCycle,
    decision = decision,
    sharedGround = sharedGround,
    snipPreviewUrl = snipPreviewUrl
)

private fun MatchRecordEntity.toDomain() = MatchRecord(
    id = id,
    userId = userId,
    candidateCode = candidateCode,
    displayName = displayName,
    age = age,
    neighborhood = neighborhood,
    snipPreviewUrl = snipPreviewUrl,
    revealPhotoUrl = revealPhotoUrl,
    compatibilityScore = compatibilityScore,
    sharedGround = sharedGround,
    status = status,
    contactSharedByMe = contactSharedByMe,
    sharedPhoneNumber = sharedPhoneNumber,
    theirSharedPhone = theirSharedPhone,
    revealSeen = revealSeen,
    closureTipMessage = closureTipMessage,
    roomCreatedAtMillis = roomCreatedAtMillis,
    roomTotalDays = roomTotalDays,
    simulatedDayOffset = simulatedDayOffset,
    extensionUsed = extensionUsed,
    myStand = myStand,
    partnerStand = partnerStand,
    bothReadyToConnect = bothReadyToConnect,
    photoRequestAcceptedByPartner = photoRequestAcceptedByPartner,
    photoRequestAcceptedByMe = photoRequestAcceptedByMe,
    lastPhotoNoThanksAtMillis = lastPhotoNoThanksAtMillis,
    handoverConfirmedByMe = handoverConfirmedByMe,
    handoverContactToShare = handoverContactToShare,
    partnerHandoverContact = partnerHandoverContact,
    closureReason = closureReason
)

private fun ChatMessageEntity.toDomain() = ChatMessage(
    id = id,
    userId = userId,
    matchId = matchId,
    senderRole = senderRole,
    body = body,
    createdAtMillis = createdAtMillis,
    type = type,
    cardStatus = cardStatus,
    secondaryText = secondaryText,
    photoPath = photoPath,
    photoId = photoId,
    flaggedExplicit = flaggedExplicit
)

private fun SafetyReportEntity.toDomain() = SafetyReport(
    id = id,
    reporterUid = reporterUid,
    targetCode = targetCode,
    targetDisplayName = targetDisplayName,
    surface = surface,
    category = category,
    details = details,
    zeroToleranceTriggered = zeroToleranceTriggered,
    moderationStatus = moderationStatus,
    createdAtMillis = createdAtMillis,
    evidenceSnapshot = evidenceSnapshot
)

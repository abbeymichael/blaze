package com.example.data.remote

import com.example.data.BatchDecision
import com.example.data.BatchProfileEntity
import com.example.data.SelfieStatus
import com.example.data.UserAccount
import com.example.data.UserAccountEntity
import com.example.platform.EncodedImage
import com.example.platform.PlatformClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class RemoteSyncDelegate(
    private val baseUrlProvider: () -> String,
    private val tokenProvider: () -> String?
) {
    private val apiService = KtorMatchLockApiService(
        baseUrlProvider = baseUrlProvider,
        tokenProvider = tokenProvider
    )

    private val _lookupCatalog = MutableStateFlow(LookupCatalogState())
    val lookupCatalog: StateFlow<LookupCatalogState> = _lookupCatalog.asStateFlow()

    suspend fun refreshLookups(): Result<LookupCatalogState> = runCatching {
        val body = apiService.getLookups()
        val updated = MatchLockApiMapper.parseLookups(body, _lookupCatalog.value)
        _lookupCatalog.value = updated
        updated
    }

    suspend fun loadDistricts(regionCode: String): Result<List<DistrictItem>> = runCatching {
        val body = apiService.getDistrictsForRegion(regionCode)
        val parsed = MatchLockApiMapper.parseDistrictsResponse(body, regionCode)
        if (parsed.isNotEmpty()) {
            val current = _lookupCatalog.value
            val updatedMap = current.districtsByRegion.toMutableMap()
            updatedMap[regionCode] = parsed
            _lookupCatalog.value = current.copy(districtsByRegion = updatedMap)
        }
        parsed
    }

    suspend fun searchCities(districtCode: String, query: String?): Result<List<CityItem>> = runCatching {
        val body = apiService.searchCitiesInDistrict(
            districtCode = districtCode,
            query = query?.takeIf { it.isNotBlank() }
        )
        val parsed = MatchLockApiMapper.parseCitiesResponse(body, districtCode)
        val current = _lookupCatalog.value
        val updatedCities = current.citiesByDistrict.toMutableMap()
        if (query.isNullOrBlank()) {
            updatedCities[districtCode] = parsed
        } else {
            val existing = updatedCities[districtCode].orEmpty()
            val merged = (existing + parsed).distinctBy { it.id }
            updatedCities[districtCode] = merged
        }
        _lookupCatalog.value = current.copy(citiesByDistrict = updatedCities)
        parsed
    }

    suspend fun submitMissingCity(districtCode: String, name: String): Result<CityItem> = runCatching {
        val cleanName = name.trim()
        require(cleanName.length >= 2) { "Please enter a valid town or city name." }
        val body = apiService.submitMissingCity(
            CreateCityRequest(districtCode = districtCode, name = cleanName)
        )
        val created = MatchLockApiMapper.parseSingleCityResponse(body, districtCode)
        val current = _lookupCatalog.value
        val updated = current.citiesByDistrict.toMutableMap()
        updated[districtCode] = (updated[districtCode].orEmpty() + created).distinctBy { it.id }
        _lookupCatalog.value = current.copy(citiesByDistrict = updated)
        created
    }

    suspend fun register(
        displayName: String,
        email: String,
        password: String
    ): Result<Pair<ParsedAuthPayload, UserAccountEntity>> = runCatching {
        val body = apiService.register(
            RegisterRequest(
                displayName = displayName,
                email = email,
                password = password,
                deviceName = "MatchLock User"
            )
        )
        val auth = MatchLockApiMapper.parseAuthPayload(body)
        val entity = MatchLockApiMapper.mergeUserEntity(
            existing = null,
            userJson = auth.userJson,
            catalog = _lookupCatalog.value,
            emailFallback = email
        ).copy(firebaseCustomToken = auth.firebaseCustomToken.orEmpty())
        auth to entity
    }

    suspend fun login(
        email: String,
        password: String
    ): Result<Pair<ParsedAuthPayload, UserAccountEntity>> = runCatching {
        val body = apiService.login(
            LoginRequest(
                email = email,
                password = password,
                deviceName = "MatchLock User"
            )
        )
        val auth = MatchLockApiMapper.parseAuthPayload(body)
        val entity = MatchLockApiMapper.mergeUserEntity(
            existing = null,
            userJson = auth.userJson,
            catalog = _lookupCatalog.value,
            emailFallback = email
        ).copy(firebaseCustomToken = auth.firebaseCustomToken.orEmpty())
        auth to entity
    }

    suspend fun logoutBestEffort() {
        if (ApiDefaults.normalizeBaseUrl(baseUrlProvider()).isBlank() || tokenProvider().isNullOrBlank()) return
        runCatching {
            apiService.logout()
        }
    }

    suspend fun refreshFirebaseToken(): Result<FirebaseTokenPayload> = runCatching {
        val body = apiService.refreshFirebaseToken()
        MatchLockApiMapper.parseFirebaseTokenPayload(body)
    }

    suspend fun fetchMe(existing: UserAccountEntity?): Result<UserAccountEntity> = runCatching {
        val body = apiService.getMe()
        val userJson = MatchLockApiMapper.parseUserObject(body)
        MatchLockApiMapper.mergeUserEntity(existing, userJson, _lookupCatalog.value)
    }

    suspend fun requestPhoneOtp(phoneNumber: String): Result<PhoneOtpChallenge> = runCatching {
        val body = apiService.requestPhoneOtp(RequestOtpRequest(phoneNumber))
        MatchLockApiMapper.parsePhoneOtpChallenge(body)
    }

    suspend fun verifyPhone(
        existing: UserAccountEntity,
        phoneNumber: String,
        otpCode: String,
        ageConfirmed: Boolean
    ): Result<UserAccountEntity> = runCatching {
        val body = apiService.verifyPhoneAndAge(
            VerifyPhoneRequest(
                phoneNumber = phoneNumber,
                otpCode = otpCode,
                ageConfirmed = ageConfirmed
            )
        )
        val root = MatchLockApiMapper.parseUserObject(body)
        MatchLockApiMapper.mergeUserEntity(existing, root, _lookupCatalog.value)
    }

    suspend fun uploadSelfie(image: EncodedImage): Result<String> = runCatching {
        val body = apiService.uploadSelfie(image.bytes, image.fileName)
        val root = MatchLockApiMapper.parseUserObject(body)
        val selfieRaw = root.optNullableString("selfie_status") ?: SelfieStatus.PENDING_REVIEW.name
        SelfieStatus.safeValueOf(selfieRaw).name
    }

    suspend fun uploadSelfie(existing: UserAccountEntity, image: EncodedImage): Result<UserAccountEntity> = runCatching {
        val body = apiService.uploadSelfie(image.bytes, image.fileName)
        val root = MatchLockApiMapper.parseUserObject(body)
        val selfieRaw = root.optNullableString("selfie_status") ?: SelfieStatus.PENDING_REVIEW.name
        existing.copy(
            selfieStatus = SelfieStatus.safeValueOf(selfieRaw).name,
            selfieRejectionReason = "",
            remoteSynced = true,
            updatedAtMillis = PlatformClock.nowMillis()
        )
    }

    suspend fun getVerificationStatus(): Result<SelfieStatus> = runCatching {
        val body = apiService.getVerificationStatus()
        val root = MatchLockApiMapper.parseUserObject(body)
        val selfieRaw = root.optNullableString("selfie_status") ?: SelfieStatus.NOT_SUBMITTED.name
        SelfieStatus.safeValueOf(selfieRaw)
    }

    suspend fun fetchVerificationStatus(existing: UserAccountEntity): Result<UserAccountEntity> = runCatching {
        val body = apiService.getVerificationStatus()
        val root = MatchLockApiMapper.parseUserObject(body)
        val statusRaw = root.optNullableString("selfie_status") ?: existing.selfieStatus
        existing.copy(
            phoneVerified = root["phone_verified"]?.jsonPrimitive?.booleanOrNull ?: existing.phoneVerified,
            ageConfirmed = root["age_confirmed"]?.jsonPrimitive?.booleanOrNull ?: existing.ageConfirmed,
            underageBlocked = root["underage_blocked"]?.jsonPrimitive?.booleanOrNull ?: existing.underageBlocked,
            selfieStatus = SelfieStatus.safeValueOf(statusRaw).name,
            selfieRejectionReason = root.optNullableString("selfie_rejection_reason") ?: existing.selfieRejectionReason,
            remoteSynced = true,
            updatedAtMillis = PlatformClock.nowMillis()
        )
    }

    suspend fun saveWizardDraft(request: WizardDraftRequest): Result<Unit> = runCatching {
        apiService.saveWizardDraft(request)
        Unit
    }

    suspend fun saveWizardDraft(
        existing: UserAccountEntity,
        account: UserAccount
    ): Result<UserAccountEntity> = runCatching {
        val catalog = _lookupCatalog.value
        val request = WizardDraftRequest(
            wizardStep = account.wizardStep.toInt().coerceIn(0, 8),
            displayName = account.displayName.trim().takeIf { it.isNotBlank() },
            age = account.age.toInt().coerceIn(18, 100),
            genderCode = account.gender.takeIf { it.isNotBlank() },
            interestedInCode = account.interestedIn.takeIf { it.isNotBlank() },
            regionCode = account.regionCode.takeIf { it.isNotBlank() },
            districtCode = account.districtCode.takeIf { it.isNotBlank() },
            cityId = account.cityId,
            faithPracticeCode = catalog.faithCodeFor(account.faithPractice).takeIf { it.isNotBlank() },
            faithHardFilter = account.faithHardFilter,
            childrenViewCode = catalog.childrenCodeFor(account.childrenView).takeIf { it.isNotBlank() },
            childrenHardFilter = account.childrenHardFilter,
            familyInvolvementCode = catalog.familyCodeFor(account.familyInvolvement).takeIf { it.isNotBlank() },
            fiveYearGoalCode = catalog.goalCodeFor(account.fiveYearGoal).takeIf { it.isNotBlank() },
            lifestyleRhythmCode = catalog.lifestyleCodeFor(account.lifestyleRhythm).takeIf { it.isNotBlank() },
            habitCode = catalog.habitCodeFor(account.habits).takeIf { it.isNotBlank() },
            relationshipExpectationCode = catalog.expectationCodeFor(account.relationshipExpectation).takeIf { it.isNotBlank() },
            dealbreaker = account.dealbreaker.trim(),
            bodyTypeCode = catalog.bodyTypeCodeFor(account.bodyTypeText).takeIf { it.isNotBlank() },
            priorityTopicCodes = catalog.priorityCodesFor(account.priorityTopics).takeIf { it.isNotEmpty() }
        )
        val body = apiService.saveWizardDraft(request)
        val userJson = MatchLockApiMapper.parseUserObject(body)
        MatchLockApiMapper.mergeUserEntity(existing, userJson, catalog)
    }

    suspend fun uploadHiddenPhoto(image: EncodedImage): Result<HiddenPhotoUploadResult> = runCatching {
        val body = apiService.uploadHiddenPhoto(image.bytes, image.fileName)
        MatchLockApiMapper.parseHiddenPhotoResult(body)
    }

    suspend fun uploadHiddenPhoto(
        existing: UserAccountEntity,
        image: EncodedImage,
        fallbackUri: String = ""
    ): Result<Pair<UserAccountEntity, HiddenPhotoUploadResult>> = runCatching {
        val body = apiService.uploadHiddenPhoto(image.bytes, image.fileName)
        val parsed = MatchLockApiMapper.parseHiddenPhotoResult(body)
        val updated = existing.copy(
            hiddenPhotoUri = parsed.hiddenPhotoUrl.ifBlank { fallbackUri },
            snipPreviewUrl = parsed.snipPreviewUrl,
            snipPreviewStatus = parsed.snipPreviewStatus,
            remoteSynced = true,
            updatedAtMillis = PlatformClock.nowMillis()
        )
        updated to parsed
    }

    suspend fun lockProfile(): Result<Unit> = runCatching {
        apiService.lockProfile()
        Unit
    }

    suspend fun lockProfile(existing: UserAccountEntity): Result<UserAccountEntity> = runCatching {
        val body = apiService.lockProfile()
        val userJson = MatchLockApiMapper.parseUserObject(body)
        MatchLockApiMapper.mergeUserEntity(existing, userJson, _lookupCatalog.value)
            .copy(profileLocked = true)
    }

    suspend fun lifetimeReset(): Result<Unit> = runCatching {
        apiService.lifetimeReset()
        Unit
    }

    suspend fun lifetimeReset(existing: UserAccountEntity): Result<UserAccountEntity> = runCatching {
        val body = apiService.lifetimeReset()
        val userJson = MatchLockApiMapper.parseUserObject(body)
        MatchLockApiMapper.mergeUserEntity(existing, userJson, _lookupCatalog.value)
            .copy(profileLocked = false, lifetimeResetUsed = true, wizardStep = 0L)
    }

    suspend fun fetchBatch(
        userId: String,
        catalog: LookupCatalogState = _lookupCatalog.value
    ): Result<List<BatchProfileEntity>> = runCatching {
        val body = apiService.getBatch()
        MatchLockApiMapper.parseBatchProfiles(body, userId, catalog)
    }

    suspend fun decideBatchProfile(
        batchProfileId: String,
        decision: String
    ): Result<BatchDecisionApiResult> = runCatching {
        val body = apiService.decideOnBatchProfile(batchProfileId, BatchDecisionRequest(decision))
        MatchLockApiMapper.parseBatchDecisionResponse(body)
    }

    suspend fun decideOnBatch(
        batchProfileId: String,
        interested: Boolean
    ): Result<BatchDecisionApiResult> {
        val decision = if (interested) BatchDecision.INTERESTED.name else BatchDecision.PASSED.name
        return decideBatchProfile(batchProfileId, decision)
    }

    suspend fun fetchRooms(
        userId: String,
        existingById: Map<String, com.example.data.MatchRecordEntity>
    ): Result<List<com.example.data.MatchRecordEntity>> = runCatching {
        val body = apiService.getRooms()
        MatchLockApiMapper.parseRoomsList(body, userId, existingById)
    }

    suspend fun fetchRoom(
        userId: String,
        roomId: String,
        existing: com.example.data.MatchRecordEntity?
    ): Result<com.example.data.MatchRecordEntity> = runCatching {
        val body = apiService.getRoom(roomId)
        MatchLockApiMapper.parseSingleRoom(body, userId, existing)
    }

    suspend fun markRevealSeen(roomId: String): Result<Unit> = runCatching {
        apiService.markRevealSeen(roomId)
        Unit
    }

    suspend fun ackRelayEvents(roomId: String, eventIds: List<String>): Result<Unit> = runCatching {
        if (eventIds.isEmpty()) return Result.success(Unit)
        apiService.ackRelayEvents(roomId, AckRelayRequest(eventIds))
        Unit
    }

    suspend fun sendShortNote(roomId: String, text: String): Result<RoomCardMutationResult> = runCatching {
        val body = apiService.sendShortNote(roomId, SendShortNoteRequest(text))
        MatchLockApiMapper.parseCardMutationResult(body)
    }

    suspend fun sendQuestionCard(roomId: String, promptCode: String): Result<RoomCardMutationResult> = runCatching {
        val body = apiService.sendQuestionCard(roomId, SendQuestionRequest(promptCode))
        MatchLockApiMapper.parseCardMutationResult(body)
    }

    suspend fun sendPhotoRequest(roomId: String): Result<RoomCardMutationResult> = runCatching {
        val body = apiService.sendPhotoRequest(roomId)
        MatchLockApiMapper.parseCardMutationResult(body)
    }

    suspend fun respondPhotoRequest(
        roomId: String,
        cardId: String,
        response: String
    ): Result<RoomCardMutationResult> = runCatching {
        val body = apiService.respondToPhotoRequest(roomId, cardId, RespondPhotoRequestBody(response))
        MatchLockApiMapper.parseCardMutationResult(body)
    }

    suspend fun uploadOneTimePhoto(
        roomId: String,
        image: EncodedImage,
        capturedLive: Boolean
    ): Result<OneTimePhotoUploadResult> = runCatching {
        val body = apiService.uploadOneTimePhoto(
            roomId = roomId,
            photoBytes = image.bytes,
            fileName = image.fileName,
            capturedLive = capturedLive
        )
        MatchLockApiMapper.parseOneTimePhotoUpload(body)
    }

    suspend fun openOneTimePhoto(roomId: String, photoId: String): Result<OneTimePhotoOpenResult> = runCatching {
        apiService.openOneTimePhoto(roomId, photoId)
    }

    suspend fun requestTimeExtension(roomId: String): Result<RoomCardMutationResult> = runCatching {
        val body = apiService.requestTimeExtension(roomId)
        MatchLockApiMapper.parseCardMutationResult(body)
    }

    suspend fun respondTimeExtension(
        roomId: String,
        cardId: String,
        agree: Boolean
    ): Result<TimeExtensionRespondResult> = runCatching {
        val body = apiService.respondToTimeExtension(roomId, cardId, RespondExtensionRequest(agree))
        MatchLockApiMapper.parseTimeExtensionRespond(body)
    }

    suspend fun updatePrivateStand(roomId: String, choice: String): Result<StandUpdateResult> = runCatching {
        val body = apiService.updatePrivateStand(roomId, UpdateStandRequest(choice))
        MatchLockApiMapper.parseStandUpdate(body)
    }

    suspend fun submitHandover(roomId: String, contactToShare: String): Result<HandoverResult> = runCatching {
        val body = apiService.submitHandover(roomId, HandoverRequest(contactToShare))
        MatchLockApiMapper.parseHandoverResult(body)
    }

    suspend fun registerDevice(
        fcmToken: String,
        deviceName: String,
        prefs: com.example.platform.NotificationPreferences
    ): Result<Unit> = runCatching {
        apiService.registerDevice(
            RegisterDeviceRequest(
                fcmToken = fcmToken,
                deviceName = deviceName,
                matchesEnabled = prefs.matchesEnabled,
                roomActivityEnabled = prefs.roomActivityEnabled,
                interestsAndBatchesEnabled = prefs.interestsAndBatchesEnabled,
                roomClockEnabled = prefs.roomClockEnabled
            )
        )
        Unit
    }

    suspend fun restoreCoolingOff(): Result<Unit> = runCatching {
        apiService.restoreCoolingOff()
        Unit
    }

    suspend fun restoreCoolingOff(existing: UserAccountEntity): Result<Pair<UserAccountEntity, Int>> = runCatching {
        val raw = apiService.restoreCoolingOff()
        val root = Json { ignoreUnknownKeys = true; isLenient = true }.parseToJsonElement(raw).jsonObject
        val userJson = MatchLockApiMapper.parseUserObject(raw)
        val merged = MatchLockApiMapper.mergeUserEntity(existing, userJson, _lookupCatalog.value)
            .copy(
                coolingOffActive = false,
                coolingOffStartedAtMillis = 0L,
                coolingOffEndsAtMillis = 0L,
                handoverPartnerName = "",
                handoverPartnerContact = "",
                handoverMyContact = ""
            )
        val batchCount = root["batch_count"]?.jsonPrimitive?.intOrNull ?: 0
        merged to batchCount
    }

    suspend fun submitReport(request: CreateReportRequest): Result<SubmitReportResult> = runCatching {
        val body = apiService.submitReport(request)
        MatchLockApiMapper.parseSubmitReportResult(body)
    }

    suspend fun fetchMyReports(reporterUid: String): Result<List<com.example.data.SafetyReportEntity>> = runCatching {
        val body = apiService.getMyReports()
        MatchLockApiMapper.parseMyReports(body, reporterUid)
    }

    suspend fun deleteAccount(): Result<Unit> = runCatching {
        apiService.deleteAccount()
        Unit
    }

    private fun kotlinx.serialization.json.JsonObject?.optNullableString(key: String): String? {
        if (this == null) return null
        val elem = this[key] ?: return null
        val value = elem.toString().trim().removeSurrounding("\"")
        return value.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }
}

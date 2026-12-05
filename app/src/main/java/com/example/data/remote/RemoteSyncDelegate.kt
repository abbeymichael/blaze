package com.example.data.remote

import android.content.Context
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.json.JSONObject
import retrofit2.Response

class RemoteSyncDelegate(
    private val appContext: Context,
    private val baseUrlProvider: () -> String,
    private val tokenProvider: () -> String?
) {
    private val apiClientFactory = ApiClientFactory(tokenProvider)

    private val _lookupCatalog = MutableStateFlow(LookupCatalogState())
    val lookupCatalog: StateFlow<LookupCatalogState> = _lookupCatalog.asStateFlow()

    private fun requireService(): MatchLockApiService {
        val url = baseUrlProvider()
        return apiClientFactory.serviceFor(url)
            ?: throw IllegalStateException("Laravel API base URL is not configured.")
    }

    suspend fun refreshLookups(): Result<LookupCatalogState> = runCatching {
        val service = requireService()
        val body = executeOrThrow(service.getLookups())
        val updated = MatchLockApiMapper.parseLookups(body, _lookupCatalog.value)
        _lookupCatalog.value = updated
        updated
    }

    suspend fun loadDistricts(regionCode: String): Result<List<DistrictItem>> = runCatching {
        val service = requireService()
        val body = executeOrThrow(service.getDistrictsForRegion(regionCode))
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
        val service = requireService()
        val body = executeOrThrow(
            service.searchCitiesInDistrict(
                districtCode = districtCode,
                query = query?.takeIf { it.isNotBlank() }
            )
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
        val service = requireService()
        val body = executeOrThrow(
            service.submitMissingCity(
                CreateCityRequest(districtCode = districtCode, name = cleanName)
            )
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
        val service = requireService()
        val body = executeOrThrow(
            service.register(
                RegisterRequest(
                    displayName = displayName,
                    email = email,
                    password = password,
                    deviceName = ApiDefaults.deviceName()
                )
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
        val service = requireService()
        val body = executeOrThrow(
            service.login(
                LoginRequest(
                    email = email,
                    password = password,
                    deviceName = ApiDefaults.deviceName()
                )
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
            requireService().logout()
        }
    }

    suspend fun refreshFirebaseToken(): Result<FirebaseTokenPayload> = runCatching {
        val service = requireService()
        val body = executeOrThrow(service.refreshFirebaseToken())
        MatchLockApiMapper.parseFirebaseTokenPayload(body)
    }

    suspend fun fetchMe(existing: UserAccountEntity?): Result<UserAccountEntity> = runCatching {
        val service = requireService()
        val body = executeOrThrow(service.getMe())
        val userJson = MatchLockApiMapper.parseUserObject(body)
        MatchLockApiMapper.mergeUserEntity(existing, userJson, _lookupCatalog.value)
    }

    suspend fun requestPhoneOtp(phoneNumber: String): Result<PhoneOtpChallenge> = runCatching {
        val service = requireService()
        val body = executeOrThrow(service.requestPhoneOtp(RequestOtpRequest(phoneNumber)))
        MatchLockApiMapper.parsePhoneOtpChallenge(body)
    }

    suspend fun verifyPhone(
        existing: UserAccountEntity,
        phoneNumber: String,
        otpCode: String,
        ageConfirmed: Boolean
    ): Result<UserAccountEntity> = runCatching {
        val service = requireService()
        val body = executeOrThrow(
            service.verifyPhoneAndAge(
                VerifyPhoneRequest(
                    phoneNumber = phoneNumber,
                    otpCode = otpCode,
                    ageConfirmed = ageConfirmed
                )
            )
        )
        val root = JSONObject(body)
        val userJson = root.optJSONObject("user") ?: root.optJSONObject("data")?.optJSONObject("user")
        if (userJson != null) {
            MatchLockApiMapper.mergeUserEntity(existing, userJson, _lookupCatalog.value)
        } else {
            val payload = root.optJSONObject("data") ?: root
            existing.copy(
                phoneNumber = payload.optString("phone_number", phoneNumber).ifBlank { phoneNumber },
                phoneVerified = payload.optBoolean("phone_verified", ageConfirmed),
                ageConfirmed = payload.optBoolean("age_confirmed", ageConfirmed),
                underageBlocked = payload.optBoolean("underage_blocked", !ageConfirmed),
                remoteSynced = true,
                updatedAtMillis = PlatformClock.nowMillis()
            )
        }
    }

    suspend fun uploadSelfie(existing: UserAccountEntity, image: EncodedImage): Result<UserAccountEntity> = runCatching {
        val service = requireService()
        val part = MultipartImageHelper.encodedImageToPart(
            fieldName = "image",
            image = image,
            maxBytes = 5 * 1024 * 1024
        )
        val body = executeOrThrow(service.uploadSelfie(part))
        val root = JSONObject(body)
        val payload = root.optJSONObject("data") ?: root
        val statusRaw = payload.optString("selfie_status", SelfieStatus.PENDING_REVIEW.name)
        existing.copy(
            selfieStatus = SelfieStatus.safeValueOf(statusRaw).name,
            selfieRejectionReason = "",
            remoteSynced = true,
            updatedAtMillis = PlatformClock.nowMillis()
        )
    }

    suspend fun fetchVerificationStatus(existing: UserAccountEntity): Result<UserAccountEntity> = runCatching {
        val service = requireService()
        val body = executeOrThrow(service.getVerificationStatus())
        val root = JSONObject(body)
        val payload = root.optJSONObject("data") ?: root
        val statusRaw = payload.optString("selfie_status", existing.selfieStatus)
        existing.copy(
            phoneVerified = payload.optBoolean("phone_verified", existing.phoneVerified),
            ageConfirmed = payload.optBoolean("age_confirmed", existing.ageConfirmed),
            underageBlocked = payload.optBoolean("underage_blocked", existing.underageBlocked),
            selfieStatus = SelfieStatus.safeValueOf(statusRaw).name,
            selfieRejectionReason = payload.optString("selfie_rejection_reason", existing.selfieRejectionReason)
                .takeIf { !it.equals("null", ignoreCase = true) } ?: "",
            remoteSynced = true,
            updatedAtMillis = PlatformClock.nowMillis()
        )
    }

    suspend fun saveWizardDraft(
        existing: UserAccountEntity,
        account: UserAccount
    ): Result<UserAccountEntity> = runCatching {
        val service = requireService()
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
        val body = executeOrThrow(service.saveWizardDraft(request))
        val userJson = MatchLockApiMapper.parseUserObject(body)
        MatchLockApiMapper.mergeUserEntity(existing, userJson, catalog)
    }

    suspend fun uploadHiddenPhoto(
        existing: UserAccountEntity,
        uriString: String
    ): Result<Pair<UserAccountEntity, HiddenPhotoUploadResult>> = runCatching {
        val service = requireService()
        val part = MultipartImageHelper.uriToImagePart(
            context = appContext,
            uriString = uriString,
            fieldName = "photo",
            fileName = "hidden_portrait",
            maxBytes = 8 * 1024 * 1024
        )
        val body = executeOrThrow(service.uploadHiddenPhoto(part))
        val parsed = MatchLockApiMapper.parseHiddenPhotoResult(body)
        val updated = existing.copy(
            hiddenPhotoUri = parsed.hiddenPhotoUrl.ifBlank { uriString },
            snipPreviewUrl = parsed.snipPreviewUrl,
            snipPreviewStatus = parsed.snipPreviewStatus,
            remoteSynced = true,
            updatedAtMillis = PlatformClock.nowMillis()
        )
        updated to parsed
    }

    suspend fun lockProfile(existing: UserAccountEntity): Result<UserAccountEntity> = runCatching {
        val service = requireService()
        val body = executeOrThrow(service.lockProfile())
        val userJson = MatchLockApiMapper.parseUserObject(body)
        MatchLockApiMapper.mergeUserEntity(existing, userJson, _lookupCatalog.value)
            .copy(profileLocked = true)
    }

    suspend fun lifetimeReset(existing: UserAccountEntity): Result<UserAccountEntity> = runCatching {
        val service = requireService()
        val body = executeOrThrow(service.lifetimeReset())
        val userJson = MatchLockApiMapper.parseUserObject(body)
        MatchLockApiMapper.mergeUserEntity(existing, userJson, _lookupCatalog.value)
            .copy(profileLocked = false, lifetimeResetUsed = true, wizardStep = 0L)
    }

    suspend fun fetchBatch(userId: String): Result<List<BatchProfileEntity>> = runCatching {
        val service = requireService()
        val body = executeOrThrow(service.getBatch())
        MatchLockApiMapper.parseBatchProfiles(body, userId, _lookupCatalog.value)
    }

    suspend fun decideOnBatch(
        batchProfileId: String,
        interested: Boolean
    ): Result<BatchDecisionApiResult> = runCatching {
        val service = requireService()
        val decision = if (interested) BatchDecision.INTERESTED.name else BatchDecision.PASSED.name
        val body = executeOrThrow(
            service.decideOnBatchProfile(
                batchProfileId = batchProfileId,
                request = BatchDecisionRequest(decision)
            )
        )
        MatchLockApiMapper.parseBatchDecisionResponse(body)
    }

    suspend fun fetchRooms(
        userId: String,
        existingById: Map<String, com.example.data.MatchRecordEntity>
    ): Result<List<com.example.data.MatchRecordEntity>> = runCatching {
        val service = requireService()
        val body = executeOrThrow(service.getRooms())
        MatchLockApiMapper.parseRoomsList(body, userId, existingById)
    }

    suspend fun fetchRoom(
        userId: String,
        roomId: String,
        existing: com.example.data.MatchRecordEntity?
    ): Result<com.example.data.MatchRecordEntity> = runCatching {
        val service = requireService()
        val body = executeOrThrow(service.getRoom(roomId))
        MatchLockApiMapper.parseSingleRoom(body, userId, existing)
    }

    suspend fun markRevealSeen(roomId: String): Result<Unit> = runCatching {
        val service = requireService()
        executeOrThrow(service.markRevealSeen(roomId))
    }

    suspend fun ackRelayEvents(roomId: String, eventIds: List<String>): Result<Unit> = runCatching {
        if (eventIds.isEmpty()) return@runCatching
        val service = requireService()
        executeOrThrow(service.ackRelayEvents(roomId, AckRelayRequest(eventIds)))
    }

    suspend fun sendShortNote(roomId: String, body: String): Result<RoomCardMutationResult> = runCatching {
        val service = requireService()
        val raw = executeOrThrow(service.sendShortNote(roomId, SendShortNoteRequest(body)))
        MatchLockApiMapper.parseCardMutationResult(raw)
    }

    suspend fun sendQuestionCard(roomId: String, promptCode: String): Result<RoomCardMutationResult> = runCatching {
        val service = requireService()
        val raw = executeOrThrow(service.sendQuestionCard(roomId, SendQuestionRequest(promptCode)))
        MatchLockApiMapper.parseCardMutationResult(raw)
    }

    suspend fun sendPhotoRequest(roomId: String): Result<RoomCardMutationResult> = runCatching {
        val service = requireService()
        val raw = executeOrThrow(service.sendPhotoRequest(roomId))
        MatchLockApiMapper.parseCardMutationResult(raw)
    }

    suspend fun respondToPhotoRequest(
        roomId: String,
        cardId: String,
        response: String
    ): Result<RoomCardMutationResult> = runCatching {
        val service = requireService()
        val raw = executeOrThrow(
            service.respondToPhotoRequest(roomId, cardId, RespondPhotoRequestBody(response))
        )
        MatchLockApiMapper.parseCardMutationResult(raw)
    }

    suspend fun uploadOneTimePhoto(
        roomId: String,
        image: EncodedImage
    ): Result<OneTimePhotoUploadResult> = runCatching {
        val service = requireService()
        val photoPart = MultipartImageHelper.encodedImageToPart(
            fieldName = "photo",
            image = image,
            maxBytes = 4 * 1024 * 1024
        )
        val liveBody = "true".toRequestBody("text/plain".toMediaType())
        val raw = executeOrThrow(service.uploadOneTimePhoto(roomId, photoPart, liveBody))
        MatchLockApiMapper.parseOneTimePhotoUpload(raw)
    }

    suspend fun openOneTimePhoto(
        roomId: String,
        photoId: String
    ): Result<OneTimePhotoOpenResult> = runCatching {
        val service = requireService()
        val response = service.openOneTimePhoto(roomId, photoId)
        if (!response.isSuccessful) {
            val errorBody = runCatching { response.errorBody()?.string() }.getOrNull()
            throw ApiErrorParser.parse(response.code(), errorBody)
        }
        val contentType = response.headers()["Content-Type"].orEmpty()
        val bytes = response.body()?.bytes() ?: ByteArray(0)
        if (contentType.startsWith("image/", ignoreCase = true)) {
            OneTimePhotoOpenResult(jpegBytes = bytes, flaggedExplicit = false)
        } else {
            val raw = bytes.toString(Charsets.UTF_8)
            MatchLockApiMapper.parseOneTimePhotoOpenJson(raw)
        }
    }

    suspend fun requestTimeExtension(roomId: String): Result<RoomCardMutationResult> = runCatching {
        val service = requireService()
        val raw = executeOrThrow(service.requestTimeExtension(roomId))
        MatchLockApiMapper.parseCardMutationResult(raw)
    }

    suspend fun respondToTimeExtension(
        roomId: String,
        cardId: String,
        agree: Boolean
    ): Result<TimeExtensionRespondResult> = runCatching {
        val service = requireService()
        val raw = executeOrThrow(
            service.respondToTimeExtension(roomId, cardId, RespondExtensionRequest(agree))
        )
        MatchLockApiMapper.parseTimeExtensionRespond(raw)
    }

    suspend fun updatePrivateStand(
        roomId: String,
        choice: String
    ): Result<StandUpdateResult> = runCatching {
        val service = requireService()
        val raw = executeOrThrow(service.updatePrivateStand(roomId, UpdateStandRequest(choice)))
        MatchLockApiMapper.parseStandUpdate(raw)
    }

    suspend fun submitHandover(
        roomId: String,
        contactToShare: String
    ): Result<HandoverResult> = runCatching {
        val service = requireService()
        val raw = executeOrThrow(service.submitHandover(roomId, HandoverRequest(contactToShare)))
        MatchLockApiMapper.parseHandoverResult(raw)
    }

    suspend fun registerDevice(
        fcmToken: String,
        matchesEnabled: Boolean,
        roomActivityEnabled: Boolean,
        interestsAndBatchesEnabled: Boolean,
        roomClockEnabled: Boolean
    ): Result<Unit> = runCatching {
        val service = requireService()
        executeOrThrow(
            service.registerDevice(
                RegisterDeviceRequest(
                    fcmToken = fcmToken,
                    deviceName = ApiDefaults.deviceName(),
                    matchesEnabled = matchesEnabled,
                    roomActivityEnabled = roomActivityEnabled,
                    interestsAndBatchesEnabled = interestsAndBatchesEnabled,
                    roomClockEnabled = roomClockEnabled
                )
            )
        )
    }

    suspend fun restoreCoolingOff(existing: UserAccountEntity): Result<Pair<UserAccountEntity, Int>> = runCatching {
        val service = requireService()
        val raw = executeOrThrow(service.restoreCoolingOff())
        val root = JSONObject(raw)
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
        val batchCount = root.optInt("batch_count", 0)
        merged to batchCount
    }

    suspend fun submitReport(request: CreateReportRequest): Result<SubmitReportResult> = runCatching {
        val service = requireService()
        val raw = executeOrThrow(service.submitReport(request))
        MatchLockApiMapper.parseSubmitReportResult(raw)
    }

    suspend fun fetchMyReports(reporterUid: String): Result<List<com.example.data.SafetyReportEntity>> = runCatching {
        val service = requireService()
        val raw = executeOrThrow(service.getMyReports())
        MatchLockApiMapper.parseMyReports(raw, reporterUid)
    }

    suspend fun deleteAccount(): Result<Unit> = runCatching {
        val service = requireService()
        executeOrThrow(service.deleteAccount())
    }

    private fun executeOrThrow(response: Response<ResponseBody>): String {
        if (response.isSuccessful) {
            return response.body()?.string().orEmpty()
        }
        val errorBody = runCatching { response.errorBody()?.string() }.getOrNull()
        throw ApiErrorParser.parse(response.code(), errorBody)
    }
}

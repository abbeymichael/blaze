package com.example.data.remote

import com.example.data.BatchDecision
import com.example.data.BatchProfileEntity
import com.example.data.FieldLibrary
import com.example.data.MatchRecordEntity
import com.example.data.MatchStatus
import com.example.data.PrivateStandChoice
import com.example.data.SafetyReportEntity
import com.example.data.SelfieStatus
import com.example.data.UserAccountEntity
import io.ktor.util.decodeBase64Bytes
import io.ktor.util.decodeBase64String
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class ParsedAuthPayload(
    val token: String,
    val firebaseCustomToken: String?,
    val userJson: JsonObject
)

object MatchLockApiMapper {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parseAuthPayload(rawJson: String): ParsedAuthPayload {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val payload = root["data"]?.jsonObject ?: root
        val token = payload["token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: root["token"]?.jsonPrimitive?.contentOrNull
        require(!token.isNullOrBlank()) { "Authentication response did not include a Sanctum token." }
        val firebaseToken = payload.optNullableString("firebase_custom_token")
            ?: root.optNullableString("firebase_custom_token")
        val userJson = payload["user"]?.jsonObject
            ?: root["user"]?.jsonObject
            ?: payload
        return ParsedAuthPayload(
            token = token,
            firebaseCustomToken = firebaseToken,
            userJson = userJson
        )
    }

    fun parseFirebaseTokenPayload(rawJson: String): FirebaseTokenPayload {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"]?.jsonObject ?: root
        return FirebaseTokenPayload(
            customToken = obj.optNullableString("firebase_custom_token") ?: "",
            firebaseUid = obj.optNullableString("firebase_uid") ?: "",
            expiresInSeconds = obj["expires_in_seconds"]?.jsonPrimitive?.longOrNull?.toInt() ?: 3600
        )
    }

    fun parsePhoneOtpChallenge(rawJson: String): PhoneOtpChallenge {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"]?.jsonObject ?: root
        return PhoneOtpChallenge(
            normalizedPhone = obj.optNullableString("normalized_phone") ?: "",
            expiresInSeconds = obj["expires_in_seconds"]?.jsonPrimitive?.longOrNull?.toInt() ?: 300
        )
    }

    fun parseUserObject(rawJson: String): JsonObject {
        val root = json.parseToJsonElement(rawJson).jsonObject
        return root["user"]?.jsonObject
            ?: root["data"]?.jsonObject?.let { data ->
                data["user"]?.jsonObject ?: data
            }
            ?: root
    }

    fun mergeUserEntity(
        existing: UserAccountEntity?,
        userJson: JsonObject,
        catalog: LookupCatalogState,
        emailFallback: String = ""
    ): UserAccountEntity {
        val remoteId = userJson.optNullableString("id")
            ?: userJson.optNullableString("user_id")
            ?: existing?.userId
            ?: error("User summary missing id")

        val regionObj = userJson["region"]?.jsonObject
        val districtObj = userJson["district"]?.jsonObject
        val cityObj = userJson["city"]?.jsonObject

        val regionCode = userJson.optNullableString("region_code")
            ?: regionObj.optNullableString("code")
            ?: existing?.regionCode
            ?: ""
        val regionName = regionObj.optNullableString("name")
            ?: userJson.optNullableString("region_name")
            ?: catalog.regionNameFor(regionCode)

        val districtCode = userJson.optNullableString("district_code")
            ?: districtObj.optNullableString("code")
            ?: existing?.districtCode
            ?: ""
        val districtName = districtObj.optNullableString("name")
            ?: userJson.optNullableString("district_name")
            ?: catalog.districtNameFor(regionCode, districtCode)

        val cityId = userJson.optLongOrNull("city_id")
            ?: cityObj.optLongOrNull("id")
            ?: existing?.cityId
        val cityName = cityObj.optNullableString("name")
            ?: userJson.optNullableString("city_name")
            ?: catalog.cityNameFor(districtCode, cityId)
        val cityStatus = cityObj.optNullableString("status")
            ?: userJson.optNullableString("city_status")
            ?: existing?.cityStatus
            ?: ""

        val derivedNeighborhood = buildString {
            val parts = listOf(cityName, districtName).filter { it.isNotBlank() }
            if (parts.isNotEmpty()) {
                append(parts.joinToString(", "))
            } else {
                append(existing?.neighborhood ?: "")
            }
        }

        val faithCodeOrLabel = userJson.optNullableString("faith_practice_code")
            ?: userJson["faith_practice"]?.jsonObject.optNullableString("code")
            ?: userJson.optNullableString("faith_practice")
        val childrenCodeOrLabel = userJson.optNullableString("children_view_code")
            ?: userJson["children_view"]?.jsonObject.optNullableString("code")
            ?: userJson.optNullableString("children_view")
        val familyCodeOrLabel = userJson.optNullableString("family_involvement_code")
            ?: userJson["family_involvement"]?.jsonObject.optNullableString("code")
            ?: userJson.optNullableString("family_involvement")
        val goalCodeOrLabel = userJson.optNullableString("five_year_goal_code")
            ?: userJson["five_year_goal"]?.jsonObject.optNullableString("code")
            ?: userJson.optNullableString("five_year_goal")
        val lifestyleCodeOrLabel = userJson.optNullableString("lifestyle_rhythm_code")
            ?: userJson["lifestyle_rhythm"]?.jsonObject.optNullableString("code")
            ?: userJson.optNullableString("lifestyle_rhythm")
        val habitCodeOrLabel = userJson.optNullableString("habit_code")
            ?: userJson["habit"]?.jsonObject.optNullableString("code")
            ?: userJson.optNullableString("habits")
        val expectationCodeOrLabel = userJson.optNullableString("relationship_expectation_code")
            ?: userJson["relationship_expectation"]?.jsonObject.optNullableString("code")
            ?: userJson.optNullableString("relationship_expectation")
        val bodyTypeCodeOrLabel = userJson.optNullableString("body_type_code")
            ?: userJson["body_type"]?.jsonObject.optNullableString("code")
            ?: userJson.optNullableString("body_type")

        val priorityArray = userJson["priority_topic_codes"]?.jsonArray
            ?: userJson["priority_topics"]?.jsonArray
        val priorityLabels = if (priorityArray != null) {
            val rawCodes = priorityArray.mapNotNull { item ->
                when (item) {
                    is JsonObject -> item.optNullableString("code") ?: item.optNullableString("label")
                    else -> item.jsonPrimitive.contentOrNull
                }
            }
            catalog.priorityLabelsFor(rawCodes)
        } else {
            existing?.priorityTopicsSerialized?.split("|")?.filter { it.isNotBlank() }.orEmpty()
        }

        val selfieRaw = userJson.optNullableString("selfie_status")
            ?: existing?.selfieStatus
            ?: SelfieStatus.NOT_SUBMITTED.name
        val accountStatus = userJson.optNullableString("account_status")
        val underageBlocked = userJson.optBooleanOrNull("underage_blocked")
            ?: accountStatus?.let { it == "AGE_BLOCKED" }
            ?: existing?.underageBlocked
            ?: false
        val suspended = userJson.optBooleanOrNull("suspended")
            ?: accountStatus?.let { it == "SUSPENDED" }
            ?: existing?.suspended
            ?: false

        val now = com.example.platform.PlatformClock.nowMillis()
        return UserAccountEntity(
            userId = remoteId,
            email = userJson.optNullableString("email") ?: existing?.email ?: emailFallback,
            passwordHash = existing?.passwordHash ?: "",
            passwordSalt = existing?.passwordSalt ?: "",
            phoneNumber = userJson.optNullableString("phone_number") ?: existing?.phoneNumber ?: "",
            phoneVerified = userJson.optBooleanOrNull("phone_verified") ?: existing?.phoneVerified ?: false,
            ageConfirmed = userJson.optBooleanOrNull("age_confirmed") ?: existing?.ageConfirmed ?: false,
            underageBlocked = underageBlocked,
            selfieStatus = SelfieStatus.safeValueOf(selfieRaw).name,
            selfieRejectionReason = userJson.optNullableString("selfie_rejection_reason")
                ?: existing?.selfieRejectionReason ?: "",
            profileLocked = userJson.optBooleanOrNull("profile_locked") ?: existing?.profileLocked ?: false,
            lifetimeResetUsed = userJson.optBooleanOrNull("lifetime_reset_used")
                ?: existing?.lifetimeResetUsed ?: false,
            suspended = suspended,
            suspensionReason = userJson.optNullableString("suspension_reason")
                ?: existing?.suspensionReason ?: "",
            wizardStep = userJson.optLongOrNull("wizard_step") ?: existing?.wizardStep ?: 0L,
            displayName = userJson.optNullableString("display_name") ?: existing?.displayName ?: "",
            age = userJson.optLongOrNull("age") ?: existing?.age ?: 0L,
            gender = userJson.optNullableString("gender_code")
                ?: userJson.optNullableString("gender")
                ?: existing?.gender ?: "",
            interestedIn = userJson.optNullableString("interested_in_code")
                ?: userJson.optNullableString("interested_in")
                ?: existing?.interestedIn ?: "",
            neighborhood = derivedNeighborhood,
            regionCode = regionCode,
            regionName = regionName,
            districtCode = districtCode,
            districtName = districtName,
            cityId = cityId,
            cityName = cityName,
            cityStatus = cityStatus,
            faithPractice = faithCodeOrLabel?.let { catalog.faithLabelFor(it) }
                ?: existing?.faithPractice ?: "",
            faithHardFilter = userJson.optBooleanOrNull("faith_hard_filter")
                ?: existing?.faithHardFilter ?: false,
            childrenView = childrenCodeOrLabel?.let { catalog.childrenLabelFor(it) }
                ?: existing?.childrenView ?: "",
            childrenHardFilter = userJson.optBooleanOrNull("children_hard_filter")
                ?: existing?.childrenHardFilter ?: false,
            familyInvolvement = familyCodeOrLabel?.let { catalog.familyLabelFor(it) }
                ?: existing?.familyInvolvement ?: "",
            fiveYearGoal = goalCodeOrLabel?.let { catalog.goalLabelFor(it) }
                ?: existing?.fiveYearGoal ?: "",
            lifestyleRhythm = lifestyleCodeOrLabel?.let { catalog.lifestyleLabelFor(it) }
                ?: existing?.lifestyleRhythm ?: "",
            habits = habitCodeOrLabel?.let { catalog.habitLabelFor(it) }
                ?: existing?.habits ?: "",
            relationshipExpectation = expectationCodeOrLabel?.let { catalog.expectationLabelFor(it) }
                ?: existing?.relationshipExpectation ?: "",
            dealbreaker = userJson.optNullableString("dealbreaker") ?: existing?.dealbreaker ?: "",
            bodyTypeText = bodyTypeCodeOrLabel?.let { catalog.bodyTypeLabelFor(it) }
                ?: existing?.bodyTypeText ?: "",
            priorityTopicsSerialized = priorityLabels.joinToString("|"),
            hiddenPhotoUri = userJson.optNullableString("hidden_photo_url")
                ?: userJson.optNullableString("portrait_url")
                ?: existing?.hiddenPhotoUri ?: "",
            snipPreviewUrl = userJson.optNullableString("snip_preview_url")
                ?: existing?.snipPreviewUrl ?: "",
            snipPreviewStatus = userJson.optNullableString("snip_preview_status")
                ?: existing?.snipPreviewStatus ?: "",
            cohortName = userJson.optNullableString("cohort_name")
                ?: regionName.ifBlank { existing?.cohortName ?: "" },
            cohortWaitlisted = userJson.optBooleanOrNull("cohort_waitlisted")
                ?: existing?.cohortWaitlisted ?: false,
            coolingOffActive = userJson.optBooleanOrNull("cooling_off_active")
                ?: existing?.coolingOffActive ?: false,
            coolingOffStartedAtMillis = userJson.optLongOrNull("cooling_off_started_at_ms")
                ?: existing?.coolingOffStartedAtMillis ?: 0L,
            coolingOffEndsAtMillis = userJson.optLongOrNull("cooling_off_ends_at_ms")
                ?: existing?.coolingOffEndsAtMillis ?: 0L,
            handoverPartnerName = userJson.optNullableString("handover_partner_name")
                ?: existing?.handoverPartnerName ?: "",
            handoverPartnerContact = userJson.optNullableString("handover_partner_contact")
                ?: existing?.handoverPartnerContact ?: "",
            handoverMyContact = userJson.optNullableString("handover_my_contact")
                ?: existing?.handoverMyContact ?: "",
            excludedCandidateCodesSerialized = existing?.excludedCandidateCodesSerialized ?: "",
            firebaseCustomToken = userJson.optNullableString("firebase_custom_token")
                ?: existing?.firebaseCustomToken ?: "",
            firebaseUid = userJson.optNullableString("public_uid")
                ?: userJson.optNullableString("firebase_uid")
                ?: extractUidFromCustomToken(userJson.optNullableString("firebase_custom_token"))
                ?: existing?.firebaseUid ?: "",
            remoteSynced = true,
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now
        )
    }

    fun parseHiddenPhotoResult(rawJson: String): HiddenPhotoUploadResult {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"]?.jsonObject ?: root
        return HiddenPhotoUploadResult(
            hiddenPhotoUrl = obj.optNullableString("hidden_photo_url")
                ?: obj.optNullableString("portrait_url")
                ?: obj.optNullableString("photo_url")
                ?: "",
            snipPreviewUrl = obj.optNullableString("snip_preview_url")
                ?: obj.optNullableString("snip_url")
                ?: "",
            snipPreviewStatus = obj.optNullableString("snip_preview_status") ?: "READY"
        )
    }

    fun parseLookups(rawJson: String, current: LookupCatalogState): LookupCatalogState {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"]?.jsonObject ?: root

        val regionsArray = obj["regions"]?.jsonArray
        val regions = if (regionsArray != null) {
            regionsArray.mapNotNull { element ->
                val item = element as? JsonObject ?: return@mapNotNull null
                val code = item.optNullableString("code") ?: return@mapNotNull null
                val name = item.optNullableString("name") ?: code
                RegionItem(code = code, name = name)
            }.ifEmpty { current.regions }
        } else current.regions

        val districtsByRegion = current.districtsByRegion.toMutableMap()
        if (regionsArray != null) {
            for (element in regionsArray) {
                val rObj = element as? JsonObject ?: continue
                val rCode = rObj.optNullableString("code") ?: continue
                val dArr = rObj["districts"]?.jsonArray ?: continue
                val parsed = parseDistrictList(dArr, rCode)
                if (parsed.isNotEmpty()) {
                    districtsByRegion[rCode] = parsed
                }
            }
        }

        val groupsObj = obj["lookups"]?.jsonObject
            ?: obj["groups"]?.jsonObject
            ?: obj["dictionaries"]?.jsonObject
            ?: obj

        fun extractOptions(keys: List<String>, fallback: List<LookupOption>): List<LookupOption> {
            for (k in keys) {
                val arr = groupsObj[k]?.jsonArray ?: obj[k]?.jsonArray
                if (arr != null) {
                    val items = arr.mapNotNull { elem ->
                        val item = elem as? JsonObject ?: return@mapNotNull null
                        val code = item.optNullableString("code") ?: return@mapNotNull null
                        val label = item.optNullableString("label")
                            ?: item.optNullableString("name")
                            ?: code
                        LookupOption(code = code, label = label)
                    }
                    if (items.isNotEmpty()) return items
                }
            }
            return fallback
        }

        val limitsObj = obj["limits"]?.jsonObject
        val limits = if (limitsObj != null) {
            ProductLimits(
                maxActiveInterests = limitsObj["max_active_interests"]?.jsonPrimitive?.longOrNull?.toInt() ?: 3,
                maxActiveMatches = limitsObj["max_active_matches"]?.jsonPrimitive?.longOrNull?.toInt() ?: 3,
                batchSize = limitsObj["batch_size"]?.jsonPrimitive?.longOrNull?.toInt() ?: 6,
                defaultRoomDays = limitsObj["default_room_days"]?.jsonPrimitive?.longOrNull?.toInt() ?: 10,
                extensionDays = limitsObj["extension_days"]?.jsonPrimitive?.longOrNull?.toInt() ?: 3,
                maxShortNoteLength = limitsObj["max_short_note_length"]?.jsonPrimitive?.longOrNull?.toInt() ?: 300,
                maxDealbreakerLength = limitsObj["max_dealbreaker_length"]?.jsonPrimitive?.longOrNull?.toInt() ?: 180,
                coolingOffDays = limitsObj["cooling_off_days"]?.jsonPrimitive?.longOrNull?.toInt() ?: 7
            )
        } else current.limits

        val questionArr = groupsObj["room_question_prompts"]?.jsonArray
            ?: obj["room_question_prompts"]?.jsonArray
        val parsedQuestions = if (questionArr != null) {
            questionArr.mapNotNull { elem ->
                val item = elem as? JsonObject ?: return@mapNotNull null
                val code = item.optNullableString("code") ?: return@mapNotNull null
                val text = item.optNullableString("prompt_text")
                    ?: item.optNullableString("label")
                    ?: return@mapNotNull null
                QuestionPromptItem(code = code, promptText = text)
            }.ifEmpty { current.roomQuestionPrompts }
        } else current.roomQuestionPrompts

        val reportCatArr = groupsObj["report_categories"]?.jsonArray
            ?: obj["report_categories"]?.jsonArray
        val parsedReportCategories = if (reportCatArr != null) {
            reportCatArr.mapNotNull { elem ->
                val item = elem as? JsonObject ?: return@mapNotNull null
                val code = item.optNullableString("code") ?: return@mapNotNull null
                val label = item.optNullableString("label")
                    ?: item.optNullableString("title")
                    ?: code
                val subtitle = item.optNullableString("subtitle") ?: ""
                val zeroTolerance = item.optBooleanOrNull("zero_tolerance") ?: false
                ReportCategoryItem(
                    code = code,
                    label = label,
                    subtitle = subtitle,
                    zeroTolerance = zeroTolerance
                )
            }.ifEmpty { current.reportCategories }
        } else current.reportCategories

        return current.copy(
            regions = regions,
            districtsByRegion = districtsByRegion,
            genders = extractOptions(listOf("gender", "genders"), current.genders),
            interestedInOptions = extractOptions(listOf("interested_in", "interested_in_options"), current.interestedInOptions),
            faithOptions = extractOptions(listOf("faith_practice", "faith_practices"), current.faithOptions),
            childrenOptions = extractOptions(listOf("children_view", "children_views"), current.childrenOptions),
            familyInvolvementOptions = extractOptions(listOf("family_involvement", "family_involvements"), current.familyInvolvementOptions),
            fiveYearGoals = extractOptions(listOf("five_year_goal", "five_year_goals"), current.fiveYearGoals),
            lifestyleOptions = extractOptions(listOf("lifestyle_rhythm", "lifestyle_rhythms"), current.lifestyleOptions),
            habitOptions = extractOptions(listOf("habit", "habits"), current.habitOptions),
            expectationOptions = extractOptions(listOf("relationship_expectation", "relationship_expectations"), current.expectationOptions),
            bodyTypeOptions = extractOptions(listOf("body_type", "body_types"), current.bodyTypeOptions),
            priorityTopics = extractOptions(listOf("priority_topic", "priority_topics"), current.priorityTopics),
            roomQuestionPrompts = parsedQuestions,
            reportCategories = parsedReportCategories,
            limits = limits,
            syncedFromServer = true
        )
    }

    fun parseDistrictsResponse(rawJson: String, regionCode: String): List<DistrictItem> {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"]?.jsonObject ?: root
        val arr = obj["districts"]?.jsonArray
            ?: root["districts"]?.jsonArray
            ?: obj["data"]?.jsonArray
            ?: JsonArray(emptyList())
        return parseDistrictList(arr, regionCode)
    }

    private fun parseDistrictList(arr: JsonArray, regionCode: String): List<DistrictItem> {
        return arr.mapNotNull { elem ->
            val item = elem as? JsonObject ?: return@mapNotNull null
            val code = item.optNullableString("code") ?: return@mapNotNull null
            val name = item.optNullableString("name") ?: code
            val rCode = item.optNullableString("region_code") ?: regionCode
            DistrictItem(code = code, regionCode = rCode, name = name)
        }
    }

    fun parseCitiesResponse(rawJson: String, districtCode: String): List<CityItem> {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"]?.jsonObject ?: root
        val arr = obj["cities"]?.jsonArray
            ?: root["cities"]?.jsonArray
            ?: root["data"]?.jsonArray
            ?: JsonArray(emptyList())
        return arr.mapNotNull { elem ->
            val item = elem as? JsonObject ?: return@mapNotNull null
            parseSingleCityObject(item, districtCode)
        }
    }

    fun parseSingleCityResponse(rawJson: String, districtCode: String): CityItem {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["city"]?.jsonObject
            ?: root["data"]?.jsonObject?.let { it["city"]?.jsonObject ?: it }
            ?: root
        return parseSingleCityObject(obj, districtCode)
            ?: error("Could not parse city response.")
    }

    private fun parseSingleCityObject(obj: JsonObject, fallbackDistrictCode: String): CityItem? {
        val id = obj.optLongOrNull("id") ?: return null
        val name = obj.optNullableString("name") ?: return null
        return CityItem(
            id = id,
            districtCode = obj.optNullableString("district_code") ?: fallbackDistrictCode,
            name = name,
            slug = obj.optNullableString("slug") ?: "",
            status = obj.optNullableString("status") ?: "VERIFIED"
        )
    }

    fun parseBatchProfiles(
        rawJson: String,
        userId: String,
        catalog: LookupCatalogState
    ): List<BatchProfileEntity> {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val arr = root["profiles"]?.jsonArray
            ?: root["batch"]?.jsonArray
            ?: root["candidates"]?.jsonArray
            ?: root["data"]?.jsonArray
            ?: root["data"]?.jsonObject?.let { data ->
                data["profiles"]?.jsonArray
                    ?: data["batch"]?.jsonArray
                    ?: data["candidates"]?.jsonArray
            }
            ?: JsonArray(emptyList())

        return arr.mapNotNull { elem ->
            val item = elem as? JsonObject ?: return@mapNotNull null
            val candidateObj = item["candidate"]?.jsonObject ?: item["profile"]?.jsonObject ?: item
            val batchId = item.optNullableString("id")
                ?: item.optNullableString("batch_profile_id")
                ?: return@mapNotNull null
            val candidateCode = item.optNullableString("candidate_code")
                ?: candidateObj.optNullableString("candidate_code")
                ?: batchId
            val displayName = candidateObj.optNullableString("display_name") ?: ""
            val age = candidateObj.optLongOrNull("age") ?: 0L
            val gender = candidateObj.optNullableString("gender_code")
                ?: candidateObj.optNullableString("gender")
                ?: ""

            val cityName = candidateObj.optNullableString("city_name")
                ?: candidateObj["city"]?.jsonObject.optNullableString("name")
                ?: ""
            val districtName = candidateObj.optNullableString("district_name")
                ?: candidateObj["district"]?.jsonObject.optNullableString("name")
                ?: ""
            val neighborhood = candidateObj.optNullableString("neighborhood")
                ?: candidateObj.optNullableString("locality")
                ?: listOf(cityName, districtName).filter { it.isNotBlank() }.joinToString(", ")

            val faith = catalog.faithLabelFor(
                candidateObj.optNullableString("faith_practice_label")
                    ?: candidateObj.optNullableString("faith_practice_code")
                    ?: candidateObj.optNullableString("faith_practice")
                    ?: ""
            )
            val children = catalog.childrenLabelFor(
                candidateObj.optNullableString("children_view_label")
                    ?: candidateObj.optNullableString("children_view_code")
                    ?: candidateObj.optNullableString("children_view")
                    ?: ""
            )
            val family = catalog.familyLabelFor(
                candidateObj.optNullableString("family_involvement_label")
                    ?: candidateObj.optNullableString("family_involvement_code")
                    ?: candidateObj.optNullableString("family_involvement")
                    ?: ""
            )
            val goal = catalog.goalLabelFor(
                candidateObj.optNullableString("five_year_goal_label")
                    ?: candidateObj.optNullableString("five_year_goal_code")
                    ?: candidateObj.optNullableString("five_year_goal")
                    ?: ""
            )
            val lifestyle = catalog.lifestyleLabelFor(
                candidateObj.optNullableString("lifestyle_rhythm_label")
                    ?: candidateObj.optNullableString("lifestyle_rhythm_code")
                    ?: candidateObj.optNullableString("lifestyle_rhythm")
                    ?: ""
            )
            val habits = catalog.habitLabelFor(
                candidateObj.optNullableString("habit_label")
                    ?: candidateObj.optNullableString("habit_code")
                    ?: candidateObj.optNullableString("habits")
                    ?: ""
            )
            val expectation = catalog.expectationLabelFor(
                candidateObj.optNullableString("relationship_expectation_label")
                    ?: candidateObj.optNullableString("relationship_expectation_code")
                    ?: candidateObj.optNullableString("relationship_expectation")
                    ?: ""
            )
            val bodyType = catalog.bodyTypeLabelFor(
                candidateObj.optNullableString("body_type_label")
                    ?: candidateObj.optNullableString("body_type_code")
                    ?: candidateObj.optNullableString("body_type")
                    ?: ""
            )

            BatchProfileEntity(
                id = batchId,
                userId = userId,
                candidateCode = candidateCode,
                displayName = displayName,
                age = age,
                gender = gender,
                neighborhood = neighborhood,
                faithPractice = faith,
                childrenView = children,
                familyInvolvement = family,
                fiveYearGoal = goal,
                lifestyleRhythm = lifestyle,
                habits = habits,
                relationshipExpectation = expectation,
                bodyTypeText = bodyType,
                fitReason = item.optNullableString("fit_reason") ?: "",
                compatibilityScore = item.optLongOrNull("compatibility_score") ?: 0L,
                batchCycle = item.optNullableString("batch_cycle") ?: "",
                decision = BatchDecision.safeValueOf(item.optNullableString("decision")).name,
                sharedGround = item.optNullableString("shared_ground") ?: "",
                snipPreviewUrl = candidateObj.optNullableString("snip_preview_url")
                    ?: item.optNullableString("snip_preview_url")
                    ?: ""
            )
        }
    }

    fun parseBatchDecisionResponse(rawJson: String): BatchDecisionApiResult {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"]?.jsonObject ?: root
        val room = obj["room"]?.jsonObject ?: obj["match"]?.jsonObject
        return BatchDecisionApiResult(
            matched = obj.optBooleanOrNull("matched") ?: false,
            matchId = room.optNullableString("id") ?: obj.optNullableString("match_id"),
            candidateCode = room.optNullableString("candidate_code"),
            roomPartnerName = room.optNullableString("partner_name")
                ?: room.optNullableString("display_name"),
            age = room.optLongOrNull("age"),
            neighborhood = room.optNullableString("neighborhood"),
            compatibilityScore = room.optLongOrNull("compatibility_score"),
            sharedGround = room.optNullableString("shared_ground"),
            revealPhotoUrl = room.optNullableString("reveal_photo_url"),
            roomTotalDays = room.optLongOrNull("room_total_days")?.toInt(),
            roomCreatedAtMs = room.optLongOrNull("room_created_at_ms"),
            relayStatus = obj.optNullableString("relay_status")
        )
    }

    fun parseRoomsList(
        rawJson: String,
        userId: String,
        existingById: Map<String, MatchRecordEntity> = emptyMap()
    ): List<MatchRecordEntity> {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val arr = root["rooms"]?.jsonArray
            ?: root["data"]?.jsonObject?.get("rooms")?.jsonArray
            ?: root["data"]?.jsonArray
            ?: JsonArray(emptyList())
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            parseRoomObject(obj, userId, existingById[obj.optNullableString("id")])
        }
    }

    fun parseSingleRoom(
        rawJson: String,
        userId: String,
        existing: MatchRecordEntity? = null
    ): MatchRecordEntity {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["room"]?.jsonObject
            ?: root["data"]?.jsonObject?.let { it["room"]?.jsonObject ?: it }
            ?: root
        return parseRoomObject(obj, userId, existing)
            ?: error("Could not parse introduction room payload.")
    }

    private fun parseRoomObject(
        obj: JsonObject,
        userId: String,
        existing: MatchRecordEntity?
    ): MatchRecordEntity? {
        val roomId = obj.optNullableString("id") ?: return null
        val now = com.example.platform.PlatformClock.nowMillis()
        val statusRaw = obj.optNullableString("status") ?: existing?.status ?: MatchStatus.ACTIVE.name
        val status = MatchStatus.safeValueOf(statusRaw).name
        val bothReady = obj.optBooleanOrNull("both_ready_to_connect")
            ?: existing?.bothReadyToConnect ?: false
        val myStand = PrivateStandChoice.safeValueOf(
            obj.optNullableString("my_stand") ?: existing?.myStand
        ).name
        val partnerStand = if (bothReady) {
            PrivateStandChoice.READY_TO_CONNECT.name
        } else {
            existing?.partnerStand ?: PrivateStandChoice.KEEP_TALKING.name
        }
        val acceptedForMe = obj.optBooleanOrNull("photo_request_accepted_for_me")
            ?: obj.optBooleanOrNull("photo_consent_granted")
            ?: existing?.photoRequestAcceptedByPartner ?: false
        val acceptedByMe = obj.optBooleanOrNull("photo_request_accepted_by_me")
            ?: existing?.photoRequestAcceptedByMe ?: false
        val partnerHandoverContact = obj.optNullableString("partner_handover_contact")
            ?: existing?.partnerHandoverContact ?: ""
        val handoverConfirmedByMe = obj.optBooleanOrNull("handover_confirmed_by_me")
            ?: existing?.handoverConfirmedByMe ?: false

        return MatchRecordEntity(
            id = roomId,
            userId = userId,
            candidateCode = obj.optNullableString("candidate_code")
                ?: existing?.candidateCode ?: roomId,
            displayName = obj.optNullableString("display_name")
                ?: obj.optNullableString("partner_name")
                ?: existing?.displayName ?: "",
            age = obj.optLongOrNull("age") ?: existing?.age ?: 0L,
            neighborhood = obj.optNullableString("neighborhood")
                ?: existing?.neighborhood ?: "",
            snipPreviewUrl = obj.optNullableString("snip_preview_url")
                ?: existing?.snipPreviewUrl ?: "",
            revealPhotoUrl = obj.optNullableString("reveal_photo_url")
                ?: existing?.revealPhotoUrl ?: "",
            compatibilityScore = obj.optLongOrNull("compatibility_score")
                ?: existing?.compatibilityScore ?: 0L,
            sharedGround = obj.optNullableString("shared_ground")
                ?: existing?.sharedGround ?: "",
            status = status,
            contactSharedByMe = handoverConfirmedByMe,
            sharedPhoneNumber = existing?.sharedPhoneNumber ?: "",
            theirSharedPhone = partnerHandoverContact,
            revealSeen = obj.optBooleanOrNull("reveal_seen")
                ?: existing?.revealSeen ?: false,
            closureTipMessage = obj.optNullableString("closure_tip_message")
                ?: existing?.closureTipMessage ?: "",
            updatedAtMillis = now,
            roomCreatedAtMillis = obj.optLongOrNull("room_created_at_ms")
                ?: existing?.roomCreatedAtMillis ?: now,
            roomTotalDays = obj.optLongOrNull("room_total_days")?.toInt()
                ?: existing?.roomTotalDays ?: FieldLibrary.DEFAULT_ROOM_DAYS,
            simulatedDayOffset = 0,
            extensionUsed = obj.optBooleanOrNull("extension_used")
                ?: existing?.extensionUsed ?: false,
            myStand = myStand,
            partnerStand = partnerStand,
            bothReadyToConnect = bothReady,
            photoRequestAcceptedByPartner = acceptedForMe,
            photoRequestAcceptedByMe = acceptedByMe,
            lastPhotoNoThanksAtMillis = obj.optLongOrNull("last_photo_no_thanks_at_ms")
                ?: existing?.lastPhotoNoThanksAtMillis ?: 0L,
            handoverConfirmedByMe = handoverConfirmedByMe,
            handoverContactToShare = existing?.handoverContactToShare ?: "",
            partnerHandoverContact = partnerHandoverContact,
            closureReason = obj.optNullableString("closure_reason")
                ?: existing?.closureReason ?: ""
        )
    }

    fun parseCardMutationResult(rawJson: String): RoomCardMutationResult {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"]?.jsonObject ?: root
        return RoomCardMutationResult(
            cardId = obj.optNullableString("card_id") ?: obj.optNullableString("id") ?: "",
            eventId = obj.optNullableString("event_id") ?: "",
            cardStatus = obj.optNullableString("card_status") ?: "WAITING",
            promptText = obj.optNullableString("prompt_text") ?: "",
            createdAtMs = obj.optLongOrNull("created_at_ms")
                ?: obj.optLongOrNull("updated_at_ms")
                ?: com.example.platform.PlatformClock.nowMillis(),
            answeredQuestionId = obj.optNullableString("answered_question_id")
        )
    }

    fun parseOneTimePhotoUpload(rawJson: String): OneTimePhotoUploadResult {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"]?.jsonObject ?: root
        return OneTimePhotoUploadResult(
            cardId = obj.optNullableString("card_id") ?: "",
            photoId = obj.optNullableString("photo_id") ?: "",
            cardStatus = obj.optNullableString("card_status") ?: "UNOPENED",
            flaggedExplicit = obj.optBooleanOrNull("flagged_explicit") ?: false,
            createdAtMs = obj.optLongOrNull("created_at_ms") ?: com.example.platform.PlatformClock.nowMillis()
        )
    }

    fun parseOneTimePhotoOpenJson(rawJson: String): OneTimePhotoOpenResult {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"]?.jsonObject ?: root
        val base64Str = obj.optNullableString("image_base64")
            ?: error("Photo response did not include image bytes.")
        val bytes = base64Str.decodeBase64Bytes()
        return OneTimePhotoOpenResult(
            jpegBytes = bytes,
            flaggedExplicit = obj.optBooleanOrNull("flagged_explicit") ?: false
        )
    }

    fun parseTimeExtensionRespond(rawJson: String): TimeExtensionRespondResult {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"]?.jsonObject ?: root
        return TimeExtensionRespondResult(
            cardId = obj.optNullableString("card_id") ?: "",
            cardStatus = obj.optNullableString("card_status") ?: "NOT_NEEDED",
            roomTotalDays = obj.optLongOrNull("room_total_days")?.toInt() ?: FieldLibrary.DEFAULT_ROOM_DAYS
        )
    }

    fun parseStandUpdate(rawJson: String): StandUpdateResult {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"]?.jsonObject ?: root
        return StandUpdateResult(
            myStand = obj.optNullableString("my_stand") ?: PrivateStandChoice.KEEP_TALKING.name,
            bothReadyToConnect = obj.optBooleanOrNull("both_ready_to_connect") ?: false,
            roomStatus = obj.optNullableString("room_status") ?: MatchStatus.ACTIVE.name
        )
    }

    fun parseHandoverResult(rawJson: String): HandoverResult {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"]?.jsonObject ?: root
        return HandoverResult(
            handoverCompleted = obj.optBooleanOrNull("handover_completed") ?: false,
            partnerName = obj.optNullableString("partner_name") ?: "",
            partnerContact = obj.optNullableString("partner_contact") ?: "",
            myContact = obj.optNullableString("my_contact") ?: "",
            coolingOffActive = obj.optBooleanOrNull("cooling_off_active") ?: false,
            coolingOffEndsAtMs = obj.optLongOrNull("cooling_off_ends_at_ms") ?: 0L
        )
    }

    fun parseSubmitReportResult(rawJson: String): SubmitReportResult {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"]?.jsonObject ?: root
        return SubmitReportResult(
            reportId = obj.optNullableString("report_id") ?: obj.optNullableString("id") ?: "",
            zeroToleranceTriggered = obj.optBooleanOrNull("zero_tolerance_triggered") ?: false,
            moderationStatus = obj.optNullableString("moderation_status") ?: "QUEUED_FOR_REVIEW"
        )
    }

    fun parseMyReports(rawJson: String, reporterUid: String): List<SafetyReportEntity> {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val arr = root["reports"]?.jsonArray
            ?: root["data"]?.jsonObject?.get("reports")?.jsonArray
            ?: root["data"]?.jsonArray
            ?: JsonArray(emptyList())
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val id = obj.optNullableString("id") ?: obj.optNullableString("report_id") ?: return@mapNotNull null
            SafetyReportEntity(
                id = id,
                reporterUid = reporterUid,
                targetCode = obj.optNullableString("target_code") ?: "",
                targetDisplayName = obj.optNullableString("target_display_name") ?: "Member",
                surface = obj.optNullableString("surface") ?: "CHAT",
                category = obj.optNullableString("category_code")
                    ?: obj.optNullableString("category") ?: "HARASSMENT",
                details = obj.optNullableString("details") ?: "",
                zeroToleranceTriggered = obj.optBooleanOrNull("zero_tolerance_triggered") ?: false,
                moderationStatus = obj.optNullableString("moderation_status") ?: "QUEUED_FOR_REVIEW",
                createdAtMillis = obj.optLongOrNull("created_at_ms") ?: com.example.platform.PlatformClock.nowMillis(),
                evidenceSnapshot = ""
            )
        }
    }

    fun parseRelayEventJson(obj: JsonObject, fallbackEventId: String = ""): RelayEventEnvelope? {
        val eventId = obj.optNullableString("event_id") ?: fallbackEventId.takeIf { it.isNotBlank() } ?: return null
        val roomId = obj.optNullableString("room_id") ?: return null
        val patchObj = obj["room_patch"]?.jsonObject
        val patch = patchObj?.let {
            RoomPatchPayload(
                status = it.optNullableString("status"),
                closureReason = it.optNullableString("closure_reason"),
                closureTipMessage = it.optNullableString("closure_tip_message"),
                handoverPartnerContact = it.optNullableString("handover_partner_contact"),
                bothReadyToConnect = it.optBooleanOrNull("both_ready_to_connect"),
                photoConsentGranted = it.optBooleanOrNull("photo_consent_granted"),
                roomTotalDays = it.optLongOrNull("room_total_days")?.toInt(),
                answeredQuestionId = it.optNullableString("answered_question_id")
            )
        }
        return RelayEventEnvelope(
            eventId = eventId,
            roomId = roomId,
            senderUid = obj.optNullableString("sender_uid") ?: "",
            eventKind = obj.optNullableString("event_kind") ?: "NEW_CARD",
            cardId = obj.optNullableString("card_id") ?: eventId,
            cardType = obj.optNullableString("card_type") ?: "SHORT_NOTE",
            body = obj.optNullableString("body") ?: "",
            cardStatus = obj.optNullableString("card_status") ?: "",
            secondaryText = obj.optNullableString("secondary_text") ?: "",
            photoId = obj.optNullableString("photo_id"),
            flaggedExplicit = obj.optBooleanOrNull("flagged_explicit") ?: false,
            roomPatch = patch,
            createdAtMs = obj.optLongOrNull("created_at_ms") ?: com.example.platform.PlatformClock.nowMillis()
        )
    }

    fun extractUidFromCustomToken(jwt: String?): String? {
        if (jwt.isNullOrBlank()) return null
        val parts = jwt.split(".")
        if (parts.size < 2) return null
        return runCatching {
            val decoded = parts[1].decodeBase64String()
            val jsonObj = json.parseToJsonElement(decoded).jsonObject
            jsonObj.optNullableString("uid") ?: jsonObj.optNullableString("sub")
        }.getOrNull()
    }

    private fun JsonObject?.optNullableString(key: String): String? {
        if (this == null) return null
        val elem = this[key] ?: return null
        val value = elem.jsonPrimitive.contentOrNull?.trim() ?: return null
        return value.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    private fun JsonObject?.optLongOrNull(key: String): Long? {
        if (this == null) return null
        val elem = this[key] ?: return null
        return elem.jsonPrimitive.longOrNull
    }

    private fun JsonObject?.optBooleanOrNull(key: String): Boolean? {
        if (this == null) return null
        val elem = this[key] ?: return null
        val prim = elem.jsonPrimitive
        prim.booleanOrNull?.let { return it }
        prim.longOrNull?.let { return it != 0L }
        val str = prim.contentOrNull
        if (str != null) {
            return str.equals("true", ignoreCase = true) || str == "1"
        }
        return null
    }
}

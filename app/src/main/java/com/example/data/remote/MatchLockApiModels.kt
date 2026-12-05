package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.json.JSONObject

data class RegisterRequest(
    @Json(name = "display_name") val displayName: String,
    @Json(name = "email") val email: String,
    @Json(name = "password") val password: String,
    @Json(name = "device_name") val deviceName: String
)

data class LoginRequest(
    @Json(name = "email") val email: String,
    @Json(name = "password") val password: String,
    @Json(name = "device_name") val deviceName: String
)

data class RequestOtpRequest(
    @Json(name = "phone_number") val phoneNumber: String
)

data class VerifyPhoneRequest(
    @Json(name = "phone_number") val phoneNumber: String,
    @Json(name = "otp_code") val otpCode: String,
    @Json(name = "age_confirmed") val ageConfirmed: Boolean
)

data class CreateCityRequest(
    @Json(name = "district_code") val districtCode: String,
    @Json(name = "name") val name: String
)

data class WizardDraftRequest(
    @Json(name = "wizard_step") val wizardStep: Int? = null,
    @Json(name = "display_name") val displayName: String? = null,
    @Json(name = "age") val age: Int? = null,
    @Json(name = "gender_code") val genderCode: String? = null,
    @Json(name = "interested_in_code") val interestedInCode: String? = null,
    @Json(name = "region_code") val regionCode: String? = null,
    @Json(name = "district_code") val districtCode: String? = null,
    @Json(name = "city_id") val cityId: Long? = null,
    @Json(name = "faith_practice_code") val faithPracticeCode: String? = null,
    @Json(name = "faith_hard_filter") val faithHardFilter: Boolean? = null,
    @Json(name = "children_view_code") val childrenViewCode: String? = null,
    @Json(name = "children_hard_filter") val childrenHardFilter: Boolean? = null,
    @Json(name = "family_involvement_code") val familyInvolvementCode: String? = null,
    @Json(name = "five_year_goal_code") val fiveYearGoalCode: String? = null,
    @Json(name = "lifestyle_rhythm_code") val lifestyleRhythmCode: String? = null,
    @Json(name = "habit_code") val habitCode: String? = null,
    @Json(name = "relationship_expectation_code") val relationshipExpectationCode: String? = null,
    @Json(name = "dealbreaker") val dealbreaker: String? = null,
    @Json(name = "body_type_code") val bodyTypeCode: String? = null,
    @Json(name = "priority_topic_codes") val priorityTopicCodes: List<String>? = null
)

data class BatchDecisionRequest(
    @Json(name = "decision") val decision: String
)

data class AckRelayRequest(
    @Json(name = "event_ids") val eventIds: List<String>
)

data class SendShortNoteRequest(
    @Json(name = "body") val body: String
)

data class SendQuestionRequest(
    @Json(name = "prompt_code") val promptCode: String
)

data class RespondPhotoRequestBody(
    @Json(name = "response") val response: String
)

data class RespondExtensionRequest(
    @Json(name = "agree") val agree: Boolean
)

data class UpdateStandRequest(
    @Json(name = "choice") val choice: String
)

data class HandoverRequest(
    @Json(name = "contact_to_share") val contactToShare: String
)

data class RegisterDeviceRequest(
    @Json(name = "fcm_token") val fcmToken: String,
    @Json(name = "device_name") val deviceName: String,
    @Json(name = "matches_enabled") val matchesEnabled: Boolean,
    @Json(name = "room_activity_enabled") val roomActivityEnabled: Boolean,
    @Json(name = "interests_and_batches_enabled") val interestsAndBatchesEnabled: Boolean,
    @Json(name = "room_clock_enabled") val roomClockEnabled: Boolean
)

data class ReportContextItem(
    @Json(name = "sender_role") val senderRole: String,
    @Json(name = "card_type") val cardType: String,
    @Json(name = "body") val body: String,
    @Json(name = "created_at_ms") val createdAtMs: Long
)

data class CreateReportRequest(
    @Json(name = "target_code") val targetCode: String,
    @Json(name = "surface") val surface: String,
    @Json(name = "category_code") val categoryCode: String,
    @Json(name = "details") val details: String? = null,
    @Json(name = "batch_candidate_id") val batchCandidateId: String? = null,
    @Json(name = "room_id") val roomId: String? = null,
    @Json(name = "recent_context") val recentContext: List<ReportContextItem>? = null
)

data class LookupOption(
    val code: String,
    val label: String
)

data class QuestionPromptItem(
    val code: String,
    val promptText: String
)

data class ReportCategoryItem(
    val code: String,
    val label: String,
    val subtitle: String,
    val zeroTolerance: Boolean
)

data class RegionItem(
    val code: String,
    val name: String
)

data class DistrictItem(
    val code: String,
    val regionCode: String,
    val name: String
)

data class CityItem(
    val id: Long,
    val districtCode: String,
    val name: String,
    val slug: String = "",
    val status: String = "VERIFIED"
)

data class ProductLimits(
    val maxActiveInterests: Int = 3,
    val maxActiveMatches: Int = 3,
    val batchSize: Int = 6,
    val defaultRoomDays: Int = 10,
    val extensionDays: Int = 3,
    val maxShortNoteLength: Int = 300,
    val maxDealbreakerLength: Int = 180,
    val coolingOffDays: Int = 7
)

data class PhoneOtpChallenge(
    val normalizedPhone: String,
    val expiresInSeconds: Int
)

data class FirebaseTokenPayload(
    val customToken: String,
    val firebaseUid: String,
    val expiresInSeconds: Int
)

data class HiddenPhotoUploadResult(
    val hiddenPhotoUrl: String,
    val snipPreviewUrl: String,
    val snipPreviewStatus: String
)

data class BatchDecisionApiResult(
    val matched: Boolean,
    val matchId: String?,
    val candidateCode: String?,
    val roomPartnerName: String?,
    val age: Long?,
    val neighborhood: String?,
    val compatibilityScore: Long?,
    val sharedGround: String?,
    val revealPhotoUrl: String?,
    val roomTotalDays: Int?,
    val roomCreatedAtMs: Long?,
    val relayStatus: String?
)

data class RoomCardMutationResult(
    val cardId: String,
    val eventId: String,
    val cardStatus: String,
    val promptText: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val answeredQuestionId: String? = null
)

data class OneTimePhotoUploadResult(
    val cardId: String,
    val photoId: String,
    val cardStatus: String,
    val flaggedExplicit: Boolean,
    val createdAtMs: Long
)

data class OneTimePhotoOpenResult(
    val jpegBytes: ByteArray,
    val flaggedExplicit: Boolean
)

data class TimeExtensionRespondResult(
    val cardId: String,
    val cardStatus: String,
    val roomTotalDays: Int
)

data class StandUpdateResult(
    val myStand: String,
    val bothReadyToConnect: Boolean,
    val roomStatus: String
)

data class HandoverResult(
    val handoverCompleted: Boolean,
    val partnerName: String = "",
    val partnerContact: String = "",
    val myContact: String = "",
    val coolingOffActive: Boolean = false,
    val coolingOffEndsAtMs: Long = 0L
)

data class SubmitReportResult(
    val reportId: String,
    val zeroToleranceTriggered: Boolean,
    val moderationStatus: String
)

data class RoomPatchPayload(
    val status: String? = null,
    val closureReason: String? = null,
    val closureTipMessage: String? = null,
    val handoverPartnerContact: String? = null,
    val bothReadyToConnect: Boolean? = null,
    val photoConsentGranted: Boolean? = null,
    val roomTotalDays: Int? = null,
    val answeredQuestionId: String? = null
)

data class RelayEventEnvelope(
    val eventId: String,
    val roomId: String,
    val senderUid: String,
    val eventKind: String,
    val cardId: String,
    val cardType: String,
    val body: String,
    val cardStatus: String,
    val secondaryText: String,
    val photoId: String?,
    val flaggedExplicit: Boolean,
    val roomPatch: RoomPatchPayload?,
    val createdAtMs: Long
)

data class ApiErrorEnvelope(
    @Json(name = "message") val message: String? = null,
    @Json(name = "code") val code: String? = null,
    @Json(name = "errors") val errors: Map<String, List<String>>? = null
)

class ApiException(
    val httpStatus: Int,
    val errorCode: String,
    override val message: String,
    val fieldErrors: Map<String, List<String>> = emptyMap()
) : IllegalStateException(message)

object ApiErrorParser {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val envelopeAdapter = moshi.adapter(ApiErrorEnvelope::class.java)

    fun parse(httpStatus: Int, rawBody: String?): ApiException {
        val parsed = rawBody?.takeIf { it.isNotBlank() }?.let { body ->
            runCatching { envelopeAdapter.fromJson(body) }.getOrNull()
        }
        val fallbackJson = rawBody?.takeIf { it.isNotBlank() }?.let { body ->
            runCatching { JSONObject(body) }.getOrNull()
        }

        val code = parsed?.code
            ?: fallbackJson?.optString("code")?.takeIf { it.isNotBlank() }
            ?: when (httpStatus) {
                401 -> "UNAUTHENTICATED"
                403 -> "FORBIDDEN"
                409 -> "CONFLICT"
                410 -> "GONE"
                422 -> "VALIDATION_ERROR"
                429 -> "TOO_MANY_REQUESTS"
                503 -> "SERVICE_UNAVAILABLE"
                else -> "HTTP_$httpStatus"
            }

        val fieldErrors = parsed?.errors.orEmpty()
        val firstValidationDetail = fieldErrors.values.firstOrNull()?.firstOrNull()
        val serverMessage = parsed?.message
            ?: fallbackJson?.optString("message")?.takeIf { it.isNotBlank() }

        val friendlyMessage = when (code) {
            "UNAUTHENTICATED" -> "Your session expired. Please sign in again."
            "AGE_BLOCKED" -> "MatchLock is strictly for adults 18+. This account cannot continue."
            "ACCOUNT_SUSPENDED" -> serverMessage ?: "Your account is currently suspended pending review."
            "PHONE_BLOCKED" -> "This phone number is blocked from verification."
            "VERIFICATION_REQUIRED" -> "Please complete phone, age, and selfie verification first."
            "PROFILE_ALREADY_LOCKED" -> "Your profile is locked and cannot be edited unless you use your one lifetime reset."
            "LIFETIME_RESET_EXHAUSTED" -> "Your one-time lifetime reset has already been used."
            "BATCH_ALREADY_DECIDED" -> "A decision has already been saved for this profile."
            "OTP_INVALID" -> "That verification code is invalid, expired, or has too many attempts."
            "INTEREST_CAP_REACHED" -> "You have reached 3 active interests for this batch."
            "ROOM_CAP_REACHED" -> "You already have 3 active introduction rooms. Decide in one before opening another."
            "LOCALITY_MISMATCH" -> "Your selected district or city does not match the chosen region."
            "PROFILE_INCOMPLETE" -> serverMessage ?: "Please finish all required profile answers and choose 1 or 2 priority topics."
            "PROFILE_PHOTO_INCOMPLETE" -> "Please upload a hidden portrait photo so your snip preview can be generated before locking."
            "EXIT_GUARD_CONTACT_BLOCKED" -> serverMessage ?: "Contact details, URLs, or social handles are not allowed in profile fields or notes."
            "EXIT_GUARD_MONEY_FLAGGED" -> serverMessage ?: "Payment requests or financial details are blocked by MatchLock ExitGuard."
            "OPEN_QUESTION_EXISTS" -> serverMessage ?: "You already have an open question waiting for your match's reply."
            "OPEN_PHOTO_REQUEST_EXISTS" -> serverMessage ?: "There is already an open photo request in this room."
            "PHOTO_REQUEST_COOLDOWN" -> serverMessage ?: "After \"No thanks\", a photo request cannot be sent again for 24 hours."
            "PHOTO_CONSENT_REQUIRED" -> serverMessage ?: "One-time photos can only be sent after a photo request is accepted."
            "EXTENSION_ALREADY_USED" -> serverMessage ?: "Only one 3-day extension can be requested per room."
            "ONE_TIME_PHOTO_CONSUMED" -> "This one-time photo has already been opened and permanently deleted."
            "COOLING_OFF_EXPIRED" -> "Your 7-day cooling-off week elapsed and the account was permanently deleted."
            "PHOTO_DERIVATIVE_FAILED" -> "The server could not generate your blurred snip preview (PHP GD/Imagick unavailable or invalid image)."
            "SMS_PROVIDER_NOT_CONFIGURED" -> "SMS delivery is not configured on the server yet (SMS_GATEWAY_URL)."
            "FIREBASE_NOT_CONFIGURED" -> "Firebase custom token minting is not configured on the server yet."
            "VALIDATION_ERROR" -> firstValidationDetail ?: serverMessage ?: "Please check the entered fields."
            else -> firstValidationDetail ?: serverMessage ?: "Request failed (HTTP $httpStatus)."
        }

        return ApiException(
            httpStatus = httpStatus,
            errorCode = code,
            message = friendlyMessage,
            fieldErrors = fieldErrors
        )
    }
}

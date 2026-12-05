package com.example.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RegisterRequest(
    @SerialName("display_name") val displayName: String,
    @SerialName("email") val email: String,
    @SerialName("password") val password: String,
    @SerialName("device_name") val deviceName: String
)

@Serializable
data class LoginRequest(
    @SerialName("email") val email: String,
    @SerialName("password") val password: String,
    @SerialName("device_name") val deviceName: String
)

@Serializable
data class RequestOtpRequest(
    @SerialName("phone_number") val phoneNumber: String
)

@Serializable
data class VerifyPhoneRequest(
    @SerialName("phone_number") val phoneNumber: String,
    @SerialName("otp_code") val otpCode: String,
    @SerialName("age_confirmed") val ageConfirmed: Boolean
)

@Serializable
data class CreateCityRequest(
    @SerialName("district_code") val districtCode: String,
    @SerialName("name") val name: String
)

@Serializable
data class WizardDraftRequest(
    @SerialName("wizard_step") val wizardStep: Int? = null,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("age") val age: Int? = null,
    @SerialName("gender_code") val genderCode: String? = null,
    @SerialName("interested_in_code") val interestedInCode: String? = null,
    @SerialName("region_code") val regionCode: String? = null,
    @SerialName("district_code") val districtCode: String? = null,
    @SerialName("city_id") val cityId: Long? = null,
    @SerialName("faith_practice_code") val faithPracticeCode: String? = null,
    @SerialName("faith_hard_filter") val faithHardFilter: Boolean? = null,
    @SerialName("children_view_code") val childrenViewCode: String? = null,
    @SerialName("children_hard_filter") val childrenHardFilter: Boolean? = null,
    @SerialName("family_involvement_code") val familyInvolvementCode: String? = null,
    @SerialName("five_year_goal_code") val fiveYearGoalCode: String? = null,
    @SerialName("lifestyle_rhythm_code") val lifestyleRhythmCode: String? = null,
    @SerialName("habit_code") val habitCode: String? = null,
    @SerialName("relationship_expectation_code") val relationshipExpectationCode: String? = null,
    @SerialName("dealbreaker") val dealbreaker: String? = null,
    @SerialName("body_type_code") val bodyTypeCode: String? = null,
    @SerialName("priority_topic_codes") val priorityTopicCodes: List<String>? = null
)

@Serializable
data class BatchDecisionRequest(
    @SerialName("decision") val decision: String
)

@Serializable
data class AckRelayRequest(
    @SerialName("event_ids") val eventIds: List<String>
)

@Serializable
data class SendShortNoteRequest(
    @SerialName("body") val body: String
)

@Serializable
data class SendQuestionRequest(
    @SerialName("prompt_code") val promptCode: String
)

@Serializable
data class RespondPhotoRequestBody(
    @SerialName("response") val response: String
)

@Serializable
data class RespondExtensionRequest(
    @SerialName("agree") val agree: Boolean
)

@Serializable
data class UpdateStandRequest(
    @SerialName("choice") val choice: String
)

@Serializable
data class HandoverRequest(
    @SerialName("contact_to_share") val contactToShare: String
)

@Serializable
data class RegisterDeviceRequest(
    @SerialName("fcm_token") val fcmToken: String,
    @SerialName("device_name") val deviceName: String,
    @SerialName("matches_enabled") val matchesEnabled: Boolean,
    @SerialName("room_activity_enabled") val roomActivityEnabled: Boolean,
    @SerialName("interests_and_batches_enabled") val interestsAndBatchesEnabled: Boolean,
    @SerialName("room_clock_enabled") val roomClockEnabled: Boolean
)

@Serializable
data class ReportContextItem(
    @SerialName("sender_role") val senderRole: String,
    @SerialName("card_type") val cardType: String,
    @SerialName("body") val body: String,
    @SerialName("created_at_ms") val createdAtMs: Long
)

@Serializable
data class CreateReportRequest(
    @SerialName("target_code") val targetCode: String,
    @SerialName("surface") val surface: String,
    @SerialName("category_code") val categoryCode: String,
    @SerialName("details") val details: String? = null,
    @SerialName("batch_candidate_id") val batchCandidateId: String? = null,
    @SerialName("room_id") val roomId: String? = null,
    @SerialName("recent_context") val recentContext: List<ReportContextItem>? = null
)

@Serializable
data class LookupOption(
    val code: String,
    val label: String
)

@Serializable
data class QuestionPromptItem(
    val code: String,
    @SerialName("prompt_text") val promptText: String
)

@Serializable
data class ReportCategoryItem(
    val code: String,
    val label: String,
    val subtitle: String = "",
    @SerialName("zero_tolerance") val zeroTolerance: Boolean = false
)

@Serializable
data class RegionItem(
    val code: String,
    val name: String
)

@Serializable
data class DistrictItem(
    val code: String,
    @SerialName("region_code") val regionCode: String,
    val name: String
)

@Serializable
data class CityItem(
    val id: Long,
    @SerialName("district_code") val districtCode: String,
    val name: String,
    val slug: String = "",
    val status: String = "VERIFIED"
)

@Serializable
data class ProductLimits(
    @SerialName("max_active_interests") val maxActiveInterests: Int = 3,
    @SerialName("max_active_matches") val maxActiveMatches: Int = 3,
    @SerialName("batch_size") val batchSize: Int = 6,
    @SerialName("default_room_days") val defaultRoomDays: Int = 10,
    @SerialName("extension_days") val extensionDays: Int = 3,
    @SerialName("max_short_note_length") val maxShortNoteLength: Int = 300,
    @SerialName("max_dealbreaker_length") val maxDealbreakerLength: Int = 180,
    @SerialName("cooling_off_days") val coolingOffDays: Int = 7
)

@Serializable
data class PhoneOtpChallenge(
    @SerialName("normalized_phone") val normalizedPhone: String,
    @SerialName("expires_in_seconds") val expiresInSeconds: Int
)

@Serializable
data class FirebaseTokenPayload(
    @SerialName("firebase_custom_token") val customToken: String,
    @SerialName("firebase_uid") val firebaseUid: String,
    @SerialName("expires_in_seconds") val expiresInSeconds: Int = 3600
)

@Serializable
data class HiddenPhotoUploadResult(
    @SerialName("hidden_photo_url") val hiddenPhotoUrl: String,
    @SerialName("snip_preview_url") val snipPreviewUrl: String,
    @SerialName("snip_preview_status") val snipPreviewStatus: String
)

@Serializable
data class BatchDecisionApiResult(
    val matched: Boolean,
    @SerialName("match_id") val matchId: String? = null,
    @SerialName("candidate_code") val candidateCode: String? = null,
    @SerialName("room_partner_name") val roomPartnerName: String? = null,
    val age: Long? = null,
    val neighborhood: String? = null,
    @SerialName("compatibility_score") val compatibilityScore: Long? = null,
    @SerialName("shared_ground") val sharedGround: String? = null,
    @SerialName("reveal_photo_url") val revealPhotoUrl: String? = null,
    @SerialName("room_total_days") val roomTotalDays: Int? = null,
    @SerialName("room_created_at_ms") val roomCreatedAtMs: Long? = null,
    @SerialName("relay_status") val relayStatus: String? = null
)

@Serializable
data class RoomCardMutationResult(
    @SerialName("card_id") val cardId: String,
    @SerialName("event_id") val eventId: String,
    @SerialName("card_status") val cardStatus: String,
    @SerialName("prompt_text") val promptText: String = "",
    @SerialName("created_at_ms") val createdAtMs: Long = 0L,
    @SerialName("answered_question_id") val answeredQuestionId: String? = null
)

@Serializable
data class OneTimePhotoUploadResult(
    @SerialName("card_id") val cardId: String,
    @SerialName("photo_id") val photoId: String,
    @SerialName("card_status") val cardStatus: String,
    @SerialName("flagged_explicit") val flaggedExplicit: Boolean,
    @SerialName("created_at_ms") val createdAtMs: Long
)

data class OneTimePhotoOpenResult(
    val jpegBytes: ByteArray,
    val flaggedExplicit: Boolean
)

@Serializable
data class TimeExtensionRespondResult(
    @SerialName("card_id") val cardId: String,
    @SerialName("card_status") val cardStatus: String,
    @SerialName("room_total_days") val roomTotalDays: Int
)

@Serializable
data class StandUpdateResult(
    @SerialName("my_stand") val myStand: String,
    @SerialName("both_ready_to_connect") val bothReadyToConnect: Boolean,
    @SerialName("room_status") val roomStatus: String
)

@Serializable
data class HandoverResult(
    @SerialName("handover_completed") val handoverCompleted: Boolean,
    @SerialName("partner_name") val partnerName: String = "",
    @SerialName("partner_contact") val partnerContact: String = "",
    @SerialName("my_contact") val myContact: String = "",
    @SerialName("cooling_off_active") val coolingOffActive: Boolean = false,
    @SerialName("cooling_off_ends_at_ms") val coolingOffEndsAtMs: Long = 0L
)

@Serializable
data class SubmitReportResult(
    @SerialName("report_id") val reportId: String,
    @SerialName("zero_tolerance_triggered") val zeroToleranceTriggered: Boolean,
    @SerialName("moderation_status") val moderationStatus: String
)

@Serializable
data class RoomPatchPayload(
    val status: String? = null,
    @SerialName("closure_reason") val closureReason: String? = null,
    @SerialName("closure_tip_message") val closureTipMessage: String? = null,
    @SerialName("handover_partner_contact") val handoverPartnerContact: String? = null,
    @SerialName("both_ready_to_connect") val bothReadyToConnect: Boolean? = null,
    @SerialName("photo_consent_granted") val photoConsentGranted: Boolean? = null,
    @SerialName("room_total_days") val roomTotalDays: Int? = null,
    @SerialName("answered_question_id") val answeredQuestionId: String? = null
)

@Serializable
data class RelayEventEnvelope(
    @SerialName("event_id") val eventId: String,
    @SerialName("room_id") val roomId: String,
    @SerialName("sender_uid") val senderUid: String,
    @SerialName("event_kind") val eventKind: String,
    @SerialName("card_id") val cardId: String,
    @SerialName("card_type") val cardType: String,
    val body: String,
    @SerialName("card_status") val cardStatus: String,
    @SerialName("secondary_text") val secondaryText: String = "",
    @SerialName("photo_id") val photoId: String? = null,
    @SerialName("flagged_explicit") val flaggedExplicit: Boolean = false,
    @SerialName("room_patch") val roomPatch: RoomPatchPayload? = null,
    @SerialName("created_at_ms") val createdAtMs: Long
)

@Serializable
data class ApiErrorEnvelope(
    val message: String? = null,
    val code: String? = null,
    val errors: Map<String, List<String>>? = null
)

class ApiException(
    val httpStatus: Int,
    val errorCode: String,
    override val message: String,
    val fieldErrors: Map<String, List<String>> = emptyMap()
) : IllegalStateException(message)

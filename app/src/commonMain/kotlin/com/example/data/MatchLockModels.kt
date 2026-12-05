package com.example.data

import com.example.platform.PlatformClock

enum class SelfieStatus(val label: String) {
    NOT_SUBMITTED("Not submitted"),
    PENDING_REVIEW("Being checked"),
    APPROVED("Verified"),
    REJECTED("Needs retake");

    companion object {
        fun safeValueOf(raw: String?): SelfieStatus =
            entries.firstOrNull { it.name == raw } ?: NOT_SUBMITTED
    }
}

enum class BatchDecision {
    PENDING,
    INTERESTED,
    PASSED;

    companion object {
        fun safeValueOf(raw: String?): BatchDecision =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class MatchStatus {
    ACTIVE,
    CLOSURE_REQUESTED_BY_ME,
    CLOSURE_REQUESTED_BY_THEM,
    CLOSED;

    companion object {
        fun safeValueOf(raw: String?): MatchStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class PrivateStandChoice(val title: String, val subtitle: String) {
    KEEP_TALKING(
        title = "Keep talking",
        subtitle = "The default. Stay inside the guided room and continue getting to know each other."
    ),
    NOT_WORKING(
        title = "Not working",
        subtitle = "Closes the room immediately and kindly. All messages and photos are deleted straight away."
    ),
    READY_TO_CONNECT(
        title = "Ready to connect",
        subtitle = "Waits quietly for the other person. Revealed only if both choose Ready to connect."
    );

    companion object {
        fun safeValueOf(raw: String?): PrivateStandChoice =
            entries.firstOrNull { it.name == raw } ?: KEEP_TALKING
    }
}

enum class RoomCardType {
    SYSTEM_SHARED_GROUND,
    SYSTEM_DAY_MARKER,
    SHORT_NOTE,
    QUESTION_CARD,
    PHOTO_REQUEST_CARD,
    VIEW_ONCE_PHOTO_CARD,
    TIME_EXTENSION_CARD;

    companion object {
        fun safeValueOf(raw: String?): RoomCardType =
            entries.firstOrNull { it.name == raw } ?: SHORT_NOTE
    }
}

enum class ReportSurface {
    BATCH_PROFILE,
    MATCH,
    CHAT
}

enum class ReportCategory(
    val title: String,
    val subtitle: String,
    val zeroTolerance: Boolean
) {
    THREATS_OR_INTIMIDATION(
        title = "Threats or intimidation",
        subtitle = "Triggers automatic suspension pending review",
        zeroTolerance = true
    ),
    HATE_SPEECH(
        title = "Hate speech",
        subtitle = "Triggers automatic suspension pending review",
        zeroTolerance = true
    ),
    UNDER_18_SUSPECTED(
        title = "Evidence of being under 18",
        subtitle = "Triggers automatic suspension pending review",
        zeroTolerance = true
    ),
    HARASSMENT(
        title = "Harassment or disrespect",
        subtitle = "Queued for moderation team review",
        zeroTolerance = false
    ),
    FAKE_PROFILE(
        title = "Fake or misleading information",
        subtitle = "Queued for moderation team review",
        zeroTolerance = false
    ),
    UNSOLICITED_SEXUAL_CONTENT(
        title = "Unsolicited sexual content",
        subtitle = "Queued for moderation team review",
        zeroTolerance = false
    ),
    SCAM_OR_MONEY_REQUEST(
        title = "Scam or money request",
        subtitle = "Queued for moderation team review",
        zeroTolerance = false
    )
}

data class UserAccount(
    val userId: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val phoneVerified: Boolean = false,
    val ageConfirmed: Boolean = false,
    val underageBlocked: Boolean = false,
    val selfieStatus: String = SelfieStatus.NOT_SUBMITTED.name,
    val selfieRejectionReason: String = "",
    val profileLocked: Boolean = false,
    val lifetimeResetUsed: Boolean = false,
    val suspended: Boolean = false,
    val suspensionReason: String = "",
    val wizardStep: Long = 0L,
    val displayName: String = "",
    val age: Long = 0L,
    val gender: String = "",
    val interestedIn: String = "",
    val neighborhood: String = "",
    val regionCode: String = "",
    val regionName: String = "",
    val districtCode: String = "",
    val districtName: String = "",
    val cityId: Long? = null,
    val cityName: String = "",
    val cityStatus: String = "",
    val faithPractice: String = "",
    val faithHardFilter: Boolean = false,
    val childrenView: String = "",
    val childrenHardFilter: Boolean = false,
    val familyInvolvement: String = "",
    val fiveYearGoal: String = "",
    val lifestyleRhythm: String = "",
    val habits: String = "",
    val relationshipExpectation: String = "",
    val dealbreaker: String = "",
    val bodyTypeText: String = "",
    val priorityTopics: List<String> = emptyList(),
    val hiddenPhotoUri: String = "",
    val snipPreviewUrl: String = "",
    val snipPreviewStatus: String = "",
    val cohortName: String = "",
    val cohortWaitlisted: Boolean = false,
    val coolingOffActive: Boolean = false,
    val coolingOffStartedAtMillis: Long = 0L,
    val coolingOffEndsAtMillis: Long = 0L,
    val handoverPartnerName: String = "",
    val handoverPartnerContact: String = "",
    val handoverMyContact: String = "",
    val excludedCandidateCodes: List<String> = emptyList(),
    val firebaseCustomToken: String = "",
    val firebaseUid: String = "",
    val remoteSynced: Boolean = false
) {
    fun resolvedSelfieStatus(): SelfieStatus = SelfieStatus.safeValueOf(selfieStatus)
}

data class BatchProfile(
    val id: String = "",
    val userId: String = "",
    val candidateCode: String = "",
    val displayName: String = "",
    val age: Long = 0L,
    val gender: String = "",
    val neighborhood: String = "",
    val faithPractice: String = "",
    val childrenView: String = "",
    val familyInvolvement: String = "",
    val fiveYearGoal: String = "",
    val lifestyleRhythm: String = "",
    val habits: String = "",
    val relationshipExpectation: String = "",
    val bodyTypeText: String = "",
    val fitReason: String = "",
    val compatibilityScore: Long = 0L,
    val batchCycle: String = "",
    val decision: String = BatchDecision.PENDING.name,
    val sharedGround: String = "",
    val snipPreviewUrl: String = ""
) {
    fun resolvedDecision(): BatchDecision = BatchDecision.safeValueOf(decision)
}

data class MatchRecord(
    val id: String = "",
    val userId: String = "",
    val candidateCode: String = "",
    val displayName: String = "",
    val age: Long = 0L,
    val neighborhood: String = "",
    val snipPreviewUrl: String = "",
    val revealPhotoUrl: String = "",
    val compatibilityScore: Long = 0L,
    val sharedGround: String = "",
    val status: String = MatchStatus.ACTIVE.name,
    val contactSharedByMe: Boolean = false,
    val sharedPhoneNumber: String = "",
    val theirSharedPhone: String = "",
    val revealSeen: Boolean = false,
    val closureTipMessage: String = "",
    val roomCreatedAtMillis: Long = PlatformClock.nowMillis(),
    val roomTotalDays: Int = FieldLibrary.DEFAULT_ROOM_DAYS,
    val simulatedDayOffset: Int = 0,
    val extensionUsed: Boolean = false,
    val myStand: String = PrivateStandChoice.KEEP_TALKING.name,
    val partnerStand: String = PrivateStandChoice.KEEP_TALKING.name,
    val bothReadyToConnect: Boolean = false,
    val photoRequestAcceptedByPartner: Boolean = false,
    val photoRequestAcceptedByMe: Boolean = false,
    val lastPhotoNoThanksAtMillis: Long = 0L,
    val handoverConfirmedByMe: Boolean = false,
    val handoverContactToShare: String = "",
    val partnerHandoverContact: String = "",
    val closureReason: String = ""
) {
    fun resolvedStatus(): MatchStatus = MatchStatus.safeValueOf(status)
    fun resolvedMyStand(): PrivateStandChoice = PrivateStandChoice.safeValueOf(myStand)
    fun resolvedPartnerStand(): PrivateStandChoice = PrivateStandChoice.safeValueOf(partnerStand)
    fun displayPortraitUrl(): String = revealPhotoUrl.ifBlank { snipPreviewUrl }
    fun bothReadyToConnect(): Boolean =
        bothReadyToConnect ||
            (resolvedMyStand() == PrivateStandChoice.READY_TO_CONNECT &&
                resolvedPartnerStand() == PrivateStandChoice.READY_TO_CONNECT)
}

data class ChatMessage(
    val id: String = "",
    val userId: String = "",
    val matchId: String = "",
    val senderRole: String = "ME",
    val body: String = "",
    val createdAtMillis: Long = 0L,
    val type: String = RoomCardType.SHORT_NOTE.name,
    val cardStatus: String = "",
    val secondaryText: String = "",
    val photoPath: String = "",
    val photoId: String = "",
    val flaggedExplicit: Boolean = false
) {
    fun resolvedType(): RoomCardType = RoomCardType.safeValueOf(type)
}

data class SafetyReport(
    val id: String = "",
    val reporterUid: String = "",
    val targetCode: String = "",
    val targetDisplayName: String = "",
    val surface: String = ReportSurface.BATCH_PROFILE.name,
    val category: String = ReportCategory.HARASSMENT.name,
    val details: String = "",
    val zeroToleranceTriggered: Boolean = false,
    val moderationStatus: String = "QUEUED_FOR_REVIEW",
    val createdAtMillis: Long = 0L,
    val evidenceSnapshot: String = ""
)

object FieldLibrary {
    val roomQuestionPrompts = listOf(
        "What does a good Sunday look like for you?",
        "How do you prefer to resolve disagreements when life gets busy?",
        "What role do you hope extended family plays in your future home?",
        "What habit keeps you grounded during stressful seasons?",
        "What does financial honesty and teamwork look like to you?",
        "When have you felt most proud of your character recently?"
    )

    const val MAX_ACTIVE_INTERESTS = 3
    const val MAX_ACTIVE_MATCHES = 3
    const val BATCH_SIZE = 6
    const val DEFAULT_ROOM_DAYS = 10
    const val EXTENSION_DAYS = 3
    const val MAX_SHORT_NOTE_LENGTH = 300
    const val PHOTO_REQUEST_COOLDOWN_MS = 24L * 60L * 60L * 1000L
    const val COOLING_OFF_DAYS = 7
}

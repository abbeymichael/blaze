package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "user_accounts")
data class UserAccountEntity(
    @PrimaryKey val userId: String,
    val email: String,
    val passwordHash: String,
    val passwordSalt: String,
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
    val priorityTopicsSerialized: String = "",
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
    val excludedCandidateCodesSerialized: String = "",
    val firebaseCustomToken: String = "",
    val firebaseUid: String = "",
    val remoteSynced: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "batch_profiles")
data class BatchProfileEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val candidateCode: String,
    val displayName: String,
    val age: Long,
    val gender: String,
    val neighborhood: String,
    val faithPractice: String,
    val childrenView: String,
    val familyInvolvement: String,
    val fiveYearGoal: String,
    val lifestyleRhythm: String,
    val habits: String,
    val relationshipExpectation: String,
    val bodyTypeText: String,
    val fitReason: String,
    val compatibilityScore: Long,
    val batchCycle: String,
    val decision: String,
    val sharedGround: String,
    val snipPreviewUrl: String = ""
)

@Entity(tableName = "matches")
data class MatchRecordEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val candidateCode: String,
    val displayName: String,
    val age: Long,
    val neighborhood: String,
    val snipPreviewUrl: String = "",
    val revealPhotoUrl: String = "",
    val compatibilityScore: Long,
    val sharedGround: String,
    val status: String,
    val contactSharedByMe: Boolean,
    val sharedPhoneNumber: String,
    val theirSharedPhone: String,
    val revealSeen: Boolean,
    val closureTipMessage: String,
    val updatedAtMillis: Long,
    val roomCreatedAtMillis: Long = System.currentTimeMillis(),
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
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val matchId: String,
    val senderRole: String,
    val body: String,
    val createdAtMillis: Long,
    val type: String = RoomCardType.SHORT_NOTE.name,
    val cardStatus: String = "",
    val secondaryText: String = "",
    val photoPath: String = "",
    val photoId: String = "",
    val flaggedExplicit: Boolean = false
)

@Entity(tableName = "safety_reports")
data class SafetyReportEntity(
    @PrimaryKey val id: String,
    val reporterUid: String,
    val targetCode: String,
    val targetDisplayName: String,
    val surface: String,
    val category: String,
    val details: String,
    val zeroToleranceTriggered: Boolean,
    val moderationStatus: String,
    val createdAtMillis: Long,
    val evidenceSnapshot: String = ""
)

@Dao
interface MatchLockDao {
    @Query("SELECT * FROM user_accounts WHERE userId = :userId LIMIT 1")
    fun observeUserAccount(userId: String): Flow<UserAccountEntity?>

    @Query("SELECT * FROM user_accounts WHERE userId = :userId LIMIT 1")
    suspend fun getUserById(userId: String): UserAccountEntity?

    @Query("SELECT * FROM user_accounts WHERE lower(email) = lower(:email) LIMIT 1")
    suspend fun getUserByEmail(email: String): UserAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: UserAccountEntity)

    @Query("DELETE FROM user_accounts WHERE userId = :userId")
    suspend fun deleteUserById(userId: String)

    @Query("SELECT * FROM batch_profiles WHERE userId = :userId ORDER BY compatibilityScore DESC")
    fun observeBatchProfiles(userId: String): Flow<List<BatchProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatchProfiles(items: List<BatchProfileEntity>)

    @Query("UPDATE batch_profiles SET decision = :decision WHERE id = :id AND userId = :userId")
    suspend fun updateBatchDecision(id: String, userId: String, decision: String)

    @Query("DELETE FROM batch_profiles WHERE userId = :userId")
    suspend fun clearBatchProfiles(userId: String)

    @Query("SELECT * FROM matches WHERE userId = :userId ORDER BY updatedAtMillis DESC")
    fun observeMatches(userId: String): Flow<List<MatchRecordEntity>>

    @Query("SELECT * FROM matches WHERE userId = :userId")
    suspend fun getMatchesForUser(userId: String): List<MatchRecordEntity>

    @Query("SELECT * FROM matches WHERE id = :matchId AND userId = :userId LIMIT 1")
    suspend fun getMatchById(matchId: String, userId: String): MatchRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMatch(match: MatchRecordEntity)

    @Query("DELETE FROM matches WHERE userId = :userId")
    suspend fun clearMatches(userId: String)

    @Query("UPDATE matches SET revealSeen = 1, updatedAtMillis = :now WHERE id = :matchId AND userId = :userId")
    suspend fun markMatchRevealSeen(matchId: String, userId: String, now: Long)

    @Query("UPDATE matches SET status = :status, updatedAtMillis = :now WHERE id = :matchId AND userId = :userId")
    suspend fun updateMatchStatus(matchId: String, userId: String, status: String, now: Long)

    @Query("UPDATE matches SET status = 'CLOSED', contactSharedByMe = 0, sharedPhoneNumber = '', theirSharedPhone = '', closureTipMessage = :tip, closureReason = :reason, updatedAtMillis = :now WHERE id = :matchId AND userId = :userId")
    suspend fun closeMatchAndClearContact(
        matchId: String,
        userId: String,
        tip: String,
        reason: String,
        now: Long
    )

    @Query("SELECT * FROM chat_messages WHERE userId = :userId AND matchId = :matchId ORDER BY createdAtMillis ASC")
    fun observeMessages(userId: String, matchId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE userId = :userId AND matchId = :matchId ORDER BY createdAtMillis ASC")
    suspend fun getMessagesForMatch(userId: String, matchId: String): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE userId = :userId")
    suspend fun getAllMessagesForUser(userId: String): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE id = :messageId AND userId = :userId LIMIT 1")
    suspend fun getMessageById(messageId: String, userId: String): ChatMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity)

    @Query("UPDATE chat_messages SET cardStatus = :cardStatus, secondaryText = :secondaryText, photoPath = :photoPath WHERE id = :messageId AND userId = :userId")
    suspend fun updateMessageCardState(
        messageId: String,
        userId: String,
        cardStatus: String,
        secondaryText: String,
        photoPath: String
    )

    @Query("DELETE FROM chat_messages WHERE userId = :userId AND matchId = :matchId")
    suspend fun deleteMessagesForMatch(userId: String, matchId: String)

    @Query("DELETE FROM chat_messages WHERE userId = :userId")
    suspend fun deleteAllMessagesForUser(userId: String)

    @Query("SELECT * FROM safety_reports WHERE reporterUid = :userId ORDER BY createdAtMillis DESC")
    fun observeReports(userId: String): Flow<List<SafetyReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: SafetyReportEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReports(reports: List<SafetyReportEntity>)

    @Query("DELETE FROM safety_reports WHERE reporterUid = :userId")
    suspend fun clearReports(userId: String)
}

@Database(
    entities = [
        UserAccountEntity::class,
        BatchProfileEntity::class,
        MatchRecordEntity::class,
        ChatMessageEntity::class,
        SafetyReportEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun matchLockDao(): MatchLockDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "matchlock_db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

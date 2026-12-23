package com.voxaegis.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.data.local.dao.AnalysisRecordDao
import com.voxaegis.app.data.local.dao.AppSettingsDao
import com.voxaegis.app.data.local.dao.CallScreeningEventDao
import com.voxaegis.app.data.local.dao.FamilySafetyDao
import com.voxaegis.app.data.local.dao.TrustedContactDao
import com.voxaegis.app.data.local.dao.UserProfileDao
import com.voxaegis.app.data.local.entity.AnalysisRecordEntity
import com.voxaegis.app.data.local.entity.AppSettingsEntity
import com.voxaegis.app.data.local.entity.CallScreeningEventEntity
import com.voxaegis.app.data.local.entity.DevicePairingEntity
import com.voxaegis.app.data.local.entity.FamilyGroupEntity
import com.voxaegis.app.data.local.entity.FamilyMemberEntity
import com.voxaegis.app.data.local.entity.FamilySafeWordEntity
import com.voxaegis.app.data.local.entity.GuardianAlertEntity
import com.voxaegis.app.data.local.entity.GuardianPreferenceEntity
import com.voxaegis.app.data.local.entity.TrustedContactEntity
import com.voxaegis.app.data.local.entity.UserProfileEntity
import com.voxaegis.app.data.local.entity.VoiceTemplateMetadataEntity

class VoxAegisConverters {
    @TypeConverter
    fun fromRiskLevel(value: RiskLevel): String = value.name

    @TypeConverter
    fun toRiskLevel(raw: String): RiskLevel {
        return RiskLevel.entries.firstOrNull { it.name == raw } ?: RiskLevel.UNKNOWN
    }
}

@Database(
    entities = [
        UserProfileEntity::class,
        TrustedContactEntity::class,
        AnalysisRecordEntity::class,
        AppSettingsEntity::class,
        CallScreeningEventEntity::class,
        FamilyGroupEntity::class,
        FamilyMemberEntity::class,
        DevicePairingEntity::class,
        FamilySafeWordEntity::class,
        GuardianPreferenceEntity::class,
        GuardianAlertEntity::class,
        VoiceTemplateMetadataEntity::class
    ],
    version = 4,
    exportSchema = true
)
@TypeConverters(VoxAegisConverters::class)
abstract class VoxAegisDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun trustedContactDao(): TrustedContactDao
    abstract fun analysisRecordDao(): AnalysisRecordDao
    abstract fun appSettingsDao(): AppSettingsDao
    abstract fun callScreeningEventDao(): CallScreeningEventDao
    abstract fun familySafetyDao(): FamilySafetyDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN sampleRateHz INTEGER")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN channels INTEGER")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN bitDepth INTEGER")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN codecName TEXT NOT NULL DEFAULT 'Unknown'")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN modelId TEXT NOT NULL DEFAULT 'aasist-onnx-v1'")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN modelVersion TEXT NOT NULL DEFAULT 'aasist-asvspoof2019-la-v1'")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN aggregateLogitMargin REAL")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN minSegmentLogitMargin REAL")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN bonafideLogit REAL")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN spoofLogit REAL")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN audioQualityLabel TEXT NOT NULL DEFAULT 'Unknown'")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN estimatedSnrDb REAL")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN clippingRatio REAL")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN silenceRatio REAL")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN processingMethod TEXT NOT NULL DEFAULT 'On-Device ONNX Runtime'")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN analysisStatus TEXT NOT NULL DEFAULT 'COMPLETED'")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN inferenceLatencyMs INTEGER")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN explanation TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN segmentSummaryJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN errorDetails TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN detectedLanguage TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN scamIntentVerdict TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE analysis_records ADD COLUMN scamExplanation TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `call_screening_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `phoneNumber` TEXT NOT NULL,
                        `normalizedNumber` TEXT NOT NULL,
                        `screeningVerdict` TEXT NOT NULL,
                        `matchedContactName` TEXT,
                        `isManuallyFlagged` INTEGER NOT NULL,
                        `explanation` TEXT NOT NULL,
                        `screenedAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `family_groups` (
                        `id` TEXT NOT NULL, `groupName` TEXT NOT NULL, `ownerLabel` TEXT NOT NULL,
                        `role` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `family_members` (
                        `id` TEXT NOT NULL, `groupId` TEXT NOT NULL, `displayName` TEXT NOT NULL,
                        `role` TEXT NOT NULL, `joinedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `device_pairings` (
                        `id` TEXT NOT NULL, `groupId` TEXT NOT NULL, `deviceId` TEXT NOT NULL,
                        `deviceName` TEXT NOT NULL, `status` TEXT NOT NULL, `isLocalDevice` INTEGER NOT NULL,
                        `pairedKeyFingerprint` TEXT NOT NULL, `pairedAtEpochMs` INTEGER NOT NULL, `revokedAtEpochMs` INTEGER,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `family_safe_word_state` (
                        `id` INTEGER NOT NULL, `verificationQuestion` TEXT NOT NULL, `answerHash` TEXT NOT NULL,
                        `pairedSecretEncrypted` TEXT NOT NULL, `isEnabled` INTEGER NOT NULL,
                        `challengeCounter` INTEGER NOT NULL, `lastVerifiedEpochMs` INTEGER, `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `guardian_preferences` (
                        `id` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `guardianContactId` INTEGER,
                        `explicitConsentGranted` INTEGER NOT NULL, `pushAlertsEnabled` INTEGER NOT NULL,
                        `smsIntentConsentGranted` INTEGER NOT NULL, `fcmRegistered` INTEGER NOT NULL,
                        `fcmTokenEncrypted` TEXT NOT NULL, `seniorLargeTextEnabled` INTEGER NOT NULL,
                        `seniorHighContrastEnabled` INTEGER NOT NULL, `preferredLanguageCode` TEXT NOT NULL,
                        `alertOnScamLanguage` INTEGER NOT NULL, `alertOnSpoofVoice` INTEGER NOT NULL,
                        `alertOnFailedVerify` INTEGER NOT NULL, `alertOnRepeatedActivity` INTEGER NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `guardian_alerts` (
                        `id` TEXT NOT NULL, `category` TEXT NOT NULL, `guardianName` TEXT NOT NULL,
                        `guardianPhone` TEXT NOT NULL, `deliveryMethod` TEXT NOT NULL, `deliveryStatus` TEXT NOT NULL,
                        `retryCount` INTEGER NOT NULL, `consentVerified` INTEGER NOT NULL, `summary` TEXT NOT NULL,
                        `errorMessage` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `voice_template_metadata` (
                        `id` TEXT NOT NULL, `memberLabel` TEXT NOT NULL, `consentGranted` INTEGER NOT NULL,
                        `encryptedTemplatePayload` TEXT NOT NULL, `durationSec` REAL NOT NULL, `enrolledAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }
    }
}

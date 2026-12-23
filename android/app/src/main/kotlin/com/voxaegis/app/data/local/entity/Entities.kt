package com.voxaegis.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.voxaegis.app.core.model.RiskLevel

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Long = 1L,
    val displayName: String,
    val email: String,
    val emergencyRoleLabel: String,
    val encryptedVaultMarker: String = "",
    val updatedAtEpochMs: Long
)

@Entity(tableName = "trusted_contacts")
data class TrustedContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val phoneNumber: String,
    val relationship: String,
    val isPrimary: Boolean,
    val isGuardian: Boolean,
    val createdAtEpochMs: Long
)

@Entity(tableName = "analysis_records")
data class AnalysisRecordEntity(
    @PrimaryKey val id: String,
    val fileName: String,
    val audioFormat: String,
    val fileSizeBytes: Long,
    val durationSeconds: Float?,
    val riskLevel: RiskLevel,
    val summary: String,
    val statusNote: String,
    val analyzedAtEpochMs: Long,
    val sampleRateHz: Int? = null,
    val channels: Int? = null,
    val bitDepth: Int? = null,
    val codecName: String = "Unknown",
    val modelId: String = "aasist-onnx-v1",
    val modelVersion: String = "aasist-asvspoof2019-la-v1",
    val aggregateLogitMargin: Float? = null,
    val minSegmentLogitMargin: Float? = null,
    val bonafideLogit: Float? = null,
    val spoofLogit: Float? = null,
    val audioQualityLabel: String = "Unknown",
    val estimatedSnrDb: Float? = null,
    val clippingRatio: Float? = null,
    val silenceRatio: Float? = null,
    val processingMethod: String = "On-Device ONNX Runtime",
    val analysisStatus: String = "COMPLETED",
    val inferenceLatencyMs: Long? = null,
    val explanation: String = "",
    val segmentSummaryJson: String = "[]",
    val errorDetails: String? = null,
    val detectedLanguage: String = "",
    val scamIntentVerdict: String = "",
    val scamExplanation: String = ""
)

@Entity(tableName = "call_screening_events")
data class CallScreeningEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val phoneNumber: String,
    val normalizedNumber: String,
    val screeningVerdict: String,
    val matchedContactName: String? = null,
    val isManuallyFlagged: Boolean = false,
    val explanation: String,
    val screenedAtEpochMs: Long
)

@Entity(tableName = "family_groups")
data class FamilyGroupEntity(
    @PrimaryKey val id: String,
    val groupName: String,
    val ownerLabel: String,
    val role: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "family_members")
data class FamilyMemberEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val displayName: String,
    val role: String,
    val joinedAtEpochMs: Long
)

@Entity(tableName = "device_pairings")
data class DevicePairingEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val deviceId: String,
    val deviceName: String,
    val status: String,
    val isLocalDevice: Boolean,
    val pairedKeyFingerprint: String,
    val pairedAtEpochMs: Long,
    val revokedAtEpochMs: Long? = null
)

@Entity(tableName = "family_safe_word_state")
data class FamilySafeWordEntity(
    @PrimaryKey val id: Long = 1L,
    val verificationQuestion: String,
    val answerHash: String,
    val pairedSecretEncrypted: String = "",
    val isEnabled: Boolean,
    val challengeCounter: Long = 0L,
    val lastVerifiedEpochMs: Long? = null,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "guardian_preferences")
data class GuardianPreferenceEntity(
    @PrimaryKey val id: Long = 1L,
    val enabled: Boolean = false,
    val guardianContactId: Long? = null,
    val explicitConsentGranted: Boolean = false,
    val pushAlertsEnabled: Boolean = false,
    val smsIntentConsentGranted: Boolean = false,
    val fcmRegistered: Boolean = false,
    val fcmTokenEncrypted: String = "",
    val seniorLargeTextEnabled: Boolean = false,
    val seniorHighContrastEnabled: Boolean = false,
    val preferredLanguageCode: String = "en",
    val alertOnScamLanguage: Boolean = true,
    val alertOnSpoofVoice: Boolean = true,
    val alertOnFailedVerify: Boolean = true,
    val alertOnRepeatedActivity: Boolean = true,
    val updatedAtEpochMs: Long = 0L
)

@Entity(tableName = "guardian_alerts")
data class GuardianAlertEntity(
    @PrimaryKey val id: String,
    val category: String,
    val guardianName: String,
    val guardianPhone: String,
    val deliveryMethod: String,
    val deliveryStatus: String,
    val retryCount: Int = 0,
    val consentVerified: Boolean,
    val summary: String,
    val errorMessage: String? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "voice_template_metadata")
data class VoiceTemplateMetadataEntity(
    @PrimaryKey val id: String,
    val memberLabel: String,
    val consentGranted: Boolean,
    val encryptedTemplatePayload: String,
    val durationSec: Float,
    val enrolledAtEpochMs: Long
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Long = 1L,
    val onboardingCompleted: Boolean,
    val notificationsEnabled: Boolean,
    val localProcessingOnly: Boolean,
    val autoCleanupAudio: Boolean,
    val liveCallAlertsEnabled: Boolean,
    val updatedAtEpochMs: Long
)

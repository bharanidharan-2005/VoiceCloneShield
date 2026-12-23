package com.voxaegis.app.domain.model

import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.core.model.SupportedAudioFormat

data class UserProfile(
    val id: Long = 1L,
    val displayName: String,
    val email: String,
    val emergencyRoleLabel: String,
    val updatedAtEpochMs: Long
)

data class TrustedContact(
    val id: Long = 0L,
    val name: String,
    val phoneNumber: String,
    val relationship: String,
    val isPrimary: Boolean,
    val isGuardian: Boolean = false,
    val createdAtEpochMs: Long
)

data class AnalysisRecord(
    val id: String,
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

data class CallScreeningEvent(
    val id: Long = 0L,
    val phoneNumber: String,
    val normalizedNumber: String,
    val screeningVerdict: String,
    val matchedContactName: String? = null,
    val isManuallyFlagged: Boolean = false,
    val explanation: String,
    val screenedAtEpochMs: Long
)

data class AppSettings(
    val id: Long = 1L,
    val onboardingCompleted: Boolean,
    val notificationsEnabled: Boolean,
    val localProcessingOnly: Boolean,
    val autoCleanupAudio: Boolean,
    val liveCallAlertsEnabled: Boolean,
    val updatedAtEpochMs: Long
)

data class FamilySafeWordConfig(
    val isConfigured: Boolean,
    val isEnabled: Boolean,
    val verificationQuestion: String,
    val guardianContactId: Long?,
    val guardianProtectionEnabled: Boolean
)

data class AudioFileSelection(
    val uriString: String,
    val fileName: String,
    val sizeBytes: Long,
    val mimeType: String?,
    val format: SupportedAudioFormat?,
    val isValid: Boolean,
    val validationMessage: String
)

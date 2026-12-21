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
    val analyzedAtEpochMs: Long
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

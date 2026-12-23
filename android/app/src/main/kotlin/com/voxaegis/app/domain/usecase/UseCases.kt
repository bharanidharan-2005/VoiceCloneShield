package com.voxaegis.app.domain.usecase

import com.voxaegis.app.core.model.ProtectionStatus
import com.voxaegis.app.core.model.SupportedAudioFormat
import com.voxaegis.app.core.permissions.AppPermission
import com.voxaegis.app.core.permissions.PermissionManager
import com.voxaegis.app.core.security.SensitiveValueHasher
import com.voxaegis.app.data.local.dao.FamilySafetyDao
import com.voxaegis.app.domain.model.AnalysisRecord
import com.voxaegis.app.domain.model.AppSettings
import com.voxaegis.app.domain.model.AudioFileSelection
import com.voxaegis.app.domain.model.TrustedContact
import com.voxaegis.app.domain.model.UserProfile
import com.voxaegis.app.domain.repository.AnalysisRecordRepository
import com.voxaegis.app.domain.repository.AppSettingsRepository
import com.voxaegis.app.domain.repository.CallScreeningRepository
import com.voxaegis.app.domain.repository.TrustedContactRepository
import com.voxaegis.app.domain.repository.UserProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

data class DashboardOverview(
    val profile: UserProfile?,
    val settings: AppSettings,
    val protectionStatus: ProtectionStatus,
    val trustedContactsCount: Int,
    val recentRecords: List<AnalysisRecord>,
    val totalScansCount: Int
)

class GetDashboardOverviewUseCase @Inject constructor(
    private val userProfileRepository: UserProfileRepository,
    private val trustedContactRepository: TrustedContactRepository,
    private val analysisRecordRepository: AnalysisRecordRepository,
    private val appSettingsRepository: AppSettingsRepository,
    private val permissionManager: PermissionManager
) {
    operator fun invoke(): Flow<DashboardOverview> {
        return combine(
            userProfileRepository.observeProfile(),
            appSettingsRepository.observeSettings(),
            trustedContactRepository.observeContacts(),
            analysisRecordRepository.observeAllRecords()
        ) { profile, settings, contacts, records ->
            val micGranted = permissionManager.isGranted(AppPermission.MICROPHONE)
            val status = when {
                settings.liveCallAlertsEnabled && micGranted -> ProtectionStatus.ACTIVE
                settings.liveCallAlertsEnabled && !micGranted -> ProtectionStatus.PERMISSIONS_NEEDED
                else -> ProtectionStatus.FOUNDATION_READY
            }
            DashboardOverview(
                profile = profile,
                settings = settings,
                protectionStatus = status,
                trustedContactsCount = contacts.size,
                recentRecords = records.take(5),
                totalScansCount = records.size
            )
        }
    }
}

class ManageTrustedContactsUseCase @Inject constructor(
    private val repository: TrustedContactRepository
) {
    fun observeContacts(): Flow<List<TrustedContact>> = repository.observeContacts()

    suspend fun addContact(
        name: String,
        phoneNumber: String,
        relationship: String,
        isPrimary: Boolean,
        isGuardian: Boolean
    ): Result<Unit> {
        val cleanName = name.trim()
        val cleanPhone = phoneNumber.replace(Regex("[\\s\\-().]+"), "")
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Contact name must be at least 2 characters."))
        }
        if (!cleanPhone.matches(Regex("^\\+?[0-9]{7,15}$"))) {
            return Result.failure(IllegalArgumentException("Enter a valid phone number (7 to 15 digits)."))
        }
        repository.addContact(
            name = cleanName,
            phoneNumber = cleanPhone,
            relationship = relationship.trim().ifBlank { "Family" },
            isPrimary = isPrimary,
            isGuardian = isGuardian
        )
        return Result.success(Unit)
    }

    suspend fun setPrimary(contactId: Long) = repository.setPrimaryContact(contactId)

    suspend fun updateContact(
        existing: TrustedContact,
        name: String,
        phoneNumber: String,
        relationship: String,
        isPrimary: Boolean,
        isGuardian: Boolean
    ): Result<Unit> {
        val cleanName = name.trim()
        val cleanPhone = phoneNumber.replace(Regex("[\\s\\-().]+"), "")
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Contact name must be at least 2 characters."))
        }
        if (!cleanPhone.matches(Regex("^\\+?[0-9]{7,15}$"))) {
            return Result.failure(IllegalArgumentException("Enter a valid phone number (7 to 15 digits)."))
        }
        repository.updateContact(
            existing.copy(
                name = cleanName,
                phoneNumber = cleanPhone,
                relationship = relationship.trim().ifBlank { "Family" },
                isPrimary = isPrimary,
                isGuardian = isGuardian
            )
        )
        return Result.success(Unit)
    }

    suspend fun setGuardian(contactId: Long?) = repository.setGuardianContact(contactId)

    suspend fun deleteContact(contactId: Long) = repository.deleteContact(contactId)
}

class SaveSafeWordUseCase @Inject constructor(
    private val repository: AppSettingsRepository,
    private val hasher: SensitiveValueHasher
) {
    suspend operator fun invoke(
        question: String,
        rawAnswer: String?,
        isEnabled: Boolean,
        alreadyConfigured: Boolean
    ): Result<Unit> {
        val cleanQ = question.trim()
        if (cleanQ.length < 5) {
            return Result.failure(IllegalArgumentException("Verification question must be at least 5 characters."))
        }
        val answerText = rawAnswer?.trim().orEmpty()
        if (!alreadyConfigured && answerText.length < 2) {
            return Result.failure(IllegalArgumentException("Safe-word answer must be at least 2 characters."))
        }
        if (alreadyConfigured && answerText.isNotEmpty() && answerText.length < 2) {
            return Result.failure(IllegalArgumentException("Updated safe-word answer must be at least 2 characters."))
        }

        val hashed = if (answerText.isNotEmpty()) hasher.hash(answerText) else ""
        repository.saveSafeWord(question = cleanQ, answerHash = hashed, isEnabled = isEnabled)
        return Result.success(Unit)
    }
}

class VerifySafeWordUseCase @Inject constructor(
    private val repository: AppSettingsRepository,
    private val hasher: SensitiveValueHasher
) {
    suspend operator fun invoke(candidate: String): Boolean {
        val clean = candidate.trim()
        if (clean.isEmpty()) return false
        return repository.verifySafeWord(clean) { raw, encoded ->
            hasher.verify(raw, encoded)
        }
    }
}

class ValidateAudioFileUseCase @Inject constructor() {
    operator fun invoke(
        uriString: String,
        fileName: String,
        sizeBytes: Long,
        mimeType: String?
    ): AudioFileSelection {
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        val format = SupportedAudioFormat.fromExtensionOrMime(ext, mimeType)

        val (valid, message) = when {
            fileName.isBlank() -> false to "Unable to resolve audio file name."
            sizeBytes <= 0L -> false to "Selected audio file is empty (0 bytes)."
            sizeBytes > MAX_AUDIO_BYTES -> false to "Audio file exceeds the 25 MB limit."
            format == null -> false to "Unsupported format. Select a WAV, MP3, OGG, or M4A recording."
            else -> true to "Validated (${format.label}). Ready for Phase 2 on-device detection."
        }

        return AudioFileSelection(
            uriString = uriString,
            fileName = fileName,
            sizeBytes = sizeBytes,
            mimeType = mimeType,
            format = format,
            isValid = valid,
            validationMessage = message
        )
    }

    companion object {
        const val MAX_AUDIO_BYTES = 25L * 1024L * 1024L
    }
}

class ClearLocalDataUseCase @Inject constructor(
    private val profileRepository: UserProfileRepository,
    private val contactRepository: TrustedContactRepository,
    private val analysisRecordRepository: AnalysisRecordRepository,
    private val settingsRepository: AppSettingsRepository,
    private val callScreeningRepository: CallScreeningRepository,
    private val familySafetyDao: FamilySafetyDao
) {
    suspend operator fun invoke() {
        analysisRecordRepository.clearAll()
        callScreeningRepository.clearAll()
        contactRepository.clearAll()
        profileRepository.clearAll()
        settingsRepository.clearAll()
        familySafetyDao.clearGroups()
        familySafetyDao.clearMembers()
        familySafetyDao.clearPairings()
        familySafetyDao.clearSafeWordState()
        familySafetyDao.clearGuardianAlerts()
        familySafetyDao.clearVoiceTemplates()
    }
}

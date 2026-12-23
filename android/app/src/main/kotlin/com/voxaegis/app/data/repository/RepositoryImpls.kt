package com.voxaegis.app.data.repository

import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.core.security.KeystoreCryptoManager
import com.voxaegis.app.data.datastore.VoxAegisPreferencesDataStore
import com.voxaegis.app.data.local.dao.AnalysisRecordDao
import com.voxaegis.app.data.local.dao.AppSettingsDao
import com.voxaegis.app.data.local.dao.CallScreeningEventDao
import com.voxaegis.app.data.local.dao.TrustedContactDao
import com.voxaegis.app.data.local.dao.UserProfileDao
import com.voxaegis.app.data.local.entity.AnalysisRecordEntity
import com.voxaegis.app.data.local.entity.AppSettingsEntity
import com.voxaegis.app.data.local.entity.CallScreeningEventEntity
import com.voxaegis.app.data.local.entity.TrustedContactEntity
import com.voxaegis.app.data.local.entity.UserProfileEntity
import com.voxaegis.app.domain.model.AnalysisRecord
import com.voxaegis.app.domain.model.AppSettings
import com.voxaegis.app.domain.model.CallScreeningEvent
import com.voxaegis.app.domain.model.FamilySafeWordConfig
import com.voxaegis.app.domain.model.TrustedContact
import com.voxaegis.app.domain.model.UserProfile
import com.voxaegis.app.domain.repository.AnalysisRecordRepository
import com.voxaegis.app.domain.repository.AppSettingsRepository
import com.voxaegis.app.domain.repository.CallScreeningRepository
import com.voxaegis.app.domain.repository.TrustedContactRepository
import com.voxaegis.app.domain.repository.UserProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserProfileRepositoryImpl @Inject constructor(
    private val dao: UserProfileDao,
    private val cryptoManager: KeystoreCryptoManager
) : UserProfileRepository {

    override fun observeProfile(): Flow<UserProfile?> {
        return dao.observeProfile().map { entity -> entity?.toDomain() }
    }

    override suspend fun ensureDefaultProfile() {
        if (dao.getProfile() == null) {
            val sealedMarker = runCatching {
                cryptoManager.encrypt("voxaegis_local_profile_v1")
            }.getOrDefault("")
            dao.upsert(
                UserProfileEntity(
                    id = 1L,
                    displayName = "Protected User",
                    email = "",
                    emergencyRoleLabel = "Personal & Family Protection",
                    encryptedVaultMarker = sealedMarker,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    override suspend fun saveProfile(displayName: String, email: String, emergencyRoleLabel: String) {
        val current = dao.getProfile()
        val vaultMarker = current?.encryptedVaultMarker?.takeIf { it.isNotBlank() }
            ?: runCatching { cryptoManager.encrypt("voxaegis_local_profile_v1") }.getOrDefault("")
        dao.upsert(
            UserProfileEntity(
                id = 1L,
                displayName = displayName.trim().ifBlank { "Protected User" },
                email = email.trim(),
                emergencyRoleLabel = emergencyRoleLabel.trim().ifBlank { "Personal & Family Protection" },
                encryptedVaultMarker = vaultMarker,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    override suspend fun clearAll() {
        dao.clearAll()
        ensureDefaultProfile()
    }
}

@Singleton
class TrustedContactRepositoryImpl @Inject constructor(
    private val dao: TrustedContactDao
) : TrustedContactRepository {

    override fun observeContacts(): Flow<List<TrustedContact>> {
        return dao.observeAll().map { rows -> rows.map { it.toDomain() } }
    }

    override suspend fun addContact(
        name: String,
        phoneNumber: String,
        relationship: String,
        isPrimary: Boolean,
        isGuardian: Boolean
    ) {
        if (isPrimary) dao.clearPrimaryFlags()
        if (isGuardian) dao.clearGuardianFlags()
        dao.insert(
            TrustedContactEntity(
                name = name.trim(),
                phoneNumber = phoneNumber.trim(),
                relationship = relationship.trim().ifBlank { "Family" },
                isPrimary = isPrimary,
                isGuardian = isGuardian,
                createdAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    override suspend fun setPrimaryContact(contactId: Long) {
        dao.setPrimaryAtomic(contactId)
    }

    override suspend fun updateContact(contact: TrustedContact) {
        if (contact.isPrimary) dao.clearPrimaryFlags()
        if (contact.isGuardian) dao.clearGuardianFlags()
        dao.update(
            TrustedContactEntity(
                id = contact.id,
                name = contact.name.trim(),
                phoneNumber = contact.phoneNumber.trim(),
                relationship = contact.relationship.trim().ifBlank { "Family" },
                isPrimary = contact.isPrimary,
                isGuardian = contact.isGuardian,
                createdAtEpochMs = contact.createdAtEpochMs
            )
        )
    }

    override suspend fun setGuardianContact(contactId: Long?) {
        dao.setGuardianAtomic(contactId)
    }

    override suspend fun deleteContact(contactId: Long) {
        dao.deleteById(contactId)
    }

    override suspend fun clearAll() {
        dao.clearAll()
    }
}

@Singleton
class AnalysisRecordRepositoryImpl @Inject constructor(
    private val dao: AnalysisRecordDao
) : AnalysisRecordRepository {

    override fun observeAllRecords(): Flow<List<AnalysisRecord>> {
        return dao.observeAll().map { rows -> rows.map { it.toDomain() } }
    }

    override fun observeRecordsByRisk(riskLevel: RiskLevel?): Flow<List<AnalysisRecord>> {
        val source = if (riskLevel == null) dao.observeAll() else dao.observeByRisk(riskLevel)
        return source.map { rows -> rows.map { it.toDomain() } }
    }

    override suspend fun getRecordById(id: String): AnalysisRecord? {
        return dao.getById(id)?.toDomain()
    }

    override suspend fun saveRecord(record: AnalysisRecord) {
        dao.insert(record.toEntity())
    }

    override suspend fun deleteRecord(id: String) {
        dao.deleteById(id)
    }

    override suspend fun clearAll() {
        dao.clearAll()
    }
}

@Singleton
class AppSettingsRepositoryImpl @Inject constructor(
    private val dao: AppSettingsDao,
    private val dataStore: VoxAegisPreferencesDataStore
) : AppSettingsRepository {

    override fun observeSettings(): Flow<AppSettings> {
        return combine(
            dao.observeSettings(),
            dataStore.onboardingCompleted
        ) { entity, onboarded ->
            val current = entity ?: AppSettingsEntity(
                id = 1L,
                onboardingCompleted = onboarded,
                notificationsEnabled = true,
                localProcessingOnly = true,
                autoCleanupAudio = true,
                liveCallAlertsEnabled = false,
                updatedAtEpochMs = System.currentTimeMillis()
            )
            AppSettings(
                id = current.id,
                onboardingCompleted = onboarded || current.onboardingCompleted,
                notificationsEnabled = current.notificationsEnabled,
                localProcessingOnly = current.localProcessingOnly,
                autoCleanupAudio = current.autoCleanupAudio,
                liveCallAlertsEnabled = current.liveCallAlertsEnabled,
                updatedAtEpochMs = current.updatedAtEpochMs
            )
        }
    }

    override fun observeSafeWordConfig(): Flow<FamilySafeWordConfig> = dataStore.safeWordConfig

    override suspend fun ensureDefaults() {
        if (dao.getSettings() == null) {
            dao.upsert(
                AppSettingsEntity(
                    id = 1L,
                    onboardingCompleted = false,
                    notificationsEnabled = true,
                    localProcessingOnly = true,
                    autoCleanupAudio = true,
                    liveCallAlertsEnabled = false,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.setOnboardingCompleted(completed)
        val existing = dao.getSettings()
        dao.upsert(
            (existing ?: defaultEntity()).copy(
                onboardingCompleted = completed,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    override suspend fun updateSettings(
        notificationsEnabled: Boolean,
        localProcessingOnly: Boolean,
        autoCleanupAudio: Boolean,
        liveCallAlertsEnabled: Boolean
    ) {
        val existing = dao.getSettings() ?: defaultEntity()
        dao.upsert(
            existing.copy(
                notificationsEnabled = notificationsEnabled,
                localProcessingOnly = localProcessingOnly,
                autoCleanupAudio = autoCleanupAudio,
                liveCallAlertsEnabled = liveCallAlertsEnabled,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    override suspend fun saveSafeWord(question: String, answerHash: String, isEnabled: Boolean) {
        val resolvedHash = answerHash.ifBlank { dataStore.getExistingHashRegardlessOfToggle() }
        dataStore.saveSafeWord(question = question, answerHash = resolvedHash, isEnabled = isEnabled)
    }

    override suspend fun verifySafeWord(
        candidate: String,
        verifier: (String, String) -> Boolean
    ): Boolean {
        val storedHash = dataStore.getSafeWordHash() ?: return false
        return verifier(candidate, storedHash)
    }

    override suspend fun removeSafeWord() {
        dataStore.removeSafeWord()
    }

    override suspend fun updateGuardianProtection(enabled: Boolean, contactId: Long?) {
        dataStore.updateGuardianProtection(enabled = enabled, contactId = contactId)
    }

    override suspend fun clearAll() {
        dao.clearAll()
        dataStore.clearAll()
        ensureDefaults()
    }

    private fun defaultEntity() = AppSettingsEntity(
        id = 1L,
        onboardingCompleted = false,
        notificationsEnabled = true,
        localProcessingOnly = true,
        autoCleanupAudio = true,
        liveCallAlertsEnabled = false,
        updatedAtEpochMs = System.currentTimeMillis()
    )
}

private fun UserProfileEntity.toDomain() = UserProfile(
    id = id,
    displayName = displayName,
    email = email,
    emergencyRoleLabel = emergencyRoleLabel,
    updatedAtEpochMs = updatedAtEpochMs
)

private fun TrustedContactEntity.toDomain() = TrustedContact(
    id = id,
    name = name,
    phoneNumber = phoneNumber,
    relationship = relationship,
    isPrimary = isPrimary,
    isGuardian = isGuardian,
    createdAtEpochMs = createdAtEpochMs
)

private fun AnalysisRecordEntity.toDomain() = AnalysisRecord(
    id = id,
    fileName = fileName,
    audioFormat = audioFormat,
    fileSizeBytes = fileSizeBytes,
    durationSeconds = durationSeconds,
    riskLevel = riskLevel,
    summary = summary,
    statusNote = statusNote,
    analyzedAtEpochMs = analyzedAtEpochMs,
    sampleRateHz = sampleRateHz,
    channels = channels,
    bitDepth = bitDepth,
    codecName = codecName,
    modelId = modelId,
    modelVersion = modelVersion,
    aggregateLogitMargin = aggregateLogitMargin,
    minSegmentLogitMargin = minSegmentLogitMargin,
    bonafideLogit = bonafideLogit,
    spoofLogit = spoofLogit,
    audioQualityLabel = audioQualityLabel,
    estimatedSnrDb = estimatedSnrDb,
    clippingRatio = clippingRatio,
    silenceRatio = silenceRatio,
    processingMethod = processingMethod,
    analysisStatus = analysisStatus,
    inferenceLatencyMs = inferenceLatencyMs,
    explanation = explanation,
    segmentSummaryJson = segmentSummaryJson,
    errorDetails = errorDetails,
    detectedLanguage = detectedLanguage,
    scamIntentVerdict = scamIntentVerdict,
    scamExplanation = scamExplanation
)

private fun AnalysisRecord.toEntity() = AnalysisRecordEntity(
    id = id,
    fileName = fileName,
    audioFormat = audioFormat,
    fileSizeBytes = fileSizeBytes,
    durationSeconds = durationSeconds,
    riskLevel = riskLevel,
    summary = summary,
    statusNote = statusNote,
    analyzedAtEpochMs = analyzedAtEpochMs,
    sampleRateHz = sampleRateHz,
    channels = channels,
    bitDepth = bitDepth,
    codecName = codecName,
    modelId = modelId,
    modelVersion = modelVersion,
    aggregateLogitMargin = aggregateLogitMargin,
    minSegmentLogitMargin = minSegmentLogitMargin,
    bonafideLogit = bonafideLogit,
    spoofLogit = spoofLogit,
    audioQualityLabel = audioQualityLabel,
    estimatedSnrDb = estimatedSnrDb,
    clippingRatio = clippingRatio,
    silenceRatio = silenceRatio,
    processingMethod = processingMethod,
    analysisStatus = analysisStatus,
    inferenceLatencyMs = inferenceLatencyMs,
    explanation = explanation,
    segmentSummaryJson = segmentSummaryJson,
    errorDetails = errorDetails,
    detectedLanguage = detectedLanguage,
    scamIntentVerdict = scamIntentVerdict,
    scamExplanation = scamExplanation
)

@Singleton
class CallScreeningRepositoryImpl @Inject constructor(
    private val dao: CallScreeningEventDao
) : CallScreeningRepository {

    override fun observeRecentEvents(limit: Int): Flow<List<CallScreeningEvent>> {
        return dao.observeRecent(limit).map { rows -> rows.map { it.toDomain() } }
    }

    override suspend fun recordScreeningEvent(event: CallScreeningEvent): Long {
        return dao.insert(
            CallScreeningEventEntity(
                id = event.id,
                phoneNumber = event.phoneNumber,
                normalizedNumber = event.normalizedNumber,
                screeningVerdict = event.screeningVerdict,
                matchedContactName = event.matchedContactName,
                isManuallyFlagged = event.isManuallyFlagged,
                explanation = event.explanation,
                screenedAtEpochMs = event.screenedAtEpochMs
            )
        )
    }

    override suspend fun setManualFlagged(
        eventId: Long,
        flagged: Boolean,
        verdict: String,
        explanation: String
    ) {
        dao.updateReviewStatus(eventId, flagged, verdict, explanation)
    }

    override suspend fun isNumberManuallyFlagged(normalizedNumber: String): Boolean {
        if (normalizedNumber.isBlank()) return false
        return dao.findFlaggedByNormalizedNumber(normalizedNumber) != null
    }

    override suspend fun deleteEvent(eventId: Long) {
        dao.deleteById(eventId)
    }

    override suspend fun clearAll() {
        dao.clearAll()
    }
}

private fun CallScreeningEventEntity.toDomain() = CallScreeningEvent(
    id = id,
    phoneNumber = phoneNumber,
    normalizedNumber = normalizedNumber,
    screeningVerdict = screeningVerdict,
    matchedContactName = matchedContactName,
    isManuallyFlagged = isManuallyFlagged,
    explanation = explanation,
    screenedAtEpochMs = screenedAtEpochMs
)

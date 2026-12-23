package com.voxaegis.app.domain.repository

import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.domain.model.AnalysisRecord
import com.voxaegis.app.domain.model.AppSettings
import com.voxaegis.app.domain.model.CallScreeningEvent
import com.voxaegis.app.domain.model.FamilySafeWordConfig
import com.voxaegis.app.domain.model.TrustedContact
import com.voxaegis.app.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface UserProfileRepository {
    fun observeProfile(): Flow<UserProfile?>
    suspend fun ensureDefaultProfile()
    suspend fun saveProfile(displayName: String, email: String, emergencyRoleLabel: String)
    suspend fun clearAll()
}

interface TrustedContactRepository {
    fun observeContacts(): Flow<List<TrustedContact>>
    suspend fun addContact(
        name: String,
        phoneNumber: String,
        relationship: String,
        isPrimary: Boolean,
        isGuardian: Boolean
    )
    suspend fun updateContact(contact: TrustedContact)
    suspend fun setPrimaryContact(contactId: Long)
    suspend fun setGuardianContact(contactId: Long?)
    suspend fun deleteContact(contactId: Long)
    suspend fun clearAll()
}

interface AnalysisRecordRepository {
    fun observeAllRecords(): Flow<List<AnalysisRecord>>
    fun observeRecordsByRisk(riskLevel: RiskLevel?): Flow<List<AnalysisRecord>>
    suspend fun getRecordById(id: String): AnalysisRecord?
    suspend fun saveRecord(record: AnalysisRecord)
    suspend fun deleteRecord(id: String)
    suspend fun clearAll()
}

interface AppSettingsRepository {
    fun observeSettings(): Flow<AppSettings>
    fun observeSafeWordConfig(): Flow<FamilySafeWordConfig>
    suspend fun ensureDefaults()
    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun updateSettings(
        notificationsEnabled: Boolean,
        localProcessingOnly: Boolean,
        autoCleanupAudio: Boolean,
        liveCallAlertsEnabled: Boolean
    )
    suspend fun saveSafeWord(question: String, answerHash: String, isEnabled: Boolean)
    suspend fun verifySafeWord(candidate: String, verifier: (String, String) -> Boolean): Boolean
    suspend fun removeSafeWord()
    suspend fun updateGuardianProtection(enabled: Boolean, contactId: Long?)
    suspend fun clearAll()
}

interface CallScreeningRepository {
    fun observeRecentEvents(limit: Int = 50): Flow<List<CallScreeningEvent>>
    suspend fun recordScreeningEvent(event: CallScreeningEvent): Long
    suspend fun setManualFlagged(eventId: Long, flagged: Boolean, verdict: String, explanation: String)
    suspend fun isNumberManuallyFlagged(normalizedNumber: String): Boolean
    suspend fun deleteEvent(eventId: Long)
    suspend fun clearAll()
}

package com.voxaegis.app.presentation.familysafety

import android.content.Intent
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voxaegis.app.core.notifications.GuardianAlertCoordinator
import com.voxaegis.app.core.permissions.AppPermission
import com.voxaegis.app.core.permissions.PermissionManager
import com.voxaegis.app.core.security.KeystoreCryptoManager
import com.voxaegis.app.core.security.OfflineSafeWordProtocol
import com.voxaegis.app.core.security.SafeWordChallenge
import com.voxaegis.app.core.security.SafeWordVerifyOutcome
import com.voxaegis.app.data.ai.FamilyVoiceVerifier
import com.voxaegis.app.data.ai.VoiceSimilarityResult
import com.voxaegis.app.data.audio.ExplicitMicSessionRecorder
import com.voxaegis.app.data.local.dao.FamilySafetyDao
import com.voxaegis.app.data.local.entity.DevicePairingEntity
import com.voxaegis.app.data.local.entity.FamilyGroupEntity
import com.voxaegis.app.data.local.entity.FamilyMemberEntity
import com.voxaegis.app.data.local.entity.FamilySafeWordEntity
import com.voxaegis.app.data.local.entity.GuardianAlertEntity
import com.voxaegis.app.data.local.entity.GuardianPreferenceEntity
import com.voxaegis.app.data.local.entity.VoiceTemplateMetadataEntity
import com.voxaegis.app.domain.model.FamilySafeWordConfig
import com.voxaegis.app.domain.model.TrustedContact
import com.voxaegis.app.domain.repository.AppSettingsRepository
import com.voxaegis.app.domain.usecase.ManageTrustedContactsUseCase
import com.voxaegis.app.domain.usecase.SaveSafeWordUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class PendingLocalInvite(
    val inviteeLabel: String,
    val token: String,
    val expiresAtEpochMs: Long
)

data class FamilySafetyUiState(
    val contacts: List<TrustedContact> = emptyList(),
    val familyGroup: FamilyGroupEntity? = null,
    val familyMembers: List<FamilyMemberEntity> = emptyList(),
    val pairedDevices: List<DevicePairingEntity> = emptyList(),
    val activeInvite: PendingLocalInvite? = null,
    val safeWordConfig: FamilySafeWordConfig = FamilySafeWordConfig(false, false, "", null, false),
    val activeChallenge: SafeWordChallenge? = null,
    val verificationOutcome: SafeWordVerifyOutcome? = null,
    val guardianPreference: GuardianPreferenceEntity = GuardianPreferenceEntity(),
    val guardianAlerts: List<GuardianAlertEntity> = emptyList(),
    val voiceTemplate: VoiceTemplateMetadataEntity? = null,
    val voiceSimilarityResult: VoiceSimilarityResult? = null,
    val isVoiceCapturing: Boolean = false,
    val micPermissionGranted: Boolean = false,
    val pendingSmsConfirmIntent: Intent? = null,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class FamilySafetyViewModel @Inject constructor(
    private val manageContacts: ManageTrustedContactsUseCase,
    private val saveSafeWordUseCase: SaveSafeWordUseCase,
    private val appSettingsRepository: AppSettingsRepository,
    private val familySafetyDao: FamilySafetyDao,
    private val safeWordProtocol: OfflineSafeWordProtocol,
    private val cryptoManager: KeystoreCryptoManager,
    private val voiceVerifier: FamilyVoiceVerifier,
    private val micRecorder: ExplicitMicSessionRecorder,
    private val permissionManager: PermissionManager,
    private val guardianCoordinator: GuardianAlertCoordinator
) : ViewModel() {

    private val _feedback = MutableStateFlow<String?>(null)
    private val _error = MutableStateFlow<String?>(null)
    private val _verifyOutcome = MutableStateFlow<SafeWordVerifyOutcome?>(null)
    private val _activeInvite = MutableStateFlow<PendingLocalInvite?>(null)
    private val _activeChallenge = MutableStateFlow<SafeWordChallenge?>(null)
    private val _voiceSimilarity = MutableStateFlow<VoiceSimilarityResult?>(null)
    private val _isVoiceCapturing = MutableStateFlow(false)
    private val _pendingSmsIntent = MutableStateFlow<Intent?>(null)

    private val dbFlows = combine(
        manageContacts.observeContacts(),
        familySafetyDao.observePrimaryGroup(),
        familySafetyDao.observeMembers(),
        familySafetyDao.observePairings(),
        appSettingsRepository.observeSafeWordConfig(),
        familySafetyDao.observeGuardianPreference(),
        familySafetyDao.observeGuardianAlerts(),
        familySafetyDao.observeVoiceTemplate()
    ) { vals ->
        vals
    }

    private val uiActionFlows = combine(
        _feedback,
        _error,
        _verifyOutcome,
        _activeInvite,
        _activeChallenge,
        _voiceSimilarity,
        _isVoiceCapturing,
        _pendingSmsIntent
    ) { vals ->
        vals
    }

    val uiState: StateFlow<FamilySafetyUiState> = combine(dbFlows, uiActionFlows) { db, ui ->
        @Suppress("UNCHECKED_CAST")
        val contacts = db[0] as List<TrustedContact>
        val group = db[1] as FamilyGroupEntity?
        @Suppress("UNCHECKED_CAST")
        val members = db[2] as List<FamilyMemberEntity>
        @Suppress("UNCHECKED_CAST")
        val pairings = db[3] as List<DevicePairingEntity>
        val safeWord = db[4] as FamilySafeWordConfig
        val guardianPref = (db[5] as GuardianPreferenceEntity?) ?: GuardianPreferenceEntity()
        @Suppress("UNCHECKED_CAST")
        val alerts = db[6] as List<GuardianAlertEntity>
        val voiceTemplate = db[7] as VoiceTemplateMetadataEntity?

        FamilySafetyUiState(
            contacts = contacts,
            familyGroup = group,
            familyMembers = members,
            pairedDevices = pairings,
            activeInvite = ui[3] as PendingLocalInvite?,
            safeWordConfig = safeWord,
            activeChallenge = ui[4] as SafeWordChallenge?,
            verificationOutcome = ui[2] as SafeWordVerifyOutcome?,
            guardianPreference = guardianPref,
            guardianAlerts = alerts,
            voiceTemplate = voiceTemplate,
            voiceSimilarityResult = ui[5] as VoiceSimilarityResult?,
            isVoiceCapturing = ui[6] as Boolean,
            micPermissionGranted = permissionManager.isGranted(AppPermission.MICROPHONE),
            pendingSmsConfirmIntent = ui[7] as Intent?,
            feedbackMessage = ui[0] as String?,
            errorMessage = ui[1] as String?
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FamilySafetyUiState()
    )

    // --- Family Pairing ---
    fun createFamilyGroup(groupName: String, ownerName: String) {
        val cleanGroup = groupName.trim()
        val cleanOwner = ownerName.trim().ifBlank { "Family Owner" }
        if (cleanGroup.length < 2) {
            _error.value = "Family group name must be at least 2 characters."
            return
        }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val gid = UUID.randomUUID().toString()
            familySafetyDao.clearGroups()
            familySafetyDao.clearMembers()
            familySafetyDao.upsertGroup(
                FamilyGroupEntity(gid, cleanGroup, cleanOwner, "Owner", now, now)
            )
            familySafetyDao.upsertMembers(
                listOf(FamilyMemberEntity(UUID.randomUUID().toString(), gid, cleanOwner, "Owner", now))
            )
            val secret = safeWordProtocol.generatePrePairedSecretBase64()
            val existingSw = familySafetyDao.getSafeWordState()
            if (existingSw != null) {
                val enc = runCatching { cryptoManager.encrypt(secret) }.getOrDefault("")
                familySafetyDao.upsertSafeWordState(existingSw.copy(pairedSecretEncrypted = enc, updatedAtEpochMs = now))
            }
            familySafetyDao.upsertPairing(
                DevicePairingEntity(
                    id = UUID.randomUUID().toString(),
                    groupId = gid,
                    deviceId = "local-${Build.MODEL.take(12)}",
                    deviceName = "${Build.MANUFACTURER} ${Build.MODEL}",
                    status = "ACTIVE",
                    isLocalDevice = true,
                    pairedKeyFingerprint = secret.take(10),
                    pairedAtEpochMs = now
                )
            )
            _feedback.value = "Created family group \"$cleanGroup\" and registered this device."
        }
    }

    fun generateShortLivedInvite(inviteeLabel: String) {
        val group = uiState.value.familyGroup
        if (group == null) {
            _error.value = "Create a Family Group first before issuing a pairing invite."
            return
        }
        val cleanLabel = inviteeLabel.trim()
        if (cleanLabel.length < 2) {
            _error.value = "Enter family member name (2+ characters) to invite."
            return
        }
        val token = safeWordProtocol.generateInvitationToken()
        val expiresMs = System.currentTimeMillis() + 15L * 60_000L
        _activeInvite.value = PendingLocalInvite(cleanLabel, token, expiresMs)
        _feedback.value = "Issued 15-minute cryptographic invite token for $cleanLabel."
    }

    fun respondToPairingInvite(tokenInput: String, peerDeviceName: String, accept: Boolean) {
        val active = _activeInvite.value
        val group = uiState.value.familyGroup
        if (active == null || group == null) {
            _error.value = "No active local invitation found."
            return
        }
        if (System.currentTimeMillis() > active.expiresAtEpochMs) {
            _activeInvite.value = null
            _error.value = "Invitation token expired (exceeded 15-minute window). Issue a fresh invite."
            return
        }
        if (tokenInput.trim() != active.token) {
            _error.value = "Invitation token mismatch. Check exact token before pairing."
            return
        }
        if (!accept) {
            _activeInvite.value = null
            _feedback.value = "Rejected pairing invitation for ${active.inviteeLabel}."
            return
        }
        val cleanDevice = peerDeviceName.trim().ifBlank { "${active.inviteeLabel}'s Android" }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            familySafetyDao.upsertMembers(
                uiState.value.familyMembers + FamilyMemberEntity(
                    id = UUID.randomUUID().toString(),
                    groupId = group.id,
                    displayName = active.inviteeLabel,
                    role = "Member",
                    joinedAtEpochMs = now
                )
            )
            familySafetyDao.upsertPairing(
                DevicePairingEntity(
                    id = UUID.randomUUID().toString(),
                    groupId = group.id,
                    deviceId = "peer-${UUID.randomUUID().toString().take(8)}",
                    deviceName = cleanDevice,
                    status = "ACTIVE",
                    isLocalDevice = false,
                    pairedKeyFingerprint = active.token.take(10),
                    pairedAtEpochMs = now
                )
            )
            _activeInvite.value = null
            _feedback.value = "Paired \"$cleanDevice\" into ${group.groupName}."
        }
    }

    fun revokePairedDevice(pairingId: String) {
        viewModelScope.launch {
            familySafetyDao.revokePairing(pairingId, System.currentTimeMillis())
            _feedback.value = "Revoked paired device access."
        }
    }

    fun removePairedDevice(pairingId: String) {
        viewModelScope.launch {
            familySafetyDao.removePairing(pairingId)
            _feedback.value = "Removed paired device record."
        }
    }

    // --- Trusted Contacts ---
    fun addTrustedContact(name: String, phone: String, relationship: String, isPrimary: Boolean, isGuardian: Boolean, onAdded: () -> Unit) {
        viewModelScope.launch {
            _error.value = null
            manageContacts.addContact(name, phone, relationship, isPrimary, isGuardian)
                .onSuccess {
                    _feedback.value = "Trusted contact \"$name\" saved locally."
                    onAdded()
                }
                .onFailure { _error.value = it.message }
        }
    }

    fun editTrustedContact(existing: TrustedContact, name: String, phone: String, relationship: String, isPrimary: Boolean, isGuardian: Boolean, onSaved: () -> Unit) {
        viewModelScope.launch {
            _error.value = null
            manageContacts.updateContact(existing, name, phone, relationship, isPrimary, isGuardian)
                .onSuccess {
                    _feedback.value = "Updated trusted contact \"$name\"."
                    onSaved()
                }
                .onFailure { _error.value = it.message }
        }
    }

    fun setPrimaryContact(contactId: Long) {
        viewModelScope.launch {
            manageContacts.setPrimary(contactId)
            _feedback.value = "Primary callback contact updated."
        }
    }

    fun deleteContact(contactId: Long) {
        viewModelScope.launch {
            val pref = uiState.value.guardianPreference
            if (pref.guardianContactId == contactId) {
                familySafetyDao.upsertGuardianPreference(pref.copy(enabled = false, guardianContactId = null))
                appSettingsRepository.updateGuardianProtection(false, null)
            }
            manageContacts.deleteContact(contactId)
            _feedback.value = "Trusted contact removed."
        }
    }

    // --- Safe-Word + Replay-Protected Offline Challenge ---
    fun saveSafeWord(question: String, answer: String, enabled: Boolean) {
        viewModelScope.launch {
            _error.value = null
            _verifyOutcome.value = null
            saveSafeWordUseCase(question, answer, enabled, uiState.value.safeWordConfig.isConfigured)
                .onSuccess {
                    val existing = familySafetyDao.getSafeWordState()
                    val encSecret = existing?.pairedSecretEncrypted?.takeIf { it.isNotBlank() }
                        ?: runCatching { cryptoManager.encrypt(safeWordProtocol.generatePrePairedSecretBase64()) }.getOrDefault("")
                    val now = System.currentTimeMillis()
                    familySafetyDao.upsertSafeWordState(
                        FamilySafeWordEntity(
                            id = 1L,
                            verificationQuestion = question.trim(),
                            answerHash = existing?.answerHash?.takeIf { answer.isBlank() } ?: "configured_in_keystore_vault",
                            pairedSecretEncrypted = encSecret,
                            isEnabled = enabled,
                            challengeCounter = (existing?.challengeCounter ?: 0L) + 1L,
                            updatedAtEpochMs = now
                        )
                    )
                    _feedback.value = "Family safe-word saved cleanly as a salted PBKDF2 hash."
                }
                .onFailure { _error.value = it.message }
        }
    }

    fun issueOfflineVerificationChallenge() {
        viewModelScope.launch {
            val sw = familySafetyDao.getSafeWordState()
            if (sw == null || !uiState.value.safeWordConfig.isConfigured) {
                _verifyOutcome.value = SafeWordVerifyOutcome.Unavailable("Configure a Family Safe-Word first.")
                return@launch
            }
            val secret = runCatching { cryptoManager.decrypt(sw.pairedSecretEncrypted) }
                .getOrDefault(safeWordProtocol.generatePrePairedSecretBase64())
            _activeChallenge.value = safeWordProtocol.issueVerificationChallenge(secret, sw.answerHash)
            _feedback.value = "Issued single-use 5-minute verification challenge."
        }
    }

    fun verifyCandidateSafeWord(candidate: String) {
        viewModelScope.launch {
            val cfg = uiState.value.safeWordConfig
            if (!cfg.isConfigured || !cfg.isEnabled) {
                _verifyOutcome.value = SafeWordVerifyOutcome.Unavailable("Safe-word is not configured or paused.")
                return@launch
            }
            val sw = familySafetyDao.getSafeWordState()
            val challenge = _activeChallenge.value
            if (challenge != null && sw != null && sw.pairedSecretEncrypted.isNotBlank()) {
                val secret = runCatching { cryptoManager.decrypt(sw.pairedSecretEncrypted) }.getOrNull()
                val directMatch = appSettingsRepository.verifySafeWord(candidate) { raw, encoded ->
                    val outcome = safeWordProtocol.verifyWithReplayProtection(raw, encoded, challenge.copy(macTagBase64 = challenge.macTagBase64), secret)
                    outcome is SafeWordVerifyOutcome.Verified
                }
                if (!directMatch) {
                    _verifyOutcome.value = SafeWordVerifyOutcome.Failed("Did not match or challenge expired/replayed.")
                } else {
                    _verifyOutcome.value = SafeWordVerifyOutcome.Verified
                    _activeChallenge.value = null
                    familySafetyDao.upsertSafeWordState(sw.copy(lastVerifiedEpochMs = System.currentTimeMillis()))
                }
            } else {
                val verified = appSettingsRepository.verifySafeWord(candidate) { raw, encoded ->
                    safeWordProtocol.verifyWithReplayProtection(raw, encoded, null, null) is SafeWordVerifyOutcome.Verified
                }
                _verifyOutcome.value = if (verified) {
                    SafeWordVerifyOutcome.Verified
                } else {
                    SafeWordVerifyOutcome.Failed("Does not match configured safe-word.")
                }
            }
        }
    }

    fun removeSafeWord() {
        viewModelScope.launch {
            appSettingsRepository.removeSafeWord()
            familySafetyDao.clearSafeWordState()
            _activeChallenge.value = null
            _verifyOutcome.value = null
            _feedback.value = "Removed family safe-word and challenge state."
        }
    }

    // --- Family Voice Verification Foundation ---
    fun enrollFamilyVoice(memberLabel: String, explicitConsent: Boolean) {
        if (!explicitConsent) {
            _error.value = "Explicit consent checkbox must be checked before enrolling a voice template."
            return
        }
        if (_isVoiceCapturing.value) return
        viewModelScope.launch {
            _isVoiceCapturing.value = true
            _error.value = null
            micRecorder.recordSingleWindowIfPermitted().fold(
                onSuccess = { pcm ->
                    voiceVerifier.extractEncryptedTemplate(pcm.interleavedSamples, true).fold(
                        onSuccess = { encrypted ->
                            familySafetyDao.clearVoiceTemplates()
                            familySafetyDao.upsertVoiceTemplate(
                                VoiceTemplateMetadataEntity(
                                    id = UUID.randomUUID().toString(),
                                    memberLabel = memberLabel.trim().ifBlank { "Family Member" },
                                    consentGranted = true,
                                    encryptedTemplatePayload = encrypted,
                                    durationSec = pcm.durationSeconds,
                                    enrolledAtEpochMs = System.currentTimeMillis()
                                )
                            )
                            _feedback.value = "Enrolled Keystore-encrypted voice feature summary (${"%.1f".format(pcm.durationSeconds)} s)."
                        },
                        onFailure = { _error.value = it.message }
                    )
                },
                onFailure = { _error.value = it.message }
            )
            _isVoiceCapturing.value = false
        }
    }

    fun verifyFamilyVoiceSample() {
        val template = uiState.value.voiceTemplate
        if (template == null) {
            _error.value = "Enroll a voice template first."
            return
        }
        if (_isVoiceCapturing.value) return
        viewModelScope.launch {
            _isVoiceCapturing.value = true
            _error.value = null
            micRecorder.recordSingleWindowIfPermitted().fold(
                onSuccess = { pcm ->
                    voiceVerifier.compareWithEncryptedTemplate(pcm.interleavedSamples, template.encryptedTemplatePayload)
                        .fold(
                            onSuccess = { res -> _voiceSimilarity.value = res },
                            onFailure = { _error.value = it.message }
                        )
                },
                onFailure = { _error.value = it.message }
            )
            _isVoiceCapturing.value = false
        }
    }

    fun deleteVoiceTemplate() {
        viewModelScope.launch {
            familySafetyDao.clearVoiceTemplates()
            _voiceSimilarity.value = null
            _feedback.value = "Deleted stored voice template from device Keystore vault."
        }
    }

    // --- Guardian Alert Preferences, Accessibility & Dispatch ---
    fun updateGuardianPreferences(updated: GuardianPreferenceEntity) {
        viewModelScope.launch {
            val saved = updated.copy(id = 1L, updatedAtEpochMs = System.currentTimeMillis())
            familySafetyDao.upsertGuardianPreference(saved)
            manageContacts.setGuardian(saved.guardianContactId)
            appSettingsRepository.updateGuardianProtection(saved.enabled && saved.explicitConsentGranted, saved.guardianContactId)
            _feedback.value = "Saved guardian & accessibility preferences locally."
        }
    }

    fun registerPushSubscription(subscribed: Boolean) {
        viewModelScope.launch {
            val deviceId = uiState.value.pairedDevices.firstOrNull { it.isLocalDevice }?.deviceId ?: "android-local"
            val pseudoFcmToken = if (subscribed) "android_device_${safeWordProtocol.generateInvitationToken()}" else ""
            guardianCoordinator.registerPushSubscription(deviceId, pseudoFcmToken, subscribed)
                .onSuccess { _feedback.value = it }
                .onFailure { _error.value = it.message }
        }
    }

    fun triggerGuardianAlert(category: String, summary: String, preferSmsIntent: Boolean) {
        viewModelScope.launch {
            val guardian = uiState.value.contacts.firstOrNull { it.id == uiState.value.guardianPreference.guardianContactId }
            val notifEnabled = appSettingsRepository.observeSettings().first().notificationsEnabled
            guardianCoordinator.dispatchGuardianAlert(category, guardian, summary, preferSmsIntent, notifEnabled)
                .onSuccess { out ->
                    _feedback.value = out.statusMessage
                    if (out.suggestedSmsIntent != null) _pendingSmsIntent.value = out.suggestedSmsIntent
                }
                .onFailure { _error.value = it.message }
        }
    }

    fun retryGuardianAlert(alertId: String) {
        viewModelScope.launch {
            val notifEnabled = appSettingsRepository.observeSettings().first().notificationsEnabled
            guardianCoordinator.retryFailedAlert(alertId, notifEnabled)
                .onSuccess { _feedback.value = "Retried guardian alert (status=${it.deliveryStatus})." }
                .onFailure { _error.value = it.message }
        }
    }

    fun clearPendingSmsIntent() { _pendingSmsIntent.value = null }
    fun clearMessages() { _error.value = null; _feedback.value = null }
}

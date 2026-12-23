package com.voxaegis.app.presentation.familysafety

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voxaegis.app.domain.model.FamilySafeWordConfig
import com.voxaegis.app.domain.model.TrustedContact
import com.voxaegis.app.domain.repository.AppSettingsRepository
import com.voxaegis.app.domain.usecase.ManageTrustedContactsUseCase
import com.voxaegis.app.domain.usecase.SaveSafeWordUseCase
import com.voxaegis.app.domain.usecase.VerifySafeWordUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FamilySafetyUiState(
    val contacts: List<TrustedContact> = emptyList(),
    val safeWordConfig: FamilySafeWordConfig = FamilySafeWordConfig(
        isConfigured = false,
        isEnabled = false,
        verificationQuestion = "",
        guardianContactId = null,
        guardianProtectionEnabled = false
    ),
    val feedbackMessage: String? = null,
    val errorMessage: String? = null,
    val verificationResult: Boolean? = null
)

@HiltViewModel
class FamilySafetyViewModel @Inject constructor(
    private val manageContacts: ManageTrustedContactsUseCase,
    private val saveSafeWordUseCase: SaveSafeWordUseCase,
    private val verifySafeWordUseCase: VerifySafeWordUseCase,
    private val appSettingsRepository: AppSettingsRepository
) : ViewModel() {

    private val _feedback = MutableStateFlow<String?>(null)
    private val _error = MutableStateFlow<String?>(null)
    private val _verifyResult = MutableStateFlow<Boolean?>(null)

    val uiState: StateFlow<FamilySafetyUiState> = combine(
        manageContacts.observeContacts(),
        appSettingsRepository.observeSafeWordConfig(),
        _feedback,
        _error,
        _verifyResult
    ) { contacts, safeWord, feedback, error, verify ->
        FamilySafetyUiState(
            contacts = contacts,
            safeWordConfig = safeWord,
            feedbackMessage = feedback,
            errorMessage = error,
            verificationResult = verify
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FamilySafetyUiState()
    )

    fun addTrustedContact(
        name: String,
        phone: String,
        relationship: String,
        isPrimary: Boolean,
        isGuardian: Boolean,
        onAdded: () -> Unit
    ) {
        viewModelScope.launch {
            _error.value = null
            _feedback.value = null
            manageContacts.addContact(name, phone, relationship, isPrimary, isGuardian)
                .onSuccess {
                    _feedback.value = "Trusted contact \"$name\" saved locally."
                    onAdded()
                }
                .onFailure { exc ->
                    _error.value = exc.message ?: "Unable to save trusted contact."
                }
        }
    }

    fun setPrimaryContact(contactId: Long) {
        viewModelScope.launch {
            manageContacts.setPrimary(contactId)
            _feedback.value = "Primary callback contact updated."
        }
    }

    fun editTrustedContact(
        existing: TrustedContact,
        name: String,
        phone: String,
        relationship: String,
        isPrimary: Boolean,
        isGuardian: Boolean,
        onSaved: () -> Unit
    ) {
        viewModelScope.launch {
            _error.value = null
            _feedback.value = null
            manageContacts.updateContact(existing, name, phone, relationship, isPrimary, isGuardian)
                .onSuccess {
                    _feedback.value = "Updated trusted contact \"$name\"."
                    onSaved()
                }
                .onFailure { exc ->
                    _error.value = exc.message ?: "Unable to update trusted contact."
                }
        }
    }

    fun deleteContact(contactId: Long) {
        viewModelScope.launch {
            if (uiState.value.safeWordConfig.guardianContactId == contactId) {
                appSettingsRepository.updateGuardianProtection(enabled = false, contactId = null)
            }
            manageContacts.deleteContact(contactId)
            _feedback.value = "Trusted contact removed."
        }
    }

    fun saveSafeWord(question: String, answer: String, enabled: Boolean) {
        viewModelScope.launch {
            _error.value = null
            _feedback.value = null
            _verifyResult.value = null
            saveSafeWordUseCase(
                question = question,
                rawAnswer = answer,
                isEnabled = enabled,
                alreadyConfigured = uiState.value.safeWordConfig.isConfigured
            ).onSuccess {
                _feedback.value = "Family safe-word saved securely as a salted PBKDF2 hash."
            }.onFailure { exc ->
                _error.value = exc.message ?: "Unable to save family safe-word."
            }
        }
    }

    fun verifyCandidateSafeWord(candidate: String) {
        viewModelScope.launch {
            _verifyResult.value = verifySafeWordUseCase(candidate)
        }
    }

    fun removeSafeWord() {
        viewModelScope.launch {
            appSettingsRepository.removeSafeWord()
            _verifyResult.value = null
            _feedback.value = "Family safe-word removed from local storage."
        }
    }

    fun updateGuardianProtection(enabled: Boolean, contactId: Long?) {
        viewModelScope.launch {
            _error.value = null
            if (enabled && contactId == null) {
                _error.value = "Select a trusted contact before enabling Guardian Protection."
                return@launch
            }
            manageContacts.setGuardian(contactId)
            appSettingsRepository.updateGuardianProtection(enabled = enabled, contactId = contactId)
            _feedback.value = if (enabled) {
                "Guardian protection preference saved locally."
            } else {
                "Guardian protection disabled."
            }
        }
    }

    fun clearMessages() {
        _error.value = null
        _feedback.value = null
    }
}

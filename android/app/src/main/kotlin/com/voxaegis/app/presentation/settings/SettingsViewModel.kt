package com.voxaegis.app.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voxaegis.app.BuildConfig
import com.voxaegis.app.core.permissions.AppPermission
import com.voxaegis.app.core.permissions.PermissionManager
import com.voxaegis.app.core.permissions.PermissionStatusSnapshot
import com.voxaegis.app.core.security.KeystoreCryptoManager
import com.voxaegis.app.domain.model.AppSettings
import com.voxaegis.app.domain.model.UserProfile
import com.voxaegis.app.domain.repository.AppSettingsRepository
import com.voxaegis.app.domain.repository.UserProfileRepository
import com.voxaegis.app.domain.usecase.ClearLocalDataUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val profile: UserProfile? = null,
    val settings: AppSettings? = null,
    val permissions: List<PermissionStatusSnapshot> = emptyList(),
    val keystoreReady: Boolean = false,
    val appVersion: String = BuildConfig.VERSION_NAME,
    val feedbackMessage: String? = null,
    val pendingRationale: AppPermission? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val profileRepository: UserProfileRepository,
    private val settingsRepository: AppSettingsRepository,
    private val permissionManager: PermissionManager,
    private val keystoreCryptoManager: KeystoreCryptoManager,
    private val clearLocalDataUseCase: ClearLocalDataUseCase
) : ViewModel() {

    private val refreshTick = MutableStateFlow(0)
    private val _feedback = MutableStateFlow<String?>(null)
    private val _pendingRationale = MutableStateFlow<AppPermission?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        profileRepository.observeProfile(),
        settingsRepository.observeSettings(),
        refreshTick,
        _feedback,
        _pendingRationale
    ) { profile, settings, _, feedback, pending ->
        SettingsUiState(
            profile = profile,
            settings = settings,
            permissions = permissionManager.getAllSnapshots(),
            keystoreReady = keystoreCryptoManager.isKeystoreReady(),
            feedbackMessage = feedback,
            pendingRationale = pending
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    fun saveProfile(displayName: String, email: String, roleLabel: String) {
        viewModelScope.launch {
            profileRepository.saveProfile(displayName, email, roleLabel)
            _feedback.value = "Local profile updated."
        }
    }

    fun updateNotificationPref(enabled: Boolean) {
        val current = uiState.value.settings ?: return
        viewModelScope.launch {
            settingsRepository.updateSettings(
                notificationsEnabled = enabled,
                localProcessingOnly = current.localProcessingOnly,
                autoCleanupAudio = current.autoCleanupAudio,
                liveCallAlertsEnabled = current.liveCallAlertsEnabled
            )
        }
    }

    fun updatePrivacyPrefs(localOnly: Boolean, autoCleanup: Boolean) {
        val current = uiState.value.settings ?: return
        viewModelScope.launch {
            settingsRepository.updateSettings(
                notificationsEnabled = current.notificationsEnabled,
                localProcessingOnly = localOnly,
                autoCleanupAudio = autoCleanup,
                liveCallAlertsEnabled = current.liveCallAlertsEnabled
            )
        }
    }

    fun requestPermissionRationale(permission: AppPermission) {
        _pendingRationale.value = permission
    }

    fun dismissRationale() {
        _pendingRationale.value = null
    }

    fun refreshPermissions() {
        refreshTick.value += 1
    }

    fun clearAllLocalData() {
        viewModelScope.launch {
            clearLocalDataUseCase()
            _feedback.value = "All local VoxAegis database records and preferences cleared."
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }
}

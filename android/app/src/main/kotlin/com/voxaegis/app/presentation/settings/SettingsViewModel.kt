package com.voxaegis.app.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voxaegis.app.BuildConfig
import com.voxaegis.app.core.permissions.AppPermission
import com.voxaegis.app.core.permissions.PermissionManager
import com.voxaegis.app.core.permissions.PermissionStatusSnapshot
import com.voxaegis.app.core.security.KeystoreCryptoManager
import com.voxaegis.app.data.datastore.VoxAegisPreferencesDataStore
import com.voxaegis.app.data.remote.BackendSyncClient
import com.voxaegis.app.domain.model.AppSettings
import com.voxaegis.app.domain.model.BackendSyncSettings
import com.voxaegis.app.domain.model.UserProfile
import com.voxaegis.app.domain.repository.AppSettingsRepository
import com.voxaegis.app.domain.repository.TrustedContactRepository
import com.voxaegis.app.domain.repository.UserProfileRepository
import com.voxaegis.app.domain.usecase.ClearLocalDataUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val profile: UserProfile? = null,
    val settings: AppSettings? = null,
    val backendSync: BackendSyncSettings = BackendSyncSettings(),
    val permissions: List<PermissionStatusSnapshot> = emptyList(),
    val keystoreReady: Boolean = false,
    val isConnectingBackend: Boolean = false,
    val appVersion: String = BuildConfig.VERSION_NAME,
    val feedbackMessage: String? = null,
    val pendingRationale: AppPermission? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val profileRepository: UserProfileRepository,
    private val settingsRepository: AppSettingsRepository,
    private val trustedContactRepository: TrustedContactRepository,
    private val permissionManager: PermissionManager,
    private val keystoreCryptoManager: KeystoreCryptoManager,
    private val clearLocalDataUseCase: ClearLocalDataUseCase,
    private val dataStore: VoxAegisPreferencesDataStore,
    private val backendSyncClient: BackendSyncClient
) : ViewModel() {

    private val refreshTick = MutableStateFlow(0)
    private val _feedback = MutableStateFlow<String?>(null)
    private val _pendingRationale = MutableStateFlow<AppPermission?>(null)
    private val _connectingBackend = MutableStateFlow(false)

    val uiState: StateFlow<SettingsUiState> = combine(
        profileRepository.observeProfile(),
        settingsRepository.observeSettings(),
        dataStore.backendSyncSettings,
        refreshTick,
        _feedback,
        _pendingRationale,
        _connectingBackend
    ) { values ->
        val profile = values[0] as UserProfile?
        val settings = values[1] as AppSettings?
        val backendSync = values[2] as BackendSyncSettings
        val feedback = values[4] as String?
        val pending = values[5] as AppPermission?
        val connecting = values[6] as Boolean
        SettingsUiState(
            profile = profile,
            settings = settings,
            backendSync = backendSync,
            permissions = permissionManager.getAllSnapshots(),
            keystoreReady = keystoreCryptoManager.isKeystoreReady(),
            isConnectingBackend = connecting,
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

    fun connectBackendSession(baseUrl: String, identifier: String, password: String, apiKey: String) {
        if (_connectingBackend.value) return
        viewModelScope.launch {
            _connectingBackend.value = true
            val result = backendSyncClient.loginAndSaveCredentials(baseUrl, identifier, password, apiKey)
            _connectingBackend.value = false
            result.fold(
                onSuccess = { user ->
                    _feedback.value = "Connected backend session ($user) encrypted in Keystore."
                },
                onFailure = { exc ->
                    _feedback.value = exc.message ?: "Backend connection failed."
                }
            )
        }
    }

    fun registerBackendSession(baseUrl: String, username: String, email: String, password: String, apiKey: String) {
        if (_connectingBackend.value) return
        viewModelScope.launch {
            _connectingBackend.value = true
            val result = backendSyncClient.registerAndSaveCredentials(baseUrl, username, email, password, apiKey)
            _connectingBackend.value = false
            result.fold(
                onSuccess = { user ->
                    _feedback.value = "Registered and connected backend session ($user)."
                },
                onFailure = { exc ->
                    _feedback.value = exc.message ?: "Backend registration failed."
                }
            )
        }
    }

    fun checkBackendHealth(baseUrl: String, apiKey: String) {
        if (_connectingBackend.value) return
        viewModelScope.launch {
            _connectingBackend.value = true
            val result = backendSyncClient.checkServerHealth(baseUrl, apiKey)
            _connectingBackend.value = false
            result.fold(
                onSuccess = { health ->
                    _feedback.value = "Backend status: ${health.status} (DB connected: ${health.databaseConnected})."
                },
                onFailure = { exc ->
                    _feedback.value = exc.message ?: "Backend health check failed."
                }
            )
        }
    }

    fun syncTrustedContactsNow() {
        if (_connectingBackend.value) return
        viewModelScope.launch {
            _connectingBackend.value = true
            val contacts = trustedContactRepository.observeContacts().first()
            val result = backendSyncClient.syncTrustedContactsWithBackend(contacts)
            _connectingBackend.value = false
            result.fold(
                onSuccess = { (existingRemote, pushedCount) ->
                    _feedback.value = "Synced trusted contacts ($existingRemote remote, $pushedCount uploaded)."
                },
                onFailure = { exc ->
                    _feedback.value = exc.message ?: "Contact synchronization failed."
                }
            )
        }
    }

    fun disconnectBackendSession() {
        viewModelScope.launch {
            _connectingBackend.value = true
            val res = backendSyncClient.logoutFromBackend()
            _connectingBackend.value = false
            _feedback.value = if (res.isSuccess) {
                "Signed out on backend and cleared encrypted session."
            } else {
                "Cleared local backend credentials (server unreachable during logout)."
            }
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

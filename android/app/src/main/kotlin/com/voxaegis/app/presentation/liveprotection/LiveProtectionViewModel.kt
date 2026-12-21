package com.voxaegis.app.presentation.liveprotection

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voxaegis.app.core.permissions.AppPermission
import com.voxaegis.app.core.permissions.PermissionManager
import com.voxaegis.app.core.permissions.PermissionStatusSnapshot
import com.voxaegis.app.domain.model.AppSettings
import com.voxaegis.app.domain.repository.AppSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LiveProtectionUiState(
    val settings: AppSettings? = null,
    val micPermission: PermissionStatusSnapshot? = null,
    val callScreeningPermission: PermissionStatusSnapshot? = null,
    val androidVersionLabel: String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
    val pendingRationalePermission: AppPermission? = null
)

@HiltViewModel
class LiveProtectionViewModel @Inject constructor(
    private val appSettingsRepository: AppSettingsRepository,
    private val permissionManager: PermissionManager
) : ViewModel() {

    private val refreshTick = MutableStateFlow(0)
    private val _pendingRationale = MutableStateFlow<AppPermission?>(null)

    val uiState: StateFlow<LiveProtectionUiState> = combine(
        appSettingsRepository.observeSettings(),
        refreshTick,
        _pendingRationale
    ) { settings, _, pending ->
        val snapshots = permissionManager.getAllSnapshots().associateBy { it.permission }
        LiveProtectionUiState(
            settings = settings,
            micPermission = snapshots[AppPermission.MICROPHONE],
            callScreeningPermission = snapshots[AppPermission.CALL_SCREENING],
            pendingRationalePermission = pending
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LiveProtectionUiState()
    )

    fun refreshPermissions() {
        refreshTick.value += 1
    }

    fun requestRationale(permission: AppPermission) {
        _pendingRationale.value = permission
    }

    fun dismissRationale() {
        _pendingRationale.value = null
    }

    fun setLiveAlertsPreference(enabled: Boolean) {
        val current = uiState.value.settings ?: return
        viewModelScope.launch {
            appSettingsRepository.updateSettings(
                notificationsEnabled = current.notificationsEnabled,
                localProcessingOnly = current.localProcessingOnly,
                autoCleanupAudio = current.autoCleanupAudio,
                liveCallAlertsEnabled = enabled
            )
        }
    }
}

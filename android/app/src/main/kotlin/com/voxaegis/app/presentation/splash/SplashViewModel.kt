package com.voxaegis.app.presentation.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voxaegis.app.core.security.KeystoreCryptoManager
import com.voxaegis.app.domain.repository.AppSettingsRepository
import com.voxaegis.app.domain.repository.UserProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface SplashDestinationState {
    data object Initializing : SplashDestinationState
    data object GoToOnboarding : SplashDestinationState
    data object GoToDashboard : SplashDestinationState
}

@HiltViewModel
class SplashViewModel @Inject constructor(
    private val userProfileRepository: UserProfileRepository,
    private val appSettingsRepository: AppSettingsRepository,
    private val cryptoManager: KeystoreCryptoManager
) : ViewModel() {

    private val _state = MutableStateFlow<SplashDestinationState>(SplashDestinationState.Initializing)
    val state: StateFlow<SplashDestinationState> = _state.asStateFlow()

    init {
        initializeFoundation()
    }

    private fun initializeFoundation() {
        viewModelScope.launch {
            runCatching {
                cryptoManager.isKeystoreReady()
                appSettingsRepository.ensureDefaults()
                userProfileRepository.ensureDefaultProfile()
            }
            val settings = appSettingsRepository.observeSettings().first()
            delay(900)
            _state.value = if (settings.onboardingCompleted) {
                SplashDestinationState.GoToDashboard
            } else {
                SplashDestinationState.GoToOnboarding
            }
        }
    }
}

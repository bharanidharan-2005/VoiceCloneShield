package com.voxaegis.app.presentation.scanner

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voxaegis.app.data.datastore.VoxAegisPreferencesDataStore
import com.voxaegis.app.domain.audio.AnalysisOrchestrator
import com.voxaegis.app.domain.audio.ModelRepository
import com.voxaegis.app.domain.model.AnalysisPipelineStage
import com.voxaegis.app.domain.model.AnalysisRecord
import com.voxaegis.app.domain.model.AudioInspectionMetadata
import com.voxaegis.app.domain.model.ModelDescriptor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ScannerPhaseState {
    data object Idle : ScannerPhaseState
    data object Inspecting : ScannerPhaseState
    data class Analyzing(val stage: AnalysisPipelineStage) : ScannerPhaseState
    data class Completed(val record: AnalysisRecord) : ScannerPhaseState
    data class Failed(val message: String) : ScannerPhaseState
}

data class AudioScannerUiState(
    val inspection: AudioInspectionMetadata? = null,
    val optionalTranscript: String = "",
    val phaseState: ScannerPhaseState = ScannerPhaseState.Idle,
    val modelDescriptor: ModelDescriptor? = null,
    val backendConfigured: Boolean = false,
    val showCloudConsentDialog: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class AudioScannerViewModel @Inject constructor(
    private val orchestrator: AnalysisOrchestrator,
    private val modelRepository: ModelRepository,
    private val dataStore: VoxAegisPreferencesDataStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(AudioScannerUiState())
    val uiState: StateFlow<AudioScannerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val model = runCatching { modelRepository.getLocalModelDescriptor() }.getOrNull()
            _uiState.update { it.copy(modelDescriptor = model) }
        }
        viewModelScope.launch {
            dataStore.backendSyncSettings.collectLatest { sync ->
                _uiState.update {
                    it.copy(backendConfigured = sync.baseUrl.isNotBlank() && sync.hasAuthToken)
                }
            }
        }
    }

    fun onFilePicked(uri: Uri?) {
        if (uri == null) return
        if (_uiState.value.phaseState is ScannerPhaseState.Analyzing) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    phaseState = ScannerPhaseState.Inspecting,
                    errorMessage = null
                )
            }
            val meta = orchestrator.inspectSelectedAudio(uri.toString())
            _uiState.update {
                it.copy(
                    inspection = meta,
                    phaseState = ScannerPhaseState.Idle,
                    errorMessage = if (meta.isValid) null else meta.validationMessage
                )
            }
        }
    }

    fun startLocalAnalysis() {
        val state = _uiState.value
        if (state.phaseState is ScannerPhaseState.Analyzing || state.phaseState is ScannerPhaseState.Inspecting) {
            return
        }
        val current = state.inspection
        if (current == null || !current.isValid) {
            _uiState.update {
                it.copy(errorMessage = "Select a valid WAV, MP3, M4A, AAC, FLAC, or OGG file first.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    phaseState = ScannerPhaseState.Analyzing(AnalysisPipelineStage.DECODING),
                    errorMessage = null
                )
            }
            val result = orchestrator.runLocalAnalysis(
                inspection = current,
                optionalTranscript = state.optionalTranscript
            ) { stage ->
                _uiState.update { it.copy(phaseState = ScannerPhaseState.Analyzing(stage)) }
            }
            result.fold(
                onSuccess = { record ->
                    _uiState.update { it.copy(phaseState = ScannerPhaseState.Completed(record)) }
                },
                onFailure = { exc ->
                    val msg = exc.message ?: "Failed to decode or analyze the selected audio recording."
                    _uiState.update {
                        it.copy(
                            phaseState = ScannerPhaseState.Failed(msg),
                            errorMessage = msg
                        )
                    }
                }
            )
        }
    }

    fun requestCloudUploadConsent() {
        val current = _uiState.value.inspection ?: return
        if (!current.isValid) return
        _uiState.update { it.copy(showCloudConsentDialog = true) }
    }

    fun dismissCloudUploadConsent() {
        _uiState.update { it.copy(showCloudConsentDialog = false) }
    }

    fun confirmAndRunBackendSync() {
        val state = _uiState.value
        if (state.phaseState is ScannerPhaseState.Analyzing) return
        val current = state.inspection ?: return
        _uiState.update {
            it.copy(
                showCloudConsentDialog = false,
                phaseState = ScannerPhaseState.Analyzing(AnalysisPipelineStage.AI_INFERENCE),
                errorMessage = null
            )
        }

        viewModelScope.launch {
            val result = orchestrator.syncWithBackendWithConsent(
                inspection = current,
                userConfirmedConsent = true
            ) { stage ->
                _uiState.update { it.copy(phaseState = ScannerPhaseState.Analyzing(stage)) }
            }
            result.fold(
                onSuccess = { record ->
                    _uiState.update { it.copy(phaseState = ScannerPhaseState.Completed(record)) }
                },
                onFailure = { exc ->
                    val msg = exc.message ?: "Cloud analysis failed."
                    _uiState.update {
                        it.copy(
                            phaseState = ScannerPhaseState.Failed(msg),
                            errorMessage = msg
                        )
                    }
                }
            )
        }
    }

    fun updateOptionalTranscript(text: String) {
        _uiState.update { it.copy(optionalTranscript = text) }
    }

    fun clearSelection() {
        _uiState.update {
            AudioScannerUiState(
                modelDescriptor = it.modelDescriptor,
                backendConfigured = it.backendConfigured
            )
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}

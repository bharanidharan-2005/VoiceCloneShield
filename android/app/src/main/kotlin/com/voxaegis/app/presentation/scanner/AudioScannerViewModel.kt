package com.voxaegis.app.presentation.scanner

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voxaegis.app.domain.model.AudioFileSelection
import com.voxaegis.app.domain.usecase.ValidateAudioFileUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ScannerPhaseState {
    data object Idle : ScannerPhaseState
    data object Preparing : ScannerPhaseState
    data object ModelIntegrationPendingPhase2 : ScannerPhaseState
}

data class AudioScannerUiState(
    val selection: AudioFileSelection? = null,
    val phaseState: ScannerPhaseState = ScannerPhaseState.Idle,
    val validationProgress: Float = 0f,
    val errorMessage: String? = null
)

@HiltViewModel
class AudioScannerViewModel @Inject constructor(
    private val validateAudioFileUseCase: ValidateAudioFileUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(AudioScannerUiState())
    val uiState: StateFlow<AudioScannerUiState> = _uiState.asStateFlow()

    fun onFilePicked(context: Context, uri: Uri?) {
        if (uri == null) return
        val metadata = resolveFileMetadata(context, uri)
        val selection = validateAudioFileUseCase(
            uriString = uri.toString(),
            fileName = metadata.first,
            sizeBytes = metadata.second,
            mimeType = metadata.third
        )
        _uiState.update {
            AudioScannerUiState(
                selection = selection,
                phaseState = ScannerPhaseState.Idle,
                validationProgress = if (selection.isValid) 1f else 0f,
                errorMessage = if (selection.isValid) null else selection.validationMessage
            )
        }
    }

    fun initiateScanFoundationCheck() {
        val current = _uiState.value.selection
        if (current == null || !current.isValid) {
            _uiState.update { it.copy(errorMessage = "Select a valid WAV, MP3, OGG, or M4A audio file first.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(phaseState = ScannerPhaseState.Preparing, errorMessage = null) }
            delay(450)
            _uiState.update { it.copy(phaseState = ScannerPhaseState.ModelIntegrationPendingPhase2) }
        }
    }

    fun clearSelection() {
        _uiState.value = AudioScannerUiState()
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun resolveFileMetadata(context: Context, uri: Uri): Triple<String, Long, String?> {
        var name = uri.lastPathSegment ?: "recording.wav"
        var size = 0L
        val mime = context.contentResolver.getType(uri)
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIndex >= 0) name = cursor.getString(nameIndex) ?: name
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
            }
        }
        return Triple(name, size, mime)
    }
}

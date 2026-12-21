package com.voxaegis.app.presentation.scanner

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voxaegis.app.core.model.SupportedAudioFormat
import com.voxaegis.app.presentation.components.EmptyStateView
import com.voxaegis.app.presentation.components.ErrorBanner
import com.voxaegis.app.presentation.components.LoadingStateView
import com.voxaegis.app.presentation.components.SecurityCard
import com.voxaegis.app.presentation.components.StatusIndicatorChip
import com.voxaegis.app.presentation.components.StatusTone
import com.voxaegis.app.presentation.theme.ElectricBlue
import com.voxaegis.app.presentation.theme.ElevatedSurface
import com.voxaegis.app.presentation.theme.TextPrimary
import com.voxaegis.app.presentation.theme.TextSecondary
import com.voxaegis.app.presentation.theme.VoxAegisSpacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioScannerScreen(
    viewModel: AudioScannerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.onFilePicked(context, uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(VoxAegisSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(VoxAegisSpacing.lg)
    ) {
        Text(
            text = "Select an audio recording or voice note from your device storage. File selection and container validation are active; on-device AI authenticity detection will be wired in Phase 2.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )

        if (!state.errorMessage.isNullOrBlank()) {
            ErrorBanner(message = state.errorMessage!!, onDismiss = viewModel::dismissError)
        }

        // File Picker Card
        SecurityCard(highlighted = true) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.FileOpen, contentDescription = null, tint = ElectricBlue)
                Text(
                    text = "Select Audio Recording",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Supported formats (Max 25 MB):",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SupportedAudioFormat.entries.forEach { fmt ->
                    StatusIndicatorChip(label = fmt.label, tone = StatusTone.INFO)
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = { pickerLauncher.launch(arrayOf("audio/*")) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (state.selection == null) "Choose Audio File" else "Replace Audio File")
            }
        }

        val selection = state.selection
        if (selection == null) {
            EmptyStateView(
                icon = Icons.Rounded.AudioFile,
                title = "No audio file selected",
                message = "Choose a WAV, MP3, OGG, or M4A file above to inspect metadata and prepare an analysis job."
            )
        } else {
            SecurityCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Selected File Details",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    StatusIndicatorChip(
                        label = if (selection.isValid) "Validated" else "Invalid",
                        tone = if (selection.isValid) StatusTone.SUCCESS else StatusTone.DANGER
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                MetaRow("File Name", selection.fileName)
                MetaRow("File Size", Formatter.formatShortFileSize(context, selection.sizeBytes))
                MetaRow("Detected Format", selection.format?.label ?: "Unsupported")
                MetaRow("MIME Type", selection.mimeType ?: "Unknown")
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { state.validationProgress },
                    modifier = Modifier.fillMaxWidth(),
                    color = ElectricBlue,
                    trackColor = ElevatedSurface
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = viewModel::clearSelection,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                        Text(" Clear")
                    }
                    Button(
                        onClick = viewModel::initiateScanFoundationCheck,
                        enabled = selection.isValid && state.phaseState != ScannerPhaseState.Preparing,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                        Text(" Prepare Scan")
                    }
                }
            }

            when (state.phaseState) {
                ScannerPhaseState.Idle -> Unit
                ScannerPhaseState.Preparing -> LoadingStateView("Validating audio stream metadata...")
                ScannerPhaseState.ModelIntegrationPendingPhase2 -> {
                    SecurityCard(highlighted = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ready for Phase 2 AI Analysis",
                                style = MaterialTheme.typography.titleMedium,
                                color = ElectricBlue
                            )
                            StatusIndicatorChip(label = "Foundation Active", tone = StatusTone.INFO)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Audio file validation succeeded locally. VoxAegis does not fabricate deepfake probabilities or fake verdicts in Phase 1. Phase 2 connects this pipeline to on-device acoustic anti-spoofing and scam-intent detection.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
    }
}

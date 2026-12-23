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
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.voxaegis.app.presentation.components.StructuredAnalysisReportView
import com.voxaegis.app.presentation.components.VoxAegisConfirmationDialog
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
        viewModel.onFilePicked(uri)
    }

    if (state.showCloudConsentDialog && state.inspection != null) {
        VoxAegisConfirmationDialog(
            title = "Explicit Consent for Cloud Upload",
            message = "You are about to upload \"${state.inspection!!.fileName}\" to your configured Django backend server for secondary AASIST + ASR + scam-intent analysis. VoxAegis never uploads audio silently.",
            confirmLabel = "Consent & Upload",
            onConfirm = viewModel::confirmAndRunBackendSync,
            onDismiss = viewModel::dismissCloudUploadConsent
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(VoxAegisSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(VoxAegisSpacing.lg)
    ) {
        // Offline Model Status Header
        SecurityCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.modelDescriptor?.name ?: "On-Device AASIST Engine",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "16 kHz mono PCM • 4.04s AASIST windows • Offline CPU inference",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                val modelReady = state.modelDescriptor?.isBundledAssetReady == true
                StatusIndicatorChip(
                    label = if (modelReady) "ONNX Ready" else "Asset Missing",
                    tone = if (modelReady) StatusTone.SUCCESS else StatusTone.WARNING
                )
            }
        }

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
                text = "Supported containers (Max 25 MB; bounded to 180 s decoding):",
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
                enabled = state.phaseState !is ScannerPhaseState.Analyzing,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (state.inspection == null) "Choose Audio File" else "Replace Audio File")
            }
        }

        when (val phase = state.phaseState) {
            ScannerPhaseState.Inspecting -> LoadingStateView("Inspecting container headers and metadata...")
            is ScannerPhaseState.Analyzing -> {
                SecurityCard(highlighted = true) {
                    Text(
                        text = phase.stage.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = ElectricBlue
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = ElectricBlue,
                        trackColor = ElevatedSurface
                    )
                }
            }
            else -> Unit
        }

        val inspection = state.inspection
        if (inspection == null) {
            EmptyStateView(
                icon = Icons.Rounded.AudioFile,
                title = "No audio file selected",
                message = "Choose a WAV, MP3, M4A, AAC, FLAC, or OGG file above to inspect metadata and run on-device AASIST detection."
            )
        } else {
            SecurityCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Inspected Audio Metadata",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    StatusIndicatorChip(
                        label = if (inspection.isValid) "Validated" else "Invalid",
                        tone = if (inspection.isValid) StatusTone.SUCCESS else StatusTone.DANGER
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                MetaRow("Filename", inspection.fileName)
                MetaRow("Size", Formatter.formatShortFileSize(context, inspection.sizeBytes))
                MetaRow("Format / Codec", "${inspection.detectedFormat?.label ?: "Unsupported"} • ${inspection.codecName}")
                MetaRow(
                    "Duration",
                    inspection.durationSeconds?.let { "${"%.2f".format(it)} s" } ?: "Not reported"
                )
                MetaRow(
                    "Sample Rate / Channels",
                    "${inspection.sampleRateHz?.let { "$it Hz" } ?: "Auto"} • ${inspection.channels ?: "?"} ch"
                )
                MetaRow(
                    "Bit Depth",
                    inspection.bitDepth?.let { "$it-bit" } ?: "Compressed / Auto"
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.optionalTranscript,
                    onValueChange = viewModel::updateOptionalTranscript,
                    label = { Text("Optional Transcript / Notes (Tamil, English, Tanglish)") },
                    placeholder = { Text("Paste voice-note transcript to include offline scam-phrase spotting...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = viewModel::clearSelection,
                        enabled = state.phaseState !is ScannerPhaseState.Analyzing,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                        Text(" Clear")
                    }
                    Button(
                        onClick = viewModel::startLocalAnalysis,
                        enabled = inspection.isValid && state.phaseState !is ScannerPhaseState.Analyzing,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                        Text(" Analyze On-Device")
                    }
                }
                if (state.backendConfigured && inspection.isValid) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = viewModel::requestCloudUploadConsent,
                        enabled = state.phaseState !is ScannerPhaseState.Analyzing,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null)
                        Text(" Upload to Configured Backend (Consent Required)")
                    }
                }
            }

            val completed = state.phaseState as? ScannerPhaseState.Completed
            if (completed != null) {
                StructuredAnalysisReportView(record = completed.record)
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

package com.voxaegis.app.presentation.history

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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.domain.model.AnalysisRecord
import com.voxaegis.app.presentation.components.EmptyStateView
import com.voxaegis.app.presentation.components.SecurityCard
import com.voxaegis.app.presentation.components.StatusIndicatorChip
import com.voxaegis.app.presentation.components.VoxAegisConfirmationDialog
import com.voxaegis.app.presentation.components.toStatusTone
import com.voxaegis.app.presentation.theme.SecurityRed
import com.voxaegis.app.presentation.theme.TextPrimary
import com.voxaegis.app.presentation.theme.TextSecondary
import com.voxaegis.app.presentation.theme.VoxAegisSpacing
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecurityHistoryScreen(
    onOpenScanner: () -> Unit,
    onOpenDetail: (String) -> Unit,
    viewModel: SecurityHistoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var deleteTarget by remember { mutableStateOf<AnalysisRecord?>(null) }

    deleteTarget?.let { target ->
        VoxAegisConfirmationDialog(
            title = "Delete Scan Record",
            message = "Remove \"${target.fileName}\" from your local VoxAegis history?",
            confirmLabel = "Delete",
            onConfirm = {
                viewModel.deleteRecord(target.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(VoxAegisSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(VoxAegisSpacing.md)
    ) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = viewModel::setSearchQuery,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            placeholder = { Text("Search recordings by filename or format...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = state.selectedFilter == null,
                onClick = { viewModel.setFilter(null) },
                label = { Text("All") }
            )
            listOf(RiskLevel.HIGH_RISK, RiskLevel.INCONCLUSIVE, RiskLevel.LOW_RISK).forEach { risk ->
                FilterChip(
                    selected = state.selectedFilter == risk,
                    onClick = { viewModel.setFilter(risk) },
                    label = { Text(risk.displayName) }
                )
            }
        }

        if (state.records.isEmpty()) {
            EmptyStateView(
                icon = Icons.Rounded.History,
                title = "No analysis history",
                message = "VoxAegis stores real user scans locally without fabricated sample logs. Open Audio Scanner to inspect an audio file.",
                actionLabel = "Go to Audio Scanner",
                onActionClick = onOpenScanner
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.records.forEach { rec ->
                    SecurityCard(onClick = { onOpenDetail(rec.id) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.fileName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "${rec.audioFormat.uppercase()} • ${
                                        DateFormat.getDateTimeInstance(
                                            DateFormat.SHORT,
                                            DateFormat.SHORT
                                        ).format(Date(rec.analyzedAtEpochMs))
                                    }",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusIndicatorChip(
                                    label = rec.riskLevel.displayName,
                                    tone = rec.riskLevel.toStatusTone()
                                )
                                IconButton(onClick = { deleteTarget = rec }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete ${rec.fileName}",
                                        tint = SecurityRed
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AnalysisDetailScreen(
    recordId: String,
    onBack: () -> Unit,
    viewModel: SecurityHistoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(recordId) {
        viewModel.loadRecordDetail(recordId)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(VoxAegisSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(VoxAegisSpacing.lg)
    ) {
        val record = state.selectedDetail
        if (record == null) {
            EmptyStateView(
                icon = Icons.Rounded.History,
                title = "Record Not Found",
                message = "This local analysis entry may have been cleared.",
                actionLabel = "Back to History",
                onActionClick = onBack
            )
        } else {
            SecurityCard(highlighted = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = record.fileName,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    StatusIndicatorChip(
                        label = record.riskLevel.displayName,
                        tone = record.riskLevel.toStatusTone()
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = record.summary,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary
                )
            }

            SecurityCard {
                Text("Recording Metadata", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                DetailRow("Format", record.audioFormat)
                DetailRow("Size", "${record.fileSizeBytes} bytes")
                DetailRow(
                    "Duration",
                    record.durationSeconds?.let { "${String.format("%.1f", it)} s" } ?: "Not measured"
                )
                DetailRow("Notes", record.statusNote)
            }

            OutlinedButton(
                onClick = {
                    viewModel.deleteRecord(record.id)
                    onBack()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Delete This Record", color = SecurityRed)
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
    }
}

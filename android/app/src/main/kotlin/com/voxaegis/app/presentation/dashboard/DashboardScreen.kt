package com.voxaegis.app.presentation.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voxaegis.app.presentation.components.EmptyStateView
import com.voxaegis.app.presentation.components.LoadingStateView
import com.voxaegis.app.presentation.components.ProtectionStatusBanner
import com.voxaegis.app.presentation.components.QuickShortcutCard
import com.voxaegis.app.presentation.components.SecurityCard
import com.voxaegis.app.presentation.components.StatusIndicatorChip
import com.voxaegis.app.presentation.components.toStatusTone
import com.voxaegis.app.presentation.theme.ElectricBlue
import com.voxaegis.app.presentation.theme.SecurityGreen
import com.voxaegis.app.presentation.theme.TextPrimary
import com.voxaegis.app.presentation.theme.TextSecondary
import com.voxaegis.app.presentation.theme.VioletAccent
import com.voxaegis.app.presentation.theme.VoxAegisSpacing
import java.text.DateFormat
import java.util.Date

@Composable
fun DashboardScreen(
    onOpenScanner: () -> Unit,
    onOpenLiveProtection: () -> Unit,
    onOpenFamilySafety: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenRecordDetail: (String) -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val overview by viewModel.uiState.collectAsStateWithLifecycle()

    if (overview == null) {
        LoadingStateView("Loading VoxAegis dashboard...")
        return
    }
    val data = overview!!

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(VoxAegisSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(VoxAegisSpacing.lg)
    ) {
        // Welcome Header
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Welcome, ${data.profile?.displayName ?: "Protected User"}",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
            Text(
                text = "AI voice security, caller awareness, and family verification tools stored privately on your device.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        // Real Protection Status
        ProtectionStatusBanner(
            status = data.protectionStatus,
            subtitle = "Local Room vault & Keystore protection active. On-device AI voice inference will activate in Phase 2."
        )

        // Shortcuts Grid
        Text(
            text = "Protection Modules",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
        )

        QuickShortcutCard(
            title = "Scan Audio File",
            subtitle = "Select a WAV, MP3, OGG, or M4A recording for inspection preparation.",
            icon = Icons.Rounded.AudioFile,
            accent = ElectricBlue,
            onClick = onOpenScanner
        )

        QuickShortcutCard(
            title = "Live Protection",
            subtitle = "Review caller screening role, device limits, and explicit permission controls.",
            icon = Icons.Rounded.PhoneInTalk,
            accent = VioletAccent,
            onClick = onOpenLiveProtection
        )

        QuickShortcutCard(
            title = "Family Safety",
            subtitle = "${data.trustedContactsCount} trusted contact(s) saved • Safe-word & guardian controls.",
            icon = Icons.Rounded.FamilyRestroom,
            accent = SecurityGreen,
            onClick = onOpenFamilySafety
        )

        // Security Overview (Honest counts only — zero fabricated risk scores)
        SecurityCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.material3.Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = SecurityGreen
                )
                Text(
                    text = "Security & Privacy Overview",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            OverviewMetricRow(
                label = "Recorded Audio Scans",
                value = data.totalScansCount.toString()
            )
            OverviewMetricRow(
                label = "Trusted Contacts Configured",
                value = data.trustedContactsCount.toString()
            )
            OverviewMetricRow(
                label = "Audio Processing Mode",
                value = if (data.settings.localProcessingOnly) "Local Only" else "Consented Hybrid"
            )
            OverviewMetricRow(
                label = "Hidden Background Recording",
                value = "Disabled"
            )
        }

        // Recent Activity
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Recent Activity",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            TextButton(onClick = onOpenHistory) {
                Text("View History", color = ElectricBlue)
            }
        }

        if (data.recentRecords.isEmpty()) {
            EmptyStateView(
                icon = Icons.Rounded.History,
                title = "No voice scans recorded yet",
                message = "VoxAegis never creates sample or synthetic scan history. Select an audio file in Audio Scanner when ready.",
                actionLabel = "Open Audio Scanner",
                onActionClick = onOpenScanner
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                data.recentRecords.forEach { record ->
                    SecurityCard(onClick = { onOpenRecordDetail(record.id) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = record.fileName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = DateFormat.getDateTimeInstance(
                                        DateFormat.SHORT,
                                        DateFormat.SHORT
                                    ).format(Date(record.analyzedAtEpochMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            StatusIndicatorChip(
                                label = record.riskLevel.displayName,
                                tone = record.riskLevel.toStatusTone()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewMetricRow(label: String, value: String) {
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

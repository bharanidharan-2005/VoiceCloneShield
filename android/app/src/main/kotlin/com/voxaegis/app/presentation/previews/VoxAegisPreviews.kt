package com.voxaegis.app.presentation.previews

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.voxaegis.app.core.model.ProtectionStatus
import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.core.model.SupportedAudioFormat
import com.voxaegis.app.domain.model.AnalysisRecord
import com.voxaegis.app.navigation.VoxAegisBottomTabs
import com.voxaegis.app.navigation.VoxAegisDestination
import com.voxaegis.app.presentation.components.EmptyStateView
import com.voxaegis.app.presentation.components.ProtectionStatusBanner
import com.voxaegis.app.presentation.components.QuickShortcutCard
import com.voxaegis.app.presentation.components.SecurityCard
import com.voxaegis.app.presentation.components.StatusIndicatorChip
import com.voxaegis.app.presentation.components.StatusTone
import com.voxaegis.app.presentation.components.StructuredAnalysisReportView
import com.voxaegis.app.presentation.components.VoxAegisBottomBar
import com.voxaegis.app.presentation.components.VoxAegisLogo
import com.voxaegis.app.presentation.components.VoxAegisTopBar
import com.voxaegis.app.presentation.theme.ElectricBlue
import com.voxaegis.app.presentation.theme.NavyBackground
import com.voxaegis.app.presentation.theme.SecurityAmber
import com.voxaegis.app.presentation.theme.SecurityGreen
import com.voxaegis.app.presentation.theme.TextPrimary
import com.voxaegis.app.presentation.theme.TextSecondary
import com.voxaegis.app.presentation.theme.VioletAccent
import com.voxaegis.app.presentation.theme.VoxAegisSpacing
import com.voxaegis.app.presentation.theme.VoxAegisTheme

@Preview(showBackground = true, backgroundColor = 0xFF070B14)
@Composable
fun VoxAegisLogoPreview() {
    VoxAegisTheme {
        VoxAegisLogo()
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF070B14, widthDp = 390, heightDp = 844)
@Composable
fun VoxAegisDashboardShellPreview() {
    VoxAegisTheme {
        Scaffold(
            containerColor = NavyBackground,
            topBar = {
                VoxAegisTopBar(
                    title = "VoxAegis",
                    subtitle = "Voice Security & Scam Protection"
                )
            },
            bottomBar = {
                VoxAegisBottomBar(
                    tabs = VoxAegisBottomTabs,
                    currentRoute = VoxAegisDestination.Dashboard.route,
                    onSelectRoute = {}
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(VoxAegisSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(VoxAegisSpacing.md)
            ) {
                ProtectionStatusBanner(
                    status = ProtectionStatus.FOUNDATION_READY,
                    subtitle = "Local Room vault & Keystore protection active."
                )
                QuickShortcutCard(
                    title = "Scan Audio File",
                    subtitle = "Select a WAV, MP3, OGG, or M4A recording.",
                    icon = Icons.Rounded.AudioFile,
                    accent = ElectricBlue,
                    onClick = {}
                )
                QuickShortcutCard(
                    title = "Live Protection",
                    subtitle = "Review caller screening role & permissions.",
                    icon = Icons.Rounded.PhoneInTalk,
                    accent = VioletAccent,
                    onClick = {}
                )
                QuickShortcutCard(
                    title = "Family Safety",
                    subtitle = "Trusted contacts, safe-word & guardian settings.",
                    icon = Icons.Rounded.FamilyRestroom,
                    accent = SecurityGreen,
                    onClick = {}
                )
                EmptyStateView(
                    icon = Icons.Rounded.History,
                    title = "No voice scans recorded yet",
                    message = "VoxAegis never creates sample scan results."
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Preview(showBackground = true, backgroundColor = 0xFF070B14, widthDp = 390, heightDp = 844)
@Composable
fun VoxAegisAudioScannerPreview() {
    VoxAegisTheme {
        Scaffold(
            containerColor = NavyBackground,
            topBar = {
                VoxAegisTopBar(
                    title = "Audio Scanner",
                    subtitle = "Select Recordings & Voice Notes"
                )
            },
            bottomBar = {
                VoxAegisBottomBar(
                    tabs = VoxAegisBottomTabs,
                    currentRoute = VoxAegisDestination.AudioScanner.route,
                    onSelectRoute = {}
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(VoxAegisSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(VoxAegisSpacing.lg)
            ) {
                SecurityCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AASIST (clovaai/aasist ONNX Opset 17)",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "16 kHz mono PCM • 4.04s AASIST windows • Offline CPU inference",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        StatusIndicatorChip(label = "ONNX Ready", tone = StatusTone.SUCCESS)
                    }
                }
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
                    Button(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                        Text("Choose Audio File")
                    }
                }
                EmptyStateView(
                    icon = Icons.Rounded.AudioFile,
                    title = "No audio file selected",
                    message = "Choose a WAV, MP3, M4A, AAC, FLAC, or OGG file above to inspect metadata and run on-device AASIST detection."
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF070B14, widthDp = 390, heightDp = 844)
@Composable
fun VoxAegisLiveProtectionPreview() {
    VoxAegisTheme {
        Scaffold(
            containerColor = NavyBackground,
            topBar = {
                VoxAegisTopBar(
                    title = "Live Protection",
                    subtitle = "Call Screening & Permission Controls"
                )
            },
            bottomBar = {
                VoxAegisBottomBar(
                    tabs = VoxAegisBottomTabs,
                    currentRoute = VoxAegisDestination.LiveProtection.route,
                    onSelectRoute = {}
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(VoxAegisSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(VoxAegisSpacing.lg)
            ) {
                SecurityCard(highlighted = true) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = SecurityAmber)
                        Text(
                            text = "Android Call-Audio Platform Limitation",
                            style = MaterialTheme.typography.titleMedium,
                            color = SecurityAmber
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Ordinary third-party Android applications generally cannot directly capture or monitor cellular call audio due to Android OS security restrictions. VoxAegis never performs hidden background recording.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
                SecurityCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.PhoneInTalk, contentDescription = null, tint = ElectricBlue)
                            Text(
                                text = "Caller Screening Service",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        StatusIndicatorChip(label = "Role Active", tone = StatusTone.SUCCESS)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "CallScreeningService inspects incoming caller metadata against your trusted contacts without accessing call audio.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
                SecurityCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = ElectricBlue)
                            Text(
                                text = "Security Alerts & Haptics",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        StatusIndicatorChip(label = "6 Channels", tone = StatusTone.INFO)
                    }
                }
                SecurityCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = VioletAccent)
                        Text(
                            text = "On-Device Scam Phrase Spotting",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Supports Tamil, English & Tanglish multi-factor scam intent detection offline.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF070B14, widthDp = 390, heightDp = 844)
@Composable
fun VoxAegisFamilySafetyPreview() {
    VoxAegisTheme {
        Scaffold(
            containerColor = NavyBackground,
            topBar = {
                VoxAegisTopBar(
                    title = "Family Safety",
                    subtitle = "Trusted Contacts & Safe-Word"
                )
            },
            bottomBar = {
                VoxAegisBottomBar(
                    tabs = VoxAegisBottomTabs,
                    currentRoute = VoxAegisDestination.FamilySafety.route,
                    onSelectRoute = {}
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(VoxAegisSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(VoxAegisSpacing.lg)
            ) {
                SecurityCard(highlighted = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = VioletAccent)
                            Text(
                                text = "Family Safe-Word Protection",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        StatusIndicatorChip(label = "Not Configured", tone = StatusTone.NEUTRAL)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Safe-word answers are salted PBKDF2-SHA256 hashed locally with Keystore-backed protection and never shown in logs or reports.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
                SecurityCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = SecurityGreen)
                        Text(
                            text = "Senior Safety & Guardian Alerts",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Pair trusted devices with short-lived tokens, verify safe-word with replay protection, and enable Large Text & Hindi/Telugu/Malayalam/Tamil scam checks.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
                EmptyStateView(
                    icon = Icons.Rounded.FamilyRestroom,
                    title = "No trusted contacts added",
                    message = "Add family contacts so VoxAegis can support safe callback verification in later phases."
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF070B14, widthDp = 390, heightDp = 844)
@Composable
fun VoxAegisAnalysisReportPreview() {
    VoxAegisTheme {
        Scaffold(
            containerColor = NavyBackground,
            topBar = {
                VoxAegisTopBar(
                    title = "Analysis Details",
                    subtitle = "Explainable Forensic Summary",
                    showBack = true
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(VoxAegisSpacing.lg)
            ) {
                StructuredAnalysisReportView(
                    record = AnalysisRecord(
                        id = "preview-report-only",
                        fileName = "call_sample.wav",
                        audioFormat = "WAV",
                        fileSizeBytes = 128_000L,
                        durationSeconds = 4.10f,
                        riskLevel = RiskLevel.INCONCLUSIVE,
                        summary = "Preview layout showcasing explainable AASIST logits, audio quality gate, and window timeline.",
                        statusNote = "Degraded signal quality",
                        analyzedAtEpochMs = 1797865000000L,
                        sampleRateHz = 16000,
                        channels = 1,
                        bitDepth = 16,
                        codecName = "PCM (16-bit)",
                        modelId = "aasist-onnx-v1",
                        modelVersion = "aasist-asvspoof2019-la-v1",
                        aggregateLogitMargin = 0.42f,
                        minSegmentLogitMargin = 0.15f,
                        bonafideLogit = 0.21f,
                        spoofLogit = -0.21f,
                        audioQualityLabel = "Reliable",
                        estimatedSnrDb = 19.4f,
                        clippingRatio = 0.0f,
                        silenceRatio = 0.18f,
                        processingMethod = "On-Device ONNX Runtime",
                        inferenceLatencyMs = 420L,
                        explanation = "Uncertain threshold zone [-1.5, +1.5]. Spoof score is not proof of fraud."
                    )
                )
            }
        }
    }
}

package com.voxaegis.app.presentation.liveprotection

import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.core.model.ScamIntentVerdict
import com.voxaegis.app.core.model.ScreeningVerdict
import com.voxaegis.app.core.permissions.AppPermission
import com.voxaegis.app.presentation.components.EmptyStateView
import com.voxaegis.app.presentation.components.ErrorBanner
import com.voxaegis.app.presentation.components.PermissionRationaleDialog
import com.voxaegis.app.presentation.components.SecurityCard
import com.voxaegis.app.presentation.components.StatusIndicatorChip
import com.voxaegis.app.presentation.components.StatusTone
import com.voxaegis.app.presentation.components.toStatusTone
import com.voxaegis.app.presentation.theme.ElectricBlue
import com.voxaegis.app.presentation.theme.SecurityAmber
import com.voxaegis.app.presentation.theme.SecurityGreen
import com.voxaegis.app.presentation.theme.SecurityRed
import com.voxaegis.app.presentation.theme.SubtleBorder
import com.voxaegis.app.presentation.theme.TextPrimary
import com.voxaegis.app.presentation.theme.TextSecondary
import com.voxaegis.app.presentation.theme.VioletAccent
import com.voxaegis.app.presentation.theme.VoxAegisSpacing
import java.text.DateFormat
import java.util.Date

@Composable
fun LiveProtectionScreen(
    viewModel: LiveProtectionViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissions()
    }

    state.pendingRationalePermission?.let { permission ->
        PermissionRationaleDialog(
            permission = permission,
            onConfirmRequest = {
                viewModel.dismissRationale()
                when (permission) {
                    AppPermission.MICROPHONE,
                    AppPermission.NOTIFICATIONS -> {
                        permission.manifestPermission?.let { permLauncher.launch(it) }
                    }
                    AppPermission.CALL_SCREENING -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val roleManager = context.getSystemService(RoleManager::class.java)
                            val intent = if (roleManager?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true) {
                                roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
                            } else {
                                Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                            }
                            roleLauncher.launch(intent)
                        }
                    }
                    else -> Unit
                }
            },
            onDismiss = viewModel::dismissRationale
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(VoxAegisSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(VoxAegisSpacing.lg)
    ) {
        if (!state.feedbackMessage.isNullOrBlank()) {
            ErrorBanner(message = state.feedbackMessage!!, onDismiss = viewModel::dismissFeedback)
        }

        // Explicit Android Call Audio Limitation Notice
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
                text = "Android's CallScreeningService receives incoming caller number metadata ONLY — it does not access cellular call audio or identify AI-generated voices on a live phone call. VoxAegis never hides recording or blocks calls silently.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        // Caller Screening Role & Activation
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
                    Column {
                        Text(
                            text = "Caller Screening Service",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Screens unknown & trusted numbers cleanly",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
                val csGranted = state.callScreeningPermission?.isGranted == true
                StatusIndicatorChip(
                    label = if (csGranted) "Role Active" else "Unassigned",
                    tone = if (csGranted) StatusTone.SUCCESS else StatusTone.WARNING
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "How to enable: Tap below -> Select VoxAegis as Default Caller ID & Spam / Call Screening app (Android Settings -> Apps -> Default apps -> Caller ID & spam).",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Enable Screening Alert Notifications",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = state.settings?.liveCallAlertsEnabled == true,
                    onCheckedChange = viewModel::setLiveAlertsPreference
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = { viewModel.requestRationale(AppPermission.CALL_SCREENING) },
                enabled = state.callScreeningPermission?.isSupportedOnDevice == true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (state.callScreeningPermission?.isSupportedOnDevice == true) {
                        if (state.callScreeningPermission?.isGranted == true) {
                            "VoxAegis Screening Role Assigned"
                        } else {
                            "Set VoxAegis as Call Screening App"
                        }
                    } else {
                        "Call Screening Requires Android 10+"
                    }
                )
            }
        }

        // Security Notification Channels & Vibration Test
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
                    Column {
                        Text(
                            text = "Security Alerts & Haptics",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "${state.registeredChannelCount} notification channels registered",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
                val notifGranted = state.notificationPermission?.isGranted == true
                StatusIndicatorChip(
                    label = if (notifGranted) "Permitted" else "Denied",
                    tone = if (notifGranted) StatusTone.SUCCESS else StatusTone.WARNING
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.notificationPermission?.isGranted != true) {
                    OutlinedButton(
                        onClick = { viewModel.requestRationale(AppPermission.NOTIFICATIONS) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Allow Notifications")
                    }
                }
                Button(
                    onClick = viewModel::sendTestSecurityNotification,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test Alert & Vibration")
                }
            }
        }

        // On-Device Tamil / English / Tanglish Keyword Spotting Engine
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
                text = "Evaluates Tamil, English & Tanglish text locally. Single isolated keywords never mark a call as fraud without multi-factor urgency/coercion context.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = state.transcriptInput,
                onValueChange = viewModel::updateTranscriptInput,
                label = { Text("Enter speech transcript (Tamil / English / Tanglish)") },
                placeholder = { Text("e.g. Udane panam anuppunga, OTP sollunga, yaarukkum solladheenga") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = viewModel::analyzeTranscriptPhrases,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Analyze Scam Context Locally")
            }

            state.keywordResult?.let { kw ->
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = SubtleBorder)
                Spacer(modifier = Modifier.height(8.dp))
                CompatRow("Detected Language", kw.language.languageLabel)
                CompatRow("Classifier Verdict", kw.classification.verdict.label)
                CompatRow("Context Score", "${"%.2f".format(kw.classification.contextScore)}")
                if (kw.classification.flaggedPhrases.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Matched Contextual Phrases:",
                        style = MaterialTheme.typography.labelLarge,
                        color = SecurityAmber
                    )
                    kw.classification.flaggedPhrases.forEach { p ->
                        Text(
                            text = "• [${p.category.label}] \"${p.matchedText}\" (${p.languageTag})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = kw.classification.explanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        // Combined 6-Category Risk Breakdown (when evaluated)
        state.combinedRisk?.let { combined ->
            SecurityCard(highlighted = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "6-Signal Risk Evaluation",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    StatusIndicatorChip(
                        label = combined.overallRisk.displayName,
                        tone = combined.overallRisk.toStatusTone()
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = combined.explanation, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                combined.evidenceCategories.forEach { ev ->
                    CompatRow(ev.label, ev.status)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = combined.limitationsNotice, style = MaterialTheme.typography.labelSmall, color = SecurityAmber)
            }
        }

        // Explicit Opt-In Foreground Speakerphone Mic Check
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
                    Icon(Icons.Rounded.Mic, contentDescription = null, tint = VioletAccent)
                    Column {
                        Text(
                            text = "Explicit Speakerphone Mic Check",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Captures 4.04 s ambient MIC audio ONLY on tap",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
                val micGranted = state.micPermission?.isGranted == true
                StatusIndicatorChip(
                    label = if (state.isMicCheckRunning) "MIC LIVE" else if (micGranted) "Permitted" else "Locked",
                    tone = if (state.isMicCheckRunning) StatusTone.DANGER else if (micGranted) StatusTone.SUCCESS else StatusTone.WARNING
                )
            }
            if (state.isMicCheckRunning) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = SecurityRed)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Recording explicit 4.04s foreground check via MIC...", style = MaterialTheme.typography.labelSmall, color = SecurityRed)
            }
            state.micCheckSummary?.let { summary ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = summary, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = viewModel::runExplicitMicCheckSession,
                enabled = !state.isMicCheckRunning,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (state.micPermission?.isGranted == true) {
                        if (state.isMicCheckRunning) "Listening (4.04 s)..." else "Start Explicit 4s Mic Check"
                    } else {
                        "Enable Microphone Permission First"
                    }
                )
            }
        }

        // Recent Call Screening Events
        Text(
            text = "Recent Screening Events",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
        )
        if (state.recentEvents.isEmpty()) {
            EmptyStateView(
                icon = Icons.Rounded.PhoneInTalk,
                title = "No call screening events yet",
                message = "Once VoxAegis is assigned the Android Call Screening role, incoming number screening events are logged locally here."
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.recentEvents.forEach { ev ->
                    val verdictEnum = ScreeningVerdict.entries.firstOrNull { it.name == ev.screeningVerdict }
                    val tone = when (verdictEnum) {
                        ScreeningVerdict.TRUSTED -> StatusTone.SUCCESS
                        ScreeningVerdict.MANUAL_FLAGGED -> StatusTone.DANGER
                        ScreeningVerdict.UNKNOWN_CALLER,
                        ScreeningVerdict.PRIVATE_OR_HIDDEN -> StatusTone.WARNING
                        else -> StatusTone.NEUTRAL
                    }
                    SecurityCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = ev.phoneNumber, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    text = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ev.screenedAtEpochMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            StatusIndicatorChip(label = verdictEnum?.label ?: ev.screeningVerdict, tone = tone)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(text = ev.explanation, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.toggleFlagEvent(ev) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Flag, contentDescription = null, tint = SecurityAmber)
                                Text(if (ev.isManuallyFlagged) " Unflag" else " Flag Review")
                            }
                            if (verdictEnum != ScreeningVerdict.TRUSTED && ev.normalizedNumber.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { viewModel.trustScreenedNumber(ev) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = SecurityGreen)
                                    Text(" Trust")
                                }
                            }
                            IconButton(onClick = { viewModel.deleteScreeningEvent(ev.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete event", tint = SecurityRed)
                            }
                        }
                    }
                }
            }
        }

        // Device Compatibility
        SecurityCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, tint = ElectricBlue)
                Text(text = "Device Compatibility", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
            Spacer(modifier = Modifier.height(6.dp))
            CompatRow("OS Environment", state.androidVersionLabel)
            CompatRow(
                "Call Screening API",
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "Supported (API 29+)" else "Requires Android 10+"
            )
            CompatRow("Hidden Call Recording", "Never Permitted")
        }
    }
}

@Composable
private fun CompatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.weight(1f))
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
    }
}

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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.voxaegis.app.core.permissions.AppPermission
import com.voxaegis.app.presentation.components.PermissionRationaleDialog
import com.voxaegis.app.presentation.components.SecurityCard
import com.voxaegis.app.presentation.components.StatusIndicatorChip
import com.voxaegis.app.presentation.components.StatusTone
import com.voxaegis.app.presentation.theme.ElectricBlue
import com.voxaegis.app.presentation.theme.SecurityAmber
import com.voxaegis.app.presentation.theme.TextPrimary
import com.voxaegis.app.presentation.theme.TextSecondary
import com.voxaegis.app.presentation.theme.VioletAccent
import com.voxaegis.app.presentation.theme.VoxAegisSpacing

@Composable
fun LiveProtectionScreen(
    viewModel: LiveProtectionViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val micLauncher = rememberLauncherForActivityResult(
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
                    AppPermission.MICROPHONE -> {
                        permission.manifestPermission?.let { micLauncher.launch(it) }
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
                text = "Ordinary third-party Android applications generally cannot directly capture or monitor cellular call audio due to Android OS security restrictions. VoxAegis never performs hidden background recording and clearly discloses live protection boundaries.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        // Caller Screening Preparation
        SecurityCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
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
                            text = "Caller Screening Foundation",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Screen incoming number metadata cleanly on Android 10+",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
                val csGranted = state.callScreeningPermission?.isGranted == true
                StatusIndicatorChip(
                    label = if (csGranted) "Role Active" else "Not Assigned",
                    tone = if (csGranted) StatusTone.SUCCESS else StatusTone.NEUTRAL
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "CallScreeningService inspects incoming caller numbers against your trusted lists without accessing private audio.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = { viewModel.requestRationale(AppPermission.CALL_SCREENING) },
                enabled = state.callScreeningPermission?.isSupportedOnDevice == true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (state.callScreeningPermission?.isSupportedOnDevice == true) {
                        "Review & Configure Call Screening Role"
                    } else {
                        "Call Screening Requires Android 10+"
                    }
                )
            }
        }

        // Experimental Microphone Readiness (Opt-in only)
        SecurityCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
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
                            text = "Experimental Mic Analysis (Opt-In)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Speakerphone microphone option (Phase 3+)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
                val micGranted = state.micPermission?.isGranted == true
                StatusIndicatorChip(
                    label = if (micGranted) "Granted" else "Locked",
                    tone = if (micGranted) StatusTone.SUCCESS else StatusTone.WARNING
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Microphone access is strictly optional and only requested after showing an explanation dialog when you activate an explicit speakerphone check.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { viewModel.requestRationale(AppPermission.MICROPHONE) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (state.micPermission?.isGranted == true) {
                        "Microphone Permission Ready"
                    } else {
                        "Request Microphone Permission"
                    }
                )
            }
        }

        // Live Preference & Device Compatibility
        SecurityCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Prepare Live Protection Alerts",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Stores your alert readiness preference locally (no active background listening in Phase 1).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = state.settings?.liveCallAlertsEnabled == true,
                    onCheckedChange = viewModel::setLiveAlertsPreference
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, tint = ElectricBlue)
                Text(
                    text = "Device Compatibility",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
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
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
    }
}

package com.voxaegis.app.presentation.settings

import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voxaegis.app.core.permissions.AppPermission
import com.voxaegis.app.presentation.components.PermissionRationaleDialog
import com.voxaegis.app.presentation.components.SecurityCard
import com.voxaegis.app.presentation.components.StatusIndicatorChip
import com.voxaegis.app.presentation.components.StatusTone
import com.voxaegis.app.presentation.components.VoxAegisConfirmationDialog
import com.voxaegis.app.presentation.theme.ElectricBlue
import com.voxaegis.app.presentation.theme.SecurityGreen
import com.voxaegis.app.presentation.theme.SecurityRed
import com.voxaegis.app.presentation.theme.TextPrimary
import com.voxaegis.app.presentation.theme.TextSecondary
import com.voxaegis.app.presentation.theme.VoxAegisSpacing

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var displayName by remember(state.profile?.displayName) {
        mutableStateOf(state.profile?.displayName ?: "Protected User")
    }
    var email by remember(state.profile?.email) {
        mutableStateOf(state.profile?.email ?: "")
    }
    var roleLabel by remember(state.profile?.emergencyRoleLabel) {
        mutableStateOf(state.profile?.emergencyRoleLabel ?: "Personal & Family Protection")
    }
    var confirmClearData by remember { mutableStateOf(false) }

    val runtimePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissions()
    }

    state.pendingRationale?.let { perm ->
        PermissionRationaleDialog(
            permission = perm,
            onConfirmRequest = {
                viewModel.dismissRationale()
                when (perm) {
                    AppPermission.CALL_SCREENING -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val roleManager = context.getSystemService(RoleManager::class.java)
                            val intent = if (roleManager?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true) {
                                roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
                            } else {
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                            }
                            roleLauncher.launch(intent)
                        }
                    }
                    else -> {
                        val manifestPerm = perm.manifestPermission
                        if (manifestPerm != null) {
                            runtimePermLauncher.launch(manifestPerm)
                        }
                    }
                }
            },
            onDismiss = viewModel::dismissRationale
        )
    }

    if (confirmClearData) {
        VoxAegisConfirmationDialog(
            title = "Clear All Local Data",
            message = "Delete your stored profile, trusted contacts, safe-word hash, scan history, and preferences from this device? This cannot be undone.",
            confirmLabel = "Clear Data",
            onConfirm = {
                viewModel.clearAllLocalData()
                confirmClearData = false
            },
            onDismiss = { confirmClearData = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(VoxAegisSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(VoxAegisSpacing.lg)
    ) {
        state.feedbackMessage?.let { msg ->
            SecurityCard(highlighted = true) {
                Text(text = msg, style = MaterialTheme.typography.bodyMedium, color = SecurityGreen)
            }
        }

        // Local Profile Placeholder / Editor
        SecurityCard {
            SectionHeader(Icons.Rounded.Person, "Local Profile")
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Account Email (Optional — Local Only)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = roleLabel,
                onValueChange = { roleLabel = it },
                label = { Text("Protection Mode") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = { viewModel.saveProfile(displayName, email, roleLabel) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Local Profile")
            }
        }

        // Notifications & Privacy
        val settings = state.settings
        if (settings != null) {
            SecurityCard {
                SectionHeader(Icons.Rounded.Notifications, "Notification Preferences")
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    title = "Scan Status Notifications",
                    subtitle = "Notify when user-initiated audio analysis finishes.",
                    checked = settings.notificationsEnabled,
                    onCheckedChange = viewModel::updateNotificationPref
                )
            }

            SecurityCard {
                SectionHeader(Icons.Rounded.Lock, "Privacy Controls")
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    title = "Local-Only Processing Default",
                    subtitle = "Keep audio processing on-device; require explicit consent before any cloud sync.",
                    checked = settings.localProcessingOnly,
                    onCheckedChange = { local ->
                        viewModel.updatePrivacyPrefs(localOnly = local, autoCleanup = settings.autoCleanupAudio)
                    }
                )
                ToggleRow(
                    title = "Auto-Cleanup Temporary Audio",
                    subtitle = "Delete temporary copied clips immediately after inspection.",
                    checked = settings.autoCleanupAudio,
                    onCheckedChange = { cleanup ->
                        viewModel.updatePrivacyPrefs(localOnly = settings.localProcessingOnly, autoCleanup = cleanup)
                    }
                )
            }
        }

        // Contextual Permission Management
        SecurityCard {
            SectionHeader(Icons.Rounded.Security, "Permission Management")
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Permissions are never requested at launch. Activate only what you choose to use.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.permissions.forEach { snap ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = snap.permission.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = snap.permission.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        if (snap.isGranted) {
                            StatusIndicatorChip(label = "Granted", tone = StatusTone.SUCCESS)
                        } else if (!snap.isSupportedOnDevice) {
                            StatusIndicatorChip(label = "Unsupported", tone = StatusTone.NEUTRAL)
                        } else {
                            OutlinedButton(
                                onClick = { viewModel.requestPermissionRationale(snap.permission) }
                            ) {
                                Text("Enable")
                            }
                        }
                    }
                }
            }
        }

        // Local Data & Keystore Info + Clear Data
        SecurityCard {
            SectionHeader(Icons.Rounded.CloudSync, "Optional Backend Sync (Explicit Consent)")
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "VoxAegis scans audio offline on-device by default. Optionally link an HTTPS Django server (or http://10.0.2.2:8080 on Android Emulator) for explicit-consent sync.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            var backendUrl by remember(state.backendSync.baseUrl) { mutableStateOf(state.backendSync.baseUrl) }
            var backendUser by remember(state.backendSync.username) { mutableStateOf(state.backendSync.username) }
            var backendEmail by remember { mutableStateOf("") }
            var backendPass by remember { mutableStateOf("") }
            var backendApiKey by remember { mutableStateOf("") }
            var isRegisterMode by remember { mutableStateOf(false) }
            OutlinedTextField(
                value = backendUrl,
                onValueChange = { backendUrl = it },
                label = { Text("Backend URL (https://... or http://10.0.2.2:8080)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = backendUser,
                onValueChange = { backendUser = it },
                label = { Text(if (isRegisterMode) "New Username" else "Account Username or Email") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (isRegisterMode) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = backendEmail,
                    onValueChange = { backendEmail = it },
                    label = { Text("Registration Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = backendPass,
                onValueChange = { backendPass = it },
                label = { Text("Account Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = backendApiKey,
                onValueChange = { backendApiKey = it },
                label = { Text("Optional X-API-Key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (isRegisterMode) {
                            viewModel.registerBackendSession(backendUrl, backendUser, backendEmail, backendPass, backendApiKey)
                        } else {
                            viewModel.connectBackendSession(backendUrl, backendUser, backendPass, backendApiKey)
                        }
                        backendPass = ""
                    },
                    enabled = !state.isConnectingBackend,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        when {
                            state.isConnectingBackend -> "Working..."
                            isRegisterMode -> "Register"
                            else -> "Sign In"
                        }
                    )
                }
                OutlinedButton(
                    onClick = { isRegisterMode = !isRegisterMode },
                    enabled = !state.isConnectingBackend,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isRegisterMode) "Use Sign In" else "New Account")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.checkBackendHealth(backendUrl, backendApiKey) },
                    enabled = !state.isConnectingBackend && backendUrl.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Check Health")
                }
                if (state.backendSync.hasAuthToken) {
                    OutlinedButton(
                        onClick = viewModel::syncTrustedContactsNow,
                        enabled = !state.isConnectingBackend,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Sync Contacts")
                    }
                    OutlinedButton(
                        onClick = viewModel::disconnectBackendSession,
                        enabled = !state.isConnectingBackend,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Sign Out")
                    }
                }
            }
            if (state.backendSync.hasAuthToken) {
                Spacer(modifier = Modifier.height(8.dp))
                StatusIndicatorChip(
                    label = "Connected as ${state.backendSync.username}",
                    tone = StatusTone.SUCCESS
                )
            }
        }

        // Local Data & Keystore Info + Clear Data
        SecurityCard {
            SectionHeader(Icons.Rounded.Storage, "Local Storage & Security")
            Spacer(modifier = Modifier.height(8.dp))
            InfoRow("Database", "Room SQLite (On-Device)")
            InfoRow("Preferences", "Jetpack DataStore")
            InfoRow(
                "Android Keystore AES-256-GCM",
                if (state.keystoreReady) "Active" else "Software Fallback / Unavailable"
            )
            InfoRow("Safe-Word Storage", "Salted PBKDF2-HMAC-SHA256 Hash Only")
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { confirmClearData = true },
                colors = ButtonDefaults.buttonColors(containerColor = SecurityRed),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                Text(" Clear All Local Application Data")
            }
        }

        // About VoxAegis
        SecurityCard {
            SectionHeader(Icons.Rounded.Info, "About VoxAegis")
            Spacer(modifier = Modifier.height(8.dp))
            InfoRow("Application", "VoxAegis")
            InfoRow("Version", state.appVersion)
            InfoRow("Architecture", "Native Kotlin • Jetpack Compose • MVVM Clean Architecture")
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "AI-Powered Voice Cloning Detection and Intelligent Scam Call Protection System for individuals, families, and senior citizens.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun SectionHeader(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = ElectricBlue)
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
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

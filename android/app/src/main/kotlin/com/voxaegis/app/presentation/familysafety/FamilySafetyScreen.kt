package com.voxaegis.app.presentation.familysafety

import android.content.Intent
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
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.voxaegis.app.core.security.SafeWordVerifyOutcome
import com.voxaegis.app.data.ai.FamilyVoiceVerifier
import com.voxaegis.app.data.local.entity.GuardianPreferenceEntity
import com.voxaegis.app.domain.model.TrustedContact
import com.voxaegis.app.presentation.components.EmptyStateView
import com.voxaegis.app.presentation.components.ErrorBanner
import com.voxaegis.app.presentation.components.SecurityCard
import com.voxaegis.app.presentation.components.StatusIndicatorChip
import com.voxaegis.app.presentation.components.StatusTone
import com.voxaegis.app.presentation.components.VoxAegisConfirmationDialog
import com.voxaegis.app.presentation.theme.CharcoalSurface
import com.voxaegis.app.presentation.theme.ElectricBlue
import com.voxaegis.app.presentation.theme.SecurityAmber
import com.voxaegis.app.presentation.theme.SecurityGreen
import com.voxaegis.app.presentation.theme.SecurityRed
import com.voxaegis.app.presentation.theme.SubtleBorder
import com.voxaegis.app.presentation.theme.TextPrimary
import com.voxaegis.app.presentation.theme.TextSecondary
import com.voxaegis.app.presentation.theme.VioletAccent
import com.voxaegis.app.presentation.theme.VoxAegisSpacing
import com.voxaegis.app.presentation.theme.VoxAegisTheme
import java.text.DateFormat
import java.util.Date

private val FAMILY_TABS = listOf("Contacts", "Pairing", "Safe-Word", "Voice", "Guardian")

@Composable
fun FamilySafetyScreen(
    viewModel: FamilySafetyViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }
    var deleteTarget by remember { mutableStateOf<TrustedContact?>(null) }
    var editTarget by remember { mutableStateOf<TrustedContact?>(null) }

    val pref = state.guardianPreference

    // Apply Senior Citizen Large Text & High Contrast accessibility dynamically
    VoxAegisTheme(
        largeText = pref.seniorLargeTextEnabled,
        highContrast = pref.seniorHighContrastEnabled
    ) {
        state.pendingSmsConfirmIntent?.let { smsIntent ->
            AlertDialog(
                onDismissRequest = viewModel::clearPendingSmsIntent,
                containerColor = CharcoalSurface,
                title = { Text("Confirm SMS App Draft", color = TextPrimary) },
                text = {
                    Text(
                        text = "VoxAegis never sends SMS messages silently. Tapping Proceed opens your device SMS app with a pre-filled emergency check-in for your guardian (no audio or conversation transcripts are included).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        viewModel.clearPendingSmsIntent()
                        runCatching { context.startActivity(smsIntent) }
                    }) { Text("Open SMS App") }
                },
                dismissButton = {
                    TextButton(onClick = viewModel::clearPendingSmsIntent) { Text("Cancel") }
                }
            )
        }

        editTarget?.let { target ->
            var editName by remember(target.id) { mutableStateOf(target.name) }
            var editPhone by remember(target.id) { mutableStateOf(target.phoneNumber) }
            var editRelation by remember(target.id) { mutableStateOf(target.relationship) }
            var editPrimary by remember(target.id) { mutableStateOf(target.isPrimary) }
            AlertDialog(
                onDismissRequest = { editTarget = null },
                containerColor = CharcoalSurface,
                title = { Text("Edit Trusted Contact", color = TextPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = editPhone, onValueChange = { editPhone = it }, label = { Text("Phone Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = editRelation, onValueChange = { editRelation = it }, label = { Text("Relationship") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = editPrimary, onCheckedChange = { editPrimary = it })
                            Text("Primary callback contact", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        viewModel.editTrustedContact(target, editName, editPhone, editRelation, editPrimary, target.isGuardian) {
                            editTarget = null
                        }
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { editTarget = null }) { Text("Cancel") } }
            )
        }

        deleteTarget?.let { target ->
            VoxAegisConfirmationDialog(
                title = "Remove Trusted Contact",
                message = "Delete ${target.name} (${target.phoneNumber}) from your trusted contacts list?",
                confirmLabel = "Remove",
                onConfirm = {
                    viewModel.deleteContact(target.id)
                    deleteTarget = null
                },
                onDismiss = { deleteTarget = null }
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = CharcoalSurface,
                contentColor = ElectricBlue,
                edgePadding = 12.dp
            ) {
                FAMILY_TABS.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = {
                            selectedTab = index
                            viewModel.clearMessages()
                        },
                        text = {
                            Text(text = title, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(VoxAegisSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(VoxAegisSpacing.lg)
            ) {
                // Senior-friendly practical guidance banner (regional language aware)
                SeniorGuidanceBanner(pref.preferredLanguageCode)

                state.errorMessage?.let { err ->
                    ErrorBanner(message = err, onDismiss = viewModel::clearMessages)
                }
                state.feedbackMessage?.let { msg ->
                    SecurityCard(highlighted = true) {
                        Text(text = msg, style = MaterialTheme.typography.bodyMedium, color = SecurityGreen)
                    }
                }

                // Compact Family Safety Dashboard Summary
                SecurityCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Family Safety Status", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        StatusIndicatorChip(
                            label = if (state.familyGroup != null) state.familyGroup!!.groupName else "Local Mode",
                            tone = if (state.familyGroup != null) StatusTone.SUCCESS else StatusTone.INFO
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    SummaryRow("Paired Devices", "${state.pairedDevices.count { it.status == "ACTIVE" }} active")
                    SummaryRow("Trusted Contacts", "${state.contacts.size} saved")
                    SummaryRow("Family Safe-Word", if (state.safeWordConfig.isConfigured && state.safeWordConfig.isEnabled) "Active (Hashed)" else "Unconfigured")
                    SummaryRow("Voice Template", if (state.voiceTemplate != null) "Enrolled (Encrypted)" else "Not Enrolled")
                    SummaryRow("Guardian Alerts", if (pref.enabled && pref.explicitConsentGranted) "Consent Active" else "Paused")
                }

                when (selectedTab) {
                    0 -> TrustedContactsTab(
                        contacts = state.contacts,
                        onAddContact = viewModel::addTrustedContact,
                        onSetPrimary = viewModel::setPrimaryContact,
                        onEditClick = { editTarget = it },
                        onDeleteClick = { deleteTarget = it }
                    )
                    1 -> FamilyPairingTab(
                        state = state,
                        onCreateGroup = viewModel::createFamilyGroup,
                        onIssueInvite = viewModel::generateShortLivedInvite,
                        onRespondInvite = viewModel::respondToPairingInvite,
                        onRevokeDevice = viewModel::revokePairedDevice,
                        onRemoveDevice = viewModel::removePairedDevice
                    )
                    2 -> SafeWordTab(
                        state = state,
                        onSaveSafeWord = viewModel::saveSafeWord,
                        onIssueChallenge = viewModel::issueOfflineVerificationChallenge,
                        onVerify = viewModel::verifyCandidateSafeWord,
                        onRemove = viewModel::removeSafeWord
                    )
                    3 -> FamilyVoiceVerificationTab(
                        state = state,
                        onEnroll = viewModel::enrollFamilyVoice,
                        onVerify = viewModel::verifyFamilyVoiceSample,
                        onDelete = viewModel::deleteVoiceTemplate
                    )
                    4 -> GuardianAndSeniorTab(
                        state = state,
                        onUpdatePref = viewModel::updateGuardianPreferences,
                        onTogglePush = viewModel::registerPushSubscription,
                        onSendAlert = viewModel::triggerGuardianAlert,
                        onRetryAlert = viewModel::retryGuardianAlert
                    )
                }
            }
        }
    }
}

@Composable
private fun SeniorGuidanceBanner(langCode: String) {
    val localizedAdvice = when (langCode) {
        "ta" -> "உடனே பணம் அனுப்பாதீர்கள். குடும்பப் பாதுகாப்பு வார்த்தை அல்லது தெரிந்த எண்ணிற்கு மீண்டும் அழைத்து உறுதிப்படுத்தவும்."
        "hi" -> "तुरंत पैसे न भेजें। अपने परिवार के सेफ-वर्ड या अलग कॉल से पहचान की पुष्टि करें।"
        "te" -> "వెంటనే డబ్బు పంపకండి. కుటుంబ సేఫ్-వర్డ్ లేదా వేరే కాల్ ద్వారా నిర్ధారించుకోండి."
        "ml" -> "ഉടൻ പണം അയക്കരുത്. കുടുംബ സേഫ്-വേർഡ് വഴിയോ മറ്റൊരു കോളിലൂടെയോ ഉറപ്പുവരുത്തുക."
        else -> "Do not transfer money yet. Verify urgent requests with your family using your Safe-Word or a separate callback."
    }
    SecurityCard(highlighted = true) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = SecurityAmber)
            Text("Family Verification Rule", style = MaterialTheme.typography.titleMedium, color = SecurityAmber)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = localizedAdvice, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
    }
}

@Composable
private fun TrustedContactsTab(
    contacts: List<TrustedContact>,
    onAddContact: (String, String, String, Boolean, Boolean, () -> Unit) -> Unit,
    onSetPrimary: (Long) -> Unit,
    onEditClick: (TrustedContact) -> Unit,
    onDeleteClick: (TrustedContact) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var relationship by remember { mutableStateOf("Family") }
    var isPrimary by remember { mutableStateOf(false) }

    SecurityCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = ElectricBlue)
            Text("Add Trusted Contact", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Contact Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(value = relationship, onValueChange = { relationship = it }, label = { Text("Relationship (e.g. Parent, Spouse)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
            Checkbox(checked = isPrimary, onCheckedChange = { isPrimary = it })
            Text("Set as primary callback contact", style = MaterialTheme.typography.bodyMedium)
        }
        Button(
            onClick = {
                onAddContact(name, phone, relationship, isPrimary, false) {
                    name = ""
                    phone = ""
                    relationship = "Family"
                    isPrimary = false
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save Trusted Contact") }
    }

    if (contacts.isEmpty()) {
        EmptyStateView(
            icon = Icons.Rounded.FamilyRestroom,
            title = "No trusted contacts yet",
            message = "Add family members or caregivers for callback verification and guardian alerts."
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            contacts.forEach { contact ->
                SecurityCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(text = contact.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                if (contact.isPrimary) StatusIndicatorChip(label = "Primary", tone = StatusTone.SUCCESS)
                            }
                            Text(text = "${contact.relationship} • ${contact.phoneNumber}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        Row {
                            IconButton(onClick = { onEditClick(contact) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit ${contact.name}", tint = ElectricBlue)
                            }
                            if (!contact.isPrimary) {
                                IconButton(onClick = { onSetPrimary(contact.id) }) {
                                    Icon(Icons.Rounded.Star, contentDescription = "Mark ${contact.name} primary", tint = SecurityAmber)
                                }
                            }
                            IconButton(onClick = { onDeleteClick(contact) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${contact.name}", tint = SecurityRed)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FamilyPairingTab(
    state: FamilySafetyUiState,
    onCreateGroup: (String, String) -> Unit,
    onIssueInvite: (String) -> Unit,
    onRespondInvite: (String, String, Boolean) -> Unit,
    onRevokeDevice: (String) -> Unit,
    onRemoveDevice: (String) -> Unit
) {
    var groupName by remember { mutableStateOf("") }
    var ownerName by remember { mutableStateOf("") }
    var inviteeLabel by remember { mutableStateOf("") }
    var tokenInput by remember { mutableStateOf("") }
    var peerDeviceName by remember { mutableStateOf("") }

    SecurityCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.GroupAdd, contentDescription = null, tint = ElectricBlue)
            Text("Family Group & Device Pairing", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Pairing uses CSPRNG 15-minute tokens. Offline tokens establish pre-shared keys manually; remote synchronization requires an authenticated backend session.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        if (state.familyGroup == null) {
            OutlinedTextField(value = groupName, onValueChange = { groupName = it }, label = { Text("Family Group Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = ownerName, onValueChange = { ownerName = it }, label = { Text("Your Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(10.dp))
            Button(onClick = { onCreateGroup(groupName, ownerName) }, modifier = Modifier.fillMaxWidth()) {
                Text("Create Family Group")
            }
        } else {
            OutlinedTextField(value = inviteeLabel, onValueChange = { inviteeLabel = it }, label = { Text("Invite Member Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = { onIssueInvite(inviteeLabel); inviteeLabel = "" }, modifier = Modifier.fillMaxWidth()) {
                Text("Generate 15-Min Invite Token")
            }
            state.activeInvite?.let { inv ->
                Spacer(modifier = Modifier.height(10.dp))
                SecurityCard(highlighted = true) {
                    Text("Pending Invite for ${inv.inviteeLabel}", style = MaterialTheme.typography.labelLarge, color = ElectricBlue)
                    Text("Token (single-use): ${inv.token}", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(value = tokenInput, onValueChange = { tokenInput = it }, label = { Text("Enter Token to Accept/Reject") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(value = peerDeviceName, onValueChange = { peerDeviceName = it }, label = { Text("Companion Device Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onRespondInvite(tokenInput, peerDeviceName, false) }, modifier = Modifier.weight(1f)) { Text("Reject") }
                    Button(onClick = { onRespondInvite(tokenInput, peerDeviceName, true) }, modifier = Modifier.weight(1f)) { Text("Accept & Pair") }
                }
            }
        }
    }

    if (state.pairedDevices.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.pairedDevices.forEach { dev ->
                SecurityCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Devices, contentDescription = null, tint = ElectricBlue)
                                Text(dev.deviceName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            }
                            Text("Fingerprint: ${dev.pairedKeyFingerprint} • ${if (dev.isLocalDevice) "This Device" else "Paired Peer"}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        StatusIndicatorChip(label = dev.status, tone = if (dev.status == "ACTIVE") StatusTone.SUCCESS else StatusTone.DANGER)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (dev.status == "ACTIVE") {
                            OutlinedButton(onClick = { onRevokeDevice(dev.id) }, modifier = Modifier.weight(1f)) { Text("Revoke Pairing") }
                        }
                        OutlinedButton(onClick = { onRemoveDevice(dev.id) }, modifier = Modifier.weight(1f)) { Text("Remove", color = SecurityRed) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SafeWordTab(
    state: FamilySafetyUiState,
    onSaveSafeWord: (String, String, Boolean) -> Unit,
    onIssueChallenge: () -> Unit,
    onVerify: (String) -> Unit,
    onRemove: () -> Unit
) {
    val cfg = state.safeWordConfig
    var question by remember(cfg.verificationQuestion) { mutableStateOf(cfg.verificationQuestion) }
    var answer by remember { mutableStateOf("") }
    var enabled by remember(cfg.isEnabled, cfg.isConfigured) { mutableStateOf(if (cfg.isConfigured) cfg.isEnabled else true) }
    var testCandidate by remember { mutableStateOf("") }

    SecurityCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = ElectricBlue)
                Text("Family Safe-Word", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
            StatusIndicatorChip(
                label = if (cfg.isConfigured && cfg.isEnabled) "Active" else if (cfg.isConfigured) "Paused" else "Unset",
                tone = if (cfg.isConfigured && cfg.isEnabled) StatusTone.SUCCESS else StatusTone.NEUTRAL
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("Hashed with salted PBKDF2; offline challenge uses 5-minute nonce replay protection and never appears in notifications or logs.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(value = question, onValueChange = { question = it }, label = { Text("Verification Prompt Question") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = answer,
            onValueChange = { answer = it },
            label = { Text(if (cfg.isConfigured) "New Safe-Word (optional to keep current)" else "Secret Safe-Word Answer") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Enable safe-word verification", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = enabled, onCheckedChange = { enabled = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { onSaveSafeWord(question, answer, enabled); answer = "" }, modifier = Modifier.weight(1f)) { Text("Save Safe-Word") }
            if (cfg.isConfigured) OutlinedButton(onClick = onRemove) { Text("Remove", color = SecurityRed) }
        }
    }

    if (cfg.isConfigured && cfg.isEnabled) {
        SecurityCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = SecurityGreen)
                Text("Verify Family Safe-Word", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = onIssueChallenge, modifier = Modifier.fillMaxWidth()) {
                Text(if (state.activeChallenge != null) "Challenge Ready (5-min Replay-Protected)" else "Issue Fresh Verification Challenge")
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = testCandidate, onValueChange = { testCandidate = it }, label = { Text("Enter phrase to verify match") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = { onVerify(testCandidate); testCandidate = "" }, modifier = Modifier.fillMaxWidth()) { Text("Verify Match") }
            state.verificationOutcome?.let { out ->
                Spacer(modifier = Modifier.height(8.dp))
                val (msg, col) = when (out) {
                    is SafeWordVerifyOutcome.Verified -> "Verified: Safe-word matched and nonce consumed." to SecurityGreen
                    is SafeWordVerifyOutcome.Failed -> "Failed: ${out.reason}" to SecurityRed
                    is SafeWordVerifyOutcome.Unavailable -> "Unavailable: ${out.reason}" to SecurityAmber
                }
                Text(text = msg, style = MaterialTheme.typography.labelLarge, color = col)
            }
        }
    }
}

@Composable
private fun FamilyVoiceVerificationTab(
    state: FamilySafetyUiState,
    onEnroll: (String, Boolean) -> Unit,
    onVerify: () -> Unit,
    onDelete: () -> Unit
) {
    var memberLabel by remember { mutableStateOf("") }
    var consentChecked by remember { mutableStateOf(false) }

    SecurityCard(highlighted = true) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = VioletAccent)
                Text("Family Voice Verification (Experimental)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
            StatusIndicatorChip(label = if (state.voiceTemplate != null) "Enrolled" else "Unset", tone = if (state.voiceTemplate != null) StatusTone.INFO else StatusTone.NEUTRAL)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = FamilyVoiceVerifier.NON_PROOF_WARNING, style = MaterialTheme.typography.bodyMedium, color = SecurityAmber)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Instructions: Grant Microphone permission, speak a 4-second phrase clearly into the phone mic, and store only the AES-256-GCM Keystore-encrypted acoustic summary on this device (zero uploads).",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(value = memberLabel, onValueChange = { memberLabel = it }, label = { Text("Family Member Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = consentChecked, onCheckedChange = { consentChecked = it })
            Text("Explicitly consent to local Keystore feature enrollment", style = MaterialTheme.typography.bodyMedium)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onEnroll(memberLabel, consentChecked) }, enabled = !state.isVoiceCapturing, modifier = Modifier.weight(1f)) {
                Text(if (state.isVoiceCapturing) "Recording..." else if (state.voiceTemplate == null) "Enroll 4s Voice" else "Re-Enroll")
            }
            if (state.voiceTemplate != null) {
                OutlinedButton(onClick = onDelete) { Text("Delete Template", color = SecurityRed) }
            }
        }
        if (state.voiceTemplate != null) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(onClick = onVerify, enabled = !state.isVoiceCapturing, modifier = Modifier.fillMaxWidth()) {
                Text("Capture & Compare Voice Sample")
            }
        }
        state.voiceSimilarityResult?.let { res ->
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = SubtleBorder)
            Spacer(modifier = Modifier.height(8.dp))
            Text("${res.label}: ${"%.0f".format(res.similarityScore * 100f)}%", style = MaterialTheme.typography.titleMedium, color = ElectricBlue)
            Text(res.explanation, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
    }
}

@Composable
private fun GuardianAndSeniorTab(
    state: FamilySafetyUiState,
    onUpdatePref: (GuardianPreferenceEntity) -> Unit,
    onTogglePush: (Boolean) -> Unit,
    onSendAlert: (String, String, Boolean) -> Unit,
    onRetryAlert: (String) -> Unit
) {
    val pref = state.guardianPreference
    var localPref by remember(pref) { mutableStateOf(pref) }

    // Senior Accessibility Card
    SecurityCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, tint = ElectricBlue)
            Text("Senior Citizen Protection & Accessibility", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Large Text Mode (+22%)", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = localPref.seniorLargeTextEnabled, onCheckedChange = {
                localPref = localPref.copy(seniorLargeTextEnabled = it)
                onUpdatePref(localPref)
            })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("High-Contrast Colors", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = localPref.seniorHighContrastEnabled, onCheckedChange = {
                localPref = localPref.copy(seniorHighContrastEnabled = it)
                onUpdatePref(localPref)
            })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("en" to "EN", "ta" to "தமிழ்", "hi" to "हिंदी", "te" to "తెలుగు", "ml" to "മലയാളം").forEach { (code, label) ->
                OutlinedButton(
                    onClick = {
                        localPref = localPref.copy(preferredLanguageCode = code)
                        onUpdatePref(localPref)
                    },
                    modifier = Modifier.weight(1f)
                ) { Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall) }
            }
        }
    }

    // Guardian Selection & Consent Card
    SecurityCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Shield, contentDescription = null, tint = ElectricBlue)
            Text("Guardian Alert Controls", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Enable Guardian Alerts", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = localPref.enabled, onCheckedChange = { localPref = localPref.copy(enabled = it) })
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = localPref.explicitConsentGranted, onCheckedChange = { localPref = localPref.copy(explicitConsentGranted = it) })
            Text("Explicitly consent to sending redacted safety metadata", style = MaterialTheme.typography.bodyMedium)
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = localPref.smsIntentConsentGranted, onCheckedChange = { localPref = localPref.copy(smsIntentConsentGranted = it) })
            Text("Allow user-confirmed SMS app fallback", style = MaterialTheme.typography.bodyMedium)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Push Subscription", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = localPref.pushAlertsEnabled, onCheckedChange = onTogglePush)
        }
        Spacer(modifier = Modifier.height(6.dp))
        state.contacts.forEach { contact ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = localPref.guardianContactId == contact.id,
                    onCheckedChange = { checked -> localPref = localPref.copy(guardianContactId = if (checked) contact.id else null) }
                )
                Text("${contact.name} (${contact.phoneNumber})", style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = { onUpdatePref(localPref) }, modifier = Modifier.fillMaxWidth()) { Text("Save Guardian Preferences") }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onSendAlert("user_emergency_alert", "Requested family check-in from Senior Safety card.", false) },
                colors = ButtonDefaults.buttonColors(containerColor = SecurityRed),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                Text(" Alert Guardian")
            }
            OutlinedButton(
                onClick = { onSendAlert("user_emergency_alert", "User-initiated SMS guardian check-in requested.", true) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Sms, contentDescription = null)
                Text(" SMS Draft")
            }
        }
    }

    // Guardian Alert History & Retry
    if (state.guardianAlerts.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.guardianAlerts.forEach { al ->
                SecurityCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(al.guardianName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        StatusIndicatorChip(label = al.deliveryStatus, tone = if (al.deliveryStatus.startsWith("sent") || al.deliveryStatus == "user_initiated_sms") StatusTone.SUCCESS else StatusTone.WARNING)
                    }
                    Text("${al.category} • ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(al.createdAtEpochMs))}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text(al.summary, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    if (al.deliveryStatus == "failed") {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(onClick = { onRetryAlert(al.id) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Text(" Retry Alert (${al.retryCount})")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
    }
}

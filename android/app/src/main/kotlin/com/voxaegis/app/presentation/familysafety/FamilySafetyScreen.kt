package com.voxaegis.app.presentation.familysafety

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.voxaegis.app.presentation.theme.TextPrimary
import com.voxaegis.app.presentation.theme.TextSecondary
import com.voxaegis.app.presentation.theme.VioletAccent
import com.voxaegis.app.presentation.theme.VoxAegisSpacing

private val FAMILY_TABS = listOf("Contacts", "Safe-Word", "Verification", "Guardian")

@Composable
fun FamilySafetyScreen(
    viewModel: FamilySafetyViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }
    var deleteTarget by remember { mutableStateOf<TrustedContact?>(null) }
    var editTarget by remember { mutableStateOf<TrustedContact?>(null) }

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
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editPhone,
                        onValueChange = { editPhone = it },
                        label = { Text("Phone Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editRelation,
                        onValueChange = { editRelation = it },
                        label = { Text("Relationship") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = editPrimary, onCheckedChange = { editPrimary = it })
                        Text("Primary callback contact", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.editTrustedContact(
                        existing = target,
                        name = editName,
                        phone = editPhone,
                        relationship = editRelation,
                        isPrimary = editPrimary,
                        isGuardian = target.isGuardian
                    ) { editTarget = null }
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editTarget = null }) {
                    Text("Cancel")
                }
            }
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
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = CharcoalSurface,
            contentColor = ElectricBlue
        ) {
            FAMILY_TABS.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = {
                        selectedTab = index
                        viewModel.clearMessages()
                    },
                    text = {
                        Text(
                            text = title,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelLarge
                        )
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
            state.errorMessage?.let { err ->
                ErrorBanner(message = err, onDismiss = viewModel::clearMessages)
            }
            state.feedbackMessage?.let { msg ->
                SecurityCard(highlighted = true) {
                    Text(text = msg, style = MaterialTheme.typography.bodyMedium, color = SecurityGreen)
                }
            }

            when (selectedTab) {
                0 -> TrustedContactsTab(
                    contacts = state.contacts,
                    onAddContact = viewModel::addTrustedContact,
                    onSetPrimary = viewModel::setPrimaryContact,
                    onEditClick = { editTarget = it },
                    onDeleteClick = { deleteTarget = it }
                )
                1 -> SafeWordTab(
                    state = state,
                    onSaveSafeWord = viewModel::saveSafeWord,
                    onVerify = viewModel::verifyCandidateSafeWord,
                    onRemove = viewModel::removeSafeWord
                )
                2 -> FamilyVoiceVerificationTab()
                3 -> GuardianProtectionTab(
                    contacts = state.contacts,
                    guardianEnabled = state.safeWordConfig.guardianProtectionEnabled,
                    guardianContactId = state.safeWordConfig.guardianContactId,
                    onUpdateGuardian = viewModel::updateGuardianProtection
                )
            }
        }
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
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = ElectricBlue)
            Text("Add Trusted Contact", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Contact Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Phone Number") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = relationship,
            onValueChange = { relationship = it },
            label = { Text("Relationship (e.g. Parent, Spouse)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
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
        ) {
            Text("Save Trusted Contact")
        }
    }

    if (contacts.isEmpty()) {
        EmptyStateView(
            icon = Icons.Rounded.FamilyRestroom,
            title = "No trusted contacts yet",
            message = "Add family members or caregivers for quick callback verification and guardian configuration."
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            contacts.forEach { contact ->
                SecurityCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = contact.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                if (contact.isPrimary) {
                                    StatusIndicatorChip(label = "Primary", tone = StatusTone.SUCCESS)
                                }
                            }
                            Text(
                                text = "${contact.relationship} • ${contact.phoneNumber}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        Row {
                            IconButton(onClick = { onEditClick(contact) }) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = "Edit ${contact.name}",
                                    tint = ElectricBlue
                                )
                            }
                            if (!contact.isPrimary) {
                                IconButton(onClick = { onSetPrimary(contact.id) }) {
                                    Icon(
                                        Icons.Rounded.Star,
                                        contentDescription = "Mark ${contact.name} primary",
                                        tint = SecurityAmber
                                    )
                                }
                            }
                            IconButton(onClick = { onDeleteClick(contact) }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete ${contact.name}",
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

@Composable
private fun SafeWordTab(
    state: FamilySafetyUiState,
    onSaveSafeWord: (String, String, Boolean) -> Unit,
    onVerify: (String) -> Unit,
    onRemove: () -> Unit
) {
    val cfg = state.safeWordConfig
    var question by remember(cfg.verificationQuestion) { mutableStateOf(cfg.verificationQuestion) }
    var answer by remember { mutableStateOf("") }
    var enabled by remember(cfg.isEnabled, cfg.isConfigured) {
        mutableStateOf(if (cfg.isConfigured) cfg.isEnabled else true)
    }
    var testCandidate by remember { mutableStateOf("") }

    SecurityCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = ElectricBlue)
                Text("Family Safe-Word", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
            StatusIndicatorChip(
                label = if (cfg.isConfigured && cfg.isEnabled) "Active" else if (cfg.isConfigured) "Paused" else "Unset",
                tone = if (cfg.isConfigured && cfg.isEnabled) StatusTone.SUCCESS else StatusTone.NEUTRAL
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Stored only as a one-way salted PBKDF2 hash. Never displayed in plain text.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = question,
            onValueChange = { question = it },
            label = { Text("Verification Prompt Question") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = answer,
            onValueChange = { answer = it },
            label = {
                Text(
                    if (cfg.isConfigured) {
                        "New Safe-Word Answer (optional to keep current)"
                    } else {
                        "Secret Safe-Word Answer"
                    }
                )
            },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Enable safe-word verification", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = enabled, onCheckedChange = { enabled = it })
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    onSaveSafeWord(question, answer, enabled)
                    answer = ""
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Save Safe-Word")
            }
            if (cfg.isConfigured) {
                OutlinedButton(onClick = onRemove) {
                    Text("Remove", color = SecurityRed)
                }
            }
        }
    }

    if (cfg.isConfigured && cfg.isEnabled) {
        SecurityCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = SecurityGreen)
                Text("Test Safe-Word Check", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = testCandidate,
                onValueChange = { testCandidate = it },
                label = { Text("Enter phrase to verify match") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { onVerify(testCandidate) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Verify Match")
            }
            state.verificationResult?.let { matched ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (matched) "Safe-word matches stored hash." else "Does not match configured safe-word.",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (matched) SecurityGreen else SecurityRed
                )
            }
        }
    }
}

@Composable
private fun FamilyVoiceVerificationTab() {
    SecurityCard(highlighted = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = VioletAccent)
                Text(
                    text = "Family Voice Verification",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
            StatusIndicatorChip(label = "Phase 7 Roadmap", tone = StatusTone.INFO)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Phase 1 prepares the navigation and privacy-first data layer for family callback & safe-word confirmation. VoxAegis does not capture biometric voiceprints or impersonate voice-identity verification in this foundation release.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
    }
}

@Composable
private fun GuardianProtectionTab(
    contacts: List<TrustedContact>,
    guardianEnabled: Boolean,
    guardianContactId: Long?,
    onUpdateGuardian: (Boolean, Long?) -> Unit
) {
    var selectedContactId by remember(guardianContactId) { mutableStateOf(guardianContactId) }
    var enabled by remember(guardianEnabled) { mutableStateOf(guardianEnabled) }

    LaunchedEffect(contacts, selectedContactId) {
        if (selectedContactId != null && contacts.none { it.id == selectedContactId }) {
            selectedContactId = null
        }
    }

    SecurityCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Shield, contentDescription = null, tint = ElectricBlue)
            Text("Guardian Protection", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Designate a trusted guardian contact for senior-citizen or family support workflows. No automated SMS or call interception is active in Phase 1.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Enable Guardian Preference", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = enabled, onCheckedChange = { enabled = it })
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (contacts.isEmpty()) {
            Text(
                text = "Add a trusted contact first on the Contacts tab to assign a guardian.",
                style = MaterialTheme.typography.bodyMedium,
                color = SecurityAmber
            )
        } else {
            contacts.forEach { contact ->
                val isSelected = selectedContactId == contact.id
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { checked ->
                            selectedContactId = if (checked) contact.id else null
                        }
                    )
                    Column {
                        Text(contact.name, style = MaterialTheme.typography.labelLarge)
                        Text(
                            "${contact.relationship} • ${contact.phoneNumber}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = { onUpdateGuardian(enabled, selectedContactId) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save Guardian Settings")
        }
    }
}

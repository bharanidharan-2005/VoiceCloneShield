package com.voxaegis.app.service

import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallScreeningService
import com.voxaegis.app.core.model.ScreeningVerdict
import com.voxaegis.app.core.notifications.AlertCategory
import com.voxaegis.app.core.notifications.SecurityAlertManager
import com.voxaegis.app.core.permissions.AppPermission
import com.voxaegis.app.core.permissions.PermissionManager
import com.voxaegis.app.core.telecom.PhoneNumberNormalizer
import com.voxaegis.app.data.telecom.CallerClassifier
import com.voxaegis.app.domain.model.CallScreeningEvent
import com.voxaegis.app.domain.repository.AppSettingsRepository
import com.voxaegis.app.domain.repository.CallScreeningRepository
import com.voxaegis.app.domain.repository.TrustedContactRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Android CallScreeningService implementation for incoming call metadata inspection.
 *
 * Important platform boundaries:
 * - Never claims access to cellular call voice audio (not exposed to third-party apps).
 * - Immediately sends an unobtrusive CallResponse so incoming calls are never dropped or blocked automatically.
 * - Cross-checks incoming numbers locally against Room Trusted Contacts, optional single-number
 *   ContactsContract lookup (only if READ_CONTACTS is granted), and manual review flags.
 */
@AndroidEntryPoint
class VoxAegisCallScreeningService : CallScreeningService() {

    @Inject lateinit var trustedContactRepository: TrustedContactRepository
    @Inject lateinit var callScreeningRepository: CallScreeningRepository
    @Inject lateinit var appSettingsRepository: AppSettingsRepository
    @Inject lateinit var permissionManager: PermissionManager
    @Inject lateinit var callerClassifier: CallerClassifier
    @Inject lateinit var alertManager: SecurityAlertManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onScreenCall(callDetails: Call.Details) {
        // Respond immediately to respect Android Telecom screening latency limits
        // and never automatically reject or drop incoming calls.
        val allowResponse = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .build()
        respondToCall(callDetails, allowResponse)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            callDetails.callDirection != Call.Details.DIRECTION_INCOMING
        ) {
            return
        }

        val rawNumber = callDetails.handle?.schemeSpecificPart
        serviceScope.launch {
            processIncomingNumberMetadata(rawNumber)
        }
    }

    internal suspend fun processIncomingNumberMetadata(rawNumber: String?) {
        val trusted = trustedContactRepository.observeContacts().first()
        val hasContactsPerm = permissionManager.isGranted(AppPermission.CONTACTS)
        val inOsContacts = if (hasContactsPerm && !rawNumber.isNullOrBlank()) {
            lookupSingleNumberInContacts(rawNumber)
        } else {
            false
        }
        val normalized = PhoneNumberNormalizer.normalize(rawNumber)
        val isFlagged = if (normalized.isNotEmpty()) {
            callScreeningRepository.isNumberManuallyFlagged(normalized)
        } else {
            false
        }

        val result = callerClassifier.classify(
            rawNumber = rawNumber,
            trustedContacts = trusted,
            isInDeviceContacts = inOsContacts,
            hasContactsPermission = hasContactsPerm,
            isManuallyFlagged = isFlagged
        )

        val displayNumber = rawNumber?.takeIf { it.isNotBlank() } ?: "Private / Hidden Number"
        callScreeningRepository.recordScreeningEvent(
            CallScreeningEvent(
                phoneNumber = displayNumber,
                normalizedNumber = result.normalizedNumber,
                screeningVerdict = result.verdict.name,
                matchedContactName = result.matchedContactName,
                isManuallyFlagged = result.isManuallyFlagged,
                explanation = result.explanation,
                screenedAtEpochMs = System.currentTimeMillis()
            )
        )

        val settings = appSettingsRepository.observeSettings().first()
        if (!settings.liveCallAlertsEnabled || !settings.notificationsEnabled) return

        when (result.verdict) {
            ScreeningVerdict.MANUAL_FLAGGED -> alertManager.dispatchAlert(
                category = AlertCategory.SUSPICIOUS_CALLER,
                title = "Flagged Caller: $displayNumber",
                body = "${result.explanation} Call audio is not accessible; verify identity carefully before acting on requests.",
                notificationsEnabledByUser = true
            )
            ScreeningVerdict.UNKNOWN_CALLER,
            ScreeningVerdict.PRIVATE_OR_HIDDEN -> alertManager.dispatchAlert(
                category = AlertCategory.UNKNOWN_CALLER,
                title = "Unknown Caller: $displayNumber",
                body = result.explanation,
                notificationsEnabledByUser = true
            )
            ScreeningVerdict.TRUSTED,
            ScreeningVerdict.IN_CONTACTS -> Unit
        }
    }

    private fun lookupSingleNumberInContacts(phoneNumber: String): Boolean {
        return runCatching {
            val lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber)
            )
            contentResolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup._ID),
                null,
                null,
                null
            )?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        }.getOrDefault(false)
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}

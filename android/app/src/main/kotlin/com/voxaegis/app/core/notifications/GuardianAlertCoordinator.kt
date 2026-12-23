package com.voxaegis.app.core.notifications

import android.content.Intent
import android.net.Uri
import com.voxaegis.app.core.security.KeystoreCryptoManager
import com.voxaegis.app.data.local.dao.FamilySafetyDao
import com.voxaegis.app.data.local.entity.GuardianAlertEntity
import com.voxaegis.app.data.local.entity.GuardianPreferenceEntity
import com.voxaegis.app.data.remote.BackendSyncClient
import com.voxaegis.app.domain.model.TrustedContact
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class GuardianDispatchOutcome(
    val alert: GuardianAlertEntity,
    val suggestedSmsIntent: Intent? = null,
    val statusMessage: String
)

/**
 * Orchestrates consent-verified Guardian Alerts across Push, Local Notifications, and
 * user-initiated SMS Intents (`ACTION_SENDTO`). Never silently sends SMS messages and never
 * includes sensitive conversation transcripts or call audio in alert summaries.
 */
@Singleton
class GuardianAlertCoordinator @Inject constructor(
    private val familyDao: FamilySafetyDao,
    private val alertManager: SecurityAlertManager,
    private val backendSyncClient: BackendSyncClient,
    private val cryptoManager: KeystoreCryptoManager
) {

    suspend fun registerPushSubscription(
        deviceId: String,
        tokenOrEndpoint: String,
        subscribed: Boolean
    ): Result<String> {
        val current = familyDao.getGuardianPreference() ?: GuardianPreferenceEntity()
        val encryptedToken = if (subscribed && tokenOrEndpoint.isNotBlank()) {
            runCatching { cryptoManager.encrypt(tokenOrEndpoint) }.getOrDefault("")
        } else {
            ""
        }

        val updated = current.copy(
            fcmRegistered = subscribed && tokenOrEndpoint.isNotBlank(),
            fcmTokenEncrypted = encryptedToken,
            pushAlertsEnabled = subscribed,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        familyDao.upsertGuardianPreference(updated)

        if (!subscribed) {
            return Result.success("Push notification subscription disabled locally.")
        }

        val syncRes = backendSyncClient.syncFamilyPushRegistration(deviceId, tokenOrEndpoint, true)
        return syncRes.fold(
            onSuccess = { Result.success("Push subscription encrypted locally and synced to backend.") },
            onFailure = {
                Result.success("Push preference saved locally (offline/unlinked backend: ${it.message}).")
            }
        )
    }

    suspend fun dispatchGuardianAlert(
        category: String,
        guardian: TrustedContact?,
        metadataSummaryOnly: String,
        preferSmsIntent: Boolean,
        notificationsEnabledByUser: Boolean
    ): Result<GuardianDispatchOutcome> {
        val pref = familyDao.getGuardianPreference() ?: GuardianPreferenceEntity()
        if (!pref.enabled || !pref.explicitConsentGranted) {
            return Result.failure(
                SecurityException("Explicit guardian consent must be enabled before dispatching guardian alerts.")
            )
        }
        if (guardian == null) {
            return Result.failure(IllegalStateException("Select a trusted guardian contact first."))
        }

        val sanitizedSummary = metadataSummaryOnly
            .replace("\n", " ")
            .trim()
            .take(260)
            .ifBlank { "VoxAegis family safety check alert (metadata summary only; no transcript or audio shared)." }

        val method = when {
            preferSmsIntent -> "user_confirmed_sms"
            pref.pushAlertsEnabled -> "push_notification"
            else -> "local_notification"
        }

        if (preferSmsIntent && !pref.smsIntentConsentGranted) {
            return Result.failure(
                SecurityException("SMS fallback consent is not granted in Guardian Settings.")
            )
        }

        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        var deliveryStatus = "pending"
        var errorMsg: String? = null
        var smsIntent: Intent? = null

        when (method) {
            "user_confirmed_sms" -> {
                smsIntent = buildUserConfirmedSmsIntent(guardian.phoneNumber, sanitizedSummary)
                deliveryStatus = "user_initiated_sms"
            }
            "push_notification" -> {
                val remoteRes = backendSyncClient.dispatchGuardianAlertToBackend(category, method, sanitizedSummary)
                remoteRes.fold(
                    onSuccess = { status ->
                        deliveryStatus = status
                        errorMsg = if (status == "failed") "Backend reported no active FCM token for remote push." else null
                    },
                    onFailure = { exc ->
                        deliveryStatus = "failed"
                        errorMsg = exc.message ?: "Network/backend push unavailable."
                    }
                )
            }
            else -> {
                val local = alertManager.dispatchAlert(
                    category = AlertCategory.FAMILY_SAFETY,
                    title = "Guardian Alert: ${guardian.name}",
                    body = sanitizedSummary,
                    notificationsEnabledByUser = notificationsEnabledByUser
                )
                deliveryStatus = if (local.posted) "sent_local" else "failed"
                errorMsg = if (local.posted) null else local.reason
            }
        }

        val entity = GuardianAlertEntity(
            id = id,
            category = category,
            guardianName = guardian.name,
            guardianPhone = guardian.phoneNumber,
            deliveryMethod = method,
            deliveryStatus = deliveryStatus,
            retryCount = 0,
            consentVerified = true,
            summary = sanitizedSummary,
            errorMessage = errorMsg,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        familyDao.upsertGuardianAlert(entity)

        val msg = when (deliveryStatus) {
            "user_initiated_sms" -> "Prepared user-confirmed SMS draft for ${guardian.name} (never sent silently)."
            "sent", "sent_local" -> "Guardian alert delivered cleanly ($deliveryStatus)."
            else -> "Alert logged as $deliveryStatus (${errorMsg ?: "retry available"})."
        }
        return Result.success(GuardianDispatchOutcome(entity, smsIntent, msg))
    }

    suspend fun retryFailedAlert(
        alertId: String,
        notificationsEnabledByUser: Boolean
    ): Result<GuardianAlertEntity> {
        val existing = familyDao.getGuardianAlert(alertId)
            ?: return Result.failure(IllegalArgumentException("Alert record not found."))
        val pref = familyDao.getGuardianPreference()
        if (pref == null || !pref.enabled || !pref.explicitConsentGranted) {
            return Result.failure(SecurityException("Guardian consent was revoked."))
        }

        var newStatus = "failed"
        var errMsg: String? = null
        when (existing.deliveryMethod) {
            "push_notification" -> {
                backendSyncClient.dispatchGuardianAlertToBackend(
                    existing.category,
                    existing.deliveryMethod,
                    existing.summary
                ).fold(
                    onSuccess = { st -> newStatus = st },
                    onFailure = { errMsg = it.message }
                )
            }
            else -> {
                val res = alertManager.dispatchAlert(
                    category = AlertCategory.FAMILY_SAFETY,
                    title = "Guardian Alert (Retry): ${existing.guardianName}",
                    body = existing.summary,
                    notificationsEnabledByUser = notificationsEnabledByUser
                )
                newStatus = if (res.posted) "sent_local" else "failed"
                errMsg = if (res.posted) null else res.reason
            }
        }

        val updated = existing.copy(
            retryCount = existing.retryCount + 1,
            deliveryStatus = newStatus,
            errorMessage = errMsg,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        familyDao.upsertGuardianAlert(updated)
        return Result.success(updated)
    }

    fun buildUserConfirmedSmsIntent(phoneNumber: String, redactedSummary: String): Intent {
        val body = "[VoxAegis Family Alert] Please check on me / confirm identity via safe-word or callback. Context: $redactedSummary"
        return Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phoneNumber)}")).apply {
            putExtra("sms_body", body)
        }
    }
}

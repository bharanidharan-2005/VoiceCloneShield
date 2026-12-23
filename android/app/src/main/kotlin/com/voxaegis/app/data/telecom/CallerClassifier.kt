package com.voxaegis.app.data.telecom

import com.voxaegis.app.core.model.ScreeningVerdict
import com.voxaegis.app.core.telecom.PhoneNumberNormalizer
import com.voxaegis.app.domain.model.TrustedContact
import javax.inject.Inject
import javax.inject.Singleton

data class CallerClassificationResult(
    val normalizedNumber: String,
    val verdict: ScreeningVerdict,
    val matchedContactName: String?,
    val isManuallyFlagged: Boolean,
    val explanation: String
)

@Singleton
class CallerClassifier @Inject constructor() {

    fun classify(
        rawNumber: String?,
        trustedContacts: List<TrustedContact>,
        isInDeviceContacts: Boolean,
        hasContactsPermission: Boolean,
        isManuallyFlagged: Boolean
    ): CallerClassificationResult {
        val cleanRaw = rawNumber?.trim().orEmpty()
        val normalized = PhoneNumberNormalizer.normalize(cleanRaw)

        if (cleanRaw.isEmpty() || normalized.isEmpty()) {
            return CallerClassificationResult(
                normalizedNumber = "",
                verdict = ScreeningVerdict.PRIVATE_OR_HIDDEN,
                matchedContactName = null,
                isManuallyFlagged = false,
                explanation = "Incoming caller number is hidden or restricted. Caller screening checks number metadata only; call audio is not accessible."
            )
        }

        val trustedMatch = trustedContacts.firstOrNull {
            PhoneNumberNormalizer.numbersMatch(it.phoneNumber, cleanRaw)
        }
        if (trustedMatch != null) {
            return CallerClassificationResult(
                normalizedNumber = normalized,
                verdict = ScreeningVerdict.TRUSTED,
                matchedContactName = trustedMatch.name,
                isManuallyFlagged = false,
                explanation = "Matches saved trusted contact ${trustedMatch.name} (${trustedMatch.relationship}). No scam alert triggered."
            )
        }

        if (isManuallyFlagged) {
            return CallerClassificationResult(
                normalizedNumber = normalized,
                verdict = ScreeningVerdict.MANUAL_FLAGGED,
                matchedContactName = null,
                isManuallyFlagged = true,
                explanation = "Number was previously flagged by you for manual review. Treat as caution context only, not proof of fraud."
            )
        }

        if (isInDeviceContacts) {
            return CallerClassificationResult(
                normalizedNumber = normalized,
                verdict = ScreeningVerdict.IN_CONTACTS,
                matchedContactName = null,
                isManuallyFlagged = false,
                explanation = "Number exists in your local contacts (metadata lookup only; CallScreeningService has no call audio)."
            )
        }

        val reason = if (hasContactsPermission) {
            "Number is not saved in Trusted Contacts or Device Contacts. Exercise standard caution with unexpected requests."
        } else {
            "Unknown number relative to Trusted Contacts (Device Contacts permission not granted). Caller screening inspects number metadata only."
        }

        return CallerClassificationResult(
            normalizedNumber = normalized,
            verdict = ScreeningVerdict.UNKNOWN_CALLER,
            matchedContactName = null,
            isManuallyFlagged = false,
            explanation = reason
        )
    }
}

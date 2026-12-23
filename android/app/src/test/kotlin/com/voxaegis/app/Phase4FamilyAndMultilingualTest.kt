package com.voxaegis.app

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.voxaegis.app.core.model.IntentCategory
import com.voxaegis.app.core.model.ScamIntentVerdict
import com.voxaegis.app.core.notifications.GuardianAlertCoordinator
import com.voxaegis.app.core.notifications.SecurityAlertManager
import com.voxaegis.app.core.permissions.PermissionManager
import com.voxaegis.app.core.security.KeystoreCryptoManager
import com.voxaegis.app.core.security.OfflineSafeWordProtocol
import com.voxaegis.app.core.security.SafeWordVerifyOutcome
import com.voxaegis.app.core.security.SensitiveValueHasher
import com.voxaegis.app.data.ai.FamilyVoiceVerifier
import com.voxaegis.app.data.datastore.VoxAegisPreferencesDataStore
import com.voxaegis.app.data.local.VoxAegisDatabase
import com.voxaegis.app.data.local.entity.DevicePairingEntity
import com.voxaegis.app.data.local.entity.FamilyGroupEntity
import com.voxaegis.app.data.local.entity.GuardianPreferenceEntity
import com.voxaegis.app.data.remote.BackendSyncClient
import com.voxaegis.app.data.scam.DefaultKeywordSpottingEngine
import com.voxaegis.app.data.scam.DefaultLanguageDetector
import com.voxaegis.app.data.scam.DefaultScamIntentClassifier
import com.voxaegis.app.data.scam.DefaultTranscriptProcessor
import com.voxaegis.app.data.scam.MultilingualPhraseMatcher
import com.voxaegis.app.domain.model.TrustedContact
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import kotlin.math.PI
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
class Phase4FamilyAndMultilingualTest {

    private fun buildKeywordEngine() = DefaultKeywordSpottingEngine(
        languageDetector = DefaultLanguageDetector(),
        transcriptProcessor = DefaultTranscriptProcessor(),
        phraseMatcher = MultilingualPhraseMatcher(),
        classifier = DefaultScamIntentClassifier()
    )

    @Test
    fun multilingualPhraseBank_detectsHindiTeluguMalayalamTamilEnglishAndAvoidsFalsePositives() {
        val engine = buildKeywordEngine()

        // 1. Hindi native script
        val hiScam = engine.analyzeTranscript(
            "डिजिटल अरेस्ट वारंट है, तुरंत पैसे भेजो, ओटीपी बताओ, किसी को मत बताना।"
        )
        assertEquals("hi", hiScam.language.languageCode)
        assertEquals(ScamIntentVerdict.SCAM_INDICATORS_DETECTED, hiScam.classification.verdict)
        assertTrue(hiScam.classification.detectedCategories.size == 3)

        // 2. Hinglish
        val hinglish = engine.analyzeTranscript(
            "Hospital mein hai, abhi paise bhejo aur kisi ko mat batana."
        )
        assertEquals("hi-en", hinglish.language.languageCode)
        assertEquals(ScamIntentVerdict.SCAM_INDICATORS_DETECTED, hinglish.classification.verdict)

        // 3. Telugu native script + Tenglish
        val teScam = engine.analyzeTranscript(
            "యాక్సిడెంట్ అయింది ఆసుపత్రిలో ఉన్నారు, వెంటనే డబ్బు పంపండి, ఎవరికీ చెప్పకండి."
        )
        assertEquals("te", teScam.language.languageCode)
        assertEquals(ScamIntentVerdict.SCAM_INDICATORS_DETECTED, teScam.classification.verdict)

        val tenglish = engine.analyzeTranscript(
            "Dabbu ventane pampandi, OTP cheppandi, evariki cheppakandi."
        )
        assertEquals("te-en", tenglish.language.languageCode)
        assertEquals(ScamIntentVerdict.SCAM_INDICATORS_DETECTED, tenglish.classification.verdict)

        // 4. Malayalam native script + Manglish
        val mlScam = engine.analyzeTranscript(
            "അപകടം ആശുപത്രിയിൽ ആണ്, ഉടനെ പണം അയക്കൂ, ആരോടും പറയരുത്."
        )
        assertEquals("ml", mlScam.language.languageCode)
        assertEquals(ScamIntentVerdict.SCAM_INDICATORS_DETECTED, mlScam.classification.verdict)

        val manglish = engine.analyzeTranscript(
            "Udane panam ayakkoo, OTP parayoo, aarodum parayaruthu."
        )
        assertEquals("ml-en", manglish.language.languageCode)
        assertEquals(ScamIntentVerdict.SCAM_INDICATORS_DETECTED, manglish.classification.verdict)

        // 5. Tamil & Tanglish regression preserved
        val tanglish = engine.analyzeTranscript("Udane panam anuppunga, OTP sollunga, yaarukkum solladheenga.")
        assertEquals("ta-en", tanglish.language.languageCode)
        assertEquals(ScamIntentVerdict.SCAM_INDICATORS_DETECTED, tanglish.classification.verdict)

        // 6. False-positive controls
        val benignHindi = engine.analyzeTranscript("Main ghar pahunch gaya hoon, khana kha kar baat karte hain.")
        assertFalse(benignHindi.classification.verdict == ScamIntentVerdict.SCAM_INDICATORS_DETECTED)

        val benignSingleOtp = engine.analyzeTranscript("OTP")
        assertEquals(ScamIntentVerdict.ISOLATED_KEYWORD_ONLY, benignSingleOtp.classification.verdict)
    }

    @Test
    fun offlineSafeWordProtocol_enforcesChallengeExpiryAndReplayProtection() {
        val hasher = SensitiveValueHasher()
        val protocol = OfflineSafeWordProtocol(hasher)
        val storedHash = hasher.hash("LotusRiver99")
        val secret = protocol.generatePrePairedSecretBase64()

        val unavailable = protocol.verifyWithReplayProtection("lotusriver99", null, null, secret)
        assertTrue(unavailable is SafeWordVerifyOutcome.Unavailable)

        val challenge = protocol.issueVerificationChallenge(secret, storedHash, nowEpochSec = 1000L, ttlSec = 300L)

        // Expired attempt rejected
        val expired = protocol.verifyWithReplayProtection("lotusriver99", storedHash, challenge, secret, nowEpochSec = 1500L)
        assertTrue(expired is SafeWordVerifyOutcome.Failed)

        // Valid attempt within window succeeds ONCE
        val valid = protocol.verifyWithReplayProtection("lotusriver99", storedHash, challenge, secret, nowEpochSec = 1100L)
        assertEquals(SafeWordVerifyOutcome.Verified, valid)

        // Exact replay rejected!
        val replay = protocol.verifyWithReplayProtection("lotusriver99", storedHash, challenge, secret, nowEpochSec = 1101L)
        assertTrue(replay is SafeWordVerifyOutcome.Failed)
        assertTrue((replay as SafeWordVerifyOutcome.Failed).reason.contains("Replay", ignoreCase = true))
    }

    @Test
    fun familyVoiceVerifier_requiresConsentExtractsSpectralProfileAndWarnsNonProof() {
        val verifier = FamilyVoiceVerifier(KeystoreCryptoManager())
        val samples = FloatArray(16_000 * 2) { i -> (0.3 * sin(2.0 * PI * 280.0 * i / 16_000.0)).toFloat() }

        val blocked = verifier.extractEncryptedTemplate(samples, consentGranted = false)
        assertTrue(blocked.isFailure)
        assertTrue(blocked.exceptionOrNull() is SecurityException)

        val profile = verifier.computeSpectralEnergyProfile(samples)
        assertEquals(FamilyVoiceVerifier.FEATURE_BINS, profile.size)
        assertTrue(FamilyVoiceVerifier.NON_PROOF_WARNING.contains("NOT proof of identity"))
    }

    @Test
    fun guardianCoordinator_enforcesConsentSupportsRetryAndSmsFallback() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, VoxAegisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val pm = PermissionManager(app)
        val alertManager = SecurityAlertManager(app, pm)
        val dataStore = VoxAegisPreferencesDataStore(app, KeystoreCryptoManager())
        val syncClient = BackendSyncClient(app, dataStore)
        val coordinator = GuardianAlertCoordinator(db.familySafetyDao(), alertManager, syncClient, KeystoreCryptoManager())

        val guardian = TrustedContact(1L, "Deepa", "+919876543210", "Daughter", isPrimary = true, isGuardian = true, createdAtEpochMs = 1L)

        // Without explicit consent -> blocked cleanly with SecurityException
        val denied = coordinator.dispatchGuardianAlert("user_emergency_alert", guardian, "Emergency test", preferSmsIntent = false, notificationsEnabledByUser = true)
        assertTrue(denied.isFailure)
        assertTrue(denied.exceptionOrNull() is SecurityException)

        // Enable consent + SMS intent
        db.familySafetyDao().upsertGuardianPreference(
            GuardianPreferenceEntity(
                id = 1L,
                enabled = true,
                guardianContactId = 1L,
                explicitConsentGranted = true,
                pushAlertsEnabled = false,
                smsIntentConsentGranted = true
            )
        )
        val smsOut = coordinator.dispatchGuardianAlert("user_emergency_alert", guardian, "Scam alert triggered", preferSmsIntent = true, notificationsEnabledByUser = true)
        assertTrue(smsOut.isSuccess)
        val intent = smsOut.getOrNull()?.suggestedSmsIntent
        assertNotNull(intent)
        assertEquals(Intent.ACTION_SENDTO, intent?.action)
        assertTrue(intent?.dataString?.startsWith("smsto:") == true)

        // Local notification when POST_NOTIFICATIONS denied -> saved as failed, then retry succeeds after permission granted
        val failLocal = coordinator.dispatchGuardianAlert("high_risk_scam_language", guardian, "Scam phrases spotted", preferSmsIntent = false, notificationsEnabledByUser = true)
        assertEquals("failed", failLocal.getOrNull()?.alert?.deliveryStatus)

        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val retried = coordinator.retryFailedAlert(failLocal.getOrNull()!!.alert.id, notificationsEnabledByUser = true)
        assertEquals("sent_local", retried.getOrNull()?.deliveryStatus)
        assertEquals(1, retried.getOrNull()?.retryCount)

        db.close()
    }

    @Test
    fun roomMigration3To4_createsFamilyTablesAndSupportsPairingRevocation() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v3_v4.db"
        context.deleteDatabase(dbName)

        // Create authentic v3 database
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `user_profile` (`id` INTEGER NOT NULL, `displayName` TEXT NOT NULL, `email` TEXT NOT NULL, `emergencyRoleLabel` TEXT NOT NULL, `encryptedVaultMarker` TEXT NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `trusted_contacts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `phoneNumber` TEXT NOT NULL, `relationship` TEXT NOT NULL, `isPrimary` INTEGER NOT NULL, `isGuardian` INTEGER NOT NULL, `createdAtEpochMs` INTEGER NOT NULL)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `app_settings` (`id` INTEGER NOT NULL, `onboardingCompleted` INTEGER NOT NULL, `notificationsEnabled` INTEGER NOT NULL, `localProcessingOnly` INTEGER NOT NULL, `autoCleanupAudio` INTEGER NOT NULL, `liveCallAlertsEnabled` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `analysis_records` (`id` TEXT NOT NULL, `fileName` TEXT NOT NULL, `audioFormat` TEXT NOT NULL, `fileSizeBytes` INTEGER NOT NULL, `durationSeconds` REAL, `riskLevel` TEXT NOT NULL, `summary` TEXT NOT NULL, `statusNote` TEXT NOT NULL, `analyzedAtEpochMs` INTEGER NOT NULL, `sampleRateHz` INTEGER, `channels` INTEGER, `bitDepth` INTEGER, `codecName` TEXT NOT NULL, `modelId` TEXT NOT NULL, `modelVersion` TEXT NOT NULL, `aggregateLogitMargin` REAL, `minSegmentLogitMargin` REAL, `bonafideLogit` REAL, `spoofLogit` REAL, `audioQualityLabel` TEXT NOT NULL, `estimatedSnrDb` REAL, `clippingRatio` REAL, `silenceRatio` REAL, `processingMethod` TEXT NOT NULL, `analysisStatus` TEXT NOT NULL, `inferenceLatencyMs` INTEGER, `explanation` TEXT NOT NULL, `segmentSummaryJson` TEXT NOT NULL, `errorDetails` TEXT, `detectedLanguage` TEXT NOT NULL, `scamIntentVerdict` TEXT NOT NULL, `scamExplanation` TEXT NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `call_screening_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `phoneNumber` TEXT NOT NULL, `normalizedNumber` TEXT NOT NULL, `screeningVerdict` TEXT NOT NULL, `matchedContactName` TEXT, `isManuallyFlagged` INTEGER NOT NULL, `explanation` TEXT NOT NULL, `screenedAtEpochMs` INTEGER NOT NULL)")
                }
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        FrameworkSQLiteOpenHelperFactory().create(config).use { it.writableDatabase.close() }

        val roomDb = Room.databaseBuilder(context, VoxAegisDatabase::class.java, dbName)
            .addMigrations(
                VoxAegisDatabase.MIGRATION_1_2,
                VoxAegisDatabase.MIGRATION_2_3,
                VoxAegisDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        roomDb.familySafetyDao().upsertGroup(FamilyGroupEntity("g1", "Rao Family", "Arjun", "Owner", 10L, 10L))
        roomDb.familySafetyDao().upsertPairing(DevicePairingEntity("p1", "g1", "dev1", "Pixel 8", "ACTIVE", false, "fp123", 10L))
        roomDb.familySafetyDao().revokePairing("p1", 20L)

        val pairings = roomDb.familySafetyDao().observePairings().first()
        assertEquals(1, pairings.size)
        assertEquals("REVOKED", pairings.first().status)
        roomDb.close()
        context.deleteDatabase(dbName)
    }
}

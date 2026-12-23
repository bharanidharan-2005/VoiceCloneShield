package com.voxaegis.app

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.telecom.CallScreeningService
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.voxaegis.app.core.model.IntentCategory
import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.core.model.ScamIntentVerdict
import com.voxaegis.app.core.model.ScreeningVerdict
import com.voxaegis.app.core.notifications.AlertCategory
import com.voxaegis.app.core.notifications.SecurityAlertManager
import com.voxaegis.app.core.permissions.PermissionManager
import com.voxaegis.app.core.telecom.PhoneNumberNormalizer
import com.voxaegis.app.data.local.VoxAegisDatabase
import com.voxaegis.app.data.local.entity.TrustedContactEntity
import com.voxaegis.app.data.scam.DefaultKeywordRiskEvaluator
import com.voxaegis.app.data.scam.DefaultKeywordSpottingEngine
import com.voxaegis.app.data.scam.DefaultLanguageDetector
import com.voxaegis.app.data.scam.DefaultScamIntentClassifier
import com.voxaegis.app.data.scam.DefaultTranscriptProcessor
import com.voxaegis.app.data.scam.MultilingualPhraseMatcher
import com.voxaegis.app.data.telecom.CallerClassifier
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

@RunWith(RobolectricTestRunner::class)
class Phase3CallScreeningAndKeywordTest {

    private fun buildKeywordEngine() = DefaultKeywordSpottingEngine(
        languageDetector = DefaultLanguageDetector(),
        transcriptProcessor = DefaultTranscriptProcessor(),
        phraseMatcher = MultilingualPhraseMatcher(),
        classifier = DefaultScamIntentClassifier()
    )

    @Test
    fun callerClassifier_handlesTrustedContactFlaggedAndUnknownMetadataCorrectly() {
        val classifier = CallerClassifier()
        val trusted = listOf(
            TrustedContact(
                id = 1L,
                name = "Amma",
                phoneNumber = "+919876543210",
                relationship = "Mother",
                isPrimary = true,
                isGuardian = false,
                createdAtEpochMs = 1L
            )
        )

        val trustedMatch = classifier.classify("098765-43210", trusted, isInDeviceContacts = false, hasContactsPermission = false, isManuallyFlagged = false)
        assertEquals(ScreeningVerdict.TRUSTED, trustedMatch.verdict)
        assertEquals("Amma", trustedMatch.matchedContactName)

        val flagged = classifier.classify("+919000000001", trusted, isInDeviceContacts = false, hasContactsPermission = true, isManuallyFlagged = true)
        assertEquals(ScreeningVerdict.MANUAL_FLAGGED, flagged.verdict)

        val unknown = classifier.classify("+919000000002", trusted, isInDeviceContacts = false, hasContactsPermission = false, isManuallyFlagged = false)
        assertEquals(ScreeningVerdict.UNKNOWN_CALLER, unknown.verdict)
        assertTrue(unknown.explanation.contains("metadata only", ignoreCase = true))

        val hidden = classifier.classify("", trusted, isInDeviceContacts = false, hasContactsPermission = false, isManuallyFlagged = false)
        assertEquals(ScreeningVerdict.PRIVATE_OR_HIDDEN, hidden.verdict)
        assertTrue(PhoneNumberNormalizer.numbersMatch("+91 98765-43210", "9876543210"))
    }

    @Test
    fun keywordSpotting_detectsEnglishTamilAndTanglishAndAvoidsFalsePositives() {
        val engine = buildKeywordEngine()

        // 1. Multi-factor English coercion
        val enScam = engine.analyzeTranscript(
            "This is calling from CBI cyber crime. Digital arrest warrant is issued. Transfer money immediately and do not tell anyone."
        )
        assertEquals("en", enScam.language.languageCode)
        assertEquals(ScamIntentVerdict.SCAM_INDICATORS_DETECTED, enScam.classification.verdict)
        assertTrue(IntentCategory.EMERGENCY_IMPERSONATION in enScam.classification.detectedCategories)
        assertTrue(IntentCategory.FINANCIAL_PRESSURE in enScam.classification.detectedCategories)
        assertTrue(IntentCategory.SOCIAL_ENGINEERING in enScam.classification.detectedCategories)

        // 2. Tamil script scam coercion
        val taScam = engine.analyzeTranscript(
            "உடனே பணம் அனுப்புங்க, ஓடிபி சொல்லுங்க, யாருக்கும் சொல்லாதீங்க."
        )
        assertEquals("ta", taScam.language.languageCode)
        assertEquals(ScamIntentVerdict.SCAM_INDICATORS_DETECTED, taScam.classification.verdict)
        assertTrue(taScam.classification.detectedCategories.size >= 2)

        // 3. Tanglish (Tamil-English code-switch) scam coercion
        val tanglishScam = engine.analyzeTranscript(
            "Bank la irundhu pesuren, unga account freeze aagum. Udane panam anuppunga, OTP sollunga, yaarukkum solladheenga."
        )
        assertEquals("ta-en", tanglishScam.language.languageCode)
        assertEquals(ScamIntentVerdict.SCAM_INDICATORS_DETECTED, tanglishScam.classification.verdict)
        assertTrue(tanglishScam.classification.contextScore >= 0.65f)

        // 4. False-positive test A: single isolated keyword
        val singleKeyword = engine.analyzeTranscript("Please verify the OTP later.")
        assertEquals(ScamIntentVerdict.ISOLATED_KEYWORD_ONLY, singleKeyword.classification.verdict)

        // 5. False-positive test B: benign emergency/bank mention
        val benignTraffic = engine.analyzeTranscript(
            "Mom I saw an accident on the highway, traffic is slow so I will transfer the rent tomorrow morning."
        )
        assertFalse(benignTraffic.classification.verdict == ScamIntentVerdict.SCAM_INDICATORS_DETECTED)

        // 6. False-positive test C: normal Tanglish conversation
        val benignTanglish = engine.analyzeTranscript(
            "Naan office la irukken, evening veetukku vandhu pesuren."
        )
        assertEquals("ta-en", benignTanglish.language.languageCode)
        assertEquals(ScamIntentVerdict.NO_SCAM_INTENT, benignTanglish.classification.verdict)
    }

    @Test
    fun riskEvaluator_combinesAllSixCategoriesWithoutOverclaiming() {
        val engine = buildKeywordEngine()
        val evaluator = DefaultKeywordRiskEvaluator()

        val kwScam = engine.analyzeTranscript(
            "Hospital la irukkanga accident aayiduchu, udane panam anuppunga, call cut pannadheenga"
        )
        val high = evaluator.evaluate(
            callerVerdict = ScreeningVerdict.UNKNOWN_CALLER,
            callerExplanation = "Unsaved international prefix",
            spoofResult = null,
            audioQuality = null,
            keywordResult = kwScam
        )
        assertEquals(RiskLevel.HIGH_RISK, high.overallRisk)
        assertEquals(6, high.evidenceCategories.size)

        val isolated = engine.analyzeTranscript("Check bank transfer")
        val inconclusive = evaluator.evaluate(
            callerVerdict = ScreeningVerdict.UNKNOWN_CALLER,
            callerExplanation = "Unknown number",
            spoofResult = null,
            audioQuality = null,
            keywordResult = isolated
        )
        assertEquals(RiskLevel.INCONCLUSIVE, inconclusive.overallRisk)
    }

    @Test
    fun notificationsAndManifest_registerAllSixChannelsAndRespectPermissions() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val pm = PermissionManager(app)
        val alertManager = SecurityAlertManager(app, pm)

        alertManager.ensureChannelsRegistered()
        val channels = alertManager.getRegisteredChannelIds()
        assertEquals(AlertCategory.entries.size, channels.size)

        // Denied permission -> does not throw, returns posted=false
        val deniedResult = alertManager.dispatchAlert(
            category = AlertCategory.UNKNOWN_CALLER,
            title = "Unknown Caller",
            body = "Metadata check",
            notificationsEnabledByUser = true
        )
        assertFalse(deniedResult.posted)

        // Granted permission + disabled user setting -> respects user setting
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val userMuted = alertManager.dispatchAlert(
            category = AlertCategory.SUSPICIOUS_CALLER,
            title = "Flagged Caller",
            body = "Alert muted by toggle",
            notificationsEnabledByUser = false
        )
        assertFalse(userMuted.posted)

        // Manifest declares CallScreeningService action properly
        val resolveInfo = app.packageManager.queryIntentServices(
            Intent(CallScreeningService.SERVICE_INTERFACE),
            0
        )
        assertTrue(resolveInfo.any { it.serviceInfo.name.endsWith("VoxAegisCallScreeningService") })
    }

    @Test
    fun roomMigration2To3_andTrustedContactUpdatePersistCleanly() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v2_v3.db"
        context.deleteDatabase(dbName)

        // Create authentic v2 schema
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `user_profile` (
                            `id` INTEGER NOT NULL, `displayName` TEXT NOT NULL, `email` TEXT NOT NULL,
                            `emergencyRoleLabel` TEXT NOT NULL, `encryptedVaultMarker` TEXT NOT NULL,
                            `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `trusted_contacts` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL,
                            `phoneNumber` TEXT NOT NULL, `relationship` TEXT NOT NULL,
                            `isPrimary` INTEGER NOT NULL, `isGuardian` INTEGER NOT NULL,
                            `createdAtEpochMs` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `app_settings` (
                            `id` INTEGER NOT NULL, `onboardingCompleted` INTEGER NOT NULL,
                            `notificationsEnabled` INTEGER NOT NULL, `localProcessingOnly` INTEGER NOT NULL,
                            `autoCleanupAudio` INTEGER NOT NULL, `liveCallAlertsEnabled` INTEGER NOT NULL,
                            `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `analysis_records` (
                            `id` TEXT NOT NULL, `fileName` TEXT NOT NULL, `audioFormat` TEXT NOT NULL,
                            `fileSizeBytes` INTEGER NOT NULL, `durationSeconds` REAL, `riskLevel` TEXT NOT NULL,
                            `summary` TEXT NOT NULL, `statusNote` TEXT NOT NULL, `analyzedAtEpochMs` INTEGER NOT NULL,
                            `sampleRateHz` INTEGER, `channels` INTEGER, `bitDepth` INTEGER,
                            `codecName` TEXT NOT NULL, `modelId` TEXT NOT NULL, `modelVersion` TEXT NOT NULL,
                            `aggregateLogitMargin` REAL, `minSegmentLogitMargin` REAL, `bonafideLogit` REAL,
                            `spoofLogit` REAL, `audioQualityLabel` TEXT NOT NULL, `estimatedSnrDb` REAL,
                            `clippingRatio` REAL, `silenceRatio` REAL, `processingMethod` TEXT NOT NULL,
                            `analysisStatus` TEXT NOT NULL, `inferenceLatencyMs` INTEGER,
                            `explanation` TEXT NOT NULL, `segmentSummaryJson` TEXT NOT NULL, `errorDetails` TEXT,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO trusted_contacts (id, name, phoneNumber, relationship, isPrimary, isGuardian, createdAtEpochMs)
                        VALUES (1, 'Kavin', '+919876500001', 'Brother', 1, 0, 1700000000000)
                        """.trimIndent()
                    )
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

        val contacts = roomDb.trustedContactDao().observeAll().first()
        assertEquals(1, contacts.size)
        val updated = contacts.first().copy(name = "Kavin Kumar", relationship = "Sibling")
        roomDb.trustedContactDao().update(updated)
        assertEquals("Kavin Kumar", roomDb.trustedContactDao().observeAll().first().first().name)

        // Verify call_screening_events table works cleanly
        roomDb.callScreeningEventDao().insert(
            com.voxaegis.app.data.local.entity.CallScreeningEventEntity(
                phoneNumber = "+919000000099",
                normalizedNumber = "9000000099",
                screeningVerdict = ScreeningVerdict.UNKNOWN_CALLER.name,
                matchedContactName = null,
                isManuallyFlagged = true,
                explanation = "Flagged test",
                screenedAtEpochMs = 1700000001000L
            )
        )
        assertNotNull(roomDb.callScreeningEventDao().findFlaggedByNormalizedNumber("9000000099"))
        roomDb.close()
        context.deleteDatabase(dbName)
    }
}

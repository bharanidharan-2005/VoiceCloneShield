package com.voxaegis.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.core.model.SupportedAudioFormat
import com.voxaegis.app.core.security.KeystoreCryptoManager
import com.voxaegis.app.data.ai.AasistVoiceSpoofDetector
import com.voxaegis.app.data.ai.LocalRiskInterpreter
import com.voxaegis.app.data.audio.AasistAudioPreprocessor
import com.voxaegis.app.data.audio.DefaultAnalysisOrchestrator
import com.voxaegis.app.data.audio.DefaultAudioQualityAnalyzer
import com.voxaegis.app.data.datastore.VoxAegisPreferencesDataStore
import com.voxaegis.app.data.local.VoxAegisDatabase
import com.voxaegis.app.data.remote.BackendSyncClient
import com.voxaegis.app.data.scam.DefaultKeywordRiskEvaluator
import com.voxaegis.app.data.scam.DefaultKeywordSpottingEngine
import com.voxaegis.app.data.scam.DefaultLanguageDetector
import com.voxaegis.app.data.scam.DefaultScamIntentClassifier
import com.voxaegis.app.data.scam.DefaultTranscriptProcessor
import com.voxaegis.app.data.scam.MultilingualPhraseMatcher
import com.voxaegis.app.domain.audio.AudioDecoder
import com.voxaegis.app.domain.audio.AudioInspector
import com.voxaegis.app.domain.audio.ModelInferenceEngine
import com.voxaegis.app.domain.model.AnalysisRecord
import com.voxaegis.app.domain.model.AudioInspectionMetadata
import com.voxaegis.app.domain.model.DecodedPcmAudio
import com.voxaegis.app.domain.model.ModelDescriptor
import com.voxaegis.app.domain.model.TrustedContact
import com.voxaegis.app.domain.repository.AnalysisRecordRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.PI
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
class VoxAegisMigrationAndOrchestratorTest {

    @Test
    fun roomMigration1To2_preservesLegacyAnalysisRecords() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v1_v2.db"
        context.deleteDatabase(dbName)

        // 1. Create authentic v1 schema and insert a v1 row
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `analysis_records` (
                            `id` TEXT NOT NULL,
                            `fileName` TEXT NOT NULL,
                            `audioFormat` TEXT NOT NULL,
                            `fileSizeBytes` INTEGER NOT NULL,
                            `durationSeconds` REAL,
                            `riskLevel` TEXT NOT NULL,
                            `summary` TEXT NOT NULL,
                            `statusNote` TEXT NOT NULL,
                            `analyzedAtEpochMs` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `user_profile` (
                            `id` INTEGER NOT NULL,
                            `displayName` TEXT NOT NULL,
                            `email` TEXT NOT NULL,
                            `emergencyRoleLabel` TEXT NOT NULL,
                            `encryptedVaultMarker` TEXT NOT NULL,
                            `updatedAtEpochMs` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `trusted_contacts` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `name` TEXT NOT NULL,
                            `phoneNumber` TEXT NOT NULL,
                            `relationship` TEXT NOT NULL,
                            `isPrimary` INTEGER NOT NULL,
                            `isGuardian` INTEGER NOT NULL,
                            `createdAtEpochMs` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `app_settings` (
                            `id` INTEGER NOT NULL,
                            `onboardingCompleted` INTEGER NOT NULL,
                            `notificationsEnabled` INTEGER NOT NULL,
                            `localProcessingOnly` INTEGER NOT NULL,
                            `autoCleanupAudio` INTEGER NOT NULL,
                            `liveCallAlertsEnabled` INTEGER NOT NULL,
                            `updatedAtEpochMs` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO analysis_records VALUES (
                            'legacy-1', 'old_voice.wav', 'WAV', 64000, 3.5,
                            'INCONCLUSIVE', 'Legacy Phase 1 entry', 'Validated', 1700000000000
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            helper.writableDatabase.close()
        }

        // 2. Reopen using current Room schema (v4) with MIGRATION_1_2 + MIGRATION_2_3 + MIGRATION_3_4
        val roomDb = Room.databaseBuilder(context, VoxAegisDatabase::class.java, dbName)
            .addMigrations(
                VoxAegisDatabase.MIGRATION_1_2,
                VoxAegisDatabase.MIGRATION_2_3,
                VoxAegisDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        val migrated = roomDb.analysisRecordDao().getById("legacy-1")
        assertNotNull(migrated)
        assertEquals("old_voice.wav", migrated?.fileName)
        assertEquals("Unknown", migrated?.codecName)
        assertEquals("COMPLETED", migrated?.analysisStatus)
        roomDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun orchestrator_persistsResultAndEnforcesCloudConsent() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val inspector = object : AudioInspector {
            override suspend fun inspectUri(uriString: String) = AudioInspectionMetadata(
                uriString = uriString,
                fileName = "voicenote.wav",
                sizeBytes = 131_000L,
                detectedFormat = SupportedAudioFormat.WAV,
                declaredMimeType = "audio/wav",
                codecName = "PCM (16-bit)",
                durationSeconds = 4.1f,
                sampleRateHz = 16_000,
                channels = 1,
                bitDepth = 16,
                isReadable = true,
                isValid = true,
                validationMessage = "Valid"
            )
        }
        val samples = FloatArray(16_000 * 4 + 1_600) { i ->
            val env = if ((i / 8_000) % 2 == 0) 0.4f else 0.02f
            (sin(2.0 * PI * 300.0 * i / 16_000.0) * env).toFloat()
        }
        val decoder = object : AudioDecoder {
            override suspend fun decodeUri(uriString: String, inspection: AudioInspectionMetadata) = DecodedPcmAudio(
                interleavedSamples = samples,
                sampleRateHz = 16_000,
                channels = 1,
                bitDepth = 16,
                codecName = "PCM (16-bit)",
                durationSeconds = 4.1f
            )
        }
        val engine = object : ModelInferenceEngine {
            override val descriptor = ModelDescriptor(
                id = "aasist-onnx-v1",
                name = "AASIST",
                version = "aasist-asvspoof2019-la-v1",
                architecture = "AASIST",
                expectedSampleRate = 16_000,
                expectedWindowSamples = 64_600,
                expectedHopSamples = 16_000,
                isBundledAssetReady = true,
                runtimeName = "ONNX",
                fileSizeBytes = 1_586_664L
            )
            override suspend fun isReady(): Boolean = true
            override suspend fun runWindowInference(windowSamples64600: FloatArray): Pair<Float, Float> {
                return -2.2f to 2.6f // bonafide margin = +4.8
            }
        }
        val store = mutableMapOf<String, AnalysisRecord>()
        val repo = object : AnalysisRecordRepository {
            private val flow = MutableStateFlow<List<AnalysisRecord>>(emptyList())
            override fun observeAllRecords(): Flow<List<AnalysisRecord>> = flow
            override fun observeRecordsByRisk(riskLevel: RiskLevel?): Flow<List<AnalysisRecord>> = flow
            override suspend fun getRecordById(id: String): AnalysisRecord? = store[id]
            override suspend fun saveRecord(record: AnalysisRecord) {
                store[record.id] = record
                flow.value = store.values.toList()
            }
            override suspend fun deleteRecord(id: String) { store.remove(id) }
            override suspend fun clearAll() { store.clear() }
        }

        val dataStore = VoxAegisPreferencesDataStore(context, KeystoreCryptoManager())
        val syncClient = BackendSyncClient(context, dataStore)
        val orchestrator = DefaultAnalysisOrchestrator(
            audioInspector = inspector,
            audioDecoder = decoder,
            audioPreprocessor = AasistAudioPreprocessor(DefaultAudioQualityAnalyzer()),
            voiceSpoofDetector = AasistVoiceSpoofDetector(engine),
            riskInterpreter = LocalRiskInterpreter(),
            keywordSpottingEngine = DefaultKeywordSpottingEngine(
                DefaultLanguageDetector(),
                DefaultTranscriptProcessor(),
                MultilingualPhraseMatcher(),
                DefaultScamIntentClassifier()
            ),
            keywordRiskEvaluator = DefaultKeywordRiskEvaluator(),
            analysisRepository = repo,
            backendSyncClient = syncClient
        )

        val meta = orchestrator.inspectSelectedAudio("content://test/voicenote.wav")
        val localResult = orchestrator.runLocalAnalysis(meta)
        assertTrue(localResult.isSuccess)
        val saved = localResult.getOrNull()!!
        assertEquals(RiskLevel.LOW_RISK, saved.riskLevel)
        assertEquals(1, store.size)
        assertNotNull(repo.getRecordById(saved.id))

        // Verify unconsented backend sync is blocked deterministically
        val unconsented = orchestrator.syncWithBackendWithConsent(meta, userConfirmedConsent = false)
        assertTrue(unconsented.isFailure)
        assertTrue(unconsented.exceptionOrNull() is SecurityException)

        // Verify HTTPS check blocks remote insecure URLs and MockWebServer accepts loopback
        assertTrue(syncClient.validateEndpointUrl("http://remote-server.com").isFailure)
        assertTrue(syncClient.validateEndpointUrl("https://shield.example.com").isSuccess)

        val mockServer = MockWebServer()
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"detail":"Invalid username/email or password."}""")
        )
        mockServer.start()
        try {
            val loginFail = syncClient.loginAndSaveCredentials(
                mockServer.url("/").toString(),
                "user",
                "wrongpass",
                ""
            )
            assertTrue(loginFail.isFailure)
            assertTrue(loginFail.exceptionOrNull()?.message?.contains("401") == true)
        } finally {
            mockServer.shutdown()
        }
    }

    @Test
    fun backendSyncClient_registerRefreshContactsAndLogoutFlow() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val testAesKey = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val testCrypto = object : KeystoreCryptoManager() {
            override fun isKeystoreReady(): Boolean = true
            override fun encrypt(plaintext: String): String {
                if (plaintext.isEmpty()) return ""
                val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, testAesKey)
                val iv = cipher.iv
                val ct = cipher.doFinal(plaintext.toByteArray(java.nio.charset.StandardCharsets.UTF_8))
                val combined = ByteArray(1 + iv.size + ct.size)
                combined[0] = iv.size.toByte()
                System.arraycopy(iv, 0, combined, 1, iv.size)
                System.arraycopy(ct, 0, combined, 1 + iv.size, ct.size)
                return java.util.Base64.getEncoder().encodeToString(combined)
            }
            override fun decrypt(encoded: String): String {
                if (encoded.isEmpty()) return ""
                val combined = java.util.Base64.getDecoder().decode(encoded)
                val ivLen = combined[0].toInt() and 0xFF
                val iv = combined.copyOfRange(1, 1 + ivLen)
                val ct = combined.copyOfRange(1 + ivLen, combined.size)
                val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(javax.crypto.Cipher.DECRYPT_MODE, testAesKey, javax.crypto.spec.GCMParameterSpec(128, iv))
                return String(cipher.doFinal(ct), java.nio.charset.StandardCharsets.UTF_8)
            }
        }
        val dataStore = VoxAegisPreferencesDataStore(context, testCrypto)
        val syncClient = BackendSyncClient(context, dataStore)
        val server = MockWebServer()
        server.start()
        try {
            val baseUrl = server.url("/").toString()

            // 1. Health check
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"status":"ok","database_connected":true}""")
            )
            val health = syncClient.checkServerHealth(baseUrl)
            assertTrue(health.isSuccess)
            assertTrue(health.getOrNull()?.databaseConnected == true)

            // 2. Register with Set-Cookie refresh token
            server.enqueue(
                MockResponse()
                    .setResponseCode(201)
                    .addHeader("Set-Cookie", "voxaegis_refresh=refresh-v1; HttpOnly; Path=/")
                    .setBody("""{"access":"jwt-access-1","user":{"id":10,"username":"anita","email":"anita@example.com"}}""")
            )
            val reg = syncClient.registerAndSaveCredentials(baseUrl, "anita", "anita@example.com", "StrongPass!23", "")
            assertTrue(reg.isSuccess)
            assertEquals("anita", reg.getOrNull())
            val credsAfterReg = dataStore.readBackendCredentialsSnapshot()
            assertEquals("jwt-access-1", credsAfterReg.accessToken)
            assertEquals("voxaegis_refresh=refresh-v1", credsAfterReg.refreshCookie)

            // 3. Token refresh sends Cookie header and stores rotated refresh token
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Set-Cookie", "voxaegis_refresh=refresh-v2; HttpOnly; Path=/")
                    .setBody("""{"access":"jwt-access-2","user":{"id":10,"username":"anita"}}""")
            )
            val refreshed = syncClient.refreshAccessTokenIfNeeded()
            assertTrue(refreshed.isSuccess)
            assertEquals("jwt-access-2", refreshed.getOrNull())
            server.takeRequest() // health
            server.takeRequest() // register
            val refreshReq = server.takeRequest()
            assertEquals("voxaegis_refresh=refresh-v1", refreshReq.getHeader("Cookie"))
            assertEquals("voxaegis_refresh=refresh-v2", dataStore.readBackendCredentialsSnapshot().refreshCookie)

            // 4. Trusted contacts sync pushes only missing local numbers
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"total":1,"items":[{"id":"c1","contact_name":"Amma","phone_number":"+919876543210","relationship":"mother","is_primary":true}]}""")
            )
            server.enqueue(
                MockResponse()
                    .setResponseCode(201)
                    .setBody("""{"id":"c2","contact_name":"Ravi","phone_number":"+919111222333","relationship":"brother","is_primary":false}""")
            )
            val contactsResult = syncClient.syncTrustedContactsWithBackend(
                listOf(
                    TrustedContact(1L, "Amma", "+91 98765 43210", "mother", isPrimary = true, isGuardian = true, createdAtEpochMs = 1L),
                    TrustedContact(2L, "Ravi", "+919111222333", "brother", isPrimary = false, isGuardian = false, createdAtEpochMs = 2L)
                )
            )
            assertTrue(contactsResult.isSuccess)
            assertEquals(1 to 1, contactsResult.getOrNull())
            server.takeRequest() // listContacts
            val postContactReq = server.takeRequest()
            assertEquals("Bearer jwt-access-2", postContactReq.getHeader("Authorization"))

            // 5. Logout blacklists cookie and clears local credentials
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"detail":"Logged out successfully."}"""))
            val logoutRes = syncClient.logoutFromBackend()
            assertTrue(logoutRes.isSuccess)
            val afterLogout = dataStore.readBackendCredentialsSnapshot()
            assertEquals("", afterLogout.accessToken)
            assertEquals("", afterLogout.refreshCookie)
        } finally {
            server.shutdown()
        }
    }
}

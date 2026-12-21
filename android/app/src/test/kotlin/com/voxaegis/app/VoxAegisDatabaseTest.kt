package com.voxaegis.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.data.local.VoxAegisDatabase
import com.voxaegis.app.data.local.entity.AnalysisRecordEntity
import com.voxaegis.app.data.local.entity.AppSettingsEntity
import com.voxaegis.app.data.local.entity.TrustedContactEntity
import com.voxaegis.app.data.local.entity.UserProfileEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VoxAegisDatabaseTest {

    private lateinit var db: VoxAegisDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VoxAegisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun roomDaos_persistAndQueryProfileContactsHistoryAndSettings() = runTest {
        db.userProfileDao().upsert(
            UserProfileEntity(
                displayName = "Priya Nair",
                email = "priya@example.com",
                emergencyRoleLabel = "Family Protection",
                updatedAtEpochMs = 100L
            )
        )
        assertEquals("Priya Nair", db.userProfileDao().getProfile()?.displayName)

        val id1 = db.trustedContactDao().insert(
            TrustedContactEntity(
                name = "Arjun",
                phoneNumber = "+919876543210",
                relationship = "Father",
                isPrimary = true,
                isGuardian = false,
                createdAtEpochMs = 100L
            )
        )
        val id2 = db.trustedContactDao().insert(
            TrustedContactEntity(
                name = "Meera",
                phoneNumber = "+919800011122",
                relationship = "Mother",
                isPrimary = false,
                isGuardian = false,
                createdAtEpochMs = 200L
            )
        )
        db.trustedContactDao().setPrimaryAtomic(id2)
        val contacts = db.trustedContactDao().observeAll().first()
        assertFalse(contacts.first { it.id == id1 }.isPrimary)
        assertTrue(contacts.first { it.id == id2 }.isPrimary)

        db.analysisRecordDao().insert(
            AnalysisRecordEntity(
                id = "rec-1",
                fileName = "sample_call.wav",
                audioFormat = "WAV",
                fileSizeBytes = 1024L,
                durationSeconds = 4.0f,
                riskLevel = RiskLevel.INCONCLUSIVE,
                summary = "Awaiting phase 2 analysis",
                statusNote = "Validated",
                analyzedAtEpochMs = 300L
            )
        )
        val loaded = db.analysisRecordDao().getById("rec-1")
        assertNotNull(loaded)
        assertEquals(RiskLevel.INCONCLUSIVE, loaded?.riskLevel)

        db.appSettingsDao().upsert(
            AppSettingsEntity(
                onboardingCompleted = true,
                notificationsEnabled = true,
                localProcessingOnly = true,
                autoCleanupAudio = true,
                liveCallAlertsEnabled = false,
                updatedAtEpochMs = 400L
            )
        )
        assertTrue(db.appSettingsDao().getSettings()?.onboardingCompleted == true)
    }
}

package com.voxaegis.app

import com.voxaegis.app.core.security.SensitiveValueHasher
import com.voxaegis.app.domain.model.AppSettings
import com.voxaegis.app.domain.model.FamilySafeWordConfig
import com.voxaegis.app.domain.model.TrustedContact
import com.voxaegis.app.domain.repository.AppSettingsRepository
import com.voxaegis.app.domain.repository.TrustedContactRepository
import com.voxaegis.app.domain.usecase.ManageTrustedContactsUseCase
import com.voxaegis.app.domain.usecase.SaveSafeWordUseCase
import com.voxaegis.app.domain.usecase.ValidateAudioFileUseCase
import com.voxaegis.app.domain.usecase.VerifySafeWordUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainUseCasesTest {

    @Test
    fun validateAudioFileUseCase_acceptsValidAudioAndRejectsInvalidInputs() {
        val useCase = ValidateAudioFileUseCase()

        val validWav = useCase("content://test/1", "call_clip.wav", 120_000L, "audio/wav")
        assertTrue(validWav.isValid)
        assertEquals("WAV", validWav.format?.label)

        val validOgg = useCase("content://test/2", "voice_note.ogg", 48_000L, "audio/ogg")
        assertTrue(validOgg.isValid)
        assertEquals("OGG", validOgg.format?.label)

        val emptyFile = useCase("content://test/3", "empty.mp3", 0L, "audio/mpeg")
        assertFalse(emptyFile.isValid)
        assertTrue(emptyFile.validationMessage.contains("empty", ignoreCase = true))

        val oversized = useCase(
            "content://test/4",
            "huge.wav",
            ValidateAudioFileUseCase.MAX_AUDIO_BYTES + 1L,
            "audio/wav"
        )
        assertFalse(oversized.isValid)
        assertTrue(oversized.validationMessage.contains("25 MB"))

        val unsupported = useCase("content://test/5", "document.pdf", 12_000L, "application/pdf")
        assertFalse(unsupported.isValid)
        assertTrue(unsupported.validationMessage.contains("Unsupported"))
    }

    @Test
    fun safeWord_hashingNeverStoresPlaintextAndVerifiesCorrectly() = runTest {
        val fakeSettingsRepo = FakeAppSettingsRepository()
        val hasher = SensitiveValueHasher()
        val saveSafeWord = SaveSafeWordUseCase(fakeSettingsRepo, hasher)
        val verifySafeWord = VerifySafeWordUseCase(fakeSettingsRepo, hasher)

        val saveResult = saveSafeWord(
            question = "What is our family pet name?",
            rawAnswer = "SilverMango42",
            isEnabled = true,
            alreadyConfigured = false
        )
        assertTrue(saveResult.isSuccess)
        assertNotEquals("SilverMango42", fakeSettingsRepo.lastHash)
        assertTrue(fakeSettingsRepo.lastHash.startsWith("pbkdf2_sha256$"))

        assertTrue(verifySafeWord("silvermango42"))
        assertTrue(verifySafeWord("  SILVERMANGO42 "))
        assertFalse(verifySafeWord("wrong_phrase"))
    }

    @Test
    fun trustedContacts_validationRejectsBadPhonesAndNormalizesNumbers() = runTest {
        val repo = FakeTrustedContactRepository()
        val useCase = ManageTrustedContactsUseCase(repo)

        val badName = useCase.addContact("A", "+919876543210", "Parent", isPrimary = true, isGuardian = false)
        assertTrue(badName.isFailure)

        val badPhone = useCase.addContact("Asha", "abc-12", "Mother", isPrimary = false, isGuardian = false)
        assertTrue(badPhone.isFailure)

        val valid = useCase.addContact("Asha Rao", "+91 98765-43210", "Mother", isPrimary = true, isGuardian = false)
        assertTrue(valid.isSuccess)
        val saved = repo.observeContacts().first()
        assertEquals(1, saved.size)
        assertEquals("+919876543210", saved.first().phoneNumber)
    }

    private class FakeTrustedContactRepository : TrustedContactRepository {
        private val contacts = MutableStateFlow<List<TrustedContact>>(emptyList())
        private var nextId = 1L

        override fun observeContacts(): Flow<List<TrustedContact>> = contacts

        override suspend fun addContact(
            name: String,
            phoneNumber: String,
            relationship: String,
            isPrimary: Boolean,
            isGuardian: Boolean
        ) {
            val current = contacts.value.map {
                it.copy(
                    isPrimary = if (isPrimary) false else it.isPrimary,
                    isGuardian = if (isGuardian) false else it.isGuardian
                )
            }
            contacts.value = current + TrustedContact(
                id = nextId++,
                name = name,
                phoneNumber = phoneNumber,
                relationship = relationship,
                isPrimary = isPrimary,
                isGuardian = isGuardian,
                createdAtEpochMs = 1000L
            )
        }

        override suspend fun updateContact(contact: TrustedContact) {
            contacts.value = contacts.value.map { if (it.id == contact.id) contact else it }
        }
        override suspend fun setPrimaryContact(contactId: Long) = Unit
        override suspend fun setGuardianContact(contactId: Long?) = Unit
        override suspend fun deleteContact(contactId: Long) = Unit
        override suspend fun clearAll() {
            contacts.value = emptyList()
        }
    }

    private class FakeAppSettingsRepository : AppSettingsRepository {
        var lastHash: String = ""
        private val settings = MutableStateFlow(
            AppSettings(1L, false, true, true, true, false, 0L)
        )
        private val safeWord = MutableStateFlow(
            FamilySafeWordConfig(false, false, "", null, false)
        )

        override fun observeSettings(): Flow<AppSettings> = settings
        override fun observeSafeWordConfig(): Flow<FamilySafeWordConfig> = safeWord
        override suspend fun ensureDefaults() = Unit
        override suspend fun setOnboardingCompleted(completed: Boolean) = Unit
        override suspend fun updateSettings(
            notificationsEnabled: Boolean,
            localProcessingOnly: Boolean,
            autoCleanupAudio: Boolean,
            liveCallAlertsEnabled: Boolean
        ) = Unit

        override suspend fun saveSafeWord(question: String, answerHash: String, isEnabled: Boolean) {
            if (answerHash.isNotBlank()) lastHash = answerHash
            safeWord.value = safeWord.value.copy(
                isConfigured = true,
                isEnabled = isEnabled,
                verificationQuestion = question
            )
        }

        override suspend fun verifySafeWord(
            candidate: String,
            verifier: (String, String) -> Boolean
        ): Boolean = verifier(candidate, lastHash)

        override suspend fun removeSafeWord() {
            lastHash = ""
        }

        override suspend fun updateGuardianProtection(enabled: Boolean, contactId: Long?) = Unit
        override suspend fun clearAll() = Unit
    }
}

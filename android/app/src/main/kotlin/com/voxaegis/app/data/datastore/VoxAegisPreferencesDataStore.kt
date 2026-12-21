package com.voxaegis.app.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.voxaegis.app.domain.model.FamilySafeWordConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.voxAegisDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voxaegis_preferences"
)

@Singleton
class VoxAegisPreferencesDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SAFE_WORD_QUESTION = stringPreferencesKey("safe_word_question")
        val SAFE_WORD_HASH = stringPreferencesKey("safe_word_hash")
        val SAFE_WORD_ENABLED = booleanPreferencesKey("safe_word_enabled")
        val GUARDIAN_ENABLED = booleanPreferencesKey("guardian_enabled")
        val GUARDIAN_CONTACT_ID = longPreferencesKey("guardian_contact_id")
    }

    val onboardingCompleted: Flow<Boolean> = context.voxAegisDataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_COMPLETED] ?: false
    }

    val safeWordConfig: Flow<FamilySafeWordConfig> = context.voxAegisDataStore.data.map { prefs ->
        val question = prefs[Keys.SAFE_WORD_QUESTION].orEmpty()
        val hash = prefs[Keys.SAFE_WORD_HASH].orEmpty()
        val configured = question.isNotBlank() && hash.isNotBlank()
        FamilySafeWordConfig(
            isConfigured = configured,
            isEnabled = if (configured) prefs[Keys.SAFE_WORD_ENABLED] ?: true else false,
            verificationQuestion = question,
            guardianContactId = prefs[Keys.GUARDIAN_CONTACT_ID],
            guardianProtectionEnabled = prefs[Keys.GUARDIAN_ENABLED] ?: false
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.voxAegisDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun saveSafeWord(question: String, answerHash: String, isEnabled: Boolean) {
        context.voxAegisDataStore.edit { prefs ->
            prefs[Keys.SAFE_WORD_QUESTION] = question.trim()
            if (answerHash.isNotBlank()) {
                prefs[Keys.SAFE_WORD_HASH] = answerHash
            }
            prefs[Keys.SAFE_WORD_ENABLED] = isEnabled
        }
    }

    suspend fun getSafeWordHash(): String? {
        val prefs = context.voxAegisDataStore.data.first()
        val enabled = prefs[Keys.SAFE_WORD_ENABLED] ?: false
        val hash = prefs[Keys.SAFE_WORD_HASH].orEmpty()
        return if (enabled && hash.isNotBlank()) hash else null
    }

    suspend fun getExistingHashRegardlessOfToggle(): String {
        return context.voxAegisDataStore.data.first()[Keys.SAFE_WORD_HASH].orEmpty()
    }

    suspend fun removeSafeWord() {
        context.voxAegisDataStore.edit { prefs ->
            prefs.remove(Keys.SAFE_WORD_QUESTION)
            prefs.remove(Keys.SAFE_WORD_HASH)
            prefs[Keys.SAFE_WORD_ENABLED] = false
        }
    }

    suspend fun updateGuardianProtection(enabled: Boolean, contactId: Long?) {
        context.voxAegisDataStore.edit { prefs ->
            prefs[Keys.GUARDIAN_ENABLED] = enabled
            if (contactId != null) {
                prefs[Keys.GUARDIAN_CONTACT_ID] = contactId
            } else {
                prefs.remove(Keys.GUARDIAN_CONTACT_ID)
            }
        }
    }

    suspend fun clearAll() {
        context.voxAegisDataStore.edit { prefs ->
            prefs.clear()
        }
    }
}

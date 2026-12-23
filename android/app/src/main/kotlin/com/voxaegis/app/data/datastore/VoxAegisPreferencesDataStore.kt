package com.voxaegis.app.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.voxaegis.app.core.security.KeystoreCryptoManager
import com.voxaegis.app.domain.model.BackendSyncSettings
import com.voxaegis.app.domain.model.FamilySafeWordConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class DecryptedBackendCredentials(
    val baseUrl: String = "",
    val accessToken: String = "",
    val refreshCookie: String = "",
    val apiKey: String = "",
    val username: String = ""
)

private val Context.voxAegisDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voxaegis_preferences"
)

@Singleton
class VoxAegisPreferencesDataStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cryptoManager: KeystoreCryptoManager
) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SAFE_WORD_QUESTION = stringPreferencesKey("safe_word_question")
        val SAFE_WORD_HASH = stringPreferencesKey("safe_word_hash")
        val SAFE_WORD_ENABLED = booleanPreferencesKey("safe_word_enabled")
        val GUARDIAN_ENABLED = booleanPreferencesKey("guardian_enabled")
        val GUARDIAN_CONTACT_ID = longPreferencesKey("guardian_contact_id")
        val BACKEND_BASE_URL = stringPreferencesKey("backend_base_url")
        val BACKEND_TOKEN_ENC = stringPreferencesKey("backend_token_enc")
        val BACKEND_REFRESH_COOKIE_ENC = stringPreferencesKey("backend_refresh_cookie_enc")
        val BACKEND_API_KEY_ENC = stringPreferencesKey("backend_api_key_enc")
        val BACKEND_USERNAME = stringPreferencesKey("backend_username")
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

    val backendSyncSettings: Flow<BackendSyncSettings> = context.voxAegisDataStore.data.map { prefs ->
        BackendSyncSettings(
            baseUrl = prefs[Keys.BACKEND_BASE_URL].orEmpty(),
            hasApiKey = !prefs[Keys.BACKEND_API_KEY_ENC].isNullOrBlank(),
            hasAuthToken = !prefs[Keys.BACKEND_TOKEN_ENC].isNullOrBlank(),
            username = prefs[Keys.BACKEND_USERNAME].orEmpty()
        )
    }

    suspend fun saveBackendCredentials(
        baseUrl: String,
        accessToken: String,
        refreshCookie: String = "",
        apiKey: String = "",
        username: String = ""
    ) {
        val encToken = if (accessToken.isNotBlank()) cryptoManager.encrypt(accessToken) else ""
        val encRefresh = if (refreshCookie.isNotBlank()) cryptoManager.encrypt(refreshCookie) else ""
        val encKey = if (apiKey.isNotBlank()) cryptoManager.encrypt(apiKey) else ""
        context.voxAegisDataStore.edit { prefs ->
            prefs[Keys.BACKEND_BASE_URL] = baseUrl.trim()
            prefs[Keys.BACKEND_TOKEN_ENC] = encToken
            if (encRefresh.isNotBlank()) {
                prefs[Keys.BACKEND_REFRESH_COOKIE_ENC] = encRefresh
            } else {
                prefs.remove(Keys.BACKEND_REFRESH_COOKIE_ENC)
            }
            if (encKey.isNotBlank()) {
                prefs[Keys.BACKEND_API_KEY_ENC] = encKey
            } else {
                prefs.remove(Keys.BACKEND_API_KEY_ENC)
            }
            prefs[Keys.BACKEND_USERNAME] = username.trim()
        }
    }

    suspend fun readBackendCredentialsSnapshot(): DecryptedBackendCredentials {
        val prefs = context.voxAegisDataStore.data.first()
        val encToken = prefs[Keys.BACKEND_TOKEN_ENC].orEmpty()
        val encRefresh = prefs[Keys.BACKEND_REFRESH_COOKIE_ENC].orEmpty()
        val encKey = prefs[Keys.BACKEND_API_KEY_ENC].orEmpty()
        val decToken = if (encToken.isNotBlank()) runCatching { cryptoManager.decrypt(encToken) }.getOrDefault("") else ""
        val decRefresh = if (encRefresh.isNotBlank()) runCatching { cryptoManager.decrypt(encRefresh) }.getOrDefault("") else ""
        val decKey = if (encKey.isNotBlank()) runCatching { cryptoManager.decrypt(encKey) }.getOrDefault("") else ""
        return DecryptedBackendCredentials(
            baseUrl = prefs[Keys.BACKEND_BASE_URL].orEmpty(),
            accessToken = decToken,
            refreshCookie = decRefresh,
            apiKey = decKey,
            username = prefs[Keys.BACKEND_USERNAME].orEmpty()
        )
    }

    suspend fun clearBackendCredentials() {
        context.voxAegisDataStore.edit { prefs ->
            prefs.remove(Keys.BACKEND_BASE_URL)
            prefs.remove(Keys.BACKEND_TOKEN_ENC)
            prefs.remove(Keys.BACKEND_REFRESH_COOKIE_ENC)
            prefs.remove(Keys.BACKEND_API_KEY_ENC)
            prefs.remove(Keys.BACKEND_USERNAME)
        }
    }

    suspend fun clearAll() {
        context.voxAegisDataStore.edit { prefs ->
            prefs.clear()
        }
    }
}

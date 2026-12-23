package com.voxaegis.app.data.remote

import android.content.Context
import android.net.Uri
import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.data.datastore.VoxAegisPreferencesDataStore
import com.voxaegis.app.domain.model.AnalysisRecord
import com.voxaegis.app.domain.model.AudioInspectionMetadata
import com.voxaegis.app.domain.model.TrustedContact
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackendSyncClient @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dataStore: VoxAegisPreferencesDataStore
) {

    fun validateEndpointUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Backend URL cannot be empty."))
        }
        val lower = trimmed.lowercase()
        val isHttps = lower.startsWith("https://")
        val isDevLoopback = lower.startsWith("http://10.0.2.2") ||
            lower.startsWith("http://127.0.0.1") ||
            lower.startsWith("http://localhost")
        if (!isHttps && !isDevLoopback) {
            return Result.failure(
                IllegalArgumentException("Remote backend URLs must use HTTPS for transport security.")
            )
        }
        return Result.success("$trimmed/")
    }

    private fun buildApi(normalizedBaseUrl: String): VoxAegisBackendApi {
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build()
        return Retrofit.Builder()
            .baseUrl(normalizedBaseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(VoxAegisBackendApi::class.java)
    }

    private fun extractCookiePair(headers: okhttp3.Headers): String {
        val rawSetCookies = headers.values("Set-Cookie")
        val refreshLine = rawSetCookies.firstOrNull { !it.startsWith("csrftoken=", ignoreCase = true) }
            ?: rawSetCookies.firstOrNull()
            ?: return ""
        return refreshLine.substringBefore(";").trim()
    }

    suspend fun checkServerHealth(rawBaseUrl: String, apiKey: String? = null): Result<SystemHealthDto> =
        withContext(Dispatchers.IO) {
            val normalized = validateEndpointUrl(rawBaseUrl).getOrElse { return@withContext Result.failure(it) }
            runCatching {
                val resp = buildApi(normalized).getHealth(apiKey?.trim()?.ifBlank { null })
                if (!resp.isSuccessful) {
                    throw IOException("Backend health check failed (HTTP ${resp.code()}).")
                }
                resp.body() ?: throw IOException("Empty health response from backend.")
            }
        }

    suspend fun registerAndSaveCredentials(
        rawBaseUrl: String,
        username: String,
        email: String,
        password: String,
        apiKey: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val normalized = validateEndpointUrl(rawBaseUrl).getOrElse { return@withContext Result.failure(it) }
        val cleanUser = username.trim()
        val cleanEmail = email.trim()
        if (cleanUser.length < 3 || !cleanEmail.contains("@") || password.length < 8) {
            return@withContext Result.failure(
                IllegalArgumentException("Provide username (>=3 chars), valid email, and password (>=8 chars).")
            )
        }
        runCatching {
            val api = buildApi(normalized)
            val resp = api.register(
                RegisterRequestDto(cleanUser, cleanEmail, password),
                apiKey?.trim()?.ifBlank { null }
            )
            if (!resp.isSuccessful) {
                throw IOException("Backend registration failed (HTTP ${resp.code()}).")
            }
            val body = resp.body() ?: throw IOException("Empty registration response from backend.")
            if (body.access.isBlank()) {
                throw IOException("Backend returned an empty access token.")
            }
            val cookiePair = extractCookiePair(resp.headers())
            val resolvedUser = body.user?.username ?: cleanUser
            dataStore.saveBackendCredentials(
                baseUrl = normalized.trimEnd('/'),
                accessToken = body.access,
                refreshCookie = cookiePair,
                apiKey = apiKey?.trim().orEmpty(),
                username = resolvedUser
            )
            resolvedUser
        }
    }

    suspend fun loginAndSaveCredentials(
        rawBaseUrl: String,
        identifier: String,
        password: String,
        apiKey: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val normalized = validateEndpointUrl(rawBaseUrl).getOrElse { return@withContext Result.failure(it) }
        val cleanId = identifier.trim()
        if (cleanId.isEmpty() || password.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Username/email and password are required."))
        }
        runCatching {
            val api = buildApi(normalized)
            val resp = api.login(LoginRequestDto(cleanId, password), apiKey?.trim()?.ifBlank { null })
            if (!resp.isSuccessful) {
                throw IOException("Backend login failed (HTTP ${resp.code()}).")
            }
            val body = resp.body() ?: throw IOException("Empty login response from backend.")
            if (body.access.isBlank()) {
                throw IOException("Backend returned an empty access token.")
            }
            val cookiePair = extractCookiePair(resp.headers())
            val resolvedUser = body.user?.username ?: cleanId
            dataStore.saveBackendCredentials(
                baseUrl = normalized.trimEnd('/'),
                accessToken = body.access,
                refreshCookie = cookiePair,
                apiKey = apiKey?.trim().orEmpty(),
                username = resolvedUser
            )
            resolvedUser
        }
    }

    suspend fun refreshAccessTokenIfNeeded(): Result<String> = withContext(Dispatchers.IO) {
        val config = dataStore.readBackendCredentialsSnapshot()
        if (config.baseUrl.isBlank() || config.refreshCookie.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("No encrypted refresh cookie available; sign in again in Settings.")
            )
        }
        val normalized = validateEndpointUrl(config.baseUrl).getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val resp = buildApi(normalized).refreshToken(
                refreshCookie = config.refreshCookie,
                apiKey = config.apiKey.ifBlank { null }
            )
            if (!resp.isSuccessful) {
                if (resp.code() == 401) {
                    dataStore.clearBackendCredentials()
                }
                throw IOException("Backend token refresh failed (HTTP ${resp.code()}).")
            }
            val body = resp.body() ?: throw IOException("Empty refresh response from backend.")
            if (body.access.isBlank()) throw IOException("Empty refreshed access token.")
            val rotatedCookie = extractCookiePair(resp.headers()).ifBlank { config.refreshCookie }
            dataStore.saveBackendCredentials(
                baseUrl = normalized.trimEnd('/'),
                accessToken = body.access,
                refreshCookie = rotatedCookie,
                apiKey = config.apiKey,
                username = body.user?.username ?: config.username
            )
            body.access
        }
    }

    suspend fun logoutFromBackend(): Result<Unit> = withContext(Dispatchers.IO) {
        val config = dataStore.readBackendCredentialsSnapshot()
        val result = runCatching {
            if (config.baseUrl.isNotBlank()) {
                val normalized = validateEndpointUrl(config.baseUrl).getOrNull()
                if (normalized != null) {
                    buildApi(normalized).logout(
                        refreshCookie = config.refreshCookie.ifBlank { null },
                        apiKey = config.apiKey.ifBlank { null }
                    )
                }
            }
            Unit
        }
        dataStore.clearBackendCredentials()
        result
    }

    suspend fun syncTrustedContactsWithBackend(localContacts: List<TrustedContact>): Result<Pair<Int, Int>> =
        withContext(Dispatchers.IO) {
            val config = dataStore.readBackendCredentialsSnapshot()
            if (config.baseUrl.isBlank() || config.accessToken.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Backend session not configured."))
            }
            val normalized = validateEndpointUrl(config.baseUrl).getOrElse { return@withContext Result.failure(it) }
            runCatching {
                val api = buildApi(normalized)
                var activeAccess = config.accessToken
                var listResp = api.listContacts("Bearer $activeAccess", config.apiKey.ifBlank { null })
                if (listResp.code() == 401 && config.refreshCookie.isNotBlank()) {
                    activeAccess = refreshAccessTokenIfNeeded().getOrThrow()
                    listResp = api.listContacts("Bearer $activeAccess", config.apiKey.ifBlank { null })
                }
                if (!listResp.isSuccessful) {
                    throw IOException("Failed to fetch remote trusted contacts (HTTP ${listResp.code()}).")
                }
                val remoteItems = listResp.body()?.items.orEmpty()
                val existingNumbers = remoteItems.map { normalizePhone(it.phoneNumber) }.toMutableSet()
                var pushedCount = 0
                for (contact in localContacts) {
                    val norm = normalizePhone(contact.phoneNumber)
                    if (norm.length in 7..15 && norm !in existingNumbers) {
                        val createResp = api.createContact(
                            request = TrustedContactCreateDto(
                                contactName = contact.name.ifBlank { "Trusted Contact" },
                                phoneNumber = norm,
                                relationship = contact.relationship.ifBlank { "family" },
                                isPrimary = contact.isPrimary
                            ),
                            bearerToken = "Bearer $activeAccess",
                            apiKey = config.apiKey.ifBlank { null }
                        )
                        if (createResp.isSuccessful) {
                            existingNumbers.add(norm)
                            pushedCount++
                        }
                    }
                }
                remoteItems.size to pushedCount
            }
        }

    private fun normalizePhone(raw: String): String =
        raw.trim().replace(Regex("[\\s\\-().]+"), "")

    suspend fun analyzeAudioWithExplicitConsent(
        inspection: AudioInspectionMetadata,
        userConfirmedConsent: Boolean
    ): Result<AnalysisRecord> = withContext(Dispatchers.IO) {
        if (!userConfirmedConsent) {
            return@withContext Result.failure(
                SecurityException("Explicit user consent is required before uploading audio to the backend.")
            )
        }
        val config = dataStore.readBackendCredentialsSnapshot()
        if (config.baseUrl.isBlank() || config.accessToken.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Backend URL and login session are not configured in Settings.")
            )
        }
        val normalized = validateEndpointUrl(config.baseUrl).getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val uri = Uri.parse(inspection.uriString)
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IOException("Unable to read audio file for opt-in backend analysis.")
            val mediaType = (inspection.declaredMimeType ?: "audio/wav").toMediaTypeOrNull()
            val body = bytes.toRequestBody(mediaType)
            val part = MultipartBody.Part.createFormData("file", inspection.fileName, body)

            val api = buildApi(normalized)
            var activeAccess = config.accessToken
            var resp = api.analyzeAudio(
                file = part,
                bearerToken = "Bearer $activeAccess",
                apiKey = config.apiKey.ifBlank { null }
            )
            if (resp.code() == 401 && config.refreshCookie.isNotBlank()) {
                activeAccess = refreshAccessTokenIfNeeded().getOrThrow()
                val retryPart = MultipartBody.Part.createFormData("file", inspection.fileName, bytes.toRequestBody(mediaType))
                resp = api.analyzeAudio(
                    file = retryPart,
                    bearerToken = "Bearer $activeAccess",
                    apiKey = config.apiKey.ifBlank { null }
                )
            }
            if (!resp.isSuccessful) {
                val msg = when (resp.code()) {
                    401 -> "Backend session expired or invalid (HTTP 401). Sign in again in Settings."
                    403 -> "Backend rejected API key or request permission (HTTP 403)."
                    429 -> "Backend rate limit exceeded (HTTP 429). Retry shortly."
                    else -> "Backend analysis request failed (HTTP ${resp.code()})."
                }
                throw IOException(msg)
            }
            val dto = resp.body() ?: throw IOException("Empty analysis response from backend.")
            mapDtoToRecord(dto, inspection)
        }
    }

    suspend fun syncFamilyPushRegistration(
        deviceId: String,
        fcmToken: String,
        subscribed: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val config = dataStore.readBackendCredentialsSnapshot()
        if (config.baseUrl.isBlank() || config.accessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Backend session not configured."))
        }
        val normalized = validateEndpointUrl(config.baseUrl).getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val resp = buildApi(normalized).registerPushSubscription(
                request = PushRegisterDto(deviceId, fcmToken, subscribed),
                bearerToken = "Bearer ${config.accessToken}",
                apiKey = config.apiKey.ifBlank { null }
            )
            if (!resp.isSuccessful) throw IOException("Push registration failed (HTTP ${resp.code()}).")
            Unit
        }
    }

    suspend fun dispatchGuardianAlertToBackend(
        category: String,
        deliveryMethod: String,
        summaryMetadataOnly: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val config = dataStore.readBackendCredentialsSnapshot()
        if (config.baseUrl.isBlank() || config.accessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Backend session not configured."))
        }
        val normalized = validateEndpointUrl(config.baseUrl).getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val resp = buildApi(normalized).createGuardianAlert(
                request = GuardianAlertCreateDto(category, deliveryMethod, summaryMetadataOnly),
                bearerToken = "Bearer ${config.accessToken}",
                apiKey = config.apiKey.ifBlank { null }
            )
            if (!resp.isSuccessful) throw IOException("Backend guardian alert rejected (HTTP ${resp.code()}).")
            resp.body()?.deliveryStatus ?: "sent"
        }
    }

    private fun mapDtoToRecord(
        dto: BackendAnalysisResponseDto,
        inspection: AudioInspectionMetadata
    ): AnalysisRecord {
        val riskLevel = when (dto.riskAssessment.overallAssessment) {
            "suspicious" -> RiskLevel.HIGH_RISK
            "likely_genuine" -> RiskLevel.LOW_RISK
            "inconclusive" -> RiskLevel.INCONCLUSIVE
            else -> RiskLevel.UNKNOWN
        }
        val qualityLabel = when {
            dto.audioQuality.isSilent -> "Near-Silent"
            dto.audioQuality.isLowQuality -> "Degraded"
            else -> "Reliable"
        }
        val explanationText = buildString {
            appendLine(dto.riskAssessment.explainableSummary)
            if (dto.riskAssessment.safetyRecommendations.isNotEmpty()) {
                appendLine("Recommendations: ${dto.riskAssessment.safetyRecommendations.joinToString(" ")}")
            }
            if (dto.riskAssessment.limitationsNotice.isNotBlank()) {
                append(dto.riskAssessment.limitationsNotice)
            }
        }
        return AnalysisRecord(
            id = dto.analysisId.ifBlank { UUID.randomUUID().toString() },
            fileName = dto.filename.ifBlank { inspection.fileName },
            audioFormat = dto.detectedFormat.ifBlank { inspection.detectedFormat?.label ?: "AUDIO" }.uppercase(),
            fileSizeBytes = if (dto.fileSizeBytes > 0) dto.fileSizeBytes else inspection.sizeBytes,
            durationSeconds = dto.audioQuality.durationSec.takeIf { it > 0f } ?: inspection.durationSeconds,
            riskLevel = riskLevel,
            summary = dto.riskAssessment.explainableSummary.ifBlank { "Backend analysis completed." },
            statusNote = "Cloud Sync (${dto.riskAssessment.reliabilityStatus})",
            analyzedAtEpochMs = System.currentTimeMillis(),
            sampleRateHz = dto.audioQuality.sampleRateOriginal,
            channels = dto.audioQuality.channelsOriginal,
            bitDepth = inspection.bitDepth,
            codecName = inspection.codecName,
            modelId = "backend-aasist",
            modelVersion = dto.deepfakeAssessment.modelVersion.ifBlank { "backend" },
            aggregateLogitMargin = dto.deepfakeAssessment.aggregateLogitMargin,
            minSegmentLogitMargin = dto.deepfakeAssessment.minSegmentLogitMargin,
            bonafideLogit = dto.deepfakeAssessment.aggregateBonafideLogit,
            spoofLogit = dto.deepfakeAssessment.aggregateSpoofLogit,
            audioQualityLabel = qualityLabel,
            estimatedSnrDb = dto.audioQuality.estimatedSnrDb,
            clippingRatio = dto.audioQuality.clippingRatio,
            silenceRatio = dto.audioQuality.silenceRatio,
            processingMethod = "Django Backend API (Explicit Consent)",
            analysisStatus = if (riskLevel == RiskLevel.INCONCLUSIVE) "INCONCLUSIVE" else "COMPLETED",
            inferenceLatencyMs = dto.processingLatencyMs.toLong(),
            explanation = explanationText,
            segmentSummaryJson = "[]"
        )
    }
}

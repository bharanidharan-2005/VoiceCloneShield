package com.voxaegis.app.data.remote

import com.google.gson.annotations.SerializedName
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

data class LoginRequestDto(
    val identifier: String,
    val password: String
)

data class RegisterRequestDto(
    val username: String,
    val email: String,
    val password: String
)

data class AuthUserDto(
    val id: Long? = null,
    val username: String = "",
    val email: String = ""
)

data class AuthResponseDto(
    val access: String = "",
    val user: AuthUserDto? = null
)

data class DetailMessageDto(
    val detail: String = ""
)

data class TrustedContactDto(
    val id: String = "",
    @SerializedName("contact_name") val contactName: String = "",
    @SerializedName("phone_number") val phoneNumber: String = "",
    val relationship: String = "family",
    @SerializedName("is_primary") val isPrimary: Boolean = false
)

data class TrustedContactCreateDto(
    @SerializedName("contact_name") val contactName: String,
    @SerializedName("phone_number") val phoneNumber: String,
    val relationship: String = "family",
    @SerializedName("is_primary") val isPrimary: Boolean = false
)

data class TrustedContactListDto(
    val total: Int = 0,
    val items: List<TrustedContactDto> = emptyList()
)

data class SystemHealthDto(
    val status: String = "",
    @SerializedName("database_connected") val databaseConnected: Boolean = false
)

data class BackendAudioQualityDto(
    @SerializedName("duration_sec") val durationSec: Float = 0f,
    @SerializedName("sample_rate_original") val sampleRateOriginal: Int = 16000,
    @SerializedName("channels_original") val channelsOriginal: Int = 1,
    @SerializedName("clipping_ratio") val clippingRatio: Float = 0f,
    @SerializedName("silence_ratio") val silenceRatio: Float = 0f,
    @SerializedName("estimated_snr_db") val estimatedSnrDb: Float = 0f,
    @SerializedName("is_silent") val isSilent: Boolean = false,
    @SerializedName("is_low_quality") val isLowQuality: Boolean = false
)

data class BackendDeepfakeDto(
    @SerializedName("model_name") val modelName: String = "",
    @SerializedName("model_version") val modelVersion: String = "",
    @SerializedName("aggregate_bonafide_logit") val aggregateBonafideLogit: Float = 0f,
    @SerializedName("aggregate_spoof_logit") val aggregateSpoofLogit: Float = 0f,
    @SerializedName("aggregate_logit_margin") val aggregateLogitMargin: Float = 0f,
    @SerializedName("min_segment_logit_margin") val minSegmentLogitMargin: Float = 0f,
    val verdict: String = "inconclusive"
)

data class BackendRiskAssessmentDto(
    @SerializedName("overall_assessment") val overallAssessment: String = "inconclusive",
    @SerializedName("reliability_status") val reliabilityStatus: String = "reliable",
    @SerializedName("explainable_summary") val explainableSummary: String = "",
    @SerializedName("safety_recommendations") val safetyRecommendations: List<String> = emptyList(),
    @SerializedName("limitations_notice") val limitationsNotice: String = ""
)

data class BackendAnalysisResponseDto(
    @SerializedName("analysis_id") val analysisId: String = "",
    val filename: String = "",
    @SerializedName("detected_format") val detectedFormat: String = "",
    @SerializedName("file_size_bytes") val fileSizeBytes: Long = 0L,
    @SerializedName("processing_latency_ms") val processingLatencyMs: Double = 0.0,
    @SerializedName("audio_quality") val audioQuality: BackendAudioQualityDto = BackendAudioQualityDto(),
    @SerializedName("deepfake_assessment") val deepfakeAssessment: BackendDeepfakeDto = BackendDeepfakeDto(),
    @SerializedName("risk_assessment") val riskAssessment: BackendRiskAssessmentDto = BackendRiskAssessmentDto()
)

data class FamilyGroupCreateDto(val name: String, val device_id: String = "", val device_name: String = "")
data class FamilyInviteCreateDto(val group: String, val invitee_label: String, val intended_role: String = "member", val expires_in_minutes: Int = 15)
data class FamilyInviteRespondDto(val pairing_token: String, val action: String, val device_id: String = "", val device_name: String = "")
data class PushRegisterDto(val device_id: String, val fcm_token: String, val is_subscribed: Boolean = true)
data class GuardianAlertCreateDto(val category: String, val delivery_method: String, val summary_metadata_only: String)

data class GenericMapResponseDto(
    val id: String? = null,
    val status: String? = null,
    @SerializedName("pairing_token") val pairingToken: String? = null,
    @SerializedName("delivery_status") val deliveryStatus: String? = null
)

interface VoxAegisBackendApi {
    @GET("api/v1/system/health")
    suspend fun getHealth(
        @Header("X-API-Key") apiKey: String? = null
    ): Response<SystemHealthDto>

    @POST("api/v1/auth/register")
    suspend fun register(
        @Body request: RegisterRequestDto,
        @Header("X-API-Key") apiKey: String? = null
    ): Response<AuthResponseDto>

    @POST("api/v1/auth/login")
    suspend fun login(
        @Body request: LoginRequestDto,
        @Header("X-API-Key") apiKey: String? = null
    ): Response<AuthResponseDto>

    @POST("api/v1/auth/refresh")
    suspend fun refreshToken(
        @Header("Cookie") refreshCookie: String,
        @Header("X-API-Key") apiKey: String? = null
    ): Response<AuthResponseDto>

    @POST("api/v1/auth/logout")
    suspend fun logout(
        @Header("Cookie") refreshCookie: String? = null,
        @Header("X-API-Key") apiKey: String? = null
    ): Response<DetailMessageDto>

    @GET("api/v1/contacts")
    suspend fun listContacts(
        @Header("Authorization") bearerToken: String,
        @Header("X-API-Key") apiKey: String? = null
    ): Response<TrustedContactListDto>

    @POST("api/v1/contacts")
    suspend fun createContact(
        @Body request: TrustedContactCreateDto,
        @Header("Authorization") bearerToken: String,
        @Header("X-API-Key") apiKey: String? = null
    ): Response<TrustedContactDto>

    @Multipart
    @POST("api/v1/audio/analyze")
    suspend fun analyzeAudio(
        @Part file: MultipartBody.Part,
        @Header("Authorization") bearerToken: String,
        @Header("X-API-Key") apiKey: String? = null
    ): Response<BackendAnalysisResponseDto>

    @POST("api/v1/family/groups")
    suspend fun createFamilyGroup(
        @Body request: FamilyGroupCreateDto,
        @Header("Authorization") bearerToken: String,
        @Header("X-API-Key") apiKey: String? = null
    ): Response<GenericMapResponseDto>

    @POST("api/v1/family/invitations")
    suspend fun createFamilyInvitation(
        @Body request: FamilyInviteCreateDto,
        @Header("Authorization") bearerToken: String,
        @Header("X-API-Key") apiKey: String? = null
    ): Response<GenericMapResponseDto>

    @POST("api/v1/family/invitations/respond")
    suspend fun respondFamilyInvitation(
        @Body request: FamilyInviteRespondDto,
        @Header("Authorization") bearerToken: String,
        @Header("X-API-Key") apiKey: String? = null
    ): Response<GenericMapResponseDto>

    @POST("api/v1/family/devices/{deviceRecordId}/revoke")
    suspend fun revokePairedDevice(
        @retrofit2.http.Path("deviceRecordId") deviceRecordId: String,
        @Header("Authorization") bearerToken: String,
        @Header("X-API-Key") apiKey: String? = null
    ): Response<GenericMapResponseDto>

    @POST("api/v1/family/push/register")
    suspend fun registerPushSubscription(
        @Body request: PushRegisterDto,
        @Header("Authorization") bearerToken: String,
        @Header("X-API-Key") apiKey: String? = null
    ): Response<GenericMapResponseDto>

    @POST("api/v1/family/alerts")
    suspend fun createGuardianAlert(
        @Body request: GuardianAlertCreateDto,
        @Header("Authorization") bearerToken: String,
        @Header("X-API-Key") apiKey: String? = null
    ): Response<GenericMapResponseDto>
}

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

data class AuthUserDto(
    val id: Long? = null,
    val username: String = "",
    val email: String = ""
)

data class AuthResponseDto(
    val access: String = "",
    val user: AuthUserDto? = null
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

interface VoxAegisBackendApi {
    @GET("api/v1/system/health")
    suspend fun getHealth(
        @Header("X-API-Key") apiKey: String? = null
    ): Response<SystemHealthDto>

    @POST("api/v1/auth/login")
    suspend fun login(
        @Body request: LoginRequestDto,
        @Header("X-API-Key") apiKey: String? = null
    ): Response<AuthResponseDto>

    @Multipart
    @POST("api/v1/audio/analyze")
    suspend fun analyzeAudio(
        @Part file: MultipartBody.Part,
        @Header("Authorization") bearerToken: String,
        @Header("X-API-Key") apiKey: String? = null
    ): Response<BackendAnalysisResponseDto>
}

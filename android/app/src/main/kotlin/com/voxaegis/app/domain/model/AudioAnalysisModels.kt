package com.voxaegis.app.domain.model

import com.voxaegis.app.core.model.SupportedAudioFormat

enum class AnalysisPipelineStage(val label: String) {
    INSPECTING("Inspecting container & metadata"),
    DECODING("Decoding audio stream to PCM"),
    PREPROCESSING("Converting to 16 kHz mono AASIST windows"),
    QUALITY_CHECK("Evaluating SNR, clipping & speech energy"),
    AI_INFERENCE("Running AASIST on-device ONNX inference"),
    PERSISTING("Saving explainable analysis report")
}

data class AudioInspectionMetadata(
    val uriString: String,
    val fileName: String,
    val sizeBytes: Long,
    val detectedFormat: SupportedAudioFormat?,
    val declaredMimeType: String?,
    val codecName: String,
    val durationSeconds: Float?,
    val sampleRateHz: Int?,
    val channels: Int?,
    val bitDepth: Int?,
    val isReadable: Boolean,
    val isValid: Boolean,
    val validationMessage: String
)

data class DecodedPcmAudio(
    val interleavedSamples: FloatArray,
    val sampleRateHz: Int,
    val channels: Int,
    val bitDepth: Int?,
    val codecName: String,
    val durationSeconds: Float,
    val truncatedAtMaxDuration: Boolean = false
)

data class AudioQualityMetrics(
    val durationSec: Float,
    val sampleRateOriginal: Int,
    val channelsOriginal: Int,
    val sampleRateTarget: Int,
    val rmsDbfs: Float,
    val peakAmplitude: Float,
    val clippingRatio: Float,
    val silenceRatio: Float,
    val activeSpeechSec: Float,
    val estimatedSnrDb: Float,
    val isSilent: Boolean,
    val isClipped: Boolean,
    val isLowQuality: Boolean,
    val qualityLabel: String,
    val warnings: List<String>
)

data class AudioSegmentWindow(
    val index: Int,
    val startSec: Float,
    val endSec: Float,
    val originalSamples: Int,
    val paddedSamples: Int,
    val isPadded: Boolean,
    val waveform16k: FloatArray
)

data class PreprocessedAudioResult(
    val format: SupportedAudioFormat,
    val sampleRateHz: Int,
    val durationSec: Float,
    val quality: AudioQualityMetrics,
    val segments: List<AudioSegmentWindow>,
    val preprocessingSteps: List<String>
)

data class SegmentSpoofPrediction(
    val segmentIndex: Int,
    val startSec: Float,
    val endSec: Float,
    val bonafideLogit: Float,
    val spoofLogit: Float,
    val logitMargin: Float,
    val verdict: String,
    val isPadded: Boolean
)

data class SpoofDetectionResult(
    val modelId: String,
    val modelName: String,
    val modelVersion: String,
    val modelReady: Boolean,
    val aggregateBonafideLogit: Float,
    val aggregateSpoofLogit: Float,
    val aggregateLogitMargin: Float,
    val minSegmentLogitMargin: Float,
    val verdict: String,
    val inferenceLatencyMs: Long,
    val segments: List<SegmentSpoofPrediction>,
    val scoreDescription: String,
    val notes: List<String>,
    val errorMessage: String? = null
)

data class ModelDescriptor(
    val id: String,
    val name: String,
    val version: String,
    val architecture: String,
    val expectedSampleRate: Int,
    val expectedWindowSamples: Int,
    val expectedHopSamples: Int,
    val isBundledAssetReady: Boolean,
    val runtimeName: String,
    val fileSizeBytes: Long
)

data class BackendSyncSettings(
    val baseUrl: String = "",
    val hasApiKey: Boolean = false,
    val hasAuthToken: Boolean = false,
    val username: String = ""
)

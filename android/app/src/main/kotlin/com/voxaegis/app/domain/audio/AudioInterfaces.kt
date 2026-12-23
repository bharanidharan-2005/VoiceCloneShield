package com.voxaegis.app.domain.audio

import com.voxaegis.app.domain.model.AnalysisPipelineStage
import com.voxaegis.app.domain.model.AnalysisRecord
import com.voxaegis.app.domain.model.AudioInspectionMetadata
import com.voxaegis.app.domain.model.AudioQualityMetrics
import com.voxaegis.app.domain.model.AudioSegmentWindow
import com.voxaegis.app.domain.model.DecodedPcmAudio
import com.voxaegis.app.domain.model.ModelDescriptor
import com.voxaegis.app.domain.model.PreprocessedAudioResult
import com.voxaegis.app.domain.model.SpoofDetectionResult

interface AudioInspector {
    suspend fun inspectUri(uriString: String): AudioInspectionMetadata
}

interface AudioDecoder {
    suspend fun decodeUri(uriString: String, inspection: AudioInspectionMetadata): DecodedPcmAudio
}

interface AudioQualityAnalyzer {
    fun analyze(
        mono16kWaveform: FloatArray,
        sampleRateTarget: Int,
        originalSampleRate: Int,
        originalChannels: Int
    ): AudioQualityMetrics
}

interface AudioPreprocessor {
    fun preprocess(
        decoded: DecodedPcmAudio,
        inspection: AudioInspectionMetadata
    ): PreprocessedAudioResult
}

interface ModelInferenceEngine {
    val descriptor: ModelDescriptor
    suspend fun isReady(): Boolean
    /**
     * Executes raw AASIST forward inference on one 64,600-sample mono 16 kHz window.
     * Returns pair (spoofLogit, bonafideLogit).
     */
    suspend fun runWindowInference(windowSamples64600: FloatArray): Pair<Float, Float>
}

interface VoiceSpoofDetector {
    suspend fun detectSegments(
        segments: List<AudioSegmentWindow>,
        bonafideMarginHigh: Float = 1.5f,
        spoofMarginLow: Float = -1.5f
    ): SpoofDetectionResult
}

interface ModelRepository {
    suspend fun getLocalModelDescriptor(): ModelDescriptor
}

interface AnalysisOrchestrator {
    suspend fun inspectSelectedAudio(uriString: String): AudioInspectionMetadata
    suspend fun runLocalAnalysis(
        inspection: AudioInspectionMetadata,
        optionalTranscript: String = "",
        onStageChanged: (AnalysisPipelineStage) -> Unit = {}
    ): Result<AnalysisRecord>

    suspend fun syncWithBackendWithConsent(
        inspection: AudioInspectionMetadata,
        userConfirmedConsent: Boolean,
        onStageChanged: (AnalysisPipelineStage) -> Unit = {}
    ): Result<AnalysisRecord>
}

package com.voxaegis.app.data.audio

import com.google.gson.Gson
import com.voxaegis.app.data.ai.LocalRiskInterpreter
import com.voxaegis.app.data.remote.BackendSyncClient
import com.voxaegis.app.domain.audio.AnalysisOrchestrator
import com.voxaegis.app.domain.audio.AudioDecoder
import com.voxaegis.app.domain.audio.AudioInspector
import com.voxaegis.app.domain.audio.AudioPreprocessor
import com.voxaegis.app.domain.audio.VoiceSpoofDetector
import com.voxaegis.app.domain.model.AnalysisPipelineStage
import com.voxaegis.app.domain.model.AnalysisRecord
import com.voxaegis.app.domain.model.AudioInspectionMetadata
import com.voxaegis.app.domain.repository.AnalysisRecordRepository
import com.voxaegis.app.domain.scam.KeywordRiskEvaluator
import com.voxaegis.app.domain.scam.KeywordSpottingEngine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultAnalysisOrchestrator @Inject constructor(
    private val audioInspector: AudioInspector,
    private val audioDecoder: AudioDecoder,
    private val audioPreprocessor: AudioPreprocessor,
    private val voiceSpoofDetector: VoiceSpoofDetector,
    private val riskInterpreter: LocalRiskInterpreter,
    private val keywordSpottingEngine: KeywordSpottingEngine,
    private val keywordRiskEvaluator: KeywordRiskEvaluator,
    private val analysisRepository: AnalysisRecordRepository,
    private val backendSyncClient: BackendSyncClient
) : AnalysisOrchestrator {

    private val runMutex = Mutex()
    private val gson = Gson()

    override suspend fun inspectSelectedAudio(uriString: String): AudioInspectionMetadata {
        return audioInspector.inspectUri(uriString)
    }

    override suspend fun runLocalAnalysis(
        inspection: AudioInspectionMetadata,
        optionalTranscript: String,
        onStageChanged: (AnalysisPipelineStage) -> Unit
    ): Result<AnalysisRecord> = runMutex.withLock {
        if (!inspection.isValid) {
            return@withLock Result.failure(IllegalArgumentException(inspection.validationMessage))
        }

        val totalStart = System.currentTimeMillis()
        runCatching {
            onStageChanged(AnalysisPipelineStage.DECODING)
            val decoded = audioDecoder.decodeUri(inspection.uriString, inspection)

            onStageChanged(AnalysisPipelineStage.PREPROCESSING)
            val preprocessed = audioPreprocessor.preprocess(decoded, inspection)

            onStageChanged(AnalysisPipelineStage.QUALITY_CHECK)
            val quality = preprocessed.quality

            onStageChanged(AnalysisPipelineStage.AI_INFERENCE)
            val spoofResult = voiceSpoofDetector.detectSegments(preprocessed.segments)

            val interpretation = riskInterpreter.interpret(spoofResult, quality)
            val cleanTranscript = optionalTranscript.trim()
            val keywordResult = if (cleanTranscript.isNotEmpty()) {
                keywordSpottingEngine.analyzeTranscript(cleanTranscript)
            } else {
                null
            }

            val finalRisk = if (keywordResult != null) {
                keywordRiskEvaluator.evaluate(
                    callerVerdict = null,
                    callerExplanation = null,
                    spoofResult = spoofResult,
                    audioQuality = quality,
                    keywordResult = keywordResult
                ).overallRisk
            } else {
                interpretation.riskLevel
            }

            val segmentsJson = runCatching { gson.toJson(spoofResult.segments) }.getOrDefault("[]")
            val totalLatencyMs = (System.currentTimeMillis() - totalStart).coerceAtLeast(1L)

            val record = AnalysisRecord(
                id = UUID.randomUUID().toString(),
                fileName = inspection.fileName,
                audioFormat = preprocessed.format.label,
                fileSizeBytes = inspection.sizeBytes,
                durationSeconds = preprocessed.durationSec,
                riskLevel = finalRisk,
                summary = if (keywordResult != null) {
                    "${interpretation.summary} ${keywordResult.classification.explanation}"
                } else {
                    interpretation.summary
                },
                statusNote = interpretation.statusNote,
                analyzedAtEpochMs = System.currentTimeMillis(),
                sampleRateHz = decoded.sampleRateHz,
                channels = decoded.channels,
                bitDepth = decoded.bitDepth ?: inspection.bitDepth,
                codecName = decoded.codecName,
                modelId = spoofResult.modelId,
                modelVersion = spoofResult.modelVersion,
                aggregateLogitMargin = spoofResult.aggregateLogitMargin,
                minSegmentLogitMargin = spoofResult.minSegmentLogitMargin,
                bonafideLogit = spoofResult.aggregateBonafideLogit,
                spoofLogit = spoofResult.aggregateSpoofLogit,
                audioQualityLabel = quality.qualityLabel,
                estimatedSnrDb = quality.estimatedSnrDb,
                clippingRatio = quality.clippingRatio,
                silenceRatio = quality.silenceRatio,
                processingMethod = "On-Device ONNX Runtime",
                analysisStatus = if (!spoofResult.modelReady) {
                    "FAILED"
                } else if (finalRisk.name == "INCONCLUSIVE") {
                    "INCONCLUSIVE"
                } else {
                    "COMPLETED"
                },
                inferenceLatencyMs = totalLatencyMs,
                explanation = interpretation.explanation,
                segmentSummaryJson = segmentsJson,
                errorDetails = spoofResult.errorMessage,
                detectedLanguage = keywordResult?.language?.languageLabel.orEmpty(),
                scamIntentVerdict = keywordResult?.classification?.verdict?.label.orEmpty(),
                scamExplanation = keywordResult?.classification?.explanation.orEmpty()
            )

            onStageChanged(AnalysisPipelineStage.PERSISTING)
            analysisRepository.saveRecord(record)
            record
        }
    }

    override suspend fun syncWithBackendWithConsent(
        inspection: AudioInspectionMetadata,
        userConfirmedConsent: Boolean,
        onStageChanged: (AnalysisPipelineStage) -> Unit
    ): Result<AnalysisRecord> = runMutex.withLock {
        if (!userConfirmedConsent) {
            return@withLock Result.failure(
                SecurityException("User did not approve explicit cloud upload consent.")
            )
        }
        onStageChanged(AnalysisPipelineStage.AI_INFERENCE)
        val cloudResult = backendSyncClient.analyzeAudioWithExplicitConsent(
            inspection = inspection,
            userConfirmedConsent = true
        )
        cloudResult.onSuccess { record ->
            onStageChanged(AnalysisPipelineStage.PERSISTING)
            analysisRepository.saveRecord(record)
        }
        cloudResult
    }
}

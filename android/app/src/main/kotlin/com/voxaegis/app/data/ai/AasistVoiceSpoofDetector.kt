package com.voxaegis.app.data.ai

import com.voxaegis.app.domain.audio.ModelInferenceEngine
import com.voxaegis.app.domain.audio.VoiceSpoofDetector
import com.voxaegis.app.domain.model.AudioSegmentWindow
import com.voxaegis.app.domain.model.SegmentSpoofPrediction
import com.voxaegis.app.domain.model.SpoofDetectionResult
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Interprets AASIST raw output logits consistently with `backend/app/services/aasist_detector.py`:
 * - logits[0]: spoof logit
 * - logits[1]: bonafide logit
 * - margin = bonafideLogit - spoofLogit (higher favors bona fide, <= -1.5 indicates spoof artifacts)
 * Conservative aggregation monitors both mean and min segment margin so partial deepfake splices are preserved.
 */
@Singleton
class AasistVoiceSpoofDetector @Inject constructor(
    private val engine: ModelInferenceEngine
) : VoiceSpoofDetector {

    override suspend fun detectSegments(
        segments: List<AudioSegmentWindow>,
        bonafideMarginHigh: Float,
        spoofMarginLow: Float
    ): SpoofDetectionResult {
        require(segments.isNotEmpty()) { "At least one preprocessed audio window is required." }

        val desc = engine.descriptor
        val startMs = System.currentTimeMillis()
        if (!engine.isReady()) {
            return SpoofDetectionResult(
                modelId = desc.id,
                modelName = desc.name,
                modelVersion = desc.version,
                modelReady = false,
                aggregateBonafideLogit = 0f,
                aggregateSpoofLogit = 0f,
                aggregateLogitMargin = 0f,
                minSegmentLogitMargin = 0f,
                verdict = "inconclusive",
                inferenceLatencyMs = System.currentTimeMillis() - startMs,
                segments = emptyList(),
                scoreDescription = SCORE_DESCRIPTION,
                notes = listOf("Bundled AASIST ONNX model could not be initialized on this runtime."),
                errorMessage = "On-device AASIST ONNX runtime unavailable."
            )
        }

        val predictions = mutableListOf<SegmentSpoofPrediction>()
        var sumBf = 0.0
        var sumSp = 0.0
        var sumMargin = 0.0
        var minMargin = Float.MAX_VALUE

        for (seg in segments) {
            val (spoofLogit, bonafideLogit) = engine.runWindowInference(seg.waveform16k)
            val margin = bonafideLogit - spoofLogit
            val verdict = classifyMargin(margin, bonafideMarginHigh, spoofMarginLow)
            predictions += SegmentSpoofPrediction(
                segmentIndex = seg.index,
                startSec = seg.startSec,
                endSec = seg.endSec,
                bonafideLogit = bonafideLogit,
                spoofLogit = spoofLogit,
                logitMargin = margin,
                verdict = verdict,
                isPadded = seg.isPadded
            )
            sumBf += bonafideLogit
            sumSp += spoofLogit
            sumMargin += margin
            if (margin < minMargin) minMargin = margin
        }

        val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val count = predictions.size.toFloat()
        val meanBf = (sumBf / count).toFloat()
        val meanSp = (sumSp / count).toFloat()
        val meanMargin = (sumMargin / count).toFloat()

        val notes = mutableListOf<String>()
        val overallVerdict = if (minMargin <= spoofMarginLow && meanMargin > spoofMarginLow) {
            notes += "Localized synthetic acoustic patterns spotted in segment(s) (min margin=${"%.2f".format(minMargin)}, mean=${"%.2f".format(meanMargin)})."
            "spoof_suspicious"
        } else {
            classifyMargin(meanMargin, bonafideMarginHigh, spoofMarginLow)
        }

        if (segments.any { it.isPadded }) {
            notes += "Short clip or final tail was repeat-padded to 64,600 samples matching AASIST protocol."
        }

        return SpoofDetectionResult(
            modelId = desc.id,
            modelName = desc.name,
            modelVersion = desc.version,
            modelReady = true,
            aggregateBonafideLogit = meanBf,
            aggregateSpoofLogit = meanSp,
            aggregateLogitMargin = meanMargin,
            minSegmentLogitMargin = minMargin,
            verdict = overallVerdict,
            inferenceLatencyMs = latencyMs,
            segments = predictions,
            scoreDescription = SCORE_DESCRIPTION,
            notes = notes
        )
    }

    companion object {
        const val SCORE_DESCRIPTION =
            "Uncalibrated AASIST logit margin (bonafide_logit - spoof_logit). Positive favors bona fide speech; negative indicates spoof artifacts. NOT a probability of fraud."

        fun classifyMargin(
            margin: Float,
            bonafideHigh: Float = 1.5f,
            spoofLow: Float = -1.5f
        ): String = when {
            margin >= bonafideHigh -> "bona_fide"
            margin <= spoofLow -> "spoof_suspicious"
            else -> "inconclusive"
        }
    }
}

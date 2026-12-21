package com.voxaegis.app.data.audio

import com.voxaegis.app.domain.audio.AudioQualityAnalyzer
import com.voxaegis.app.domain.model.AudioQualityMetrics
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Signal quality diagnostics aligned with `ml/preprocessing/audio_pipeline.py:assess_audio_quality`.
 * Evaluates RMS dBFS, clipping ratio, 25 ms/10 ms frame energy silence ratio, and 90th-vs-15th SNR dB.
 */
class DefaultAudioQualityAnalyzer @Inject constructor() : AudioQualityAnalyzer {

    override fun analyze(
        mono16kWaveform: FloatArray,
        sampleRateTarget: Int,
        originalSampleRate: Int,
        originalChannels: Int
    ): AudioQualityMetrics {
        if (mono16kWaveform.isEmpty()) {
            return AudioQualityMetrics(
                durationSec = 0f,
                sampleRateOriginal = originalSampleRate,
                channelsOriginal = originalChannels,
                sampleRateTarget = sampleRateTarget,
                rmsDbfs = -160f,
                peakAmplitude = 0f,
                clippingRatio = 0f,
                silenceRatio = 1f,
                activeSpeechSec = 0f,
                estimatedSnrDb = 0f,
                isSilent = true,
                isClipped = false,
                isLowQuality = true,
                qualityLabel = "Near-Silent",
                warnings = listOf("Audio waveform contains zero samples.")
            )
        }

        val durationSec = mono16kWaveform.size.toFloat() / sampleRateTarget.toFloat()
        var peakAmp = 0f
        var sumSq = 0.0
        var clippedCount = 0

        for (v in mono16kWaveform) {
            val av = abs(v)
            if (av > peakAmp) peakAmp = av
            if (av >= 0.99f) clippedCount++
            sumSq += (v.toDouble() * v.toDouble())
        }

        val rms = sqrt(sumSq / mono16kWaveform.size).toFloat()
        val rmsDbfs = (20.0 * log10(max(rms.toDouble(), 1e-8))).toFloat()
        val clippingRatio = clippedCount.toFloat() / mono16kWaveform.size.toFloat()

        // 25 ms frames, 10 ms hop matching ml/preprocessing/audio_pipeline.py
        val frameLen = max(1, (0.025 * sampleRateTarget).toInt())
        val hopLen = max(1, (0.010 * sampleRateTarget).toInt())
        val frameDbList = ArrayList<Float>()

        if (mono16kWaveform.size >= frameLen) {
            var start = 0
            while (start + frameLen <= mono16kWaveform.size) {
                var fSq = 0.0
                for (i in start until start + frameLen) {
                    val sample = mono16kWaveform[i].toDouble()
                    fSq += sample * sample
                }
                val fRms = sqrt(fSq / frameLen)
                frameDbList.add((20.0 * log10(max(fRms, 1e-8))).toFloat())
                start += hopLen
            }
        } else {
            frameDbList.add(rmsDbfs)
        }

        val maxFrameDb = frameDbList.maxOrNull() ?: -160f
        val dynamicThreshold = if (maxFrameDb > -55f) max(-50f, maxFrameDb - 30f) else -50f
        val cutoff = max(-52f, minOf(-38f, dynamicThreshold))
        val silentFrames = frameDbList.count { it < cutoff }
        val silenceRatio = silentFrames.toFloat() / frameDbList.size.toFloat()
        val activeSpeechSec = durationSec * (1f - silenceRatio)

        val sortedDb = frameDbList.sorted()
        val signalDb = percentile(sortedDb, 90.0)
        val noiseDb = percentile(sortedDb, 15.0)
        val estimatedSnrDb = max(0f, signalDb - noiseDb)

        val warnings = mutableListOf<String>()
        val isSilent = rmsDbfs < -52f || activeSpeechSec < 0.4f
        val isClipped = clippingRatio > MAX_CLIPPING_RATIO
        val isLowSnr = estimatedSnrDb < MIN_SNR_DB && !isSilent

        if (isSilent) {
            warnings += "Audio is near-silent (RMS ${"%.1f".format(rmsDbfs)} dBFS, active speech ${"%.2f".format(activeSpeechSec)}s)."
        }
        if (isClipped) {
            warnings += "Significant waveform clipping detected (${"%.2f".format(clippingRatio * 100f)}% samples >= 0.99)."
        }
        if (isLowSnr) {
            warnings += "Low signal-to-noise contrast (estimated SNR ${"%.1f".format(estimatedSnrDb)} dB < ${MIN_SNR_DB} dB)."
        }
        if (originalSampleRate in 1 until sampleRateTarget) {
            warnings += "Original sample rate was $originalSampleRate Hz (< $sampleRateTarget Hz); upsampling cannot recover lost high-frequency artifacts."
        }
        if (activeSpeechSec < MIN_SPEECH_DURATION_SEC && !isSilent) {
            warnings += "Active speech duration (${"%.2f".format(activeSpeechSec)}s) is below reliability threshold (${MIN_SPEECH_DURATION_SEC}s)."
        }

        val isLowQuality = isSilent || isClipped || isLowSnr || activeSpeechSec < MIN_SPEECH_DURATION_SEC
        val qualityLabel = when {
            isSilent -> "Near-Silent"
            isLowQuality -> "Degraded"
            else -> "Reliable"
        }

        return AudioQualityMetrics(
            durationSec = durationSec,
            sampleRateOriginal = originalSampleRate,
            channelsOriginal = originalChannels,
            sampleRateTarget = sampleRateTarget,
            rmsDbfs = rmsDbfs,
            peakAmplitude = peakAmp,
            clippingRatio = clippingRatio,
            silenceRatio = silenceRatio,
            activeSpeechSec = activeSpeechSec,
            estimatedSnrDb = estimatedSnrDb,
            isSilent = isSilent,
            isClipped = isClipped,
            isLowQuality = isLowQuality,
            qualityLabel = qualityLabel,
            warnings = warnings
        )
    }

    private fun percentile(sorted: List<Float>, p: Double): Float {
        if (sorted.isEmpty()) return 0f
        if (sorted.size == 1) return sorted[0]
        val rank = (p / 100.0) * (sorted.size - 1)
        val lo = rank.toInt()
        val hi = minOf(sorted.size - 1, lo + 1)
        val frac = (rank - lo).toFloat()
        return sorted[lo] + frac * (sorted[hi] - sorted[lo])
    }

    companion object {
        const val MIN_SNR_DB = 8.0f
        const val MAX_CLIPPING_RATIO = 0.05f
        const val MIN_SPEECH_DURATION_SEC = 1.5f
    }
}

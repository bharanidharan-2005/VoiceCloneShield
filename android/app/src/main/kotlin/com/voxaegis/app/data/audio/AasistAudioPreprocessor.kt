package com.voxaegis.app.data.audio

import com.voxaegis.app.core.model.SupportedAudioFormat
import com.voxaegis.app.domain.audio.AudioPreprocessor
import com.voxaegis.app.domain.audio.AudioQualityAnalyzer
import com.voxaegis.app.domain.model.AudioInspectionMetadata
import com.voxaegis.app.domain.model.AudioSegmentWindow
import com.voxaegis.app.domain.model.DecodedPcmAudio
import com.voxaegis.app.domain.model.PreprocessedAudioResult
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.min

/**
 * Prepares decoded audio for AASIST ONNX inference matching `ml/preprocessing/audio_pipeline.py`:
 * - Channel mixdown -> mono
 * - Resample -> 16,000 Hz
 * - Amplitude clamp -> [-1.0, 1.0]
 * - Overlapping segmentation -> 64,600 samples (4.0375s) window, 16,000 samples (1.0s) hop, repeat-tile tail pad
 */
class AasistAudioPreprocessor @Inject constructor(
    private val qualityAnalyzer: AudioQualityAnalyzer
) : AudioPreprocessor {

    override fun preprocess(
        decoded: DecodedPcmAudio,
        inspection: AudioInspectionMetadata
    ): PreprocessedAudioResult {
        val steps = mutableListOf<String>()
        val format = inspection.detectedFormat ?: SupportedAudioFormat.WAV
        steps += "container_verified=${format.label} (${decoded.codecName})"

        // 1. Mixdown multi-channel interleaved PCM -> mono
        val monoOriginal = mixToMono(decoded.interleavedSamples, decoded.channels)
        steps += if (decoded.channels > 1) {
            "channel_mixdown: averaged ${decoded.channels} channels to mono"
        } else {
            "channel_check: already mono"
        }

        // 2. Resample -> 16,000 Hz
        val waveform16k = if (decoded.sampleRateHz == AASIST_TARGET_SAMPLE_RATE) {
            steps += "sample_rate_check: already $AASIST_TARGET_SAMPLE_RATE Hz"
            monoOriginal
        } else {
            steps += "resample: ${decoded.sampleRateHz} Hz -> $AASIST_TARGET_SAMPLE_RATE Hz"
            resampleLinear(monoOriginal, decoded.sampleRateHz, AASIST_TARGET_SAMPLE_RATE)
        }

        if (waveform16k.isEmpty()) {
            throw IllegalArgumentException("Decoded waveform is empty after preprocessing.")
        }

        val durationSec = waveform16k.size.toFloat() / AASIST_TARGET_SAMPLE_RATE.toFloat()
        if (durationSec < MIN_DURATION_SEC) {
            throw IllegalArgumentException(
                "Audio duration (${"%.2f".format(durationSec)}s) is shorter than minimum required ($MIN_DURATION_SEC s)."
            )
        }
        if (decoded.truncatedAtMaxDuration) {
            steps += "memory_bound: truncated decoded stream at ${"%.0f".format(durationSec)}s max window"
        }

        // 3. Amplitude clamp [-1.0, 1.0] (matching audio_pipeline.py lines 285-288)
        var maxAbs = 0f
        for (sample in waveform16k) {
            val av = abs(sample)
            if (av > maxAbs) maxAbs = av
        }
        val clamped16k = if (maxAbs > 1.0f) {
            steps += "amplitude_clamp: clamped peak ${"%.3f".format(maxAbs)} to [-1.0, 1.0]"
            FloatArray(waveform16k.size) { i -> waveform16k[i].coerceIn(-1.0f, 1.0f) }
        } else {
            waveform16k
        }

        // 4. Signal quality check
        val quality = qualityAnalyzer.analyze(
            mono16kWaveform = clamped16k,
            sampleRateTarget = AASIST_TARGET_SAMPLE_RATE,
            originalSampleRate = decoded.sampleRateHz,
            originalChannels = decoded.channels
        )
        steps += "quality_check: ${quality.qualityLabel}, snr=${"%.1f".format(quality.estimatedSnrDb)}dB, active=${"%.2f".format(quality.activeSpeechSec)}s"

        // 5. Windowing into 64,600-sample windows with 16,000-sample hop + repeat padding
        val segments = segmentWaveform(clamped16k, AASIST_TARGET_SAMPLE_RATE)
        steps += "segmentation: ${segments.size} AASIST windows (64,600 samples / 16,000 hop)"

        return PreprocessedAudioResult(
            format = format,
            sampleRateHz = AASIST_TARGET_SAMPLE_RATE,
            durationSec = durationSec,
            quality = quality,
            segments = segments,
            preprocessingSteps = steps
        )
    }

    companion object {
        const val AASIST_TARGET_SAMPLE_RATE = 16_000
        const val AASIST_WINDOW_SAMPLES = 64_600
        const val AASIST_HOP_SAMPLES = 16_000
        const val MIN_TAIL_SAMPLES = 12_800 // 0.8 s at 16 kHz matching audio_pipeline.py:418
        const val MIN_DURATION_SEC = 1.0f

        fun mixToMono(interleaved: FloatArray, channels: Int): FloatArray {
            if (channels <= 1) return interleaved
            val frames = interleaved.size / channels
            return FloatArray(frames) { f ->
                var acc = 0f
                val base = f * channels
                for (c in 0 until channels) {
                    acc += interleaved[base + c]
                }
                acc / channels.toFloat()
            }
        }

        fun resampleLinear(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
            if (srcRate <= 0 || dstRate <= 0 || input.isEmpty()) return input
            if (srcRate == dstRate) return input
            val outLen = ((input.size.toLong() * dstRate.toLong()) / srcRate.toLong()).toInt().coerceAtLeast(1)
            val ratio = (srcRate.toDouble() / dstRate.toDouble())
            val lastIdx = input.size - 1
            return FloatArray(outLen) { i ->
                val srcPos = i * ratio
                val idx0 = srcPos.toInt().coerceIn(0, lastIdx)
                val idx1 = min(lastIdx, idx0 + 1)
                val frac = (srcPos - idx0).toFloat()
                input[idx0] + frac * (input[idx1] - input[idx0])
            }
        }

        fun padRepeatToLength(waveform: FloatArray, targetLen: Int = AASIST_WINDOW_SAMPLES): FloatArray {
            if (waveform.isEmpty()) throw IllegalArgumentException("Cannot pad empty waveform.")
            if (waveform.size >= targetLen) return waveform.copyOf(targetLen)
            val out = FloatArray(targetLen)
            var offset = 0
            while (offset < targetLen) {
                val copyLen = min(waveform.size, targetLen - offset)
                System.arraycopy(waveform, 0, out, offset, copyLen)
                offset += copyLen
            }
            return out
        }

        fun segmentWaveform(
            waveform: FloatArray,
            sampleRate: Int = AASIST_TARGET_SAMPLE_RATE
        ): List<AudioSegmentWindow> {
            val totalSamples = waveform.size
            if (totalSamples <= AASIST_WINDOW_SAMPLES) {
                val padded = padRepeatToLength(waveform, AASIST_WINDOW_SAMPLES)
                return listOf(
                    AudioSegmentWindow(
                        index = 0,
                        startSec = 0f,
                        endSec = totalSamples.toFloat() / sampleRate.toFloat(),
                        originalSamples = totalSamples,
                        paddedSamples = padded.size,
                        isPadded = totalSamples < AASIST_WINDOW_SAMPLES,
                        waveform16k = padded
                    )
                )
            }

            val segments = mutableListOf<AudioSegmentWindow>()
            var idx = 0
            var start = 0
            while (start < totalSamples) {
                val end = min(start + AASIST_WINDOW_SAMPLES, totalSamples)
                val origLen = end - start
                if (idx > 0 && origLen < MIN_TAIL_SAMPLES) break

                val slice = waveform.copyOfRange(start, end)
                val isPadded = origLen < AASIST_WINDOW_SAMPLES
                val modelChunk = if (isPadded) {
                    padRepeatToLength(slice, AASIST_WINDOW_SAMPLES)
                } else {
                    slice
                }
                segments += AudioSegmentWindow(
                    index = idx,
                    startSec = start.toFloat() / sampleRate.toFloat(),
                    endSec = end.toFloat() / sampleRate.toFloat(),
                    originalSamples = origLen,
                    paddedSamples = modelChunk.size,
                    isPadded = isPadded,
                    waveform16k = modelChunk
                )
                idx++
                if (end >= totalSamples) break
                start += AASIST_HOP_SAMPLES
            }
            return segments
        }
    }
}

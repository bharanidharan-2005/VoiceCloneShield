package com.voxaegis.app

import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.core.model.SupportedAudioFormat
import com.voxaegis.app.data.ai.AasistVoiceSpoofDetector
import com.voxaegis.app.data.ai.LocalRiskInterpreter
import com.voxaegis.app.data.audio.AasistAudioPreprocessor
import com.voxaegis.app.data.audio.DefaultAudioQualityAnalyzer
import com.voxaegis.app.data.audio.WavParseException
import com.voxaegis.app.data.audio.WavStreamDecoder
import com.voxaegis.app.domain.audio.ModelInferenceEngine
import com.voxaegis.app.domain.model.AudioInspectionMetadata
import com.voxaegis.app.domain.model.ModelDescriptor
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class Phase2AudioPipelineTest {

    @Test
    fun wavStreamDecoder_decodesStereoPcmAndRejectsInvalidHeaders() {
        val wavBytes = buildPcm16Wav(
            sampleRate = 48_000,
            channels = 2,
            durationSec = 2.0f,
            freqHz = 440f,
            amplitude = 0.5f
        )

        val header = WavStreamDecoder.inspectHeader(ByteArrayInputStream(wavBytes))
        assertEquals(48_000, header.sampleRateHz)
        assertEquals(2, header.channels)
        assertEquals(16, header.bitsPerSample)
        assertEquals(2.0f, header.durationSeconds, 0.02f)

        val decoded = WavStreamDecoder.decode(ByteArrayInputStream(wavBytes))
        assertEquals(48_000, decoded.sampleRateHz)
        assertEquals(2, decoded.channels)
        assertEquals(48_000 * 2 * 2, decoded.interleavedSamples.size)

        val badThrown = runCatching {
            WavStreamDecoder.decode(ByteArrayInputStream("NOT_A_WAV_FILE".toByteArray()))
        }.exceptionOrNull()
        assertTrue(badThrown is WavParseException)
    }

    @Test
    fun aasistAudioPreprocessor_resamplesMixesDownAndSegmentsCorrectly() {
        val wavBytes = buildPcm16Wav(
            sampleRate = 48_000,
            channels = 2,
            durationSec = 5.5f,
            freqHz = 320f,
            amplitude = 0.45f
        )
        val decoded = WavStreamDecoder.decode(ByteArrayInputStream(wavBytes))
        val inspection = AudioInspectionMetadata(
            uriString = "content://test/clip.wav",
            fileName = "clip.wav",
            sizeBytes = wavBytes.size.toLong(),
            detectedFormat = SupportedAudioFormat.WAV,
            declaredMimeType = "audio/wav",
            codecName = "PCM (16-bit)",
            durationSeconds = 5.5f,
            sampleRateHz = 48_000,
            channels = 2,
            bitDepth = 16,
            isReadable = true,
            isValid = true,
            validationMessage = "Valid"
        )

        val qualityAnalyzer = DefaultAudioQualityAnalyzer()
        val preprocessor = AasistAudioPreprocessor(qualityAnalyzer)
        val result = preprocessor.preprocess(decoded, inspection)

        assertEquals(16_000, result.sampleRateHz)
        assertEquals(5.5f, result.durationSec, 0.05f)
        // Windows with 64600 width, 16000 hop over 88000 samples: [0..64600], [16000..80600], [32000..88000] -> 3 windows
        assertEquals(3, result.segments.size)
        assertEquals(64_600, result.segments[0].waveform16k.size)
        assertFalse(result.segments[0].isPadded)
        assertTrue(result.segments[2].isPadded)
        assertFalse(result.quality.isSilent)
        assertTrue(result.quality.activeSpeechSec > 2.0f)

        // Near-silent check
        val silentWav = buildPcm16Wav(16_000, 1, 4.1f, 0f, 0.0001f)
        val silentDecoded = WavStreamDecoder.decode(ByteArrayInputStream(silentWav))
        val silentPre = preprocessor.preprocess(silentDecoded, inspection.copy(sampleRateHz = 16_000, channels = 1))
        assertTrue(silentPre.quality.isSilent)
    }

    @Test
    fun spoofDetectorAndRiskInterpreter_enforceQualityGatesAndSplicedAggregation() = runTest {
        val fakeEngine = object : ModelInferenceEngine {
            var callCount = 0
            var perCallOutputs = listOf(-2.0f to 3.0f, 3.5f to -2.5f) // seg0 bonafide (margin +5), seg1 spoof (margin -6)
            override val descriptor = ModelDescriptor(
                id = "test-aasist",
                name = "Test AASIST",
                version = "v1",
                architecture = "AASIST",
                expectedSampleRate = 16_000,
                expectedWindowSamples = 64_600,
                expectedHopSamples = 16_000,
                isBundledAssetReady = true,
                runtimeName = "Test",
                fileSizeBytes = 100L
            )
            override suspend fun isReady(): Boolean = true
            override suspend fun runWindowInference(windowSamples64600: FloatArray): Pair<Float, Float> {
                val out = perCallOutputs[callCount % perCallOutputs.size]
                callCount++
                return out
            }
        }

        val detector = AasistVoiceSpoofDetector(fakeEngine)
        val interpreter = LocalRiskInterpreter()
        val qualityAnalyzer = DefaultAudioQualityAnalyzer()
        val preprocessor = AasistAudioPreprocessor(qualityAnalyzer)

        val wavBytes = buildPcm16Wav(16_000, 1, 5.2f, 250f, 0.4f)
        val decoded = WavStreamDecoder.decode(ByteArrayInputStream(wavBytes))
        val meta = AudioInspectionMetadata(
            uriString = "content://test/splice.wav",
            fileName = "splice.wav",
            sizeBytes = wavBytes.size.toLong(),
            detectedFormat = SupportedAudioFormat.WAV,
            declaredMimeType = "audio/wav",
            codecName = "PCM",
            durationSeconds = 5.2f,
            sampleRateHz = 16_000,
            channels = 1,
            bitDepth = 16,
            isReadable = true,
            isValid = true,
            validationMessage = "Valid"
        )
        val preprocessed = preprocessor.preprocess(decoded, meta)
        // Ensure clean SNR for synthetic tone by injecting slightly modulated signal if needed
        val reliableQuality = preprocessed.quality.copy(
            isSilent = false,
            isLowQuality = false,
            qualityLabel = "Reliable",
            activeSpeechSec = 4.5f,
            estimatedSnrDb = 22.0f
        )

        val spoofResult = detector.detectSegments(preprocessed.segments)
        assertEquals("spoof_suspicious", spoofResult.verdict)

        val riskHigh = interpreter.interpret(spoofResult, reliableQuality)
        assertEquals(RiskLevel.HIGH_RISK, riskHigh.riskLevel)

        // Poor quality forces INCONCLUSIVE even on spoof verdict
        val degradedRisk = interpreter.interpret(spoofResult, reliableQuality.copy(isLowQuality = true, qualityLabel = "Degraded"))
        assertEquals(RiskLevel.INCONCLUSIVE, degradedRisk.riskLevel)

        // Silent audio forces INCONCLUSIVE
        val silentRisk = interpreter.interpret(spoofResult, reliableQuality.copy(isSilent = true, qualityLabel = "Near-Silent"))
        assertEquals(RiskLevel.INCONCLUSIVE, silentRisk.riskLevel)

        // Reliable bona fide
        fakeEngine.callCount = 0
        fakeEngine.perCallOutputs = listOf(-3.0f to 2.5f, -2.5f to 2.8f)
        val bfResult = detector.detectSegments(preprocessed.segments)
        assertEquals("bona_fide", bfResult.verdict)
        val riskLow = interpreter.interpret(bfResult, reliableQuality)
        assertEquals(RiskLevel.LOW_RISK, riskLow.riskLevel)
    }

    @Test
    fun magicBytesDetection_identifiesAllSixSupportedFormats() {
        assertEquals(SupportedAudioFormat.WAV, SupportedAudioFormat.detectFromMagicBytes("RIFF1234WAVE".toByteArray()))
        assertEquals(SupportedAudioFormat.FLAC, SupportedAudioFormat.detectFromMagicBytes("fLaC\u0000\u0000".toByteArray()))
        assertEquals(SupportedAudioFormat.OGG, SupportedAudioFormat.detectFromMagicBytes("OggS\u0000\u0002".toByteArray()))
        assertEquals(SupportedAudioFormat.M4A, SupportedAudioFormat.detectFromMagicBytes("\u0000\u0000\u0000 ftypM4A ".toByteArray()))
        assertEquals(SupportedAudioFormat.MP3, SupportedAudioFormat.detectFromMagicBytes("ID3\u0004\u0000\u0000".toByteArray()))
        assertEquals(SupportedAudioFormat.AAC, SupportedAudioFormat.detectFromMagicBytes(byteArrayOf(0xFF.toByte(), 0xF1.toByte(), 0x50, 0x80.toByte())))
        assertNull(SupportedAudioFormat.detectFromMagicBytes("NOT_AUDIO_GARBAGE".toByteArray()))
    }

    private fun buildPcm16Wav(
        sampleRate: Int,
        channels: Int,
        durationSec: Float,
        freqHz: Float,
        amplitude: Float
    ): ByteArray {
        val totalFrames = (sampleRate * durationSec).toInt()
        val dataBytes = totalFrames * channels * 2
        val baos = ByteArrayOutputStream(44 + dataBytes)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(36 + dataBytes)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(sampleRate * channels * 2)
        header.putShort((channels * 2).toShort())
        header.putShort(16)
        header.put("data".toByteArray())
        header.putInt(dataBytes)
        baos.write(header.array())

        val sampleBuf = ByteBuffer.allocate(channels * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until totalFrames) {
            // Envelope modulation every 0.5s so frame percentile SNR reflects speech-like modulation
            val gate = if ((i / (sampleRate / 2)) % 2 == 0) 1.0f else 0.05f
            val sampleVal = (sin(2.0 * PI * freqHz * i / sampleRate) * amplitude * gate * 32767.0).toInt()
                .coerceIn(-32768, 32767).toShort()
            sampleBuf.clear()
            for (c in 0 until channels) {
                sampleBuf.putShort(sampleVal)
            }
            baos.write(sampleBuf.array())
        }
        return baos.toByteArray()
    }
}

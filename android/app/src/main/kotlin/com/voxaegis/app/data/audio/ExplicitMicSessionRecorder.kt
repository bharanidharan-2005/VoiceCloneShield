package com.voxaegis.app.data.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.voxaegis.app.core.permissions.AppPermission
import com.voxaegis.app.core.permissions.PermissionManager
import com.voxaegis.app.domain.model.DecodedPcmAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Captures a single bounded 4.04-second microphone sample ONLY when the user has
 * explicitly granted RECORD_AUDIO and manually tapped a foreground check action.
 * Never runs in the background and never claims access to cellular call lines.
 */
@Singleton
class ExplicitMicSessionRecorder @Inject constructor(
    private val permissionManager: PermissionManager
) {

    @SuppressLint("MissingPermission")
    suspend fun recordSingleWindowIfPermitted(): Result<DecodedPcmAudio> = withContext(Dispatchers.IO) {
        if (!permissionManager.isGranted(AppPermission.MICROPHONE)) {
            return@withContext Result.failure(
                SecurityException("Microphone permission is not granted. Enable it explicitly first.")
            )
        }

        val targetSamples = AasistAudioPreprocessor.AASIST_WINDOW_SAMPLES // 64,600 (~4.04s)
        val minBuf = AudioRecord.getMinBufferSize(
            AasistAudioPreprocessor.AASIST_TARGET_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                AasistAudioPreprocessor.AASIST_TARGET_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        }.getOrElse { exc ->
            return@withContext Result.failure(IllegalStateException("Unable to initialize AudioRecord: ${exc.message}", exc))
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            return@withContext Result.failure(IllegalStateException("Microphone hardware failed to initialize on this device."))
        }

        val samples = FloatArray(targetSamples)
        val readBuf = ShortArray(2048)
        var captured = 0

        try {
            recorder.startRecording()
            while (captured < targetSamples && isActive) {
                val want = minOf(readBuf.size, targetSamples - captured)
                val read = recorder.read(readBuf, 0, want)
                if (read < 0) break
                for (i in 0 until read) {
                    samples[captured++] = readBuf[i] / 32768f
                }
            }
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }

        if (captured < AasistAudioPreprocessor.AASIST_TARGET_SAMPLE_RATE) {
            return@withContext Result.failure(
                IllegalStateException("Microphone captured less than 1.0 second of audio before stopping.")
            )
        }

        val finalSlice = if (captured == samples.size) samples else samples.copyOf(captured)
        Result.success(
            DecodedPcmAudio(
                interleavedSamples = finalSlice,
                sampleRateHz = AasistAudioPreprocessor.AASIST_TARGET_SAMPLE_RATE,
                channels = 1,
                bitDepth = 16,
                codecName = "Live MIC PCM (16-bit)",
                durationSeconds = finalSlice.size.toFloat() / 16_000f
            )
        )
    }
}

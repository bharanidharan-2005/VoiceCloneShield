package com.voxaegis.app.data.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import com.voxaegis.app.core.model.SupportedAudioFormat
import com.voxaegis.app.domain.audio.AudioDecoder
import com.voxaegis.app.domain.model.AudioInspectionMetadata
import com.voxaegis.app.domain.model.DecodedPcmAudio
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decodes WAV, MP3, M4A, AAC, FLAC, and OGG into bounded PCM float arrays:
 * 1) Fast streaming RIFF/WAVE decoder for standard PCM WAV.
 * 2) Android MediaExtractor + MediaCodec fallback for compressed codecs (MP3, M4A, AAC, FLAC, OGG).
 * Decoded audio is bounded to [MAX_DECODE_DURATION_SEC] so huge recordings never OOM.
 */
@Singleton
class HybridAudioDecoder @Inject constructor(
    @ApplicationContext private val context: Context
) : AudioDecoder {

    override suspend fun decodeUri(
        uriString: String,
        inspection: AudioInspectionMetadata
    ): DecodedPcmAudio = withContext(Dispatchers.IO) {
        val uri = Uri.parse(uriString)

        // Try direct streaming WAV parser first when WAV container
        if (inspection.detectedFormat == SupportedAudioFormat.WAV) {
            val wavResult = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    WavStreamDecoder.decode(stream, MAX_DECODE_DURATION_SEC)
                }
            }.getOrNull()
            if (wavResult != null) {
                return@withContext wavResult
            }
        }

        decodeViaMediaCodec(uri, inspection)
    }

    private fun decodeViaMediaCodec(
        uri: Uri,
        inspection: AudioInspectionMetadata
    ): DecodedPcmAudio {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var trackIndex = -1
            var trackFormat: MediaFormat? = null
            var trackMime = ""

            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    trackFormat = fmt
                    trackMime = mime
                    break
                }
            }

            if (trackIndex < 0 || trackFormat == null) {
                throw IOException("No audio stream found inside '${inspection.fileName}'.")
            }

            extractor.selectTrack(trackIndex)
            codec = try {
                MediaCodec.createDecoderByType(trackMime)
            } catch (exc: Exception) {
                throw IOException("Device hardware/software decoder unavailable for $trackMime: ${exc.message}", exc)
            }

            codec.configure(trackFormat, null, null, 0)
            codec.start()

            var sampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                16_000
            }
            var channels = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                1
            }
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            val maxInterleavedSamples = (MAX_DECODE_DURATION_SEC * sampleRate * channels).toInt().coerceAtLeast(16_000)
            val collected = ArrayList<Float>(minOf(maxInterleavedSamples, sampleRate * channels * 12))
            val bufferInfo = MediaCodec.BufferInfo()

            var inputDone = false
            var outputDone = false
            var truncated = false
            var safetyIterations = 0

            while (!outputDone && safetyIterations < 50_000) {
                safetyIterations++
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                            outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)
                        ) {
                            pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                    outIndex >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIndex)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val capLimit = (MAX_DECODE_DURATION_SEC * sampleRate * channels).toInt()
                            val chunk = outBuf.order(ByteOrder.LITTLE_ENDIAN)
                            if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                val floatBuf = chunk.asFloatBuffer()
                                while (floatBuf.hasRemaining()) {
                                    if (collected.size >= capLimit) {
                                        truncated = true
                                        break
                                    }
                                    val s = floatBuf.get()
                                    collected.add(if (s.isFinite()) s else 0f)
                                }
                            } else {
                                val shortBuf = chunk.asShortBuffer()
                                while (shortBuf.hasRemaining()) {
                                    if (collected.size >= capLimit) {
                                        truncated = true
                                        break
                                    }
                                    collected.add(shortBuf.get() / 32768f)
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (truncated || (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            if (collected.isEmpty()) {
                throw IOException("Decoded 0 PCM samples from '$trackMime'. File may be corrupted or empty.")
            }

            val samplesArray = collected.toFloatArray()
            val durationSec = samplesArray.size.toFloat() / (sampleRate * channels).toFloat()
            val bitDepth = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) 32 else 16

            return DecodedPcmAudio(
                interleavedSamples = samplesArray,
                sampleRateHz = sampleRate,
                channels = channels,
                bitDepth = bitDepth,
                codecName = trackMime.substringAfter("audio/").uppercase(),
                durationSeconds = durationSec,
                truncatedAtMaxDuration = truncated
            )
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    companion object {
        const val MAX_DECODE_DURATION_SEC = 180f
        private const val TIMEOUT_US = 10_000L
    }
}

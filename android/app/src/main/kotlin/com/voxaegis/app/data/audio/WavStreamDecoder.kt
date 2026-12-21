package com.voxaegis.app.data.audio

import com.voxaegis.app.domain.model.DecodedPcmAudio
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

data class WavHeaderInfo(
    val audioFormatCode: Int,
    val channels: Int,
    val sampleRateHz: Int,
    val bitsPerSample: Int,
    val dataSizeBytes: Long,
    val durationSeconds: Float,
    val codecName: String
)

class WavParseException(message: String) : IllegalArgumentException(message)

/**
 * Pure-Kotlin streaming RIFF/WAVE inspector & bounded PCM decoder.
 * Decodes PCM (8/16/24/32-bit int) and IEEE float (32-bit) up to [maxDurationSeconds]
 * without loading unbounded multi-hour files into memory.
 */
object WavStreamDecoder {

    private const val FORMAT_PCM = 1
    private const val FORMAT_IEEE_FLOAT = 3
    private const val FORMAT_EXTENSIBLE = 0xFFFE
    private const val DEFAULT_MAX_DURATION_SEC = 180f

    fun inspectHeader(stream: InputStream): WavHeaderInfo {
        val header = readExactOrNull(stream, 12) ?: throw WavParseException("WAV header is too short.")
        if (header[0] != 'R'.code.toByte() || header[1] != 'I'.code.toByte() ||
            header[2] != 'F'.code.toByte() || header[3] != 'F'.code.toByte() ||
            header[8] != 'W'.code.toByte() || header[9] != 'A'.code.toByte() ||
            header[10] != 'V'.code.toByte() || header[11] != 'E'.code.toByte()
        ) {
            throw WavParseException("Invalid RIFF/WAVE signature.")
        }

        var audioFormat = -1
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataSizeBytes = -1L

        while (true) {
            val chunkHeader = readExactOrNull(stream, 8) ?: break
            val chunkId = String(chunkHeader, 0, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(chunkHeader, 4, 4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .int
                .toLong() and 0xFFFFFFFFL

            if (chunkId == "fmt ") {
                if (chunkSize < 16 || chunkSize > 1024) {
                    throw WavParseException("Corrupted WAV fmt chunk size: $chunkSize.")
                }
                val fmtBytes = readExactOrNull(stream, chunkSize.toInt())
                    ?: throw WavParseException("Truncated WAV fmt chunk.")
                val buf = ByteBuffer.wrap(fmtBytes).order(ByteOrder.LITTLE_ENDIAN)
                audioFormat = buf.short.toInt() and 0xFFFF
                channels = buf.short.toInt() and 0xFFFF
                sampleRate = buf.int
                buf.int // byteRate
                buf.short // blockAlign
                bitsPerSample = buf.short.toInt() and 0xFFFF
                if (audioFormat == FORMAT_EXTENSIBLE && fmtBytes.size >= 40) {
                    audioFormat = ByteBuffer.wrap(fmtBytes, 24, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
                }
                if (chunkSize % 2L == 1L) skipExact(stream, 1L)
            } else if (chunkId == "data") {
                dataSizeBytes = chunkSize
                break
            } else {
                val skipCount = chunkSize + (chunkSize % 2L)
                skipExact(stream, skipCount)
            }
        }

        if (audioFormat == -1 || channels <= 0 || sampleRate <= 0 || bitsPerSample <= 0) {
            throw WavParseException("Missing or invalid WAV fmt chunk parameters.")
        }
        if (dataSizeBytes < 0) {
            throw WavParseException("Missing WAV data chunk.")
        }

        val bytesPerFrame = channels * (bitsPerSample / 8)
        if (bytesPerFrame <= 0) {
            throw WavParseException("Unsupported WAV bit depth: $bitsPerSample.")
        }
        val totalFrames = dataSizeBytes / bytesPerFrame
        val durationSec = totalFrames.toFloat() / sampleRate.toFloat()
        val codec = when (audioFormat) {
            FORMAT_PCM -> "PCM ($bitsPerSample-bit)"
            FORMAT_IEEE_FLOAT -> "IEEE Float ($bitsPerSample-bit)"
            else -> "WAV Codec 0x${audioFormat.toString(16)}"
        }

        return WavHeaderInfo(
            audioFormatCode = audioFormat,
            channels = channels,
            sampleRateHz = sampleRate,
            bitsPerSample = bitsPerSample,
            dataSizeBytes = dataSizeBytes,
            durationSeconds = durationSec,
            codecName = codec
        )
    }

    fun isStandardPcmFormat(info: WavHeaderInfo): Boolean {
        return (info.audioFormatCode == FORMAT_PCM && info.bitsPerSample in setOf(8, 16, 24, 32)) ||
            (info.audioFormatCode == FORMAT_IEEE_FLOAT && info.bitsPerSample == 32)
    }

    fun decode(stream: InputStream, maxDurationSeconds: Float = DEFAULT_MAX_DURATION_SEC): DecodedPcmAudio {
        val info = inspectHeader(stream)
        if (!isStandardPcmFormat(info)) {
            throw WavParseException("Non-PCM WAV codec (${info.codecName}) requires platform MediaCodec fallback.")
        }
        if (info.dataSizeBytes == 0L) {
            throw WavParseException("WAV data chunk is empty (0 audio frames).")
        }

        val bytesPerSample = info.bitsPerSample / 8
        val bytesPerFrame = info.channels * bytesPerSample
        val totalFrames = (info.dataSizeBytes / bytesPerFrame).coerceAtLeast(0L)
        val maxFrames = (maxDurationSeconds * info.sampleRateHz).toLong().coerceAtLeast(1L)
        val framesToRead = min(totalFrames, maxFrames).toInt()
        val truncated = totalFrames > maxFrames

        val outSamples = FloatArray(framesToRead * info.channels)
        val bufferFrames = 4096
        val byteBuf = ByteArray(bufferFrames * bytesPerFrame)
        var framesRead = 0
        var outIndex = 0

        while (framesRead < framesToRead) {
            val wantFrames = min(bufferFrames, framesToRead - framesRead)
            val wantBytes = wantFrames * bytesPerFrame
            val got = readAtMost(stream, byteBuf, wantBytes)
            val gotFrames = got / bytesPerFrame
            if (gotFrames == 0) break

            val sampleCount = gotFrames * info.channels
            var byteOffset = 0
            for (s in 0 until sampleCount) {
                val sample = when {
                    info.audioFormatCode == FORMAT_IEEE_FLOAT && info.bitsPerSample == 32 -> {
                        val bits = (byteBuf[byteOffset].toInt() and 0xFF) or
                            ((byteBuf[byteOffset + 1].toInt() and 0xFF) shl 8) or
                            ((byteBuf[byteOffset + 2].toInt() and 0xFF) shl 16) or
                            ((byteBuf[byteOffset + 3].toInt() and 0xFF) shl 24)
                        val v = java.lang.Float.intBitsToFloat(bits)
                        if (v.isFinite()) v else 0f
                    }
                    info.bitsPerSample == 8 -> {
                        ((byteBuf[byteOffset].toInt() and 0xFF) - 128) / 128f
                    }
                    info.bitsPerSample == 16 -> {
                        val lo = byteBuf[byteOffset].toInt() and 0xFF
                        val hi = byteBuf[byteOffset + 1].toInt()
                        ((hi shl 8) or lo) / 32768f
                    }
                    info.bitsPerSample == 24 -> {
                        val b0 = byteBuf[byteOffset].toInt() and 0xFF
                        val b1 = byteBuf[byteOffset + 1].toInt() and 0xFF
                        val b2 = byteBuf[byteOffset + 2].toInt()
                        ((b2 shl 16) or (b1 shl 8) or b0) / 8388608f
                    }
                    info.bitsPerSample == 32 -> {
                        val v = (byteBuf[byteOffset].toInt() and 0xFF) or
                            ((byteBuf[byteOffset + 1].toInt() and 0xFF) shl 8) or
                            ((byteBuf[byteOffset + 2].toInt() and 0xFF) shl 16) or
                            ((byteBuf[byteOffset + 3].toInt() and 0xFF) shl 24)
                        v / 2147483648f
                    }
                    else -> 0f
                }
                outSamples[outIndex++] = sample
                byteOffset += bytesPerSample
            }
            framesRead += gotFrames
        }

        if (outIndex == 0) {
            throw WavParseException("Decoded 0 valid audio samples from WAV stream.")
        }

        val finalSamples = if (outIndex == outSamples.size) outSamples else outSamples.copyOf(outIndex)
        return DecodedPcmAudio(
            interleavedSamples = finalSamples,
            sampleRateHz = info.sampleRateHz,
            channels = info.channels,
            bitDepth = info.bitsPerSample,
            codecName = info.codecName,
            durationSeconds = info.durationSeconds,
            truncatedAtMaxDuration = truncated
        )
    }

    private fun readExactOrNull(stream: InputStream, count: Int): ByteArray? {
        val buf = ByteArray(count)
        val got = readAtMost(stream, buf, count)
        return if (got < count) null else buf
    }

    private fun readAtMost(stream: InputStream, dest: ByteArray, length: Int): Int {
        var total = 0
        while (total < length) {
            val read = stream.read(dest, total, length - total)
            if (read <= 0) break
            total += read
        }
        return total
    }

    private fun skipExact(stream: InputStream, count: Long) {
        var remaining = count
        val scratch = ByteArray(2048)
        while (remaining > 0) {
            val skipped = stream.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                val read = stream.read(scratch, 0, min(scratch.size.toLong(), remaining).toInt())
                if (read < 0) throw EOFException("Unexpected end of WAV stream while skipping chunk.")
                remaining -= read
            }
        }
    }
}

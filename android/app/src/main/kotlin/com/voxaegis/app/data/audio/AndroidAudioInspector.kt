package com.voxaegis.app.data.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.voxaegis.app.core.model.SupportedAudioFormat
import com.voxaegis.app.domain.audio.AudioInspector
import com.voxaegis.app.domain.model.AudioInspectionMetadata
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidAudioInspector @Inject constructor(
    @ApplicationContext private val context: Context
) : AudioInspector {

    override suspend fun inspectUri(uriString: String): AudioInspectionMetadata = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            ?: return@withContext invalidMetadata(uriString, "unknown", 0L, null, "Invalid audio URI.")

        val resolver = context.contentResolver
        val declaredMime = runCatching { resolver.getType(uri) }.getOrNull()
        var displayName = uri.lastPathSegment ?: "audio_recording"
        var sizeBytes = 0L

        runCatching {
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameCol = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeCol = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameCol >= 0) displayName = cursor.getString(nameCol) ?: displayName
                    if (sizeCol >= 0 && !cursor.isNull(sizeCol)) sizeBytes = cursor.getLong(sizeCol)
                }
            }
        }

        if (sizeBytes <= 0L) {
            runCatching {
                resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0L) sizeBytes = afd.length
                }
            }
        }

        // Verify readability & inspect binary magic header (never trust filename/MIME alone)
        val header = ByteArray(1024)
        var headerRead = 0
        val readable = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                headerRead = stream.read(header)
                if (sizeBytes <= 0L && headerRead > 0) {
                    // Stream-count unknown-length SAF providers up to limit + 1
                    var total = headerRead.toLong()
                    val buf = ByteArray(8192)
                    while (total <= MAX_AUDIO_BYTES) {
                        val n = stream.read(buf)
                        if (n <= 0) break
                        total += n
                    }
                    sizeBytes = total
                }
            } ?: return@runCatching false
            true
        }.getOrDefault(false)

        if (!readable) {
            return@withContext invalidMetadata(
                uriString = uriString,
                fileName = displayName,
                sizeBytes = sizeBytes,
                declaredMime = declaredMime,
                message = "Unable to open or read the selected file."
            )
        }

        if (sizeBytes <= 0L || headerRead <= 0) {
            return@withContext invalidMetadata(
                uriString = uriString,
                fileName = displayName,
                sizeBytes = 0L,
                declaredMime = declaredMime,
                message = "Selected audio file is empty (0 bytes)."
            )
        }

        if (sizeBytes > MAX_AUDIO_BYTES) {
            return@withContext invalidMetadata(
                uriString = uriString,
                fileName = displayName,
                sizeBytes = sizeBytes,
                declaredMime = declaredMime,
                message = "Audio file exceeds the 25 MB limit."
            )
        }

        val slice = if (headerRead < header.size) header.copyOf(headerRead) else header
        val magicFormat = SupportedAudioFormat.detectFromMagicBytes(slice)
        val ext = displayName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        val extFormat = SupportedAudioFormat.fromExtensionOrMime(ext, declaredMime)
        val detectedFormat = magicFormat ?: extFormat

        if (magicFormat == null && extFormat == null) {
            return@withContext invalidMetadata(
                uriString = uriString,
                fileName = displayName,
                sizeBytes = sizeBytes,
                declaredMime = declaredMime,
                message = "Unsupported or unrecognized binary audio format. Select WAV, MP3, M4A, AAC, FLAC, or OGG."
            )
        }

        // Probe codec, duration, sampleRate, channels, and bitDepth
        var codecName = detectedFormat?.label ?: "Unknown"
        var durationSec: Float? = null
        var sampleRateHz: Int? = null
        var channels: Int? = null
        var bitDepth: Int? = null
        var inspectError: String? = null

        if (detectedFormat == SupportedAudioFormat.WAV) {
            runCatching {
                resolver.openInputStream(uri)?.use { stream ->
                    val wavInfo = WavStreamDecoder.inspectHeader(stream)
                    codecName = wavInfo.codecName
                    durationSec = wavInfo.durationSeconds
                    sampleRateHz = wavInfo.sampleRateHz
                    channels = wavInfo.channels
                    bitDepth = wavInfo.bitsPerSample
                }
            }.onFailure { err ->
                // Fall back to MediaExtractor below if WAV metadata is unusual
                inspectError = err.message
            }
        }

        if (durationSec == null || sampleRateHz == null || channels == null) {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, uri, null)
                var foundAudio = false
                for (i in 0 until extractor.trackCount) {
                    val trackFormat = extractor.getTrackFormat(i)
                    val trackMime = trackFormat.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (trackMime.startsWith("audio/")) {
                        foundAudio = true
                        codecName = trackMime.substringAfter("audio/").uppercase()
                        if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRateHz = trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
                            durationSec = trackFormat.getLong(MediaFormat.KEY_DURATION) / 1_000_000f
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                            trackFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)
                        ) {
                            bitDepth = when (trackFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)) {
                                AudioFormat.ENCODING_PCM_8BIT -> 8
                                AudioFormat.ENCODING_PCM_16BIT -> 16
                                AudioFormat.ENCODING_PCM_FLOAT -> 32
                                else -> bitDepth
                            }
                        }
                        inspectError = null
                        break
                    }
                }
                if (!foundAudio) {
                    inspectError = "Selected file contains no readable audio track."
                }
            } catch (exc: Exception) {
                if (inspectError == null) {
                    inspectError = exc.message ?: "Unable to read audio container track."
                }
            } finally {
                runCatching { extractor.release() }
            }

            if (durationSec == null) {
                val retriever = MediaMetadataRetriever()
                runCatching {
                    retriever.setDataSource(context, uri)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()
                        ?.let { ms -> durationSec = ms / 1000f }
                }
                runCatching { retriever.release() }
            }
        }

        val valid = when {
            inspectError != null -> false
            durationSec != null && durationSec!! <= 0f -> false
            durationSec != null && durationSec!! < MIN_DURATION_SEC -> false
            else -> true
        }

        val message = when {
            inspectError != null -> "Corrupted or unsupported audio container: $inspectError"
            durationSec != null && durationSec!! <= 0f -> "Audio track reports 0.0 seconds duration."
            durationSec != null && durationSec!! < MIN_DURATION_SEC ->
                "Audio duration (${"%.2f".format(durationSec)}s) is shorter than minimum $MIN_DURATION_SEC s."
            magicFormat == null ->
                "Extension suggests ${detectedFormat?.label}; decoder verification required during analysis."
            else ->
                "Inspected ${detectedFormat?.label} stream. Ready for on-device analysis."
        }

        AudioInspectionMetadata(
            uriString = uriString,
            fileName = displayName,
            sizeBytes = sizeBytes,
            detectedFormat = detectedFormat,
            declaredMimeType = declaredMime,
            codecName = codecName,
            durationSeconds = durationSec,
            sampleRateHz = sampleRateHz,
            channels = channels,
            bitDepth = bitDepth,
            isReadable = true,
            isValid = valid,
            validationMessage = message
        )
    }

    private fun invalidMetadata(
        uriString: String,
        fileName: String,
        sizeBytes: Long,
        declaredMime: String?,
        message: String
    ) = AudioInspectionMetadata(
        uriString = uriString,
        fileName = fileName,
        sizeBytes = sizeBytes,
        detectedFormat = null,
        declaredMimeType = declaredMime,
        codecName = "Unsupported",
        durationSeconds = null,
        sampleRateHz = null,
        channels = null,
        bitDepth = null,
        isReadable = false,
        isValid = false,
        validationMessage = message
    )

    companion object {
        const val MAX_AUDIO_BYTES = 25L * 1024L * 1024L
        const val MIN_DURATION_SEC = 1.0f
    }
}

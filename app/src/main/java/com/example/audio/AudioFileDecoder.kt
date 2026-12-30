package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Decodes user-selected audio files (MP3, WAV, M4A, FLAC, OGG, AAC) via Android MediaExtractor
 * and MediaCodec using zero-permission Storage Access Framework Uris.
 */
object AudioFileDecoder {
    // Cap in-memory stereo float PCM to ~180 seconds at 48 kHz to prevent OOM on long mixes
    private const val MAX_DECODED_FRAMES = 48_000 * 180

    suspend fun decodeUri(context: Context, uri: Uri): Result<DecodedAudioBuffer> =
        withContext(Dispatchers.IO) {
            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                extractor.setDataSource(context, uri, null)
                var audioTrackIndex = -1
                var inputFormat: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        inputFormat = fmt
                        break
                    }
                }
                if (audioTrackIndex < 0 || inputFormat == null) {
                    return@withContext Result.failure(IllegalArgumentException("No audio track found in selected file."))
                }

                extractor.selectTrack(audioTrackIndex)
                val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
                var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                var channelCount = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

                codec = MediaCodec.createDecoderByType(mime)
                codec.configure(inputFormat, null, null, 0)
                codec.start()

                val pcmShortsStream = ByteArrayOutputStream(256 * 1024)
                val bufferInfo = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                var decodedFrames = 0

                while (!outputDone && decodedFrames < MAX_DECODED_FRAMES) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(
                                        inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    inputDone = true
                                } else {
                                    val pts = extractor.sampleTime.coerceAtLeast(0L)
                                    codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val chunk = ByteArray(bufferInfo.size)
                                outBuf.get(chunk)
                                pcmShortsStream.write(chunk)
                                decodedFrames += bufferInfo.size / (2 * channelCount)
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }

                val rawBytes = pcmShortsStream.toByteArray()
                if (rawBytes.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException("Decoded audio was empty."))
                }

                val shortBuf = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                val totalShorts = shortBuf.remaining()
                val totalFrames = (totalShorts / channelCount).coerceAtMost(MAX_DECODED_FRAMES)
                val stereoFloats = FloatArray(totalFrames * 2)

                for (f in 0 until totalFrames) {
                    val base = f * channelCount
                    val left = shortBuf.get(base) / 32768f
                    val right = if (channelCount >= 2) shortBuf.get(base + 1) / 32768f else left
                    stereoFloats[f * 2] = left
                    stereoFloats[f * 2 + 1] = right
                }

                val displayName = resolveDisplayName(context, uri)
                val formatDesc = "${mime.substringAfter("audio/").uppercase()} • ${sampleRate / 1000f} kHz Stereo"
                Result.success(
                    DecodedAudioBuffer(
                        samples = stereoFloats,
                        sampleRate = sampleRate,
                        title = displayName,
                        subtitle = formatDesc
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                runCatching { extractor.release() }
            }
        }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Imported Audio"
    }
}

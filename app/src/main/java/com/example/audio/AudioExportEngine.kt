package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.example.audio.dsp.RebassDspProcessor
import com.example.model.ExportFormat
import com.example.model.RebassConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.roundToInt

/**
 * Offline mastering render and multi-format audio exporter.
 * Processes full audio through the active RebassDspProcessor (including speed/tempo resampling)
 * and writes valid, playable WAV, Native FLAC, M4A (AAC-LC), or M4R (AAC Ringtone) files.
 */
object AudioExportEngine {

    suspend fun exportToUri(
        context: Context,
        destinationUri: Uri,
        source: DecodedAudioBuffer,
        config: RebassConfig,
        format: ExportFormat,
        targetSampleRate: Int,
        onProgress: (Float, String) -> Unit
    ): Result<Long> = withContext(Dispatchers.IO) {
        try {
            onProgress(0.05f, "Resampling & preparing DSP chain…")
            val processedStereo = renderProcessedAudio(
                source = source,
                config = config,
                targetSampleRate = targetSampleRate
            ) { renderFraction ->
                onProgress(0.08f + renderFraction * 0.52f, "Applying Rebass DSP & 7-Band EQ…")
            }

            val bytesWritten = when (format) {
                ExportFormat.WAV -> {
                    onProgress(0.68f, "Writing lossless WAV PCM container…")
                    context.contentResolver.openOutputStream(destinationUri)?.use { os ->
                        writeWav(os, processedStereo, targetSampleRate)
                    } ?: error("Unable to open output stream for WAV export.")
                }
                ExportFormat.FLAC -> {
                    onProgress(0.68f, "Encoding Native FLAC lossless frames…")
                    context.contentResolver.openOutputStream(destinationUri)?.use { os ->
                        writeFlac(os, processedStereo, targetSampleRate) { p ->
                            onProgress(0.68f + p * 0.28f, "Encoding FLAC lossless stream…")
                        }
                    } ?: error("Unable to open output stream for FLAC export.")
                }
                ExportFormat.M4A, ExportFormat.M4R -> {
                    onProgress(0.65f, "Encoding ${format.displayName} (AAC-LC 256 kbps)…")
                    encodeAacToUri(
                        context = context,
                        destinationUri = destinationUri,
                        stereoSamples = processedStereo,
                        sampleRate = targetSampleRate
                    ) { p ->
                        onProgress(0.65f + p * 0.32f, "Muxing ${format.displayName} container…")
                    }
                }
            }

            onProgress(1.0f, "Export complete")
            Result.success(bytesWritten)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Resamples (for playbackSpeed + sample-rate conversion) and processes the entire track
     * through an isolated RebassDspProcessor instance.
     */
    fun renderProcessedAudio(
        source: DecodedAudioBuffer,
        config: RebassConfig,
        targetSampleRate: Int,
        onProgress: (Float) -> Unit = {}
    ): FloatArray {
        val speed = config.playbackSpeed.coerceIn(0.5f, 1.5f).toDouble()
        val rateRatio = (source.sampleRate.toDouble() / targetSampleRate.toDouble()) * speed
        val srcFrames = source.frameCount
        val outFrames = ((srcFrames / rateRatio).toInt()).coerceAtLeast(1)
        val outStereo = FloatArray(outFrames * 2)

        // Linear interpolation resample
        for (i in 0 until outFrames) {
            val srcPos = i * rateRatio
            val idx0 = srcPos.toInt().coerceIn(0, srcFrames - 1)
            val idx1 = (idx0 + 1).coerceAtMost(srcFrames - 1)
            val frac = (srcPos - idx0).toFloat()

            val l0 = source.samples[idx0 * 2]
            val r0 = source.samples[idx0 * 2 + 1]
            val l1 = source.samples[idx1 * 2]
            val r1 = source.samples[idx1 * 2 + 1]

            outStereo[i * 2] = l0 + (l1 - l0) * frac
            outStereo[i * 2 + 1] = r0 + (r1 - r0) * frac
        }

        // Run fresh DSP processor in blocks so progress updates smoothly
        val dsp = RebassDspProcessor(targetSampleRate)
        dsp.updateConfig(config)
        val blockSize = 4096
        val blockBuf = FloatArray(blockSize * 2)
        var cursor = 0
        while (cursor < outFrames) {
            val count = (outFrames - cursor).coerceAtMost(blockSize)
            System.arraycopy(outStereo, cursor * 2, blockBuf, 0, count * 2)
            dsp.processStereoInPlace(blockBuf, count)
            System.arraycopy(blockBuf, 0, outStereo, cursor * 2, count * 2)
            cursor += count
            onProgress(cursor.toFloat() / outFrames.toFloat())
        }
        return outStereo
    }

    /**
     * Writes a standard 16-bit Stereo RIFF/WAVE PCM file.
     */
    fun writeWav(outputStream: OutputStream, stereoSamples: FloatArray, sampleRate: Int): Long {
        val bos = BufferedOutputStream(outputStream, 65536)
        val channels = 2
        val bitsPerSample = 16
        val dataSize = stereoSamples.size * 2
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM fmt chunk size
        header.putShort(1) // AudioFormat = 1 (PCM)
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign.toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        bos.write(header.array())

        val chunkBytes = ByteArray(16384)
        var bytePos = 0
        for (sample in stereoSamples) {
            val pcm = (sample.coerceIn(-1f, 1f) * 32767f).roundToInt().coerceIn(-32768, 32767)
            chunkBytes[bytePos++] = (pcm and 0xFF).toByte()
            chunkBytes[bytePos++] = ((pcm ushr 8) and 0xFF).toByte()
            if (bytePos == chunkBytes.size) {
                bos.write(chunkBytes, 0, bytePos)
                bytePos = 0
            }
        }
        if (bytePos > 0) bos.write(chunkBytes, 0, bytePos)
        bos.flush()
        return 44L + dataSize.toLong()
    }

    /**
     * Encodes a standards-compliant lossless Native FLAC stream (`fLaC` + STREAMINFO with MD5
     * + 16-bit stereo VERBATIM frames with exact CRC-8 headers and CRC-16 footers).
     */
    fun writeFlac(
        outputStream: OutputStream,
        stereoSamples: FloatArray,
        sampleRate: Int,
        onProgress: (Float) -> Unit = {}
    ): Long {
        val totalFrames = stereoSamples.size / 2
        val pcm16 = ShortArray(stereoSamples.size) { i ->
            (stereoSamples[i].coerceIn(-1f, 1f) * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
        }

        // Compute MD5 of uncompressed interleaved little-endian 16-bit samples per FLAC spec
        val md5 = MessageDigest.getInstance("MD5")
        val mdChunk = ByteArray(16384)
        var mc = 0
        for (s in pcm16) {
            val v = s.toInt()
            mdChunk[mc++] = (v and 0xFF).toByte()
            mdChunk[mc++] = ((v ushr 8) and 0xFF).toByte()
            if (mc == mdChunk.size) {
                md5.update(mdChunk, 0, mc)
                mc = 0
            }
        }
        if (mc > 0) md5.update(mdChunk, 0, mc)
        val md5Bytes = md5.digest()

        val blockSize = 4096
        val bos = BufferedOutputStream(outputStream, 65536)
        var bytesWritten = 0L

        // 1. Magic "fLaC"
        bos.write(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))
        bytesWritten += 4

        // 2. METADATA_BLOCK_HEADER: last-metadata-block flag (1) | type STREAMINFO (0) = 0x80, length = 34
        bos.write(byteArrayOf(0x80.toByte(), 0x00, 0x00, 34))
        bytesWritten += 4

        // 3. STREAMINFO (34 bytes)
        val streamInfo = ByteArray(34)
        // Min/max block size = 4096 (0x1000)
        streamInfo[0] = ((blockSize ushr 8) and 0xFF).toByte()
        streamInfo[1] = (blockSize and 0xFF).toByte()
        streamInfo[2] = ((blockSize ushr 8) and 0xFF).toByte()
        streamInfo[3] = (blockSize and 0xFF).toByte()
        // Min/max frame size = 0 (unknown) -> bytes 4..9 remain 0
        // Sample rate (20 bits) | (channels - 1) (3 bits) | (bps - 1) (5 bits) | total samples (36 bits)
        val sr20 = sampleRate.toLong() and 0xFFFFFL
        val ch3 = 1L // 2 channels -> 2 - 1 = 1
        val bps5 = 15L // 16 bits -> 16 - 1 = 15
        val tot36 = totalFrames.toLong() and 0xFFFFFFFFFL
        streamInfo[10] = ((sr20 ushr 12) and 0xFF).toByte()
        streamInfo[11] = ((sr20 ushr 4) and 0xFF).toByte()
        streamInfo[12] = (((sr20 and 0xF) shl 4) or (ch3 shl 1) or ((bps5 ushr 4) and 0x1)).toByte()
        streamInfo[13] = (((bps5 and 0xF) shl 4) or ((tot36 ushr 32) and 0xF)).toByte()
        streamInfo[14] = ((tot36 ushr 24) and 0xFF).toByte()
        streamInfo[15] = ((tot36 ushr 16) and 0xFF).toByte()
        streamInfo[16] = ((tot36 ushr 8) and 0xFF).toByte()
        streamInfo[17] = (tot36 and 0xFF).toByte()
        System.arraycopy(md5Bytes, 0, streamInfo, 18, 16)
        bos.write(streamInfo)
        bytesWritten += 34

        // 4. Write FLAC Frames
        val srCode = when (sampleRate) {
            44100 -> 9
            48000 -> 10
            else -> 12 // 16-bit Hz follows
        }
        var frameNumber = 0L
        var sampleCursor = 0
        val frameOut = java.io.ByteArrayOutputStream(blockSize * 4 + 64)

        while (sampleCursor < totalFrames) {
            val currentBlock = (totalFrames - sampleCursor).coerceAtMost(blockSize)
            frameOut.reset()

            // Frame header
            frameOut.write(0xFF) // Sync high
            frameOut.write(0xF8) // Sync low + fixed-blocksize (0)
            val bsCode = if (currentBlock == 4096) 0xC else 0x7 // 0x7 = 16-bit (blocksize - 1) follows
            frameOut.write((bsCode shl 4) or srCode)
            // Channel assignment: 0x1 (Left/Right independent), sample size: 0x4 (16-bit), reserved: 0
            frameOut.write((0x1 shl 4) or (0x4 shl 1))
            writeUtf8UInt(frameOut, frameNumber)
            if (bsCode == 0x7) {
                val bm1 = currentBlock - 1
                frameOut.write((bm1 ushr 8) and 0xFF)
                frameOut.write(bm1 and 0xFF)
            }
            if (srCode == 12) {
                val srKhz = sampleRate / 1000
                frameOut.write(srKhz and 0xFF)
            }

            val headerBytes = frameOut.toByteArray()
            frameOut.write(crc8(headerBytes))

            // Subframe 0 (Left) & Subframe 1 (Right): VERBATIM (header byte = 0x02: 0 | 000001 | 0)
            // Subframe header 0x02 is byte-aligned! Each sample is 16-bit big-endian signed.
            frameOut.write(0x02)
            for (k in 0 until currentBlock) {
                val l = pcm16[(sampleCursor + k) * 2].toInt()
                frameOut.write((l ushr 8) and 0xFF)
                frameOut.write(l and 0xFF)
            }
            frameOut.write(0x02)
            for (k in 0 until currentBlock) {
                val r = pcm16[(sampleCursor + k) * 2 + 1].toInt()
                frameOut.write((r ushr 8) and 0xFF)
                frameOut.write(r and 0xFF)
            }

            // Frame footer: CRC-16 over entire frame bytes so far
            val frameWithoutCrc16 = frameOut.toByteArray()
            val c16 = crc16(frameWithoutCrc16)
            bos.write(frameWithoutCrc16)
            bos.write((c16 ushr 8) and 0xFF)
            bos.write(c16 and 0xFF)
            bytesWritten += frameWithoutCrc16.size + 2

            sampleCursor += currentBlock
            frameNumber++
            onProgress(sampleCursor.toFloat() / totalFrames.toFloat())
        }

        bos.flush()
        return bytesWritten
    }

    private fun writeUtf8UInt(out: java.io.ByteArrayOutputStream, value: Long) {
        when {
            value < 0x80L -> out.write(value.toInt())
            value < 0x800L -> {
                out.write((0xC0 or ((value ushr 6) and 0x1F).toInt()))
                out.write((0x80 or (value and 0x3F).toInt()))
            }
            value < 0x10000L -> {
                out.write((0xE0 or ((value ushr 12) and 0x0F).toInt()))
                out.write((0x80 or ((value ushr 6) and 0x3F).toInt()))
                out.write((0x80 or (value and 0x3F).toInt()))
            }
            else -> {
                out.write((0xF0 or ((value ushr 18) and 0x07).toInt()))
                out.write((0x80 or ((value ushr 12) and 0x3F).toInt()))
                out.write((0x80 or ((value ushr 6) and 0x3F).toInt()))
                out.write((0x80 or (value and 0x3F).toInt()))
            }
        }
    }

    private fun crc8(data: ByteArray): Int {
        var crc = 0
        for (b in data) {
            crc = crc xor (b.toInt() and 0xFF)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x80) != 0) ((crc shl 1) xor 0x07) and 0xFF else (crc shl 1) and 0xFF
            }
        }
        return crc
    }

    private fun crc16(data: ByteArray): Int {
        var crc = 0
        for (b in data) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) ((crc shl 1) xor 0x8005) and 0xFFFF else (crc shl 1) and 0xFFFF
            }
        }
        return crc
    }

    /**
     * Encodes processed stereo float PCM to AAC-LC in MPEG-4 container (.m4a or .m4r)
     * using Android's hardware/software MediaCodec + MediaMuxer, then copies to the SAF Uri.
     */
    private fun encodeAacToUri(
        context: Context,
        destinationUri: Uri,
        stereoSamples: FloatArray,
        sampleRate: Int,
        onProgress: (Float) -> Unit
    ): Long {
        val tempFile = File.createTempFile("subforge_export_", ".m4a", context.cacheDir)
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            val mime = MediaFormat.MIMETYPE_AUDIO_AAC
            val format = MediaFormat.createAudioFormat(mime, sampleRate, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 256_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            codec = MediaCodec.createEncoderByType(mime)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()

            val totalSamples = stereoSamples.size
            var sampleIdx = 0
            var inputDone = false
            var outputDone = false
            var totalFramesFed = 0L

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        val remaining = totalSamples - sampleIdx
                        if (remaining <= 0) {
                            val ptsUs = (totalFramesFed * 1_000_000L) / sampleRate
                            codec.queueInputBuffer(
                                inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            val maxSamples = (inBuf.capacity() / 2).coerceAtMost(remaining)
                            // Ensure even sample count (stereo pairs)
                            val count = maxSamples - (maxSamples % 2)
                            for (k in 0 until count) {
                                val pcm = (stereoSamples[sampleIdx + k].coerceIn(-1f, 1f) * 32767f)
                                    .roundToInt().coerceIn(-32768, 32767)
                                inBuf.put((pcm and 0xFF).toByte())
                                inBuf.put(((pcm ushr 8) and 0xFF).toByte())
                            }
                            val ptsUs = (totalFramesFed * 1_000_000L) / sampleRate
                            codec.queueInputBuffer(inIdx, 0, count * 2, ptsUs, 0)
                            sampleIdx += count
                            totalFramesFed += (count / 2)
                            onProgress(sampleIdx.toFloat() / totalSamples.toFloat())
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0 &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                            muxerStarted
                        ) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            runCatching { codec.stop() }
            runCatching { codec.release() }
            codec = null
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
            muxer = null

            val fileLength = tempFile.length()
            context.contentResolver.openOutputStream(destinationUri)?.use { os ->
                tempFile.inputStream().use { input -> input.copyTo(os, 32768) }
            } ?: error("Unable to write encoded audio to destination.")
            return fileLength
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            tempFile.delete()
        }
    }
}

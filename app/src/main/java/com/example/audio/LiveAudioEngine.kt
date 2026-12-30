package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import com.example.audio.dsp.FftAnalyzer
import com.example.audio.dsp.RebassDspProcessor
import com.example.model.RebassConfig
import com.example.model.SpectrumSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * Real-time audio playback & live microphone monitoring engine powered by AudioTrack,
 * AudioRecord, RebassDspProcessor, and 4096-point FftAnalyzer.
 */
class LiveAudioEngine {
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val dspProcessor = RebassDspProcessor(ReferenceTrackSynthesizer.DEFAULT_SAMPLE_RATE)
    private val fftAnalyzer = FftAnalyzer(fftSize = 4096, barCount = 48)

    @Volatile
    private var currentBuffer: DecodedAudioBuffer? = null

    @Volatile
    private var currentConfig: RebassConfig = RebassConfig()

    @Volatile
    private var playbackCursorFrame: Double = 0.0

    private var activeJob: Job? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isLiveListening = MutableStateFlow(false)
    val isLiveListening: StateFlow<Boolean> = _isLiveListening.asStateFlow()

    private val _playbackProgress = MutableStateFlow(0f)
    val playbackProgress: StateFlow<Float> = _playbackProgress.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _spectrum = MutableStateFlow(SpectrumSnapshot())
    val spectrum: StateFlow<SpectrumSnapshot> = _spectrum.asStateFlow()

    fun setAudioBuffer(buffer: DecodedAudioBuffer, autoPlay: Boolean = false) {
        stopAll()
        currentBuffer = buffer
        playbackCursorFrame = 0.0
        _playbackProgress.value = 0f
        _positionMs.value = 0L
        dspProcessor.updateSampleRate(buffer.sampleRate)
        dspProcessor.resetState()
        fftAnalyzer.reset()
        _spectrum.value = SpectrumSnapshot()
        if (autoPlay) {
            playTrack()
        }
    }

    fun updateConfig(config: RebassConfig) {
        currentConfig = config
        dspProcessor.updateConfig(config)
    }

    fun evaluateEqCurve(frequencies: FloatArray, includeRebass: Boolean = true): FloatArray {
        return FloatArray(frequencies.size) { i ->
            dspProcessor.evaluateResponseDb(frequencies[i], includeRebass)
        }
    }

    fun seekToFraction(fraction: Float) {
        val buf = currentBuffer ?: return
        val clamped = fraction.coerceIn(0f, 1f)
        playbackCursorFrame = clamped.toDouble() * buf.frameCount.coerceAtLeast(1)
        _playbackProgress.value = clamped
        _positionMs.value = (clamped * buf.durationMs).toLong()
    }

    fun togglePlayPause() {
        if (_isLiveListening.value) {
            stopAll()
            playTrack()
        } else if (_isPlaying.value) {
            pauseTrack()
        } else {
            playTrack()
        }
    }

    fun playTrack() {
        val buffer = currentBuffer ?: return
        stopAll()
        dspProcessor.updateSampleRate(buffer.sampleRate)
        _isPlaying.value = true

        activeJob = engineScope.launch {
            val sr = buffer.sampleRate
            val blockFrames = 1024
            val minBufBytes = AudioTrack.getMinBufferSize(
                sr,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_FLOAT
            ).coerceAtLeast(blockFrames * 2 * 4 * 2)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(max(minBufBytes, blockFrames * 8 * 2))
                    .build()
            }.getOrNull()

            val workBuf = FloatArray(blockFrames * 2)
            val totalFrames = buffer.frameCount.coerceAtLeast(1)
            val blockDurationMs = (blockFrames * 1000L) / sr

            try {
                track?.play()
                var frameCounter = 0

                while (isActive && _isPlaying.value) {
                    val speed = currentConfig.playbackSpeed.coerceIn(0.5f, 1.5f).toDouble()

                    // Fill stereo float block with live speed resampling (seamless loop)
                    for (i in 0 until blockFrames) {
                        var pos = playbackCursorFrame
                        if (pos >= totalFrames) {
                            pos %= totalFrames.toDouble()
                        }
                        val idx0 = pos.toInt().coerceIn(0, totalFrames - 1)
                        val idx1 = (idx0 + 1) % totalFrames
                        val frac = (pos - idx0).toFloat()

                        val l0 = buffer.samples[idx0 * 2]
                        val r0 = buffer.samples[idx0 * 2 + 1]
                        val l1 = buffer.samples[idx1 * 2]
                        val r1 = buffer.samples[idx1 * 2 + 1]

                        workBuf[i * 2] = l0 + (l1 - l0) * frac
                        workBuf[i * 2 + 1] = r0 + (r1 - r0) * frac

                        playbackCursorFrame = (pos + speed) % totalFrames.toDouble()
                    }

                    // Run real-time Rebass + Vocal Preservation + 7-Band EQ + Limiter DSP
                    dspProcessor.processStereoInPlace(workBuf, blockFrames)

                    // Feed processed audio into 4096-pt FFT analyzer
                    fftAnalyzer.pushInterleavedStereo(workBuf, blockFrames)

                    // Write to Android AudioTrack (or pace in headless/unit environments)
                    if (track != null && track.state == AudioTrack.STATE_INITIALIZED) {
                        track.write(workBuf, 0, workBuf.size, AudioTrack.WRITE_BLOCKING)
                    } else {
                        kotlinx.coroutines.delay(blockDurationMs.coerceAtLeast(16L))
                    }

                    // Emit UI telemetry (~22-30 fps)
                    frameCounter++
                    if (frameCounter % 2 == 0) {
                        val frac = (playbackCursorFrame / totalFrames.toDouble()).toFloat().coerceIn(0f, 1f)
                        _playbackProgress.value = frac
                        _positionMs.value = (frac * buffer.durationMs).toLong()
                        _spectrum.value = fftAnalyzer.computeSnapshot(
                            sampleRate = sr,
                            limiterGainReductionDb = dspProcessor.lastGainReductionDb
                        )
                    }
                }
            } finally {
                runCatching { track?.pause() }
                runCatching { track?.flush() }
                runCatching { track?.release() }
                _isPlaying.value = false
            }
        }
    }

    fun pauseTrack() {
        _isPlaying.value = false
        activeJob?.cancel()
        activeJob = null
    }

    /**
     * Starts Auto Rebass real-time live audio listening from the device microphone,
     * synthesizing a deep sub-bass layer in real time and outputting to headphones/speakers.
     * Caller MUST ensure RECORD_AUDIO permission is granted before calling.
     */
    @SuppressLint("MissingPermission")
    fun startLiveListening(onError: (String) -> Unit) {
        stopAll()
        val sr = 44100
        dspProcessor.updateSampleRate(sr)
        dspProcessor.resetState()
        fftAnalyzer.reset()
        _isLiveListening.value = true

        activeJob = engineScope.launch {
            val blockFrames = 1024
            val minRecBytes = AudioRecord.getMinBufferSize(
                sr,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minRecBytes <= 0) {
                _isLiveListening.value = false
                onError("Audio input is unavailable on this device.")
                return@launch
            }

            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sr,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    max(minRecBytes * 2, blockFrames * 4)
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder?.release() }
                _isLiveListening.value = false
                onError("Could not initialize live audio capture.")
                return@launch
            }

            val minTrackBytes = AudioTrack.getMinBufferSize(
                sr,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_FLOAT
            ).coerceAtLeast(blockFrames * 8 * 2)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(max(minTrackBytes, blockFrames * 8 * 2))
                    .build()
            }.getOrNull()

            val monoShort = ShortArray(blockFrames)
            val stereoFloat = FloatArray(blockFrames * 2)

            try {
                recorder.startRecording()
                track?.play()
                var ticks = 0

                while (isActive && _isLiveListening.value) {
                    val readCount = recorder.read(monoShort, 0, blockFrames)
                    if (readCount > 0) {
                        for (i in 0 until readCount) {
                            val s = (monoShort[i] / 32768f)
                            stereoFloat[i * 2] = s
                            stereoFloat[i * 2 + 1] = s
                        }
                        dspProcessor.processStereoInPlace(stereoFloat, readCount)
                        fftAnalyzer.pushInterleavedStereo(stereoFloat, readCount)

                        if (track != null && track.state == AudioTrack.STATE_INITIALIZED) {
                            track.write(stereoFloat, 0, readCount * 2, AudioTrack.WRITE_BLOCKING)
                        }

                        ticks++
                        if (ticks % 2 == 0) {
                            _spectrum.value = fftAnalyzer.computeSnapshot(
                                sampleRate = sr,
                                limiterGainReductionDb = dspProcessor.lastGainReductionDb
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                onError(e.message ?: "Live listen stopped unexpectedly.")
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                runCatching { track?.pause() }
                runCatching { track?.flush() }
                runCatching { track?.release() }
                _isLiveListening.value = false
            }
        }
    }

    fun stopAll() {
        _isPlaying.value = false
        _isLiveListening.value = false
        activeJob?.cancel()
        activeJob = null
    }

    fun release() {
        stopAll()
        engineScope.cancel()
    }
}

package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.model.BassPresetPadMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.tanh

/**
 * High-precision real-time pure sine wave bass tone generator (20 Hz – 80 Hz)
 * for subwoofer, amplifier, and enclosure tuning.
 *
 * Uses double-precision phase accumulation and per-sample parameter smoothing
 * so frequency sweeps, instant preset jumps, and bass drops are completely
 * click-free and harmonic-clean.
 */
class SineToneGeneratorEngine(
    private val sampleRate: Int = DEFAULT_SAMPLE_RATE
) {
    companion object {
        const val DEFAULT_SAMPLE_RATE = 44100
        const val MIN_FREQ_HZ = 20.0f
        const val MAX_FREQ_HZ = 80.0f
    }

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var audioJob: Job? = null

    @Volatile
    private var targetFrequencyHz: Double = 35.0

    @Volatile
    private var smoothedFrequencyHz: Double = 35.0

    @Volatile
    private var targetVolume: Double = 0.78

    @Volatile
    private var smoothedVolume: Double = 0.0

    @Volatile
    private var toneGateOpen: Boolean = false

    @Volatile
    private var smoothGlideEnabled: Boolean = true

    @Volatile
    private var autoSweepActive: Boolean = false

    @Volatile
    private var autoSweepDirection: Double = 1.0 // +1 up, -1 down

    @Volatile
    private var bassDropActive: Boolean = false

    @Volatile
    private var bassDropStartHz: Double = 78.0

    @Volatile
    private var bassDropEndHz: Double = 28.0

    @Volatile
    private var bassDropProgress: Double = 0.0

    @Volatile
    private var phaseRad: Double = 0.0

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _frequencyHz = MutableStateFlow(35.0f)
    val frequencyHz: StateFlow<Float> = _frequencyHz.asStateFlow()

    private val _volume = MutableStateFlow(0.78f)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    private val _isAutoSweeping = MutableStateFlow(false)
    val isAutoSweeping: StateFlow<Boolean> = _isAutoSweeping.asStateFlow()

    private val _smoothGlide = MutableStateFlow(true)
    val smoothGlide: StateFlow<Boolean> = _smoothGlide.asStateFlow()

    private val _padMode = MutableStateFlow(BassPresetPadMode.LATCH_TUNE)
    val padMode: StateFlow<BassPresetPadMode> = _padMode.asStateFlow()

    private val _activePadHz = MutableStateFlow<Float?>(35f)
    val activePadHz: StateFlow<Float?> = _activePadHz.asStateFlow()

    private val _isBassDropRunning = MutableStateFlow(false)
    val isBassDropRunning: StateFlow<Boolean> = _isBassDropRunning.asStateFlow()

    // Live instantaneous cone drive energy [0..1] for UI metering & virtual subwoofer
    private val _outputLevel = MutableStateFlow(0f)
    val outputLevel: StateFlow<Float> = _outputLevel.asStateFlow()

    fun setFrequency(freqHz: Float, fromPreset: Boolean = false) {
        val clamped = freqHz.coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ)
        autoSweepActive = false
        _isAutoSweeping.value = false
        bassDropActive = false
        _isBassDropRunning.value = false
        targetFrequencyHz = clamped.toDouble()
        _frequencyHz.value = clamped
        _activePadHz.value = if (fromPreset) clamped else null
    }

    fun stepFrequency(deltaHz: Float) {
        setFrequency(_frequencyHz.value + deltaHz, fromPreset = false)
    }

    fun setVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        targetVolume = clamped.toDouble()
        _volume.value = clamped
    }

    fun setSmoothGlide(enabled: Boolean) {
        smoothGlideEnabled = enabled
        _smoothGlide.value = enabled
    }

    fun setPadMode(mode: BassPresetPadMode) {
        _padMode.value = mode
        if (mode == BassPresetPadMode.BEAT_PAD) {
            // In Beat Pad mode, stop continuous latch tone until a pad is held
            stopTone()
        }
    }

    fun toggleAutoSweep() {
        if (autoSweepActive) {
            autoSweepActive = false
            _isAutoSweeping.value = false
        } else {
            bassDropActive = false
            _isBassDropRunning.value = false
            autoSweepDirection = if (targetFrequencyHz >= MAX_FREQ_HZ - 1.0) -1.0 else 1.0
            autoSweepActive = true
            _isAutoSweeping.value = true
            _activePadHz.value = null
            startTone()
        }
    }

    /**
     * Triggers a classic car-audio sine bass drop (sweeping from 78 Hz down to 28 Hz
     * over ~1.4 seconds with punchy sub-bass hold).
     */
    fun triggerBassDrop(startHz: Float = 78f, endHz: Float = 28f) {
        autoSweepActive = false
        _isAutoSweeping.value = false
        bassDropStartHz = startHz.coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ).toDouble()
        bassDropEndHz = endHz.coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ).toDouble()
        bassDropProgress = 0.0
        smoothedFrequencyHz = bassDropStartHz
        targetFrequencyHz = bassDropStartHz
        _frequencyHz.value = bassDropStartHz.toFloat()
        _activePadHz.value = null
        bassDropActive = true
        _isBassDropRunning.value = true
        startTone()
    }

    /**
     * Handles quick preset pad press for Beat Pad (hold-to-play) or Latch Tune mode.
     */
    fun onPresetPadPress(freqHz: Float) {
        setFrequency(freqHz, fromPreset = true)
        if (_padMode.value == BassPresetPadMode.BEAT_PAD) {
            // Instant snap to frequency for crisp beats
            smoothedFrequencyHz = targetFrequencyHz
            startTone()
        } else {
            startTone()
        }
    }

    fun onPresetPadRelease() {
        if (_padMode.value == BassPresetPadMode.BEAT_PAD) {
            toneGateOpen = false
            _activePadHz.value = null
        }
    }

    fun togglePlayStop() {
        if (_isPlaying.value && toneGateOpen) {
            stopTone()
        } else {
            startTone()
        }
    }

    fun startTone() {
        toneGateOpen = true
        if (_isPlaying.value && audioJob?.isActive == true) {
            return
        }
        _isPlaying.value = true
        audioJob?.cancel()
        audioJob = engineScope.launch {
            runAudioLoop()
        }
    }

    fun stopTone() {
        toneGateOpen = false
        autoSweepActive = false
        _isAutoSweeping.value = false
        bassDropActive = false
        _isBassDropRunning.value = false
        _isPlaying.value = false
        _outputLevel.value = 0f
        audioJob?.cancel()
        audioJob = null
        smoothedVolume = 0.0
    }

    /**
     * Pure deterministic sine block generator — also exposed for unit tests.
     */
    fun renderBlock(
        stereoOut: FloatArray,
        frameCount: Int,
        sr: Int = sampleRate
    ): Float {
        val freqSmoothAlpha = if (smoothGlideEnabled) {
            1.0 - exp(-1.0 / (sr * 0.032)) // ~32ms silky glissando
        } else {
            1.0 - exp(-1.0 / (sr * 0.004)) // ~4ms snappy click-free jump
        }
        val gainAttackAlpha = 1.0 - exp(-1.0 / (sr * 0.008))  // 8ms punchy click-free attack
        val gainReleaseAlpha = 1.0 - exp(-1.0 / (sr * 0.022)) // 22ms smooth release

        // Auto-sweep traverses 20..80 Hz logarithmically (~8 seconds full sweep)
        val sweepOctavesPerSample = 2.0 / (sr * 8.0)
        // Bass drop sweeps from startHz down to endHz over 1.35 seconds, then holds 0.45s
        val dropStepPerSample = 1.0 / (sr * 1.35)
        val twoPiOverSr = (2.0 * PI) / sr.toDouble()

        var peakAbs = 0f

        for (i in 0 until frameCount) {
            if (bassDropActive) {
                bassDropProgress += dropStepPerSample
                if (bassDropProgress <= 1.0) {
                    // Exponential pitch dive feels natural like an 808 sub drop
                    val ratio = bassDropEndHz / bassDropStartHz
                    val dropFreq = bassDropStartHz * Math.pow(ratio, bassDropProgress)
                    targetFrequencyHz = dropFreq
                    smoothedFrequencyHz = dropFreq
                } else if (bassDropProgress >= 1.35) {
                    // End drop cleanly
                    bassDropActive = false
                    _isBassDropRunning.value = false
                    if (_padMode.value == BassPresetPadMode.BEAT_PAD) {
                        toneGateOpen = false
                    }
                }
            } else if (autoSweepActive && toneGateOpen) {
                val factor = Math.pow(2.0, sweepOctavesPerSample * autoSweepDirection)
                var nextFreq = targetFrequencyHz * factor
                if (nextFreq >= MAX_FREQ_HZ) {
                    nextFreq = MAX_FREQ_HZ.toDouble()
                    autoSweepDirection = -1.0
                } else if (nextFreq <= MIN_FREQ_HZ) {
                    nextFreq = MIN_FREQ_HZ.toDouble()
                    autoSweepDirection = 1.0
                }
                targetFrequencyHz = nextFreq
                smoothedFrequencyHz = nextFreq
            } else {
                smoothedFrequencyHz += (targetFrequencyHz - smoothedFrequencyHz) * freqSmoothAlpha
            }

            val desiredGain = if (toneGateOpen) targetVolume else 0.0
            val gainAlpha = if (desiredGain >= smoothedVolume) gainAttackAlpha else gainReleaseAlpha
            smoothedVolume += (desiredGain - smoothedVolume) * gainAlpha

            val rawSine = sin(phaseRad)
            phaseRad += twoPiOverSr * smoothedFrequencyHz
            if (phaseRad >= 2.0 * PI) {
                phaseRad -= 2.0 * PI
            }

            // Soft safety ceiling at 0.96 so amp/DAC never digitally clips
            val sample = (tanh(rawSine * smoothedVolume * 0.96) / tanh(0.96) * 0.94).toFloat()
            val a = abs(sample)
            if (a > peakAbs) peakAbs = a

            stereoOut[i * 2] = sample
            stereoOut[i * 2 + 1] = sample
        }
        return peakAbs
    }

    private suspend fun runAudioLoop() {
        val blockFrames = 512
        val minBufBytes = runCatching {
            AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_FLOAT
            )
        }.getOrDefault(blockFrames * 2 * 4 * 2).coerceAtLeast(blockFrames * 2 * 4 * 2)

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
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(max(minBufBytes, blockFrames * 8 * 2))
                .build()
        }.getOrNull()

        val stereoBuf = FloatArray(blockFrames * 2)
        val blockDurationMs = (blockFrames * 1000L) / sampleRate

        try {
            track?.play()
            var ticks = 0
            while (currentCoroutineContext().isActive && _isPlaying.value) {
                val peak = renderBlock(stereoBuf, blockFrames, sampleRate)

                if (track != null && track.state == AudioTrack.STATE_INITIALIZED) {
                    track.write(stereoBuf, 0, stereoBuf.size, AudioTrack.WRITE_BLOCKING)
                } else {
                    delay(blockDurationMs.coerceAtLeast(12L))
                }

                ticks++
                if (ticks % 2 == 0) {
                    _outputLevel.value = peak
                    if (autoSweepActive || bassDropActive) {
                        _frequencyHz.value = smoothedFrequencyHz.toFloat()
                    }
                }

                // If gate closed in Beat Pad mode and envelope fully decayed, idle cleanly
                if (!toneGateOpen && smoothedVolume < 0.0005 && _padMode.value == BassPresetPadMode.BEAT_PAD) {
                    _outputLevel.value = 0f
                    _isPlaying.value = false
                    break
                }
            }
        } finally {
            runCatching { track?.pause() }
            runCatching { track?.flush() }
            runCatching { track?.release() }
            _outputLevel.value = 0f
            _isPlaying.value = false
        }
    }

    fun release() {
        stopTone()
        engineScope.cancel()
    }
}

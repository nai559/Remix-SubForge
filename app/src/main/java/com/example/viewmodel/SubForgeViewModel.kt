package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioExportEngine
import com.example.audio.AudioFileDecoder
import com.example.audio.DecodedAudioBuffer
import com.example.audio.LiveAudioEngine
import com.example.audio.ReferenceTrackSynthesizer
import com.example.audio.SineToneGeneratorEngine
import com.example.data.PresetRepository
import com.example.model.AudioSourceType
import com.example.model.BassPresetPadMode
import com.example.model.ExportFormat
import com.example.model.ExportUiState
import com.example.model.FACTORY_PRESETS
import com.example.model.RebassConfig
import com.example.model.RebassMode
import com.example.model.RebassPreset
import com.example.model.ReferenceTrack
import com.example.model.SpectrumSnapshot
import com.example.model.TrackMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

class SubForgeViewModel(application: Application) : AndroidViewModel(application) {

    private val audioEngine = LiveAudioEngine()
    private val toneEngine = SineToneGeneratorEngine()
    private val presetRepository = PresetRepository(application.applicationContext)

    private var activeBuffer: DecodedAudioBuffer? = null
    private var persistConfigJob: Job? = null

    private val _config = MutableStateFlow(RebassConfig())
    val config: StateFlow<RebassConfig> = _config.asStateFlow()

    private val _trackMetadata = MutableStateFlow(
        TrackMetadata(
            title = ReferenceTrack.TRAP_808_GROOVE.title,
            subtitle = ReferenceTrack.TRAP_808_GROOVE.subtitle,
            sampleRate = ReferenceTrackSynthesizer.DEFAULT_SAMPLE_RATE,
            durationMs = ReferenceTrack.TRAP_808_GROOVE.durationSec * 1000L,
            sourceType = AudioSourceType.REFERENCE_TRACK,
            referenceTrack = ReferenceTrack.TRAP_808_GROOVE
        )
    )
    val trackMetadata: StateFlow<TrackMetadata> = _trackMetadata.asStateFlow()

    private val _isLoadingTrack = MutableStateFlow(false)
    val isLoadingTrack: StateFlow<Boolean> = _isLoadingTrack.asStateFlow()

    private val _selectedExportFormat = MutableStateFlow(ExportFormat.WAV)
    val selectedExportFormat: StateFlow<ExportFormat> = _selectedExportFormat.asStateFlow()

    private val _exportSampleRate = MutableStateFlow(44100)
    val exportSampleRate: StateFlow<Int> = _exportSampleRate.asStateFlow()

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _activePresetId = MutableStateFlow<String?>(null)
    val activePresetId: StateFlow<String?> = _activePresetId.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val isPlaying: StateFlow<Boolean> = audioEngine.isPlaying
    val isLiveListening: StateFlow<Boolean> = audioEngine.isLiveListening
    val playbackProgress: StateFlow<Float> = audioEngine.playbackProgress
    val positionMs: StateFlow<Long> = audioEngine.positionMs
    val spectrum: StateFlow<SpectrumSnapshot> = audioEngine.spectrum

    // Real Sine Wave Bass Tone Generator State
    val isTonePlaying: StateFlow<Boolean> = toneEngine.isPlaying
    val toneFrequencyHz: StateFlow<Float> = toneEngine.frequencyHz
    val toneVolume: StateFlow<Float> = toneEngine.volume
    val isToneAutoSweeping: StateFlow<Boolean> = toneEngine.isAutoSweeping
    val toneSmoothGlide: StateFlow<Boolean> = toneEngine.smoothGlide
    val tonePadMode: StateFlow<BassPresetPadMode> = toneEngine.padMode
    val activeTonePadHz: StateFlow<Float?> = toneEngine.activePadHz
    val isBassDropRunning: StateFlow<Boolean> = toneEngine.isBassDropRunning
    val toneOutputLevel: StateFlow<Float> = toneEngine.outputLevel

    val customPresets: StateFlow<List<RebassPreset>> = presetRepository.customPresets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val factoryPresets: List<RebassPreset> = FACTORY_PRESETS

    init {
        viewModelScope.launch {
            val saved = presetRepository.savedActiveConfig.firstOrNull()
            if (saved != null) {
                _config.value = saved
                audioEngine.updateConfig(saved)
            } else {
                audioEngine.updateConfig(_config.value)
            }
            loadReferenceTrack(ReferenceTrack.TRAP_808_GROOVE, autoPlay = false)
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun showMessage(message: String) {
        _statusBanner.value = message
    }

    fun loadReferenceTrack(track: ReferenceTrack, autoPlay: Boolean = true) {
        viewModelScope.launch {
            _isLoadingTrack.value = true
            val buffer = withContext(Dispatchers.Default) {
                ReferenceTrackSynthesizer.generate(track)
            }
            activeBuffer = buffer
            _trackMetadata.value = TrackMetadata(
                title = buffer.title,
                subtitle = buffer.subtitle,
                sampleRate = buffer.sampleRate,
                durationMs = buffer.durationMs,
                sourceType = AudioSourceType.REFERENCE_TRACK,
                referenceTrack = track
            )
            audioEngine.setAudioBuffer(buffer, autoPlay = autoPlay)
            _exportState.value = ExportUiState.Idle
            _isLoadingTrack.value = false
        }
    }

    fun importAudioFile(uri: Uri) {
        viewModelScope.launch {
            _isLoadingTrack.value = true
            _statusBanner.value = "Decoding selected audio file…"
            val result = AudioFileDecoder.decodeUri(getApplication(), uri)
            result.onSuccess { buffer ->
                activeBuffer = buffer
                _trackMetadata.value = TrackMetadata(
                    title = buffer.title,
                    subtitle = buffer.subtitle,
                    sampleRate = buffer.sampleRate,
                    durationMs = buffer.durationMs,
                    sourceType = AudioSourceType.IMPORTED_FILE
                )
                audioEngine.setAudioBuffer(buffer, autoPlay = true)
                _exportState.value = ExportUiState.Idle
                _statusBanner.value = "Loaded ${buffer.title}"
            }.onFailure { err ->
                _statusBanner.value = "Could not decode file: ${err.message ?: "Unsupported format"}"
            }
            _isLoadingTrack.value = false
        }
    }

    fun togglePlayPause() {
        toneEngine.stopTone()
        audioEngine.togglePlayPause()
    }

    fun seekTo(fraction: Float) {
        audioEngine.seekToFraction(fraction)
    }

    fun startLiveMicMode() {
        toneEngine.stopTone()
        _trackMetadata.value = _trackMetadata.value.copy(sourceType = AudioSourceType.LIVE_MIC)
        audioEngine.startLiveListening { errorMsg ->
            _statusBanner.value = errorMsg
            restoreTrackMetadataFromBuffer()
        }
    }

    fun stopLiveMicMode() {
        audioEngine.stopAll()
        restoreTrackMetadataFromBuffer()
    }

    // --- Real Sine Wave Bass Tone Generator Actions ---

    fun toggleTonePlayStop() {
        if (!toneEngine.isPlaying.value) {
            audioEngine.stopAll()
        }
        toneEngine.togglePlayStop()
    }

    fun setToneFrequency(freqHz: Float) {
        toneEngine.setFrequency(freqHz, fromPreset = false)
    }

    fun stepToneFrequency(deltaHz: Float) {
        toneEngine.stepFrequency(deltaHz)
    }

    fun setToneVolume(volume: Float) {
        toneEngine.setVolume(volume)
    }

    fun setToneSmoothGlide(enabled: Boolean) {
        toneEngine.setSmoothGlide(enabled)
    }

    fun setTonePadMode(mode: BassPresetPadMode) {
        toneEngine.setPadMode(mode)
    }

    fun toggleToneAutoSweep() {
        audioEngine.stopAll()
        toneEngine.toggleAutoSweep()
    }

    fun triggerBassDrop() {
        audioEngine.stopAll()
        toneEngine.triggerBassDrop(startHz = 78f, endHz = 28f)
    }

    fun onBassPresetPadPress(freqHz: Float) {
        audioEngine.stopAll()
        toneEngine.onPresetPadPress(freqHz)
    }

    fun onBassPresetPadRelease() {
        toneEngine.onPresetPadRelease()
    }

    fun stopToneGenerator() {
        toneEngine.stopTone()
    }

    private fun restoreTrackMetadataFromBuffer() {
        val buf = activeBuffer ?: return
        val matchedRef = ReferenceTrack.entries.firstOrNull { it.title == buf.title }
        _trackMetadata.value = TrackMetadata(
            title = buf.title,
            subtitle = buf.subtitle,
            sampleRate = buf.sampleRate,
            durationMs = buf.durationMs,
            sourceType = if (matchedRef != null) AudioSourceType.REFERENCE_TRACK else AudioSourceType.IMPORTED_FILE,
            referenceTrack = matchedRef
        )
    }

    fun updateConfig(clearPresetSelection: Boolean = true, transform: (RebassConfig) -> RebassConfig) {
        val updated = sanitizeConfig(transform(_config.value))
        _config.value = updated
        if (clearPresetSelection) _activePresetId.value = null
        audioEngine.updateConfig(updated)
        schedulePersist(updated)
    }

    private fun sanitizeConfig(raw: RebassConfig): RebassConfig {
        val low = raw.lowCutoffHz.coerceIn(20f, 90f)
        val high = raw.highCutoffHz.coerceIn(low + 4f, 120f)
        return raw.copy(
            fixedFrequencyHz = raw.fixedFrequencyHz.coerceIn(20f, 65f),
            lowCutoffHz = low,
            highCutoffHz = high,
            bassBoostDb = raw.bassBoostDb.coerceIn(-12f, 18f),
            subHarmonicMix = raw.subHarmonicMix.coerceIn(0f, 1f),
            playbackSpeed = raw.playbackSpeed.coerceIn(0.50f, 1.50f),
            vocalPreserveStrength = raw.vocalPreserveStrength.coerceIn(0f, 1f),
            preampDb = raw.preampDb.coerceIn(-12f, 12f),
            eqGainsDb = raw.eqGainsDb.map { it.coerceIn(-12f, 12f) }
        )
    }

    private fun schedulePersist(config: RebassConfig) {
        persistConfigJob?.cancel()
        persistConfigJob = viewModelScope.launch {
            delay(350)
            presetRepository.saveActiveConfig(config)
        }
    }

    fun updateEqBand(index: Int, gainDb: Float) {
        updateConfig { current ->
            val mutable = current.eqGainsDb.toMutableList()
            if (index in mutable.indices) {
                mutable[index] = gainDb.coerceIn(-12f, 12f)
            }
            current.copy(eqGainsDb = mutable)
        }
    }

    fun flattenEq() {
        updateConfig { it.copy(eqGainsDb = List(7) { 0f }, preampDb = 0f) }
    }

    fun applyQuickEqCurve(gains: List<Float>) {
        if (gains.size == 7) {
            updateConfig { it.copy(eqGainsDb = gains) }
        }
    }

    /**
     * One-tap REBOOM / Auto Rebass intelligent rebuild: analyzes the active track's sub-bass
     * energy and tunes cutoff window, dB boost, sub-harmonic mix, and vocal protection.
     */
    fun runAutoRebassRebuild() {
        viewModelScope.launch {
            val buf = activeBuffer
            val recommendation = withContext(Dispatchers.Default) {
                if (buf == null || buf.frameCount < 1024) {
                    RebassConfig(
                        mode = RebassMode.AUTO_REBASS,
                        lowCutoffHz = 30f,
                        highCutoffHz = 36f,
                        bassBoostDb = 11.0f,
                        subHarmonicMix = 0.62f,
                        vocalPreserveEnabled = true,
                        vocalPreserveStrength = 0.82f,
                        limiterEnabled = true,
                        bypassed = false,
                        eqGainsDb = listOf(5.0f, 2.5f, -1.0f, 0f, 1.5f, 2.0f, 1.0f)
                    )
                } else {
                    // Measure raw RMS energy across track to tailor boost without distortion
                    var sumSq = 0.0
                    val step = (buf.samples.size / 8000).coerceAtLeast(1)
                    var count = 0
                    var i = 0
                    while (i < buf.samples.size) {
                        val s = buf.samples[i].toDouble()
                        sumSq += s * s
                        count++
                        i += step
                    }
                    val rms = kotlin.math.sqrt(sumSq / count.coerceAtLeast(1))
                    val targetBoost = if (rms < 0.16) 13.0f else if (rms < 0.28) 10.5f else 8.5f
                    val targetSubMix = if (rms < 0.18) 0.68f else 0.56f
                    _config.value.copy(
                        mode = RebassMode.AUTO_REBASS,
                        lowCutoffHz = 30f,
                        highCutoffHz = 36f,
                        bassBoostDb = targetBoost,
                        subHarmonicMix = targetSubMix,
                        vocalPreserveEnabled = true,
                        vocalPreserveStrength = 0.84f,
                        limiterEnabled = true,
                        bypassed = false,
                        eqGainsDb = listOf(5.5f, 2.5f, -1.0f, 0f, 1.5f, 2.0f, 1.0f)
                    )
                }
            }
            updateConfig { recommendation }
            _statusBanner.value = "Auto Rebass tuned: 30–36 Hz (+${recommendation.bassBoostDb.roundToInt()} dB) with Vocal Protection"
        }
    }

    fun applyPreset(preset: RebassPreset) {
        _activePresetId.value = preset.id
        updateConfig(clearPresetSelection = false) { preset.config.copy(bypassed = false) }
        _statusBanner.value = "Applied preset: ${preset.name}"
    }

    fun saveCurrentAsPreset(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val cfg = _config.value
        val tag = when (cfg.mode) {
            RebassMode.FIXED_HZ -> "${cfg.fixedFrequencyHz.toInt()} Hz LOCK"
            RebassMode.OCTAVE_DOWN -> "${cfg.lowCutoffHz.toInt()}–${cfg.highCutoffHz.toInt()} Hz"
            RebassMode.AUTO_REBASS -> "AUTO +${cfg.bassBoostDb.roundToInt()}dB"
        }
        val subtitle = "${cfg.mode.label} • +${cfg.bassBoostDb.roundToInt()} dB • ${String.format("%.2fx", cfg.playbackSpeed)}"
        val preset = RebassPreset(
            id = "custom_${UUID.randomUUID()}",
            name = trimmed,
            subtitle = subtitle,
            tag = tag,
            isFactory = false,
            config = cfg
        )
        viewModelScope.launch {
            presetRepository.saveCustomPreset(preset, customPresets.value)
            _activePresetId.value = preset.id
            _statusBanner.value = "Saved preset \"$trimmed\""
        }
    }

    fun deleteCustomPreset(presetId: String) {
        viewModelScope.launch {
            presetRepository.deleteCustomPreset(presetId, customPresets.value)
            if (_activePresetId.value == presetId) _activePresetId.value = null
        }
    }

    fun selectExportFormat(format: ExportFormat) {
        _selectedExportFormat.value = format
        _exportState.value = ExportUiState.Idle
    }

    fun selectExportSampleRate(sampleRate: Int) {
        _exportSampleRate.value = sampleRate
        _exportState.value = ExportUiState.Idle
    }

    fun suggestedExportFileName(): String {
        val base = _trackMetadata.value.title
            .substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .take(28)
            .ifBlank { "subforge_track" }
        val hzTag = if (_config.value.mode == RebassMode.FIXED_HZ) {
            "${_config.value.fixedFrequencyHz.toInt()}hz"
        } else {
            "${_config.value.lowCutoffHz.toInt()}-${_config.value.highCutoffHz.toInt()}hz"
        }
        val ext = _selectedExportFormat.value.extension
        return "${base}_rebass_${hzTag}.$ext"
    }

    fun exportToUri(destinationUri: Uri) {
        val source = activeBuffer
        if (source == null) {
            _exportState.value = ExportUiState.Error("No audio track loaded to export.")
            return
        }
        val format = _selectedExportFormat.value
        val sampleRate = _exportSampleRate.value
        val activeConfig = _config.value
        val fileName = suggestedExportFileName()

        audioEngine.pauseTrack()
        viewModelScope.launch {
            _exportState.value = ExportUiState.Rendering(0.02f, "Starting export…")
            val result = AudioExportEngine.exportToUri(
                context = getApplication(),
                destinationUri = destinationUri,
                source = source,
                config = activeConfig,
                format = format,
                targetSampleRate = sampleRate
            ) { progress, message ->
                _exportState.value = ExportUiState.Rendering(progress, message)
            }

            result.onSuccess { bytes ->
                _exportState.value = ExportUiState.Success(
                    fileName = fileName,
                    format = format,
                    sizeKb = (bytes / 1024L).coerceAtLeast(1L)
                )
            }.onFailure { err ->
                _exportState.value = ExportUiState.Error(
                    err.message ?: "Export failed. Try another format or destination."
                )
            }
        }
    }

    fun evaluateEqCurve(frequencies: FloatArray): FloatArray {
        return audioEngine.evaluateEqCurve(frequencies, includeRebass = true)
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.release()
        toneEngine.release()
    }
}

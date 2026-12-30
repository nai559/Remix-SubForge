package com.example.model

enum class RebassMode(val label: String, val shortLabel: String, val description: String) {
    AUTO_REBASS(
        label = "Auto Rebass",
        shortLabel = "Auto",
        description = "Adapts octave-down sub synthesis to track bass deficit in real time"
    ),
    OCTAVE_DOWN(
        label = "Octave-Down",
        shortLabel = "Octave",
        description = "Tracks bass fundamentals and synthesizes a sub-harmonic layer one octave deeper"
    ),
    FIXED_HZ(
        label = "Fixed Hz Lock",
        shortLabel = "Fixed Hz",
        description = "Locks generated sub-bass bursts precisely to your target Hz (e.g. 32 Hz)"
    )
}

enum class ExportFormat(
    val displayName: String,
    val mimeType: String,
    val extension: String,
    val specLabel: String
) {
    WAV("WAV", "audio/wav", "wav", "Uncompressed 16-bit PCM"),
    FLAC("FLAC", "audio/flac", "flac", "Lossless Native FLAC"),
    M4A("M4A", "audio/mp4", "m4a", "AAC-LC Studio 256 kbps"),
    M4R("M4R", "audio/mp4", "m4r", "AAC Ringtone Container")
}

enum class AudioSourceType {
    REFERENCE_TRACK,
    IMPORTED_FILE,
    LIVE_MIC
}

enum class ReferenceTrack(
    val id: String,
    val title: String,
    val subtitle: String,
    val bpm: Int,
    val durationSec: Int
) {
    TRAP_808_GROOVE(
        id = "trap_808",
        title = "808 Trap Groove",
        subtitle = "Punchy kick + 64 Hz bassline + vocal synth hook",
        bpm = 132,
        durationSec = 16
    ),
    SUB_SWEEP_TEST(
        id = "sub_sweep",
        title = "Sub Sweep 90→24 Hz",
        subtitle = "Logarithmic bass calibration sweep + mid reference tone",
        bpm = 120,
        durationSec = 14
    ),
    VOCAL_KICK_STUDIO(
        id = "vocal_kick",
        title = "Vocal & Kick Reference",
        subtitle = "Formant vocal melody over tight 55 Hz club kick",
        bpm = 118,
        durationSec = 16
    )
}

data class EqBandSpec(
    val index: Int,
    val freqHz: Float,
    val label: String
)

val DEFAULT_EQ_BANDS = listOf(
    EqBandSpec(0, 32f, "32"),
    EqBandSpec(1, 64f, "64"),
    EqBandSpec(2, 125f, "125"),
    EqBandSpec(3, 250f, "250"),
    EqBandSpec(4, 1000f, "1k"),
    EqBandSpec(5, 4000f, "4k"),
    EqBandSpec(6, 12000f, "12k")
)

data class RebassConfig(
    val mode: RebassMode = RebassMode.AUTO_REBASS,
    val fixedFrequencyHz: Float = 32f,
    val lowCutoffHz: Float = 30f,
    val highCutoffHz: Float = 35f,
    val bassBoostDb: Float = 9.0f,
    val subHarmonicMix: Float = 0.55f,
    val playbackSpeed: Float = 1.0f,
    val vocalPreserveEnabled: Boolean = true,
    val vocalPreserveStrength: Float = 0.78f,
    val limiterEnabled: Boolean = true,
    val bypassed: Boolean = false,
    val preampDb: Float = 0f,
    val eqGainsDb: List<Float> = List(7) { 0f }
) {
    val targetCenterHz: Float
        get() = if (mode == RebassMode.FIXED_HZ) {
            fixedFrequencyHz
        } else {
            (lowCutoffHz + highCutoffHz) * 0.5f
        }
}

data class RebassPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val tag: String,
    val isFactory: Boolean,
    val config: RebassConfig
)

val FACTORY_PRESETS: List<RebassPreset> = listOf(
    RebassPreset(
        id = "factory_auto_32",
        name = "32 Hz Fixed Lock",
        subtitle = "Auto Rebass style locked 32 Hz seismic sub-layer with vocal clarity",
        tag = "32 Hz LOCK",
        isFactory = true,
        config = RebassConfig(
            mode = RebassMode.FIXED_HZ,
            fixedFrequencyHz = 32f,
            lowCutoffHz = 28f,
            highCutoffHz = 38f,
            bassBoostDb = 11.5f,
            subHarmonicMix = 0.70f,
            playbackSpeed = 1.0f,
            vocalPreserveEnabled = true,
            vocalPreserveStrength = 0.85f,
            limiterEnabled = true,
            eqGainsDb = listOf(5.5f, 2.0f, -1.0f, 0f, 1.5f, 2.0f, 1.0f)
        )
    ),
    RebassPreset(
        id = "factory_downlow_30_35",
        name = "DownLow 30–35 Hz",
        subtitle = "Precision 30–35 Hz cutoff boost for rebuilding rolled-off MP3 low end",
        tag = "30–35 Hz",
        isFactory = true,
        config = RebassConfig(
            mode = RebassMode.OCTAVE_DOWN,
            fixedFrequencyHz = 32f,
            lowCutoffHz = 30f,
            highCutoffHz = 35f,
            bassBoostDb = 13.0f,
            subHarmonicMix = 0.62f,
            playbackSpeed = 1.0f,
            vocalPreserveEnabled = true,
            vocalPreserveStrength = 0.72f,
            limiterEnabled = true,
            eqGainsDb = listOf(7.0f, 3.5f, -1.5f, -0.5f, 1.0f, 1.5f, 0.5f)
        )
    ),
    RebassPreset(
        id = "factory_reboom_slowed",
        name = "REBOOM Slowed 0.82x",
        subtitle = "Automated deep sub rebuild paired with slowed & pitched groove",
        tag = "0.82x SLOW",
        isFactory = true,
        config = RebassConfig(
            mode = RebassMode.AUTO_REBASS,
            fixedFrequencyHz = 30f,
            lowCutoffHz = 26f,
            highCutoffHz = 42f,
            bassBoostDb = 10.5f,
            subHarmonicMix = 0.65f,
            playbackSpeed = 0.82f,
            vocalPreserveEnabled = true,
            vocalPreserveStrength = 0.80f,
            limiterEnabled = true,
            eqGainsDb = listOf(6.0f, 3.0f, 0f, -1.0f, 2.0f, 2.5f, 1.5f)
        )
    ),
    RebassPreset(
        id = "factory_vocal_safe",
        name = "Vocal-Safe Master",
        subtitle = "Maximum mid-band isolation for crystal vocals over deep 35 Hz lows",
        tag = "VOCAL SAFE",
        isFactory = true,
        config = RebassConfig(
            mode = RebassMode.AUTO_REBASS,
            fixedFrequencyHz = 35f,
            lowCutoffHz = 32f,
            highCutoffHz = 44f,
            bassBoostDb = 8.0f,
            subHarmonicMix = 0.48f,
            playbackSpeed = 1.0f,
            vocalPreserveEnabled = true,
            vocalPreserveStrength = 0.96f,
            limiterEnabled = true,
            eqGainsDb = listOf(4.0f, 1.5f, -2.0f, 0.5f, 3.0f, 3.5f, 2.0f)
        )
    ),
    RebassPreset(
        id = "factory_spl_40",
        name = "Car Audio SPL 40 Hz",
        subtitle = "High-output chest-thumping 36–48 Hz ported enclosure tune",
        tag = "40 Hz SPL",
        isFactory = true,
        config = RebassConfig(
            mode = RebassMode.FIXED_HZ,
            fixedFrequencyHz = 40f,
            lowCutoffHz = 36f,
            highCutoffHz = 48f,
            bassBoostDb = 14.5f,
            subHarmonicMix = 0.78f,
            playbackSpeed = 1.0f,
            vocalPreserveEnabled = true,
            vocalPreserveStrength = 0.65f,
            limiterEnabled = true,
            eqGainsDb = listOf(4.0f, 6.0f, 1.0f, -1.5f, 0.5f, 2.0f, 2.5f)
        )
    )
)

data class SpectrumSnapshot(
    val magnitudes: List<Float> = List(48) { 0f },
    val peakHolds: List<Float> = List(48) { 0f },
    val peakFreqHz: Float = 0f,
    val subEnergyDb: Float = -60f,
    val rmsLevel: Float = 0f,
    val limiterGainReductionDb: Float = 0f
)

data class TrackMetadata(
    val title: String,
    val subtitle: String,
    val sampleRate: Int,
    val durationMs: Long,
    val sourceType: AudioSourceType,
    val referenceTrack: ReferenceTrack? = null
)

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Rendering(val progress: Float, val statusMessage: String) : ExportUiState
    data class Success(val fileName: String, val format: ExportFormat, val sizeKb: Long) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

enum class BassPresetPadMode(val label: String, val description: String) {
    LATCH_TUNE(
        label = "Continuous Tune",
        description = "Tap any frequency preset to lock and sustain tone for enclosure & amp tuning"
    ),
    BEAT_PAD(
        label = "Beat & Drop Pads",
        description = "Press & hold pads to trigger punchy bass notes and create custom drops on the fly"
    )
}

data class QuickBassPreset(
    val freqHz: Float,
    val label: String,
    val subtitle: String,
    val zoneName: String
)

val QUICK_BASS_PRESETS: List<QuickBassPreset> = listOf(
    QuickBassPreset(25f, "25 Hz", "Infra Sub", "Seismic"),
    QuickBassPreset(30f, "30 Hz", "Deep Low", "Sub-Bass"),
    QuickBassPreset(32f, "32 Hz", "Ported SPL", "Sub-Bass"),
    QuickBassPreset(35f, "35 Hz", "Daily Tune", "Sub-Bass"),
    QuickBassPreset(40f, "40 Hz", "Chest Hit", "Low Bass"),
    QuickBassPreset(45f, "45 Hz", "Sealed Box", "Low Bass"),
    QuickBassPreset(50f, "50 Hz", "Kick Punch", "Punch"),
    QuickBassPreset(60f, "60 Hz", "Tight Slam", "Mid-Bass"),
    QuickBassPreset(70f, "70 Hz", "Upper Bass", "Mid-Bass"),
    QuickBassPreset(80f, "80 Hz", "Crossover", "Mid-Bass")
)

fun describeBassZone(freqHz: Float): Pair<String, String> = when {
    freqHz < 28f -> "INFRA SUB-BASS" to "Extreme excursion • Competition ported enclosures"
    freqHz < 40f -> "DEEP SUB-BASS" to "Window-flexing sub resonance • Daily ported tuning"
    freqHz < 55f -> "CHEST-THUMP BASS" to "Maximum cabin pressure • Sealed & high-tune boxes"
    else -> "PUNCHY MID-BASS" to "Tight kick attack & subwoofer-to-door crossover"
}


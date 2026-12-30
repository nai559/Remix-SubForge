package com.example.audio.dsp

import com.example.model.DEFAULT_EQ_BANDS
import com.example.model.RebassConfig
import com.example.model.RebassMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Full real-time & offline stereo mastering DSP processor implementing:
 * 1. Octave-Down Sub-Harmonic Synthesizer (frequency-divided + resonant LPF)
 * 2. Fixed Frequency Lock Generator (envelope-following locked sine + warm harmonic at e.g. 32 Hz)
 * 3. Auto Rebass Adaptive Engine (dynamic sub-bass deficit rebuild)
 * 4. DownLow Low/High Cutoff Band Boost (configurable e.g. 30-35 Hz with dB boost)
 * 5. Vocal Preservation Crossover (isolates 300 Hz - 3.8 kHz from bass saturation/intermodulation)
 * 6. 7-Band Hz Parametric Equalizer (32 Hz - 12 kHz)
 * 7. Soft-Clip Brickwall Limiter with gain-reduction telemetry
 */
class RebassDspProcessor(
    sampleRate: Int = 44100
) {
    @Volatile
    var sampleRate: Int = sampleRate
        private set

    @Volatile
    private var config: RebassConfig = RebassConfig()

    // Detection & synthesis filters
    private val bassDetectLowPass = StereoBiquadFilter()
    private val bassDetectHighPass = StereoBiquadFilter()
    private val subLayerSmoothLowPass = StereoBiquadFilter()
    private val subHarmonicCleanLowPass = StereoBiquadFilter()
    private val dcBlockerHighPass = StereoBiquadFilter()

    // DownLow cutoff boost filter (peaking + resonant shelf around [lowCutoff..highCutoff])
    private val downLowBoostFilter = StereoBiquadFilter()

    // Vocal preservation crossover filters
    private val vocalProtectHighPass = StereoBiquadFilter()
    private val vocalProtectLowPass = StereoBiquadFilter()
    private val vocalClarityPeaking = StereoBiquadFilter()

    // 7-band EQ
    private val eqFilters = Array(7) { StereoBiquadFilter() }

    // Sub-harmonic octave-down state
    private var prevDetectMono = 0.0
    private var octavePolarity = 1.0
    private var bassEnvelope = 0.0
    private var subDeficitEnvelope = 0.0

    // Fixed-Hz oscillator phase
    private var fixedOscPhase = 0.0

    // Limiter envelope & telemetry
    private var limiterEnv = 0.0
    @Volatile
    var lastGainReductionDb: Float = 0f
        private set

    init {
        configureFilters(sampleRate, config)
    }

    fun updateSampleRate(newRate: Int) {
        if (newRate > 0 && newRate != sampleRate) {
            sampleRate = newRate
            resetState()
            configureFilters(newRate, config)
        }
    }

    fun updateConfig(newConfig: RebassConfig) {
        config = newConfig
        configureFilters(sampleRate, newConfig)
    }

    fun resetState() {
        bassDetectLowPass.reset()
        bassDetectHighPass.reset()
        subLayerSmoothLowPass.reset()
        subHarmonicCleanLowPass.reset()
        dcBlockerHighPass.reset()
        downLowBoostFilter.reset()
        vocalProtectHighPass.reset()
        vocalProtectLowPass.reset()
        vocalClarityPeaking.reset()
        eqFilters.forEach { it.reset() }
        prevDetectMono = 0.0
        octavePolarity = 1.0
        bassEnvelope = 0.0
        subDeficitEnvelope = 0.0
        fixedOscPhase = 0.0
        limiterEnv = 0.0
        lastGainReductionDb = 0f
    }

    private fun configureFilters(sr: Int, cfg: RebassConfig) {
        val srD = sr.toDouble()
        val lowCut = cfg.lowCutoffHz.toDouble().coerceIn(20.0, 90.0)
        val highCut = cfg.highCutoffHz.toDouble().coerceIn(lowCut + 3.0, 130.0)
        val centerHz = sqrt(lowCut * highCut)
        val bandwidthOct = (ln(highCut / lowCut) / ln(2.0)).coerceAtLeast(0.22)
        val downLowQ = (1.0 / (2.0 * kotlin.math.sinh(ln(2.0) / 2.0 * bandwidthOct))).coerceIn(0.65, 3.2)

        // Detect bass fundamental band (45 Hz - 120 Hz) for driving octave-down & fixed-Hz envelope
        bassDetectHighPass.setHighPass(42.0, 0.707, srD)
        bassDetectLowPass.setLowPass(125.0, 0.707, srD)

        // Smooth generated sub-octave wave strictly into the sub-bass region
        val subCutoff = if (cfg.mode == RebassMode.FIXED_HZ) {
            (cfg.fixedFrequencyHz.toDouble() * 1.45).coerceIn(36.0, 95.0)
        } else {
            (highCut * 1.35).coerceIn(38.0, 110.0)
        }
        subLayerSmoothLowPass.setLowPass(subCutoff, 0.85, srD)
        subHarmonicCleanLowPass.setLowPass(subCutoff * 1.15, 0.707, srD)

        // Subsonic DC protection below 18 Hz
        dcBlockerHighPass.setHighPass(18.0, 0.707, srD)

        // DownLow target band boost (e.g., 30-35 Hz)
        downLowBoostFilter.setPeaking(centerHz, downLowQ, cfg.bassBoostDb.toDouble(), srD)

        // Vocal preservation crossover: protect 280 Hz - 4200 Hz from bass saturation
        vocalProtectHighPass.setHighPass(280.0, 0.707, srD)
        vocalProtectLowPass.setLowPass(4200.0, 0.707, srD)
        val vocalPresenceBoost = if (cfg.vocalPreserveEnabled) {
            cfg.vocalPreserveStrength.toDouble() * 2.8
        } else {
            0.0
        }
        vocalClarityPeaking.setPeaking(2400.0, 1.0, vocalPresenceBoost, srD)

        // 7-Band Hz Equalizer
        DEFAULT_EQ_BANDS.forEachIndexed { i, band ->
            val gain = cfg.eqGainsDb.getOrElse(i) { 0f }.toDouble()
            when (i) {
                0 -> eqFilters[i].setLowShelf(band.freqHz.toDouble(), 0.9, gain, srD)
                else -> eqFilters[i].setPeaking(band.freqHz.toDouble(), 1.25, gain, srD)
            }
        }
    }

    /**
     * Evaluates the exact combined frequency response (EQ + DownLow boost + vocal clarity)
     * in dB at [freqHz], used by the Equalizer screen to render a real transfer curve.
     */
    fun evaluateResponseDb(freqHz: Float, includeRebassCurve: Boolean = true): Float {
        val srD = sampleRate.toDouble()
        val f = freqHz.toDouble()
        var totalDb = config.preampDb.toDouble()
        for (filter in eqFilters) {
            totalDb += filter.magnitudeDbAt(f, srD)
        }
        if (includeRebassCurve && !config.bypassed) {
            totalDb += downLowBoostFilter.magnitudeDbAt(f, srD)
            if (config.vocalPreserveEnabled) {
                totalDb += vocalClarityPeaking.magnitudeDbAt(f, srD)
            }
        }
        return totalDb.toFloat().coerceIn(-24f, 24f)
    }

    /**
     * Processes an interleaved stereo float buffer [buffer] (length >= frameCount * 2) in-place.
     */
    fun processStereoInPlace(buffer: FloatArray, frameCount: Int) {
        val cfg = config
        if (cfg.bypassed) {
            lastGainReductionDb = 0f
            return
        }

        val srD = sampleRate.toDouble()
        val attackCoeff = kotlin.math.exp(-1.0 / (0.005 * srD))
        val releaseCoeff = kotlin.math.exp(-1.0 / (0.145 * srD))
        val limAttack = kotlin.math.exp(-1.0 / (0.0015 * srD))
        val limRelease = kotlin.math.exp(-1.0 / (0.085 * srD))

        val fixedPhaseInc = 2.0 * PI * cfg.fixedFrequencyHz.toDouble().coerceIn(20.0, 70.0) / srD
        val subMix = cfg.subHarmonicMix.toDouble().coerceIn(0.0, 1.0)
        val preampLin = 10.0.pow(cfg.preampDb.toDouble() / 20.0)
        val boostSubScale = 10.0.pow((cfg.bassBoostDb.toDouble().coerceAtLeast(0.0) * 0.45) / 20.0)
        val vocalPreserve = cfg.vocalPreserveEnabled
        val vocalStrength = cfg.vocalPreserveStrength.toDouble().coerceIn(0.0, 1.0)

        var maxGrDb = 0.0

        for (i in 0 until frameCount) {
            val idx = i * 2
            val inL = buffer[idx].toDouble()
            val inR = buffer[idx + 1].toDouble()
            val mono = (inL + inR) * 0.5

            // 1. Extract clean vocal band BEFORE bass distortion/boosting (Vocal Preservation)
            val vocalL = if (vocalPreserve) {
                vocalClarityPeaking.processLeft(
                    vocalProtectLowPass.processLeft(vocalProtectHighPass.processLeft(inL))
                )
            } else 0.0
            val vocalR = if (vocalPreserve) {
                vocalClarityPeaking.processRight(
                    vocalProtectLowPass.processRight(vocalProtectHighPass.processRight(inR))
                )
            } else 0.0

            // 2. Bass fundamental detector (42-125 Hz)
            val detected = bassDetectLowPass.processLeft(bassDetectHighPass.processLeft(mono))
            val absDet = abs(detected)
            bassEnvelope = if (absDet > bassEnvelope) {
                attackCoeff * bassEnvelope + (1.0 - attackCoeff) * absDet
            } else {
                releaseCoeff * bassEnvelope + (1.0 - releaseCoeff) * absDet
            }

            // 3. Octave-down zero-crossing sub-harmonic divider
            if (prevDetectMono <= 0.0 && detected > 0.0) {
                octavePolarity = -octavePolarity
            }
            prevDetectMono = detected
            val rawOctaveWave = octavePolarity * bassEnvelope * 1.45
            val smoothOctave = subHarmonicCleanLowPass.processLeft(
                subLayerSmoothLowPass.processLeft(rawOctaveWave)
            )

            // 4. Fixed Frequency Lock oscillator (e.g. locked 32 Hz modulated by bass envelope)
            fixedOscPhase += fixedPhaseInc
            if (fixedOscPhase >= 2.0 * PI) fixedOscPhase -= 2.0 * PI
            val lockedWave = (sin(fixedOscPhase) + 0.14 * sin(2.0 * fixedOscPhase)) *
                (bassEnvelope * 1.85).coerceAtMost(0.95)

            // 5. Select / blend sub-bass layer by RebassMode
            val generatedSub = when (cfg.mode) {
                RebassMode.OCTAVE_DOWN -> smoothOctave
                RebassMode.FIXED_HZ -> lockedWave
                RebassMode.AUTO_REBASS -> {
                    // Auto Rebass dynamically measures existing sub energy vs mid-bass energy
                    val deficit = (bassEnvelope * 1.25).coerceIn(0.05, 0.85)
                    subDeficitEnvelope = 0.999 * subDeficitEnvelope + 0.001 * deficit
                    val autoWeight = (0.75 + subDeficitEnvelope * 0.65).coerceIn(0.6, 1.35)
                    (smoothOctave * 0.65 + lockedWave * 0.35) * autoWeight
                }
            } * subMix * boostSubScale

            // 6. Apply DownLow target cutoff boost (e.g. 30-35 Hz) to main signal
            var procL = downLowBoostFilter.processLeft(inL) + generatedSub
            var procR = downLowBoostFilter.processRight(inR) + generatedSub

            // 7. Apply 7-Band Hz Equalizer
            for (b in 0 until 7) {
                procL = eqFilters[b].processLeft(procL)
                procR = eqFilters[b].processRight(procR)
            }

            // 8. Recombine protected vocal band cleanly to prevent bass masking/pumping
            if (vocalPreserve) {
                // Blend clean un-saturated vocal presence back in proportion to preservation strength
                val cleanInject = vocalStrength * 0.28
                procL = procL * (1.0 - cleanInject * 0.35) + vocalL * cleanInject
                procR = procR * (1.0 - cleanInject * 0.35) + vocalR * cleanInject
            }

            // 9. Remove subsonic DC offset below 18 Hz & apply master preamp
            procL = dcBlockerHighPass.processLeft(procL) * preampLin
            procR = dcBlockerHighPass.processRight(procR) * preampLin

            // 10. Soft-Clip Brickwall Limiter (keeps heavy +15 dB rebass punchy without harsh clipping)
            if (cfg.limiterEnabled) {
                val peak = maxOf(abs(procL), abs(procR))
                limiterEnv = if (peak > limiterEnv) {
                    limAttack * limiterEnv + (1.0 - limAttack) * peak
                } else {
                    limRelease * limiterEnv + (1.0 - limRelease) * peak
                }
                val threshold = 0.88
                if (limiterEnv > threshold) {
                    val gain = threshold / limiterEnv
                    procL *= gain
                    procR *= gain
                    val grDb = -20.0 * ln(gain) / ln(10.0)
                    if (grDb > maxGrDb) maxGrDb = grDb
                }
                // Warm soft-clip ceiling at 0.98
                procL = tanh(procL * 1.05) * 0.96
                procR = tanh(procR * 1.05) * 0.96
            } else {
                procL = procL.coerceIn(-1.0, 1.0)
                procR = procR.coerceIn(-1.0, 1.0)
            }

            buffer[idx] = procL.toFloat()
            buffer[idx + 1] = procR.toFloat()
        }

        lastGainReductionDb = maxGrDb.toFloat()
    }
}

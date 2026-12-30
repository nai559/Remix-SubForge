package com.example.audio.dsp

import com.example.model.SpectrumSnapshot
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time 4096-point Radix-2 Cooley-Tukey FFT analyzer with 48 logarithmic frequency bars
 * spanning 20 Hz to 16,000 Hz (~10.7 Hz resolution at 44.1 kHz for crisp sub-bass metering).
 */
class FftAnalyzer(
    private val fftSize: Int = 4096,
    val barCount: Int = 48
) {
    private val ringBuffer = FloatArray(fftSize)
    private var ringPos = 0

    private val hannWindow = FloatArray(fftSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))).toFloat()
    }

    private val real = DoubleArray(fftSize)
    private val imag = DoubleArray(fftSize)

    private val smoothedBars = FloatArray(barCount)
    private val peakHolds = FloatArray(barCount)

    private val minFreq = 20.0
    private val maxFreq = 16000.0

    // Precompute frequency boundaries for each logarithmic bar
    private val barLowFreqs = DoubleArray(barCount)
    private val barHighFreqs = DoubleArray(barCount)

    init {
        val ratio = maxFreq / minFreq
        for (i in 0 until barCount) {
            barLowFreqs[i] = minFreq * ratio.pow(i.toDouble() / barCount)
            barHighFreqs[i] = minFreq * ratio.pow((i + 1).toDouble() / barCount)
        }
    }

    fun reset() {
        ringBuffer.fill(0f)
        smoothedBars.fill(0f)
        peakHolds.fill(0f)
        ringPos = 0
    }

    fun pushMonoSamples(monoSamples: FloatArray, count: Int = monoSamples.size) {
        val limit = count.coerceAtMost(monoSamples.size)
        for (i in 0 until limit) {
            ringBuffer[ringPos] = monoSamples[i]
            ringPos = (ringPos + 1) % fftSize
        }
    }

    fun pushInterleavedStereo(stereoSamples: FloatArray, frameCount: Int) {
        for (i in 0 until frameCount) {
            val idx = i * 2
            val mono = (stereoSamples[idx] + stereoSamples[idx + 1]) * 0.5f
            ringBuffer[ringPos] = mono
            ringPos = (ringPos + 1) % fftSize
        }
    }

    fun computeSnapshot(
        sampleRate: Int,
        limiterGainReductionDb: Float
    ): SpectrumSnapshot {
        // Copy ring buffer in chronological order with Hann window
        var sumSq = 0.0
        for (i in 0 until fftSize) {
            val sample = ringBuffer[(ringPos + i) % fftSize]
            sumSq += sample * sample
            real[i] = (sample * hannWindow[i]).toDouble()
            imag[i] = 0.0
        }
        val rms = sqrt(sumSq / fftSize).toFloat().coerceIn(0f, 1f)

        fftInPlace(real, imag)

        val binHz = sampleRate.toDouble() / fftSize.toDouble()
        val halfN = fftSize / 2
        val normFactor = 2.0 / (fftSize * 0.5) // Compensate for Hann window coherent gain

        // Peak frequency tracking (20 Hz .. 2000 Hz focus for bass/musical peak)
        var maxMag = 0.0
        var peakBin = 1
        var subPowerSum = 0.0
        var subBinCount = 0

        val minBinPeak = (20.0 / binHz).toInt().coerceAtLeast(1)
        val maxBinPeak = (4000.0 / binHz).toInt().coerceAtMost(halfN - 2)
        val subLowBin = (20.0 / binHz).toInt().coerceAtLeast(1)
        val subHighBin = (80.0 / binHz).toInt().coerceAtMost(halfN - 1)

        val magnitudesLinear = DoubleArray(halfN)
        for (k in 1 until halfN) {
            val mag = sqrt(real[k] * real[k] + imag[k] * imag[k]) * normFactor
            magnitudesLinear[k] = mag
            if (k in minBinPeak..maxBinPeak && mag > maxMag) {
                maxMag = mag
                peakBin = k
            }
            if (k in subLowBin..subHighBin) {
                subPowerSum += mag * mag
                subBinCount++
            }
        }

        // Parabolic interpolation for sub-bin Hz accuracy (crucial for 30-35 Hz display!)
        val peakFreqHz = if (maxMag > 0.002 && peakBin in 1 until (halfN - 1)) {
            val y1 = magnitudesLinear[peakBin - 1]
            val y2 = magnitudesLinear[peakBin]
            val y3 = magnitudesLinear[peakBin + 1]
            val denom = (y1 - 2.0 * y2 + y3)
            val delta = if (kotlin.math.abs(denom) > 1e-12) {
                (0.5 * (y1 - y3) / denom).coerceIn(-0.5, 0.5)
            } else 0.0
            ((peakBin + delta) * binHz).toFloat()
        } else {
            0f
        }

        val subRms = if (subBinCount > 0) sqrt(subPowerSum / subBinCount) else 0.0
        val subEnergyDb = if (subRms > 1e-5) {
            (20.0 * log10(subRms)).toFloat().coerceIn(-60f, 0f)
        } else {
            -60f
        }

        // Map bins into 48 logarithmic display bars
        for (b in 0 until barCount) {
            val lowBin = (barLowFreqs[b] / binHz).toInt().coerceIn(1, halfN - 1)
            val highBin = (barHighFreqs[b] / binHz).toInt().coerceIn(lowBin, halfN - 1)

            var barPeak = 0.0
            for (k in lowBin..highBin) {
                if (magnitudesLinear[k] > barPeak) barPeak = magnitudesLinear[k]
            }

            // Convert magnitude to normalized 0..1 across -62 dBFS to -2 dBFS
            val db = if (barPeak > 1e-6) 20.0 * log10(barPeak) else -80.0
            val normalized = ((db + 62.0) / 60.0).toFloat().coerceIn(0f, 1f)

            // Fast attack, musical decay
            val current = smoothedBars[b]
            smoothedBars[b] = if (normalized > current) {
                current * 0.25f + normalized * 0.75f
            } else {
                current * 0.76f + normalized * 0.24f
            }

            // Peak hold with gentle falloff
            val hold = peakHolds[b]
            peakHolds[b] = if (smoothedBars[b] >= hold) {
                smoothedBars[b]
            } else {
                (hold - 0.015f).coerceAtLeast(smoothedBars[b])
            }
        }

        return SpectrumSnapshot(
            magnitudes = smoothedBars.toList(),
            peakHolds = peakHolds.toList(),
            peakFreqHz = peakFreqHz,
            subEnergyDb = subEnergyDb,
            rmsLevel = rms,
            limiterGainReductionDb = limiterGainReductionDb
        )
    }

    companion object {
        /**
         * Maps any frequency (20 Hz .. 16,000 Hz) to normalized horizontal position [0f..1f]
         * matching the logarithmic spectrum bar layout.
         */
        fun freqToLogFraction(freqHz: Float, minHz: Float = 20f, maxHz: Float = 16000f): Float {
            val clamped = freqHz.coerceIn(minHz, maxHz)
            return (ln(clamped / minHz) / ln(maxHz / minHz)).coerceIn(0f, 1f)
        }

        fun fftInPlace(real: DoubleArray, imag: DoubleArray) {
            val n = real.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                if (i < j) {
                    val tr = real[i]; real[i] = real[j]; real[j] = tr
                    val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
                }
            }

            var len = 2
            while (len <= n) {
                val halfLen = len shr 1
                val ang = -2.0 * PI / len
                val wLenRe = cos(ang)
                val wLenIm = sin(ang)
                var i = 0
                while (i < n) {
                    var wRe = 1.0
                    var wIm = 0.0
                    for (k in 0 until halfLen) {
                        val uRe = real[i + k]
                        val uIm = imag[i + k]
                        val vRe = real[i + k + halfLen] * wRe - imag[i + k + halfLen] * wIm
                        val vIm = real[i + k + halfLen] * wIm + imag[i + k + halfLen] * wRe
                        real[i + k] = uRe + vRe
                        imag[i + k] = uIm + vIm
                        real[i + k + halfLen] = uRe - vRe
                        imag[i + k + halfLen] = uIm - vIm
                        val nextWRe = wRe * wLenRe - wIm * wLenIm
                        wIm = wRe * wLenIm + wIm * wLenRe
                        wRe = nextWRe
                    }
                    i += len
                }
                len = len shl 1
            }
        }
    }
}

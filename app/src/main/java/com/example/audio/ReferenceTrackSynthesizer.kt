package com.example.audio

import com.example.model.ReferenceTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

data class DecodedAudioBuffer(
    val samples: FloatArray, // Interleaved stereo [-1f..1f]
    val sampleRate: Int,
    val title: String,
    val subtitle: String
) {
    val frameCount: Int get() = samples.size / 2
    val durationMs: Long get() = if (sampleRate > 0) (frameCount * 1000L) / sampleRate else 0L
}

/**
 * Synthesizes musical stereo 44.1 kHz studio reference tracks in memory so users can audition
 * real-time sub-bass generation, DownLow cutoff boosting, vocal preservation, speed scaling,
 * and multi-format export immediately on launch.
 */
object ReferenceTrackSynthesizer {
    const val DEFAULT_SAMPLE_RATE = 44100

    fun generate(track: ReferenceTrack, sampleRate: Int = DEFAULT_SAMPLE_RATE): DecodedAudioBuffer {
        val totalFrames = track.durationSec * sampleRate
        val stereo = FloatArray(totalFrames * 2)
        when (track) {
            ReferenceTrack.TRAP_808_GROOVE -> renderTrap808(stereo, totalFrames, sampleRate)
            ReferenceTrack.SUB_SWEEP_TEST -> renderSubSweep(stereo, totalFrames, sampleRate)
            ReferenceTrack.VOCAL_KICK_STUDIO -> renderVocalKick(stereo, totalFrames, sampleRate)
        }
        return DecodedAudioBuffer(
            samples = stereo,
            sampleRate = sampleRate,
            title = track.title,
            subtitle = track.subtitle
        )
    }

    private fun renderTrap808(out: FloatArray, frames: Int, sr: Int) {
        val bpm = 132.0
        val beatSec = 60.0 / bpm
        val barSec = beatSec * 4.0
        val bassNotes = doubleArrayOf(65.41, 65.41, 58.27, 51.91) // C2, C2, Bb1, Ab1
        val leadNotes = doubleArrayOf(523.25, 622.25, 783.99, 698.46, 622.25, 523.25, 466.16, 523.25)
        val rng = Random(42)

        var kickPhase = 0.0
        var bassPhase = 0.0
        var leadPhase = 0.0

        for (i in 0 until frames) {
            val t = i.toDouble() / sr
            val barIdx = (t / barSec).toInt()
            val beatPos = (t % beatSec) / beatSec
            val barPos = (t % barSec) / barSec
            val eighthPos = ((t * 2.0) % beatSec) / beatSec

            // Tight punchy kick on beat 1, 2.5, 3
            val kickTrigger = when {
                barPos < 0.25 -> barPos * 4.0
                barPos in 0.375..0.625 -> (barPos - 0.375) * 4.0
                barPos >= 0.75 -> (barPos - 0.75) * 4.0
                else -> 1.0
            }
            val kickEnv = exp(-kickTrigger * 14.0)
            val kickFreq = 54.0 + 95.0 * exp(-kickTrigger * 34.0)
            kickPhase += 2.0 * PI * kickFreq / sr
            val kick = sin(kickPhase) * kickEnv * 0.42

            // Upper-bass 808 body (52-65 Hz so octave-down produces crisp 26-33 Hz sub!)
            val noteFreq = bassNotes[barIdx % bassNotes.size]
            val bassEnv = exp(-beatPos * 3.1) * (1.0 - exp(-beatPos * 85.0))
            bassPhase += 2.0 * PI * noteFreq / sr
            val bass = (sin(bassPhase) + 0.28 * sin(2.0 * bassPhase)) * bassEnv * 0.30

            // Snare + hi-hat high-frequency texture
            val snareWindow = if (barPos in 0.25..0.42) (barPos - 0.25) * 6.0
            else if (barPos in 0.75..0.92) (barPos - 0.75) * 6.0 else 1.0
            val snareNoise = (rng.nextDouble() * 2.0 - 1.0) * exp(-snareWindow * 22.0) * 0.14
            val hatNoise = (rng.nextDouble() * 2.0 - 1.0) * exp(-eighthPos * 42.0) * 0.055

            // Vocal-range synth melody (500 Hz - 1.6 kHz)
            val step = ((t / (beatSec * 0.5)).toInt()) % leadNotes.size
            val leadFreq = leadNotes[step]
            val leadEnv = exp(-eighthPos * 4.5) * (1.0 - exp(-eighthPos * 60.0))
            leadPhase += 2.0 * PI * leadFreq / sr
            val leadL = (sin(leadPhase) * 0.65 + sin(leadPhase * 2.0) * 0.22) * leadEnv * 0.17
            val leadR = (sin(leadPhase + 0.35) * 0.65 + sin(leadPhase * 2.0 + 0.5) * 0.22) * leadEnv * 0.17

            val mixL = (kick + bass + snareNoise + hatNoise + leadL).coerceIn(-0.95, 0.95)
            val mixR = (kick + bass + snareNoise * 0.9 + hatNoise * 1.1 + leadR).coerceIn(-0.95, 0.95)
            out[i * 2] = mixL.toFloat()
            out[i * 2 + 1] = mixR.toFloat()
        }
    }

    private fun renderSubSweep(out: FloatArray, frames: Int, sr: Int) {
        val duration = frames.toDouble() / sr
        val fStart = 96.0
        val fEnd = 24.0
        var phase = 0.0
        var chimePhase = 0.0

        for (i in 0 until frames) {
            val t = i.toDouble() / sr
            val norm = (t / duration).coerceIn(0.0, 1.0)
            // Smooth logarithmic downward sweep across 96 Hz -> 24 Hz (passing right through 35..30 Hz)
            val freq = fStart * (fEnd / fStart).pow(norm)
            phase += 2.0 * PI * freq / sr

            // Pulse rhythm every 0.5 sec so envelope followers and Fixed Hz lock trigger cleanly
            val pulsePos = (t % 0.5) / 0.5
            val pulseEnv = 0.35 + 0.65 * exp(-pulsePos * 4.2) * (1.0 - exp(-pulsePos * 90.0))
            val sweepTone = (sin(phase) * 0.52 + sin(phase * 2.0) * 0.12) * pulseEnv

            // Gentle stereo mid-range reference chime (1.1 kHz / 1.65 kHz)
            chimePhase += 2.0 * PI * 1100.0 / sr
            val chimeEnv = exp(-((t % 1.0)) * 7.5) * 0.10
            val chimeL = sin(chimePhase) * chimeEnv
            val chimeR = sin(chimePhase * 1.5) * chimeEnv

            val fadeEdge = (t / 0.05).coerceAtMost(1.0) * ((duration - t) / 0.08).coerceIn(0.0, 1.0)
            out[i * 2] = ((sweepTone + chimeL) * fadeEdge).toFloat()
            out[i * 2 + 1] = ((sweepTone + chimeR) * fadeEdge).toFloat()
        }
    }

    private fun renderVocalKick(out: FloatArray, frames: Int, sr: Int) {
        val bpm = 118.0
        val beatSec = 60.0 / bpm
        val vocalNotes = doubleArrayOf(293.66, 349.23, 392.0, 440.0, 392.0, 349.23, 329.63, 293.66)
        var kickPhase = 0.0
        var bassPhase = 0.0
        var vPhase1 = 0.0
        var vPhase2 = 0.0
        var vPhase3 = 0.0

        for (i in 0 until frames) {
            val t = i.toDouble() / sr
            val beatPos = (t % beatSec) / beatSec
            val noteIdx = ((t / (beatSec * 2.0)).toInt()) % vocalNotes.size
            val notePos = ((t % (beatSec * 2.0)) / (beatSec * 2.0))

            // Tight 58 Hz club kick
            val kickEnv = exp(-beatPos * 12.5)
            val kickFreq = 58.0 + 75.0 * exp(-beatPos * 32.0)
            kickPhase += 2.0 * PI * kickFreq / sr
            val kick = sin(kickPhase) * kickEnv * 0.44

            // Offbeat bassline (62 Hz)
            val bassPos = ((t + beatSec * 0.5) % beatSec) / beatSec
            val bassEnv = exp(-bassPos * 5.0) * (1.0 - exp(-bassPos * 70.0))
            bassPhase += 2.0 * PI * 62.0 / sr
            val bass = (sin(bassPhase) + 0.2 * sin(2.0 * bassPhase)) * bassEnv * 0.28

            // Warm formant-style vocal stack (fundamental + 1st/2nd vocal formants ~650 Hz & 2.2 kHz)
            val vibrato = 1.0 + 0.008 * sin(2.0 * PI * 5.4 * t)
            val f0 = vocalNotes[noteIdx] * vibrato
            vPhase1 += 2.0 * PI * f0 / sr
            vPhase2 += 2.0 * PI * (f0 * 2.0) / sr
            vPhase3 += 2.0 * PI * (f0 * 4.0) / sr
            val vocalEnv = (1.0 - exp(-notePos * 18.0)) * exp(-notePos * 1.4)
            val vocalCore = (sin(vPhase1) * 0.52 + sin(vPhase2) * 0.34 + sin(vPhase3) * 0.16) * vocalEnv * 0.28

            val shimmerL = sin(vPhase2 + 0.4) * vocalEnv * 0.07
            val shimmerR = sin(vPhase2 - 0.4) * vocalEnv * 0.07

            out[i * 2] = (kick + bass + vocalCore + shimmerL).coerceIn(-0.95, 0.95).toFloat()
            out[i * 2 + 1] = (kick + bass + vocalCore + shimmerR).coerceIn(-0.95, 0.95).toFloat()
        }
    }
}

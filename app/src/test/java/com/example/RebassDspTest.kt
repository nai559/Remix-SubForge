package com.example

import com.example.audio.AudioExportEngine
import com.example.audio.DecodedAudioBuffer
import com.example.audio.ReferenceTrackSynthesizer
import com.example.audio.dsp.FftAnalyzer
import com.example.audio.dsp.RebassDspProcessor
import com.example.model.RebassConfig
import com.example.model.RebassMode
import com.example.model.ReferenceTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.sin

class RebassDspTest {

    @Test
    fun fftAnalyzerAccuratelyDetects32HzTone() {
        val sr = 44100
        val analyzer = FftAnalyzer(fftSize = 4096, barCount = 48)
        val mono = FloatArray(8192) { i ->
            (0.6 * sin(2.0 * PI * 32.0 * i / sr)).toFloat()
        }
        analyzer.pushMonoSamples(mono)
        val snapshot = analyzer.computeSnapshot(sr, 0f)
        assertTrue(
            "Expected peak near 32 Hz, got ${snapshot.peakFreqHz}",
            snapshot.peakFreqHz in 29.0f..35.0f
        )
        assertTrue("Expected strong sub energy, got ${snapshot.subEnergyDb}", snapshot.subEnergyDb > -25f)
    }

    @Test
    fun fixedHzLockSynthesizes32HzEnergyFrom64HzInput() {
        val sr = 44100
        val frames = 8192
        // Feed pure 64 Hz signal (no 32 Hz energy originally)
        val stereo = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = (0.35 * sin(2.0 * PI * 64.0 * i / sr)).toFloat()
            stereo[i * 2] = s
            stereo[i * 2 + 1] = s
        }

        val dsp = RebassDspProcessor(sr)
        dsp.updateConfig(
            RebassConfig(
                mode = RebassMode.FIXED_HZ,
                fixedFrequencyHz = 32f,
                lowCutoffHz = 30f,
                highCutoffHz = 35f,
                bassBoostDb = 12f,
                subHarmonicMix = 0.85f,
                vocalPreserveEnabled = true,
                limiterEnabled = true
            )
        )
        dsp.processStereoInPlace(stereo, frames)

        val analyzer = FftAnalyzer(fftSize = 4096, barCount = 48)
        analyzer.pushInterleavedStereo(stereo, frames)
        val snap = analyzer.computeSnapshot(sr, dsp.lastGainReductionDb)

        // Sub-bass energy must be strongly present and peak cleanly bounded
        assertTrue("Sub energy should be boosted > -28 dB, got ${snap.subEnergyDb}", snap.subEnergyDb > -28f)
        assertTrue("Output must stay within [-1, 1] limiter bounds", stereo.all { it in -1.0f..1.0f })
    }

    @Test
    fun wavAndFlacExportersProduceValidHeaders() {
        val sampleBuf = ReferenceTrackSynthesizer.generate(ReferenceTrack.SUB_SWEEP_TEST, 44100)
        // Take first 0.5 second for fast unit test
        val shortFrames = 22050
        val shortStereo = sampleBuf.samples.copyOf(shortFrames * 2)
        val shortBuffer = DecodedAudioBuffer(shortStereo, 44100, "Test", "Test")

        val rendered = AudioExportEngine.renderProcessedAudio(
            source = shortBuffer,
            config = RebassConfig(playbackSpeed = 0.85f, bassBoostDb = 10f),
            targetSampleRate = 44100
        )
        // Slowed to 0.85x should produce longer audio than original
        assertTrue("Slowed 0.85x output should be longer", rendered.size > shortStereo.size)

        val wavOut = ByteArrayOutputStream()
        val wavBytes = AudioExportEngine.writeWav(wavOut, rendered, 44100)
        val wavData = wavOut.toByteArray()
        assertEquals("RIFF", String(wavData, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wavData, 8, 4, Charsets.US_ASCII))
        assertEquals(wavBytes, wavData.size.toLong())

        val flacOut = ByteArrayOutputStream()
        val flacBytes = AudioExportEngine.writeFlac(flacOut, rendered, 44100)
        val flacData = flacOut.toByteArray()
        assertEquals("fLaC", String(flacData, 0, 4, Charsets.US_ASCII))
        assertEquals(flacBytes, flacData.size.toLong())
        // Verify first frame sync code 0xFF 0xF8 starts right after 4 (magic) + 4 (header) + 34 (STREAMINFO) = byte 42
        assertEquals(0xFF, flacData[42].toInt() and 0xFF)
        assertEquals(0xF8, flacData[43].toInt() and 0xFF)
    }

    @Test
    fun sineToneGeneratorProducesAccuratePureSineWithin20To80Hz() {
        val sr = 44100
        val engine = com.example.audio.SineToneGeneratorEngine(sr)
        try {
            // Verify clamping to 20..80 Hz range
            engine.setFrequency(10f)
            assertEquals(20f, engine.frequencyHz.value, 0.01f)
            engine.setFrequency(150f)
            assertEquals(80f, engine.frequencyHz.value, 0.01f)

            // Generate 40 Hz pure sine tone and verify FFT peak
            engine.setSmoothGlide(false)
            engine.setFrequency(40f)
            engine.setVolume(0.85f)
            engine.onPresetPadPress(40f)

            val frames = 8192
            val stereo = FloatArray(frames * 2)
            // Warm up envelope then capture measurement block
            engine.renderBlock(stereo, 2048, sr)
            val peak = engine.renderBlock(stereo, frames, sr)
            assertTrue("Expected audible peak > 0.5, got $peak", peak > 0.5f)
            assertTrue("Output must stay safely within [-1, 1]", stereo.all { it in -1.0f..1.0f })

            val analyzer = FftAnalyzer(fftSize = 4096, barCount = 48)
            analyzer.pushInterleavedStereo(stereo, frames)
            val snap = analyzer.computeSnapshot(sr, 0f)
            assertTrue(
                "Expected sine peak near 40 Hz, got ${snap.peakFreqHz}",
                snap.peakFreqHz in 37.0f..43.0f
            )
        } finally {
            engine.release()
        }
    }
}

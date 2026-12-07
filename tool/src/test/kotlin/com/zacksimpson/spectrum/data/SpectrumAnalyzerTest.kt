package com.zacksimpson.spectrum.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpectrumAnalyzerTest {
    @Test
    fun fractionAtFrequencyMatchesTheCurveEndpoints() {
        assertTrue(abs(fractionAtFrequency(MIN_FREQUENCY) - 0f) < 1e-4)
        assertTrue(abs(fractionAtFrequency(MAX_FREQUENCY) - 1f) < 1e-4)
    }

    @Test
    fun fractionAndFrequencyRoundTrip() {
        val original = 1_000.0
        val fraction = fractionAtFrequency(original)
        val recovered = frequencyAtFraction(fraction.toDouble())
        assertTrue(abs(recovered - original) < 1.0, "recovered $recovered too far from $original")
    }


    @Test
    fun higherTonePeaksInHigherBand() {
        val analyzer = SpectrumAnalyzer()

        val lowPeak = analyzer.analyze(tone(220.0), SAMPLE_RATE).bands.dominantBand()
        val highPeak = analyzer.analyze(tone(4_000.0), SAMPLE_RATE).bands.dominantBand()

        assertTrue(lowPeak >= 0)
        assertTrue(highPeak > lowPeak)
    }

    @Test
    fun silenceProducesEmptySpectrumAndNoPeak() {
        val frame = SpectrumAnalyzer().analyze(ShortArray(2_048), SAMPLE_RATE)

        assertTrue(frame.bands.all { it == 0f })
        assertNull(frame.peakFrequencyHz)
    }

    @Test
    fun quietToneBelowSilenceThresholdReportsNoPeak() {
        val frame = SpectrumAnalyzer().analyze(tone(440.0, amplitude = 0.001), SAMPLE_RATE)

        assertNull(frame.peakFrequencyHz)
    }

    @Test
    fun peakFrequencyMatchesTheToneWithinOneBin() {
        val analyzer = SpectrumAnalyzer(fftSize = 2_048)
        val peak = analyzer.analyze(tone(440.0), SAMPLE_RATE).peakFrequencyHz

        requireNotNull(peak)
        val binWidth = SAMPLE_RATE / 2_048.0
        assertTrue(abs(peak - 440.0) < binWidth, "peak $peak too far from 440")
    }

    @Test
    fun spectrumIsFiniteAndClamped() {
        val bands = SpectrumAnalyzer().analyze(tone(1_500.0), SAMPLE_RATE).bands

        assertTrue(bands.all { it.isFinite() && it in 0f..1f })
    }

    private fun tone(frequency: Double, amplitude: Double = 1.0): ShortArray = ShortArray(2_048) { index ->
        (sin(2.0 * PI * frequency * index / SAMPLE_RATE) * Short.MAX_VALUE * amplitude).toInt().toShort()
    }

    private fun FloatArray.dominantBand(): Int = indices.maxByOrNull { this[it] } ?: -1

    companion object {
        private const val SAMPLE_RATE = 48_000
    }
}

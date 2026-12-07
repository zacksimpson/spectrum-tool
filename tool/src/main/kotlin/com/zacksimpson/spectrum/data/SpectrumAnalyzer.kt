package com.zacksimpson.spectrum.data

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/** one analyzed frame: band levels, peak frequency, and input level in dBFS (uncalibrated) */
data class SpectrumFrame(val bands: FloatArray, val peakFrequencyHz: Float?, val decibelsFullScale: Float)

class SpectrumAnalyzer(
    private val fftSize: Int = 2_048,
    private val bandCount: Int = 48,
) {
    init {
        require(fftSize > 0 && fftSize.countOneBits() == 1)
        require(bandCount > 0)
    }

    private val real = DoubleArray(fftSize)
    private val imaginary = DoubleArray(fftSize)
    private val window = DoubleArray(fftSize) { index ->
        0.5 * (1.0 - cos(2.0 * PI * index / (fftSize - 1)))
    }
    private var peakMagnitude = 0f

    fun reset() {
        peakMagnitude = 0f
    }

    fun analyze(samples: ShortArray, sampleRate: Int): SpectrumFrame {
        var sumSquares = 0.0
        for (index in 0 until fftSize) {
            val sample = samples.getOrElse(index) { 0 } / Short.MAX_VALUE.toDouble()
            sumSquares += sample * sample
            real[index] = sample * window[index]
            imaginary[index] = 0.0
        }
        fft(real, imaginary)

        val nyquist = sampleRate / 2.0
        val minFrequency = MIN_FREQUENCY.coerceAtMost(nyquist)
        val maxFrequency = MAX_FREQUENCY.coerceAtMost(nyquist)

        val bands = FloatArray(bandCount)
        for (band in bands.indices) {
            val low = exponentialFrequency(minFrequency, maxFrequency, band.toDouble() / bandCount)
            val high = exponentialFrequency(minFrequency, maxFrequency, (band + 1.0) / bandCount)
            val lowBin = (low * fftSize / sampleRate).toInt().coerceIn(1, fftSize / 2)
            val highBin = (high * fftSize / sampleRate).toInt().coerceIn(lowBin + 1, fftSize / 2 + 1)
            var magnitude = 0.0
            for (bin in lowBin until highBin) {
                magnitude = maxOf(magnitude, real[bin] * real[bin] + imaginary[bin] * imaginary[bin])
            }
            bands[band] = ln(1.0 + magnitude * MAGNITUDE_GAIN).toFloat()
            peakMagnitude = maxOf(peakMagnitude, bands[band])
        }
        if (peakMagnitude > 0f) {
            for (index in bands.indices) {
                bands[index] = (bands[index] / peakMagnitude).coerceIn(0f, 1f)
            }
        }

        // gate the peak reading on input level so room noise doesn't get reported as a note
        val rms = sqrt(sumSquares / fftSize)
        val peakFrequencyHz = if (rms >= SILENCE_RMS_THRESHOLD) {
            findPeakFrequency(sampleRate, minFrequency, maxFrequency)
        } else {
            null
        }
        val decibelsFullScale = (20.0 * log10(rms.coerceAtLeast(EPSILON))).toFloat()

        return SpectrumFrame(bands, peakFrequencyHz, decibelsFullScale)
    }

    /** loudest bin in range, refined to sub-bin precision via parabolic interpolation */
    private fun findPeakFrequency(sampleRate: Int, minFrequency: Double, maxFrequency: Double): Float? {
        val minBin = (minFrequency * fftSize / sampleRate).toInt().coerceIn(1, fftSize / 2 - 1)
        val maxBin = (maxFrequency * fftSize / sampleRate).toInt().coerceIn(minBin + 1, fftSize / 2 - 1)

        var peakBin = -1
        var peakValue = 0.0
        for (bin in minBin..maxBin) {
            val magnitude = real[bin] * real[bin] + imaginary[bin] * imaginary[bin]
            if (magnitude > peakValue) {
                peakValue = magnitude
                peakBin = bin
            }
        }
        if (peakBin <= 0) return null

        val left = magnitudeAt(peakBin - 1)
        val center = ln(EPSILON + peakValue)
        val right = magnitudeAt(peakBin + 1)
        val denominator = left - 2.0 * center + right
        val offset = if (denominator != 0.0) 0.5 * (left - right) / denominator else 0.0

        return ((peakBin + offset) * sampleRate / fftSize).toFloat()
    }

    private fun magnitudeAt(bin: Int): Double =
        ln(EPSILON + real[bin] * real[bin] + imaginary[bin] * imaginary[bin])

    companion object {
        private const val MAGNITUDE_GAIN = 10_000.0
        private const val SILENCE_RMS_THRESHOLD = 0.015
        private const val EPSILON = 1e-12
    }
}

/** display range shared with the ui: the curve's x-axis runs 20 hz - 20 khz */
const val MIN_FREQUENCY = 20.0
const val MAX_FREQUENCY = 20_000.0

/** inverse of the curve's x-axis mapping: the frequency at horizontal [fraction] (0..1) */
fun frequencyAtFraction(fraction: Double): Float = exponentialFrequency(MIN_FREQUENCY, MAX_FREQUENCY, fraction).toFloat()

/** forward mapping: the horizontal fraction (0..1) where [frequencyHz] falls on the curve */
fun fractionAtFrequency(frequencyHz: Double): Float =
    (ln(frequencyHz / MIN_FREQUENCY) / ln(MAX_FREQUENCY / MIN_FREQUENCY)).toFloat()

private fun fft(real: DoubleArray, imaginary: DoubleArray) {
    val size = real.size
    var target = 0
    for (index in 1 until size) {
        var bit = size shr 1
        while (target and bit != 0) {
            target = target xor bit
            bit = bit shr 1
        }
        target = target xor bit
        if (index < target) {
            val realValue = real[index]
            real[index] = real[target]
            real[target] = realValue
            val imaginaryValue = imaginary[index]
            imaginary[index] = imaginary[target]
            imaginary[target] = imaginaryValue
        }
    }

    var length = 2
    while (length <= size) {
        val angle = -2.0 * PI / length
        val stepReal = cos(angle)
        val stepImaginary = sin(angle)
        for (start in 0 until size step length) {
            var twiddleReal = 1.0
            var twiddleImaginary = 0.0
            for (offset in 0 until length / 2) {
                val even = start + offset
                val odd = even + length / 2
                val oddReal = real[odd] * twiddleReal - imaginary[odd] * twiddleImaginary
                val oddImaginary = real[odd] * twiddleImaginary + imaginary[odd] * twiddleReal
                real[odd] = real[even] - oddReal
                imaginary[odd] = imaginary[even] - oddImaginary
                real[even] += oddReal
                imaginary[even] += oddImaginary
                val nextReal = twiddleReal * stepReal - twiddleImaginary * stepImaginary
                twiddleImaginary = twiddleReal * stepImaginary + twiddleImaginary * stepReal
                twiddleReal = nextReal
            }
        }
        length = length shl 1
    }
}

private fun exponentialFrequency(min: Double, max: Double, fraction: Double): Double =
    min * (max / min).pow(fraction)

private fun Double.pow(exponent: Double): Double = kotlin.math.exp(ln(this) * exponent)

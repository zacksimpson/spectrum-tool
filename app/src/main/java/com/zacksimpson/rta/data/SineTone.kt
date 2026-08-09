package com.zacksimpson.rta.data

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

/** sine tone with phase-continuous frequency changes and fade in/out, so retuning never clicks */
class SineTone(private val sampleRate: Int = 48_000) {
    private val targetFrequencyHz = AtomicReference(440f)
    private val running = AtomicBoolean(false)

    fun start(frequencyHz: Float) {
        targetFrequencyHz.set(frequencyHz)
        if (running.getAndSet(true)) return
        thread(start = true, isDaemon = true, name = "SineTone") { run() }
    }

    fun setFrequency(frequencyHz: Float) {
        targetFrequencyHz.set(frequencyHz)
    }

    fun stop() {
        running.set(false)
    }

    private fun run() {
        val minBufferBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferFrames = maxOf(BUFFER_FRAMES, minBufferBytes / Short.SIZE_BYTES)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build(),
            )
            .setBufferSizeInBytes(bufferFrames * Short.SIZE_BYTES)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        var phase = 0.0
        var framesIntoFadeIn = 0
        val buffer = ShortArray(bufferFrames)
        track.play()
        while (running.get()) {
            val phaseStep = 2.0 * PI * targetFrequencyHz.get() / sampleRate
            for (i in buffer.indices) {
                val amplitude = AMPLITUDE * (framesIntoFadeIn.toFloat() / FADE_FRAMES).coerceIn(0f, 1f)
                buffer[i] = (sin(phase) * Short.MAX_VALUE * amplitude).toInt().toShort()
                phase = (phase + phaseStep) % (2.0 * PI)
                framesIntoFadeIn++
            }
            track.write(buffer, 0, buffer.size)
        }

        // fade out over one buffer instead of stopping cold
        val phaseStep = 2.0 * PI * targetFrequencyHz.get() / sampleRate
        for (i in buffer.indices) {
            val amplitude = AMPLITUDE * (1f - i.toFloat() / buffer.size)
            buffer[i] = (sin(phase) * Short.MAX_VALUE * amplitude).toInt().toShort()
            phase = (phase + phaseStep) % (2.0 * PI)
        }
        track.write(buffer, 0, buffer.size)
        track.stop()
        track.release()
    }

    companion object {
        private const val BUFFER_FRAMES = 512
        private const val FADE_FRAMES = 4_000
        private const val AMPLITUDE = 0.3f
    }
}

package com.zacksimpson.spectrum.data

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow

class AudioCaptureException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** captures mono 16-bit PCM; cancelling collection stops the microphone */
class AudioCapture(
    private val sampleRate: Int,
    private val bufferFrames: Int,
) {
    private val running = AtomicBoolean(false)
    private var audioRecord: AudioRecord? = null
    private var captureThread: Thread? = null

    @SuppressLint("MissingPermission")
    private fun start(onBuffer: (ShortArray, Int) -> Unit) {
        stop()
        val minBufferBytes = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBufferBytes <= 0) {
            throw AudioCaptureException("Unsupported capture format (sampleRate=$sampleRate)")
        }

        val frames = maxOf(bufferFrames, (minBufferBytes + Short.SIZE_BYTES - 1) / Short.SIZE_BYTES)
        val record = try {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.UNPROCESSED)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build(),
                )
                .setBufferSizeInBytes(frames * Short.SIZE_BYTES)
                .build()
        } catch (e: SecurityException) {
            throw AudioCaptureException("Microphone permission was denied", e)
        } catch (e: Exception) {
            throw AudioCaptureException("Could not create the audio recorder", e)
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw AudioCaptureException("Microphone is unavailable")
        }

        try {
            record.startRecording()
        } catch (e: SecurityException) {
            record.release()
            throw AudioCaptureException("Microphone permission was denied", e)
        } catch (e: Exception) {
            record.release()
            throw AudioCaptureException("Could not start the microphone", e)
        }

        audioRecord = record
        running.set(true)
        captureThread = thread(start = true, isDaemon = true, name = "AudioCapture") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val buffer = ShortArray(frames)
            while (running.get()) {
                val read = record.read(buffer, 0, buffer.size)
                if (read > 0) onBuffer(buffer, read)
            }
        }
    }

    private fun stop() {
        running.set(false)
        val record = audioRecord
        audioRecord = null
        if (record != null) {
            runCatching { record.stop() }
            record.release()
        }
        val thread = captureThread
        captureThread = null
        if (thread != null && thread !== Thread.currentThread()) {
            runCatching { thread.join(STOP_JOIN_TIMEOUT_MS) }
        }
    }

    fun asFlow(): Flow<ShortArray> = callbackFlow {
        start { buffer, count -> trySend(buffer.copyOf(count)) }
        awaitClose { stop() }
    }.buffer(Channel.CONFLATED)

    companion object {
        private const val STOP_JOIN_TIMEOUT_MS = 500L
    }
}

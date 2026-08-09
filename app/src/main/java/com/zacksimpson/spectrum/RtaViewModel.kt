package com.zacksimpson.spectrum

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zacksimpson.spectrum.data.AudioCapture
import com.zacksimpson.spectrum.data.SpectrumAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

enum class RtaState {
    PermissionRequired,
    Live,
    Held,
}

class RtaViewModel : ViewModel() {
    val screenState = MutableStateFlow(RtaState.PermissionRequired)
    val bands = MutableStateFlow(FloatArray(BAND_COUNT))
    val peakFrequencyHz = MutableStateFlow<Float?>(null)
    val error = MutableStateFlow<String?>(null)
    val toneEnabled = MutableStateFlow(false)
    val decibelsFullScale = MutableStateFlow<Float?>(null)
    val showDecibelMeter = MutableStateFlow(false)

    private val analyzer = SpectrumAnalyzer(fftSize = FFT_SIZE, bandCount = BAND_COUNT)
    private val capture = AudioCapture(sampleRate = SAMPLE_RATE, bufferFrames = FFT_SIZE)
    private var captureJob: Job? = null
    private var pausedForTonePreview = false

    fun onPermissionResult(granted: Boolean) {
        when {
            granted && screenState.value == RtaState.PermissionRequired -> startListening()
            !granted -> {
                stopListening()
                screenState.value = RtaState.PermissionRequired
            }
        }
    }

    /** freezes the display on the last reading; tap again to resume */
    fun toggleHold() {
        when (screenState.value) {
            RtaState.Live -> {
                captureJob?.cancel()
                captureJob = null
                screenState.value = RtaState.Held
            }
            RtaState.Held -> startListening()
            RtaState.PermissionRequired -> Unit
        }
    }

    fun toggleTone() {
        toneEnabled.value = !toneEnabled.value
    }

    /** the meter always reads live, so switching to it resumes capture if it was held */
    fun toggleDecibelMeter() {
        showDecibelMeter.value = !showDecibelMeter.value
        if (showDecibelMeter.value && screenState.value == RtaState.Held) {
            startListening()
        }
    }

    /** pauses capture while a preview tone plays, so the speaker doesn't feed back into the curve */
    fun onTonePreviewStart() {
        if (screenState.value == RtaState.Live && captureJob != null) {
            captureJob?.cancel()
            captureJob = null
            pausedForTonePreview = true
        }
    }

    fun onTonePreviewEnd() {
        if (pausedForTonePreview) {
            pausedForTonePreview = false
            startListening()
        }
    }

    fun onScreenHide() {
        pausedForTonePreview = false
        stopListening()
    }

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }

    private fun startListening() {
        error.value = null
        screenState.value = RtaState.Live
        analyzer.reset()
        var nextFrameAtNs = 0L
        captureJob = viewModelScope.launch {
            capture.asFlow()
                .conflate()
                .mapNotNull { samples ->
                    val now = System.nanoTime()
                    if (now < nextFrameAtNs) return@mapNotNull null
                    nextFrameAtNs = now + FRAME_INTERVAL_NS
                    analyzer.analyze(samples, SAMPLE_RATE)
                }
                .flowOn(Dispatchers.Default)
                .catch { cause ->
                    error.value = cause.message ?: "Capture failed"
                    stopListening()
                    screenState.value = RtaState.PermissionRequired
                }
                .collect { frame ->
                    bands.value = frame.bands
                    peakFrequencyHz.value = frame.peakFrequencyHz
                    val previous = decibelsFullScale.value
                    decibelsFullScale.value = if (previous == null) {
                        frame.decibelsFullScale
                    } else {
                        previous + (frame.decibelsFullScale - previous) * DECIBEL_SMOOTHING
                    }
                }
        }
    }

    private fun stopListening() {
        captureJob?.cancel()
        captureJob = null
        bands.value = FloatArray(BAND_COUNT)
        peakFrequencyHz.value = null
        decibelsFullScale.value = null
    }

    companion object {
        const val FFT_SIZE = 2_048
        const val BAND_COUNT = 48
        const val SAMPLE_RATE = 48_000
        private const val FRAME_INTERVAL_NS = 50_000_000L
        private const val DECIBEL_SMOOTHING = 0.3f
    }
}

package com.zacksimpson.spectrum

import android.Manifest
import androidx.lifecycle.viewModelScope
import com.thelightphone.sdk.LightViewModel
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.audio.CaptureConfig
import com.thelightphone.sdk.audio.LightAudio
import com.thelightphone.sdk.audio.MicSource
import com.thelightphone.sdk.checkPermission
import com.thelightphone.sdk.shared.LightServiceMethod
import com.thelightphone.sdk.shared.asKotlinResult
import com.zacksimpson.spectrum.data.SpectrumAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

enum class SpectrumState {
    PermissionRequired,
    Live,
    Held,
}

/** Light's permission screen opens on its own once; our own allow page only follows a denial */
enum class MicPrompt {
    Pending,
    Launched,
    Finished,
}

class SpectrumViewModel(audio: LightAudio) : LightViewModel<Unit>() {
    val screenState = MutableStateFlow(SpectrumState.PermissionRequired)
    val bands = MutableStateFlow(FloatArray(BAND_COUNT))
    val peakFrequencyHz = MutableStateFlow<Float?>(null)
    val error = MutableStateFlow<String?>(null)
    val toneEnabled = MutableStateFlow(false)
    val decibelsFullScale = MutableStateFlow<Float?>(null)
    val showDecibelMeter = MutableStateFlow(false)
    val permissionChecked = MutableStateFlow(false)
    val micPrompt = MutableStateFlow(MicPrompt.Pending)

    private val sampleRate = audio.capabilities.sampleRate.takeIf { it > 0 } ?: DEFAULT_SAMPLE_RATE
    private val analyzer = SpectrumAnalyzer(fftSize = FFT_SIZE, bandCount = BAND_COUNT)
    private val capture = audio.newCapture(
        CaptureConfig(sampleRate = sampleRate, bufferFrames = FFT_SIZE, source = MicSource.Unprocessed),
    )
    private var captureJob: Job? = null
    private var pausedForTonePreview = false

    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        viewModelScope.launch { refreshPermission() }
    }

    override fun onScreenHide(screen: SimpleLightScreen<Unit>) {
        pausedForTonePreview = false
        stopListening()
    }

    /** the sdk reports backgrounding here, not through onScreenHide, so release the mic */
    override fun onAppPause() {
        pausedForTonePreview = false
        captureJob?.cancel()
        captureJob = null
    }

    /** freezes the display on the last reading; tap again to resume */
    fun toggleHold() {
        when (screenState.value) {
            SpectrumState.Live -> {
                captureJob?.cancel()
                captureJob = null
                screenState.value = SpectrumState.Held
            }
            SpectrumState.Held -> startListening()
            SpectrumState.PermissionRequired -> Unit
        }
    }

    fun toggleTone() {
        toneEnabled.value = !toneEnabled.value
    }

    /** the meter always reads live, so switching to it resumes capture if it was held */
    fun toggleDecibelMeter() {
        showDecibelMeter.value = !showDecibelMeter.value
        if (showDecibelMeter.value && screenState.value == SpectrumState.Held) {
            startListening()
        }
    }

    /** pauses capture while a preview tone plays, so the speaker doesn't feed back into the chart */
    fun onTonePreviewStart() {
        if (screenState.value == SpectrumState.Live && captureJob != null) {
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

    fun onMicPromptLaunched() {
        micPrompt.value = MicPrompt.Launched
    }

    /** nothing could be launched, so fall back to the manual allow page */
    fun onMicPromptSkipped() {
        micPrompt.value = MicPrompt.Finished
    }

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }

    private suspend fun refreshPermission() {
        val granted = checkPermission(Manifest.permission.RECORD_AUDIO).asKotlinResult
            .map { it.permissionResult == LightServiceMethod.GetPermission.Result.Granted }
            .getOrDefault(false)
        permissionChecked.value = true
        // back from Light's permission screen (or already granted), no more auto prompting
        if (granted || micPrompt.value == MicPrompt.Launched) micPrompt.value = MicPrompt.Finished
        when {
            !granted -> {
                stopListening()
                screenState.value = SpectrumState.PermissionRequired
            }
            screenState.value == SpectrumState.PermissionRequired -> startListening()
            // capture was stopped when the screen hid, pick it back up
            screenState.value == SpectrumState.Live && captureJob == null && !pausedForTonePreview -> startListening()
        }
    }

    private fun startListening() {
        captureJob?.cancel()
        error.value = null
        screenState.value = SpectrumState.Live
        analyzer.reset()
        var nextFrameAtNs = 0L
        captureJob = viewModelScope.launch {
            capture.asFlow()
                .conflate()
                .mapNotNull { samples ->
                    val now = System.nanoTime()
                    if (now < nextFrameAtNs) return@mapNotNull null
                    nextFrameAtNs = now + FRAME_INTERVAL_NS
                    analyzer.analyze(samples, sampleRate)
                }
                .flowOn(Dispatchers.Default)
                .catch { cause ->
                    error.value = cause.message ?: "Capture failed"
                    stopListening()
                    screenState.value = SpectrumState.PermissionRequired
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
        private const val DEFAULT_SAMPLE_RATE = 48_000
        private const val FRAME_INTERVAL_NS = 50_000_000L
        private const val DECIBEL_SMOOTHING = 0.3f
    }
}

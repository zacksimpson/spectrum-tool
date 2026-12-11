package com.zacksimpson.spectrum

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.thelightphone.sdk.InitialScreen
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.audio.DefaultLightAudio
import com.thelightphone.sdk.rememberPermissionRequestLauncher
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeController
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.zacksimpson.spectrum.data.SineTone
import com.zacksimpson.spectrum.data.frequencyAtFraction
import com.zacksimpson.spectrum.data.noteFor
import com.zacksimpson.spectrum.ui.DecibelReadout
import com.zacksimpson.spectrum.ui.FrequencyAxisLabels
import com.zacksimpson.spectrum.ui.SpectrumBars
import com.zacksimpson.spectrum.ui.designDp
import kotlin.math.roundToInt

// chart sits at 85% of its available height, centered by the surrounding box
private const val CHART_HEIGHT_FRACTION = 0.85f
private const val CONTENT_PADDING_DP = 16f
private const val AXIS_LABEL_GAP_DP = 8f

@InitialScreen
class SpectrumScreen(private val sealedActivity: SealedLightActivity) :
    LightScreen<Unit, SpectrumViewModel>(sealedActivity) {
    override val viewModelClass = SpectrumViewModel::class.java
    override fun createViewModel() = SpectrumViewModel(DefaultLightAudio(sealedActivity))

    @Composable
    override fun Content() {
        val permissionLauncher = rememberPermissionRequestLauncher(Manifest.permission.RECORD_AUDIO)
        val colors by LightThemeController.colors.collectAsState()
        val state by viewModel.screenState.collectAsState()
        val bands by viewModel.bands.collectAsState()
        val peakFrequencyHz by viewModel.peakFrequencyHz.collectAsState()
        val error by viewModel.error.collectAsState()
        val toneEnabled by viewModel.toneEnabled.collectAsState()
        val showDecibelMeter by viewModel.showDecibelMeter.collectAsState()
        val decibelsFullScale by viewModel.decibelsFullScale.collectAsState()
        val permissionChecked by viewModel.permissionChecked.collectAsState()
        val micPrompt by viewModel.micPrompt.collectAsState()
        var cursorFraction by remember { mutableStateOf<Float?>(null) }

        // open Light's permission screen on its own, once, instead of our own page first
        LaunchedEffect(permissionChecked, state, micPrompt) {
            if (permissionChecked && state == SpectrumState.PermissionRequired && micPrompt == MicPrompt.Pending) {
                val launcher = permissionLauncher
                if (launcher != null) {
                    viewModel.onMicPromptLaunched()
                    launcher.launch()
                } else {
                    viewModel.onMicPromptSkipped()
                }
            }
        }
        val showAllowPage = micPrompt == MicPrompt.Finished

        val tone = remember { SineTone() }
        DisposableEffect(Unit) { onDispose { tone.stop() } }
        LaunchedEffect(cursorFraction, toneEnabled) {
            val fraction = cursorFraction
            if (fraction != null && toneEnabled) {
                viewModel.onTonePreviewStart()
                tone.start(frequencyAtFraction(fraction.toDouble()))
            } else {
                tone.stop()
                viewModel.onTonePreviewEnd()
            }
        }

        val holdLabel = if (state == SpectrumState.Held) "RESUME" else "HOLD"

        LightTheme(colors = colors) {
            Column(Modifier.fillMaxSize().background(LightThemeTokens.colors.background)) {
                if (showDecibelMeter) {
                    DecibelReadout(decibelsFullScale, Modifier.weight(1f).fillMaxWidth())
                    LightBottomBar(
                        items = listOf(
                            LightBarButton.LightIcon(LightIcons.AUDIO_MESSAGE, viewModel::toggleDecibelMeter),
                            LightBarButton.Text(holdLabel, onClick = viewModel::toggleHold),
                            null,
                        ),
                    )
                } else {
                    LightTopBar(
                        center = LightTopBarCenter.Text(
                            cursorFraction?.let { formatReading(frequencyAtFraction(it.toDouble())) }
                                ?: error?.uppercase()
                                ?: when (state) {
                                    SpectrumState.PermissionRequired -> "20 HZ - 20 KHZ"
                                    SpectrumState.Live, SpectrumState.Held -> peakFrequencyHz?.let { formatReading(it) } ?: ""
                                },
                        ),
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(CONTENT_PADDING_DP.designDp()),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (state) {
                            SpectrumState.PermissionRequired -> if (showAllowPage) {
                                LightText(
                                    "MICROPHONE ACCESS REQUIRED",
                                    LightTextVariant.Copy,
                                    align = TextAlign.Center,
                                )
                            }

                            SpectrumState.Live, SpectrumState.Held -> Column(
                                Modifier.fillMaxWidth().fillMaxHeight(CHART_HEIGHT_FRACTION),
                            ) {
                                SpectrumBars(
                                    values = bands,
                                    cursorFraction = cursorFraction,
                                    onCursorFractionChange = { cursorFraction = it },
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                )
                                FrequencyAxisLabels(Modifier.fillMaxWidth().padding(top = AXIS_LABEL_GAP_DP.designDp()))
                            }
                        }
                    }

                    LightBottomBar(
                        items = when (state) {
                            SpectrumState.PermissionRequired -> if (showAllowPage) {
                                listOf(LightBarButton.Text("ALLOW", onClick = { permissionLauncher?.launch() }))
                            } else {
                                emptyList()
                            }

                            SpectrumState.Live, SpectrumState.Held -> listOf(
                                LightBarButton.LightIcon(LightIcons.MICROPHONE, viewModel::toggleDecibelMeter),
                                LightBarButton.Text(holdLabel, onClick = viewModel::toggleHold),
                                LightBarButton.LightIcon(
                                    if (toneEnabled) LightIcons.SPEAKER_ON else LightIcons.SPEAKER_MUTED,
                                    viewModel::toggleTone,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }
}

private fun formatReading(hz: Float): String {
    val hzLabel = "${hz.roundToInt()} HZ"
    val note = noteFor(hz) ?: return hzLabel
    val centsLabel = if (note.cents >= 0) "+${note.cents}" else "${note.cents}"
    return "$hzLabel  ${note.name}${note.octave} $centsLabel"
}

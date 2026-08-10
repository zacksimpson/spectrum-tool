package com.zacksimpson.spectrum.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zacksimpson.spectrum.R
import com.zacksimpson.spectrum.RtaState
import com.zacksimpson.spectrum.RtaViewModel
import com.zacksimpson.spectrum.data.SineTone
import com.zacksimpson.spectrum.data.fractionAtFrequency
import com.zacksimpson.spectrum.data.frequencyAtFraction
import com.zacksimpson.spectrum.data.noteFor
import com.zacksimpson.spectrum.ui.theme.PublicSansThin
import com.zacksimpson.spectrum.ui.theme.White
import com.zacksimpson.spectrum.utils.n
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TOP_BAR_HEIGHT_DP = 48f

// chart sits at 85% of its available height, centered by the surrounding box
private const val CHART_HEIGHT_FRACTION = 0.85f

@Composable
fun RtaScreen(viewModel: RtaViewModel = viewModel()) {
    val context = LocalContext.current
    val state by viewModel.screenState.collectAsState()
    val bands by viewModel.bands.collectAsState()
    val peakFrequencyHz by viewModel.peakFrequencyHz.collectAsState()
    val error by viewModel.error.collectAsState()
    val toneEnabled by viewModel.toneEnabled.collectAsState()
    val showDecibelMeter by viewModel.showDecibelMeter.collectAsState()
    val decibelsFullScale by viewModel.decibelsFullScale.collectAsState()
    var cursorFraction by remember { mutableStateOf<Float?>(null) }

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

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
        viewModel::onPermissionResult,
    )

    fun hasMicPermission() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onPermissionResult(hasMicPermission())
                Lifecycle.Event.ON_STOP -> viewModel.onScreenHide()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) { viewModel.onPermissionResult(hasMicPermission()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        if (showDecibelMeter) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // fixed width keeps "dB" from drifting as digits change, shifted left for balance
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.offset(x = -n(DECIBEL_GROUP_SHIFT_LEFT_DP)),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(n(DECIBEL_NUMBER_WIDTH_DP))
                                .offset(x = n(DECIBEL_NUMBER_SHIFT_RIGHT_DP)),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Text(
                                text = decibelsFullScale?.let { formatDecibels(it) } ?: "--",
                                style = DecibelDisplayStyle,
                                color = White,
                            )
                        }
                        Text(
                            text = "dB",
                            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 36.sp),
                            color = White,
                            modifier = Modifier.padding(start = n(8), bottom = n(20)),
                        )
                    }
                    DecibelLevelMeter(
                        valueDb = decibelsFullScale?.let { it + DECIBEL_DISPLAY_OFFSET },
                        modifier = Modifier.fillMaxWidth().padding(top = n(24)),
                    )
                }
            }
            BottomActionBar(
                label = if (state == RtaState.Held) "Resume" else "Hold",
                onClick = viewModel::toggleHold,
                leftSlot = { BackToSpectrumToggle(onClick = viewModel::toggleDecibelMeter) },
            )
        } else {
            Box(
                modifier = Modifier.fillMaxWidth().height(n(TOP_BAR_HEIGHT_DP)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = cursorFraction?.let { formatReading(frequencyAtFraction(it.toDouble())) }
                        ?: error?.uppercase()
                        ?: when (state) {
                            RtaState.PermissionRequired -> "20 HZ - 20 KHZ"
                            RtaState.Live, RtaState.Held -> peakFrequencyHz?.let { formatReading(it) } ?: ""
                        },
                    style = MaterialTheme.typography.titleLarge,
                    color = White,
                    textAlign = TextAlign.Center,
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(n(16)),
                contentAlignment = Alignment.Center,
            ) {
                when (state) {
                    RtaState.PermissionRequired -> Text(
                        text = "MICROPHONE ACCESS REQUIRED",
                        style = MaterialTheme.typography.displaySmall,
                        color = White,
                        textAlign = TextAlign.Center,
                    )

                    RtaState.Live, RtaState.Held -> Column(Modifier.fillMaxWidth().fillMaxHeight(CHART_HEIGHT_FRACTION)) {
                        SpectrumCurve(
                            values = bands,
                            cursorFraction = cursorFraction,
                            onCursorFractionChange = { cursorFraction = it },
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                        FrequencyAxisLabels(Modifier.fillMaxWidth().padding(top = n(8)))
                    }
                }
            }

            when (state) {
                RtaState.PermissionRequired -> BottomActionBar(
                    label = "Allow",
                    onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                )

                RtaState.Live -> BottomActionBar(
                    label = "Hold",
                    onClick = viewModel::toggleHold,
                    leftSlot = { MicrophoneToggle(onClick = viewModel::toggleDecibelMeter) },
                    rightSlot = { SpeakerToggle(enabled = toneEnabled, onClick = viewModel::toggleTone) },
                )

                RtaState.Held -> BottomActionBar(
                    label = "Resume",
                    onClick = viewModel::toggleHold,
                    leftSlot = { MicrophoneToggle(onClick = viewModel::toggleDecibelMeter) },
                    rightSlot = { SpeakerToggle(enabled = toneEnabled, onClick = viewModel::toggleTone) },
                )
            }
        }
    }
}

private val DecibelDisplayStyle = TextStyle(
    fontFamily = PublicSansThin,
    fontWeight = FontWeight.Thin,
    fontSize = 125.sp,
)
private const val DECIBEL_NUMBER_WIDTH_DP = 230f
private const val DECIBEL_GROUP_SHIFT_LEFT_DP = 38f
private const val DECIBEL_NUMBER_SHIFT_RIGHT_DP = 6f

/** uncalibrated approximation, tuned so typical room noise lands somewhere believable */
private const val DECIBEL_DISPLAY_OFFSET = 100f

private fun formatDecibels(dbfs: Float): String =
    (dbfs + DECIBEL_DISPLAY_OFFSET).roundToInt().coerceAtLeast(0).toString()

private const val METER_MIN_DB = 30f
private const val METER_MAX_DB = 120f
private const val METER_PEAK_DB = 80f
private const val METER_SEGMENT_COUNT = 24
private const val METER_PEAK_INDEX = 16
// wider bars with a tighter gap, total meter width unchanged from the original 5dp/7dp
private val METER_BAR_WIDTH_DP = 6.5f
private val METER_BAR_GAP_DP = 5.43f
private val METER_BASE_HEIGHT_DP = 17f
private val METER_MEDIUM_HEIGHT_DP = 20f
private val METER_PEAK_HEIGHT_DP = 26f
private val METER_BAR_SHAPE = RoundedCornerShape(percent = 50)

// a bar fills once the reading passes its far edge, so the peak bar's own edge must sit at 80dB
private const val METER_PEAK_FILL_STEP = METER_PEAK_INDEX + 1

// two-segment scale so the tallest bar (index 16) finishes filling exactly at 80dB within the 30-120 range
private fun meterIndexForDb(db: Float): Float = if (db <= METER_PEAK_DB) {
    (db - METER_MIN_DB) / (METER_PEAK_DB - METER_MIN_DB) * METER_PEAK_FILL_STEP
} else {
    METER_PEAK_FILL_STEP + (db - METER_PEAK_DB) / (METER_MAX_DB - METER_PEAK_DB) * (METER_SEGMENT_COUNT - METER_PEAK_FILL_STEP)
}

/** segmented level meter below the decibel readout; the middle bars stand tallest and segments fill in as the level rises */
@Composable
private fun DecibelLevelMeter(valueDb: Float?, modifier: Modifier = Modifier) {
    val filledCount = valueDb?.let { meterIndexForDb(it).toInt() }?.coerceIn(0, METER_SEGMENT_COUNT) ?: 0
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(n(METER_BAR_GAP_DP), Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(METER_SEGMENT_COUNT) { index ->
            val filled = index < filledCount
            val heightDp = when (abs(index - METER_PEAK_INDEX)) {
                0 -> METER_PEAK_HEIGHT_DP
                1 -> METER_MEDIUM_HEIGHT_DP
                else -> METER_BASE_HEIGHT_DP
            }
            Box(
                modifier = Modifier
                    .width(n(METER_BAR_WIDTH_DP))
                    .height(n(heightDp))
                    .then(
                        if (filled) Modifier.background(White, METER_BAR_SHAPE)
                        else Modifier.border(width = n(1.5f), color = White, shape = METER_BAR_SHAPE),
                    ),
            )
        }
    }
}

/** bottom bar matching nourish's settings / view logs / search layout; side slots are icon placeholders */
@Composable
private fun BottomActionBar(
    label: String,
    onClick: () -> Unit,
    leftSlot: @Composable () -> Unit = {},
    rightSlot: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = n(32), vertical = n(8)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(n(48)), contentAlignment = Alignment.Center) { leftSlot() }

        Box(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.displayMedium.copy(letterSpacing = 0.2.em),
                color = White,
            )
        }

        Box(Modifier.size(n(48)), contentAlignment = Alignment.Center) { rightSlot() }
    }
}

/** switches back to the spectrum; the audio-message glyph on the decibel meter */
@Composable
private fun BackToSpectrumToggle(onClick: () -> Unit) {
    Icon(
        painter = painterResource(R.drawable.ic_audio_message),
        contentDescription = "Back to spectrum",
        tint = White,
        modifier = Modifier.size(n(32)).clickable(onClick = onClick),
    )
}

/** toggles the drag-to-hear preview tone, muted by default; glyphs from the light-sdk icon set */
@Composable
private fun SpeakerToggle(enabled: Boolean, onClick: () -> Unit) {
    Icon(
        painter = painterResource(if (enabled) R.drawable.ic_speaker_on else R.drawable.ic_speaker_muted),
        contentDescription = if (enabled) "Tone on" else "Tone muted",
        tint = White,
        modifier = Modifier.size(n(32)).clickable(onClick = onClick),
    )
}

/** switches to the decibel meter; the microphone glyph on the spectrum screen */
@Composable
private fun MicrophoneToggle(onClick: () -> Unit) {
    Icon(
        painter = painterResource(R.drawable.ic_microphone),
        contentDescription = "Decibel meter",
        tint = White,
        modifier = Modifier.size(n(32)).clickable(onClick = onClick),
    )
}

private fun formatReading(hz: Float): String {
    val hzLabel = "${hz.roundToInt()} HZ"
    val note = noteFor(hz) ?: return hzLabel
    val centsLabel = if (note.cents >= 0) "+${note.cents}" else "${note.cents}"
    return "$hzLabel  ${note.name}${note.octave} $centsLabel"
}

/** live spectrum curve, parametric-eq style; drag horizontally to read a frequency */
@Composable
private fun SpectrumCurve(
    values: FloatArray,
    cursorFraction: Float?,
    onCursorFractionChange: (Float?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val startY = down.position.y
                var previousX = down.position.x
                var fraction = (down.position.x / size.width).coerceIn(0f, 1f)
                onCursorFractionChange(fraction)
                do {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.pressed }
                    if (change != null) {
                        // straying vertically from the touch point fine-tunes scrub speed, ios style
                        val deltaX = change.position.x - previousX
                        previousX = change.position.x
                        val verticalDistanceDp = abs(change.position.y - startY).toDp().value
                        val fineDistanceDp = (verticalDistanceDp - FINE_SCRUB_DEAD_ZONE_DP).coerceAtLeast(0f)
                        val speed = 1f / (1f + fineDistanceDp / FINE_SCRUB_FALLOFF_DP)
                        fraction = (fraction + (deltaX / size.width) * speed).coerceIn(0f, 1f)
                        onCursorFractionChange(fraction)
                        change.consume()
                    }
                } while (event.changes.any { it.pressed })
                onCursorFractionChange(null)
            }
        },
    ) {
        if (values.isEmpty()) return@Canvas
        // each bar's fraction range matches its band's true log-frequency range exactly, so bars are equal width
        val stepX = size.width / values.size
        val barWidth = (stepX - n(BAR_GAP_DP).toPx()).coerceAtLeast(1f)
        values.forEachIndexed { index, value ->
            val barHeight = size.height * value.coerceIn(0f, 1f)
            val left = index * stepX
            val cornerRadius = minOf(barWidth / 2f, barHeight / 2f)
            val path = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = left,
                        top = size.height - barHeight,
                        right = left + barWidth,
                        bottom = size.height,
                        topLeftCornerRadius = CornerRadius(cornerRadius),
                        topRightCornerRadius = CornerRadius(cornerRadius),
                        bottomLeftCornerRadius = CornerRadius.Zero,
                        bottomRightCornerRadius = CornerRadius.Zero,
                    ),
                )
            }
            drawPath(path, color = White)
        }

        if (cursorFraction != null) {
            val x = cursorFraction * size.width
            drawLine(
                color = White,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = CURSOR_LINE_WIDTH_PX,
            )
        }
    }
}

private const val CURSOR_LINE_WIDTH_PX = 3f
private const val FINE_SCRUB_DEAD_ZONE_DP = 40f
private const val FINE_SCRUB_FALLOFF_DP = 60f
private const val BAR_GAP_DP = 2f

/** frequency and its axis label, one per tick */
private val AXIS_MARKS = listOf(
    20.0 to "20",
    50.0 to "50",
    100.0 to "100",
    200.0 to "200",
    500.0 to "500",
    1_000.0 to "1K",
    2_000.0 to "2K",
    5_000.0 to "5K",
    10_000.0 to "10K",
    20_000.0 to "20K",
)

/** tick labels sit at their true log-frequency position, matching the curve's own mapping */
@Composable
private fun FrequencyAxisLabels(modifier: Modifier = Modifier) {
    Layout(
        modifier = modifier,
        content = {
            AXIS_MARKS.forEach { (_, label) ->
                Text(text = label, style = MaterialTheme.typography.labelSmall, color = White)
            }
        },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
        val width = constraints.maxWidth
        val height = placeables.maxOf { it.height }
        layout(width, height) {
            placeables.forEachIndexed { index, placeable ->
                val fraction = fractionAtFrequency(AXIS_MARKS[index].first)
                val x = (fraction * width - placeable.width / 2f)
                    .coerceIn(0f, (width - placeable.width).toFloat())
                    .roundToInt()
                placeable.placeRelative(x, 0)
            }
        }
    }
}

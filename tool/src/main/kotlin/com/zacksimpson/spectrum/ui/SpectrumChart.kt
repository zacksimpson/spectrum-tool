package com.zacksimpson.spectrum.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightThemeTokens
import com.zacksimpson.spectrum.data.fractionAtFrequency
import kotlin.math.abs
import kotlin.math.roundToInt

private const val CURSOR_LINE_WIDTH_PX = 3f
private const val FINE_SCRUB_DEAD_ZONE_DP = 40f
private const val FINE_SCRUB_FALLOFF_DP = 60f
private const val BAR_GAP_DP = 2f

/** live spectrum bars, one per band; drag horizontally to read a frequency */
@Composable
fun SpectrumBars(
    values: FloatArray,
    cursorFraction: Float?,
    onCursorFractionChange: (Float?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = LightThemeTokens.colors.content
    val density = LocalDensity.current
    val barGapPx = with(density) { BAR_GAP_DP.designDp().toPx() }
    val deadZonePx = with(density) { FINE_SCRUB_DEAD_ZONE_DP.designDp().toPx() }
    val falloffPx = with(density) { FINE_SCRUB_FALLOFF_DP.designDp().toPx() }

    Canvas(
        modifier.pointerInput(deadZonePx, falloffPx) {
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
                        val fineDistancePx = (abs(change.position.y - startY) - deadZonePx).coerceAtLeast(0f)
                        val speed = 1f / (1f + fineDistancePx / falloffPx)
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
        val barWidth = (stepX - barGapPx).coerceAtLeast(1f)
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
            drawPath(path, color = color)
        }

        if (cursorFraction != null) {
            val x = cursorFraction * size.width
            drawLine(
                color = color,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = CURSOR_LINE_WIDTH_PX,
            )
        }
    }
}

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

/** tick labels sit at their true log-frequency position, matching the bars' own mapping */
@Composable
fun FrequencyAxisLabels(modifier: Modifier = Modifier) {
    Layout(
        modifier = modifier,
        content = {
            AXIS_MARKS.forEach { (_, label) ->
                LightText(text = label, variant = LightTextVariant.Superfine)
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

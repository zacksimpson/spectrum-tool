package com.zacksimpson.spectrum.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import com.thelightphone.sdk.ui.LightThemeTokens
import kotlin.math.abs
import kotlin.math.roundToInt

private const val DECIBEL_NUMBER_SP = 130f
private const val DECIBEL_UNIT_SP = 36f
private const val DECIBEL_NUMBER_WIDTH_DP = 230f
private const val DECIBEL_GROUP_SHIFT_LEFT_DP = 41f
private const val DECIBEL_NUMBER_SHIFT_RIGHT_DP = 6f

/** uncalibrated approximation, tuned so typical room noise lands somewhere believable */
private const val DECIBEL_DISPLAY_OFFSET = 100f

private fun formatDecibels(dbfs: Float): String =
    (dbfs + DECIBEL_DISPLAY_OFFSET).roundToInt().coerceAtLeast(0).toString()

/** big readout with a "dB" suffix and the level meter below it */
@Composable
fun DecibelReadout(decibelsFullScale: Float?, modifier: Modifier = Modifier) {
    val content = LightThemeTokens.colors.content
    // akkurat light, the same weight as the sdk's title style
    val numberStyle = LightThemeTokens.typography.title.copy(
        fontWeight = FontWeight.Light,
        fontSize = DECIBEL_NUMBER_SP.designSp(),
        lineHeight = TextUnit.Unspecified,
        color = content,
    )
    val unitStyle = LightThemeTokens.typography.heading.copy(
        fontSize = DECIBEL_UNIT_SP.designSp(),
        lineHeight = TextUnit.Unspecified,
        color = content,
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // fixed width keeps "dB" from drifting as digits change, shifted left for balance
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.offset(x = -DECIBEL_GROUP_SHIFT_LEFT_DP.designDp()),
            ) {
                Box(
                    modifier = Modifier
                        .width(DECIBEL_NUMBER_WIDTH_DP.designDp())
                        .offset(x = DECIBEL_NUMBER_SHIFT_RIGHT_DP.designDp()),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    BasicText(
                        text = decibelsFullScale?.let { formatDecibels(it) } ?: "--",
                        style = numberStyle,
                    )
                }
                BasicText(
                    text = "dB",
                    style = unitStyle,
                    modifier = Modifier.padding(start = 8f.designDp(), bottom = 20f.designDp()),
                )
            }
            DecibelLevelMeter(
                valueDb = decibelsFullScale?.let { it + DECIBEL_DISPLAY_OFFSET },
                modifier = Modifier.fillMaxWidth().padding(top = 24f.designDp()),
            )
        }
    }
}

private const val METER_MIN_DB = 30f
private const val METER_MAX_DB = 120f
private const val METER_PEAK_DB = 80f
private const val METER_SEGMENT_COUNT = 24
private const val METER_PEAK_INDEX = 16
private const val METER_BAR_WIDTH_DP = 6.5f
private const val METER_BAR_GAP_DP = 5.43f
private const val METER_BASE_HEIGHT_DP = 17f
private const val METER_MEDIUM_HEIGHT_DP = 20f
private const val METER_PEAK_HEIGHT_DP = 26f
private const val METER_BORDER_DP = 1.5f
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
    val content = LightThemeTokens.colors.content
    val filledCount = valueDb?.let { meterIndexForDb(it).toInt() }?.coerceIn(0, METER_SEGMENT_COUNT) ?: 0
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(METER_BAR_GAP_DP.designDp(), Alignment.CenterHorizontally),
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
                    .width(METER_BAR_WIDTH_DP.designDp())
                    .height(heightDp.designDp())
                    .then(
                        if (filled) Modifier.background(content, METER_BAR_SHAPE)
                        else Modifier.border(width = METER_BORDER_DP.designDp(), color = content, shape = METER_BAR_SHAPE),
                    ),
            )
        }
    }
}

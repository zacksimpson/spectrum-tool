package com.zacksimpson.spectrum.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.thelightphone.sdk.ui.LightGrid
import com.thelightphone.sdk.ui.designVerticalPxToSp
import com.thelightphone.sdk.ui.gridUnitsAsDp

// sizes in this tool were tuned on an lp3 at 408dpi (1080 x 1240 px), so they are
// converted through the sdk's screen-relative grid instead of locking the density
private const val DESIGN_DENSITY = 408f / 160f
private const val DESIGN_WIDTH_PX = 1080f
private const val DESIGN_HEIGHT_PX = 1240f
private const val DESIGN_DP_PER_GRID_UNIT = DESIGN_WIDTH_PX / DESIGN_DENSITY / LightGrid.WIDTH
private const val SDK_TEXT_REFERENCE_PX = 600f

/** a dp value from the original 408dpi design, scaled to this screen */
@Composable
fun Float.designDp(): Dp = (this / DESIGN_DP_PER_GRID_UNIT).gridUnitsAsDp()

/** an sp value from the original 408dpi design, scaled to this screen */
@Composable
fun Float.designSp(): TextUnit = (this * DESIGN_DENSITY / DESIGN_HEIGHT_PX * SDK_TEXT_REFERENCE_PX).designVerticalPxToSp()

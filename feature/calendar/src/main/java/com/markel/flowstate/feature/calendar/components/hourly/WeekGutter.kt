package com.markel.flowstate.feature.calendar.components.hourly

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import kotlin.math.roundToInt

/**
 * Start inset that follows the day ⇄ week morph. [progress] is read while
 * measuring, so the animation re-lays out without recomposing.
 */
internal fun Modifier.weekGutter(progress: () -> Float): Modifier =
    layout { measurable, constraints ->
        val inset = (HourlyGutterWidth.toPx() * progress()).roundToInt()
        val placeable = measurable.measure(constraints.offset(horizontal = -inset))
        layout(placeable.width + inset, placeable.height) {
            placeable.placeRelative(inset, 0)
        }
    }

/** Left edge of each column plus the right edge of the last one, in whole pixels. */
internal fun columnEdges(
    widthPx: Int,
    selectedIndex: Int,
    dayCount: Int,
    progress: Float,
): IntArray {
    val edges = IntArray(dayCount + 1)
    var accumulated = 0f
    for (index in 0 until dayCount) {
        accumulated += columnFraction(index, selectedIndex, dayCount, progress)
        edges[index + 1] = (accumulated * widthPx).roundToInt()
    }
    edges[dayCount] = widthPx
    return edges
}

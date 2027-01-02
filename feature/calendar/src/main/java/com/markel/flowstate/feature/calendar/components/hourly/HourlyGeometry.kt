package com.markel.flowstate.feature.calendar.components.hourly

/**
 * Geometry of the hourly grid: how much width each day takes.
 *
 * [progress] is the single knob:
 *  - `0f` = Day: one column takes the whole width and the card keeps a 4 dp
 *    inset on both sides, rounded on the left, square on the right.
 *  - `1f` = Week: each of the N columns takes `1/N` and every card is an
 *    independent 8 dp card, with a 12 dp radius on the four outer corners of
 *    the whole block.
 */

// --- Shared ---------------------------------------------------------------

/** Hours drawn by the grid. */
internal const val GridHourCount = 24

/** Vertical inset of the hour card. The same in both views: keeps the hour rhythm. */
internal const val HourCellVerticalInsetDp = 2f

/** Independent cards. 8 dp matches the chip corner and the day grid's inner radius. */
internal const val HourCellRadiusDp = 8f

/** Bigger radius on the four outer corners of the whole timeline block. */
internal const val HourCellOuterRadiusDp = 12f

// --- Week endpoint --------------------------------------------------------

/**
 * Gap between day columns. Half of it goes on each side of a column, so the
 * card center stays on the calendar day's center.
 */
internal const val HourColumnGapDp = 3f

/** Gap between the chips of one cluster when they overlap. */
internal const val HourChipGapDp = 1f

// --- Day endpoint --------------------------------------------------------

/**
 * Left/right inset of the single wide card of the Day view.
 */
internal const val DayCellInsetDp = 4f

/** Gap between the chips of one cluster in the day view (wider columns, wider gap). */
internal const val DayChipGapDp = 3f

/**
 * Right inset of the chips in the day view.
 */
internal const val DayChipEndInsetDp = 19f

// --- Width ----------------------------------------------------------------

/**
 * Share of the width a column takes, as a fraction of the available width.
 *
 * In the day layout only [selectedIndex] has width (`1f`, the others `0f`); in
 * the week layout all of them take `1/dayCount`. Row weights are proportional,
 * so returning `1/N` for every column already splits the row evenly.
 */
internal fun columnFraction(
    index: Int,
    selectedIndex: Int,
    dayCount: Int,
    progress: Float,
): Float {
    if (dayCount <= 1) return 1f
    val day = if (index == selectedIndex) 1f else 0f
    return lerp(day, 1f / dayCount, progress.coerceIn(0f, 1f))
}

// --- Chip slot -----------------------------------------------------------

/**
 * Insets of the box the chips are laid out in. Not the same as the card: in
 * the day the chips stop short of the card's right edge, in the week they
 * fill it.
 */
internal data class ChipSlotInsets(
    val startDp: Float,
    val endDp: Float,
) {
    fun slotWidthDp(columnWidthDp: Float): Float =
        (columnWidthDp - startDp - endDp).coerceAtLeast(0f)
}

internal fun chipSlotInsets(progress: Float): ChipSlotInsets {
    val p = progress.coerceIn(0f, 1f)
    val weekSide = HourColumnGapDp / 2f
    return ChipSlotInsets(
        startDp = lerp(DayCellInsetDp, weekSide, p),
        endDp = lerp(DayChipEndInsetDp, weekSide, p),
    )
}

// --- Card ----------------------------------------------------------------

/** Horizontal and vertical insets of an hour card. They do not depend on the hour. */
internal data class HourCellInsets(
    val startDp: Float,
    val endDp: Float,
    val verticalDp: Float,
) {
    /** Width left for the card inside a column [columnWidthDp] wide. */
    fun cardWidthDp(columnWidthDp: Float): Float =
        (columnWidthDp - startDp - endDp).coerceAtLeast(0f)
}

internal fun hourCellInsets(progress: Float): HourCellInsets {
    val p = progress.coerceIn(0f, 1f)
    val weekSide = HourColumnGapDp / 2f
    return HourCellInsets(
        startDp = lerp(DayCellInsetDp, weekSide, p),
        endDp = lerp(DayCellInsetDp, weekSide, p),
        verticalDp = HourCellVerticalInsetDp,
    )
}

/** Corner radius of one card, clockwise from the top-left. */
internal data class HourCellCorners(
    val topStartDp: Float,
    val topEndDp: Float,
    val bottomStartDp: Float,
    val bottomEndDp: Float,
)

/**
 * Corner radius of the card at [hour] of [dayIndex].
 *
 * Only the first and the last hour ( and, in the week, the first and the last
 * day) get the outer radius.
 */
internal fun hourCellCorners(
    dayIndex: Int,
    dayCount: Int,
    hour: Int,
    progress: Float,
): HourCellCorners {
    val p = progress.coerceIn(0f, 1f)
    val isFirstDay = dayIndex == 0
    val isLastDay = dayIndex == dayCount - 1
    val isFirstHour = hour == 0
    val isLastHour = hour == GridHourCount - 1

    // Week: independent cards, big radius only on the block's outer corners.
    val weekTopStart = if (isFirstHour && isFirstDay) HourCellOuterRadiusDp else HourCellRadiusDp
    val weekTopEnd = if (isFirstHour && isLastDay) HourCellOuterRadiusDp else HourCellRadiusDp
    val weekBottomStart = if (isLastHour && isFirstDay) HourCellOuterRadiusDp else HourCellRadiusDp
    val weekBottomEnd = if (isLastHour && isLastDay) HourCellOuterRadiusDp else HourCellRadiusDp

    // Day: rounded on the timeline edge only.
    val dayTopStart = if (isFirstHour) HourCellOuterRadiusDp else HourCellRadiusDp
    val dayBottomStart = if (isLastHour) HourCellOuterRadiusDp else HourCellRadiusDp

    return HourCellCorners(
        topStartDp = lerp(dayTopStart, weekTopStart, p),
        topEndDp = lerp(0f, weekTopEnd, p),
        bottomStartDp = lerp(dayBottomStart, weekBottomStart, p),
        bottomEndDp = lerp(0f, weekBottomEnd, p),
    )
}

/** Gap between the chips of one cluster: narrow columns pack tighter. */
internal fun chipGapDp(progress: Float): Float =
    lerp(DayChipGapDp, HourChipGapDp, progress.coerceIn(0f, 1f))

private fun lerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

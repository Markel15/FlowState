@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.markel.flowstate.feature.calendar.components.calendarview.collapsible

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

/** Fixed height of a single day cell, shared by the month and week views. */
val CalendarDayCellHeight = 39.dp

/**
 * THE single implementation shared by [DayCell] (month grid) and
 * [WeekDayCell] (week strip). One implementation is what guarantees the
 * collapse/expand relay stays pixel-identical: the week strip renders the
 * exact same cell as the grid row it replaces.
 */
@Composable
internal fun CalendarDayCellCore(
    date: LocalDate,
    isSelected: Boolean,
    isInPageMonth: Boolean,
    hasTasks: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
) {
    val showSelection = isSelected && isInPageMonth
    val isTodayEmphasis = isToday && isInPageMonth
    val showDot = hasTasks && isInPageMonth

    val pillShape = MaterialShapes.Pill.toShape()

    // Pop progress: 0 = hidden, 1 = shown (the bouncy spring may overshoot).
    // Initial value matches the resting state so an already-selected day
    // starts settled.
    val highlightProgress = remember { Animatable(if (showSelection) 1f else 0f) }
    // First effect run = first composition of this cell: settle instantly instead of popping
    val isFirstEffectRun = remember { mutableStateOf(true) }

    LaunchedEffect(showSelection) {
        if (isFirstEffectRun.value) {
            isFirstEffectRun.value = false
            highlightProgress.snapTo(if (showSelection) 1f else 0f)
            return@LaunchedEffect
        }
        if (showSelection) {
            highlightProgress.snapTo(0f)
            highlightProgress.animateTo(
                1f,
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        } else {
            highlightProgress.animateTo(0f, tween(durationMillis = 120))
        }
    }

    val pop = highlightProgress.value
    val highlightVisible = pop > 0.001f
    val highlightScale = 0.5f + 0.5f * pop
    val highlightAlpha = (pop * 2f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(CalendarDayCellHeight),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(pillShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            // Static today marker under the highlight: never animated away.
            if (isTodayEmphasis) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
            }
            // Selection highlight: pops on top of the today marker.
            if (highlightVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = highlightScale
                            scaleY = highlightScale
                            alpha = highlightAlpha
                        }
                        .clip(pillShape)
                        .background(color = MaterialTheme.colorScheme.primary)
                )
            }

            Text(
                modifier = Modifier.align(Alignment.Center),
                text = date.dayOfMonth.toString(),
                color = when {
                    showSelection -> MaterialTheme.colorScheme.onPrimary
                    isTodayEmphasis -> MaterialTheme.colorScheme.onSurfaceVariant
                    isInPageMonth -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                },
                fontSize = 16.sp,
                fontWeight = if (showSelection || isTodayEmphasis) FontWeight.Bold else FontWeight.Normal
            )

            // Dot if there are tasks
            if (showDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 5.dp)
                        .size(3.5.dp)
                        .clip(CircleShape)
                        .background(
                            if (showSelection) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                )
            }
        }
    }
}

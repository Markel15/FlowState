package com.markel.flowstate.feature.calendar.components.calendarview

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.kizitonwose.calendar.core.firstDayOfWeekFromLocale
import java.time.format.TextStyle
import java.util.Locale
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun CalendarWeekdaysHeader(
    /**
     * Leading space matching the hourly gutter, so weekday labels sit on
     * the week-grid columns.
     */
    leadingInset: Dp = 0.dp,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        if (leadingInset > 0.dp) {
            Spacer(Modifier.width(leadingInset))
        }
        val daysOfWeek = remember { firstDayOfWeekFromLocale().let { first -> (0..6).map { first.plus(it.toLong()) } } }
        for (day in daysOfWeek) {
            Text(
                modifier = Modifier.weight(1f),
                text = day.getDisplayName(TextStyle.SHORT, LocalLocale.current.platformLocale).uppercase(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
            )
        }
        Spacer(Modifier.height(6.dp))
    }
}
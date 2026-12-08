package com.markel.flowstate.feature.calendar.components.calendarview

import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import com.markel.flowstate.core.data.CategoryFilter
import com.markel.flowstate.feature.calendar.R

/**
 * Filter entry point in the calendar header.
 *
 * Two visual states:
 *  - [CategoryFilter.All]: neutral icon, no badge.
 *  - [CategoryFilter.Selected]: primary-tinted icon plus a badge with the
 *    number of selected categories. The badge is the non-color signal and
 *    also the tap affordance ("something is filtered").
 *
 * The content description carries the same information for screen readers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryFilterButton(
    filter: CategoryFilter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedCount = when (filter) {
        is CategoryFilter.All -> null
        is CategoryFilter.Selected -> filter.ids.size
    }

    val description = when (selectedCount) {
        null -> stringResource(R.string.filter_categories_all)
        else -> stringResource(R.string.filter_categories_active, selectedCount)
    }

    IconButton(
        onClick = onClick,
        modifier = modifier,
    ) {
        BadgedBox(
            badge = {
                if (selectedCount != null) {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        // Counts are 1..n: the filter can't be empty.
                        androidx.compose.material3.Text(selectedCount.toString())
                    }
                }
            }
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.filter_list),
                // The icon carries the description: TalkBack announces the
                // state ("all shown" / "N selected") with the button role.
                contentDescription = description,
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

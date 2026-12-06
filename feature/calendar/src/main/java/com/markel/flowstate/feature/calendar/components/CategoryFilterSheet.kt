package com.markel.flowstate.feature.calendar.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.markel.flowstate.core.data.CategoryFilter
import com.markel.flowstate.core.domain.Category
import com.markel.flowstate.feature.calendar.R

/**
 * Bottom sheet to choose which categories the calendar shows.
 *
 * The selection is PROVISIONAL: tapping a row toggles a local copy, and
 * nothing leaves the sheet until the user presses "Apply"
 * ([onApply]). Dismissing the sheet (scrim, back, drag) discards the pending
 * changes — the sheet owns no state that survives it, so there is nothing to
 * clean up.
 *
 * Minimum-one rule: the last checked category cannot be unchecked. The model
 * can't represent an empty selection ([CategoryFilter.Selected] requires at
 * least one id).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryFilterSheet(
    categories: List<Category>,
    currentFilter: CategoryFilter,
    onApply: (CategoryFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    // Provisional selection, initialized from the filter in force. All means
    // "every existing category is shown", so its checkboxes start checked.
    var checkedIds: Set<Int> by remember(categories, currentFilter) {
        mutableStateOf<Set<Int>>(
            when (currentFilter) {
                is CategoryFilter.All -> categories.map { it.id }.toSet()
                is CategoryFilter.Selected -> currentFilter.ids
                    .filter { id -> categories.any { it.id == id } }
                    .toSet()
            }
        )
    }

    val allChecked = categories.isNotEmpty() && checkedIds.containsAll(categories.map { it.id })

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.filter_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                TextButton(
                    onClick = {
                        checkedIds =
                            if (allChecked) {
                                emptySet<Int>()
                            } else {
                                categories.map { it.id }.toSet()
                            }
                    },
                    // Clearing needs at least one category to remain
                    // checked, i.e. two existing categories.
                    enabled = if (allChecked) {
                        categories.size > 1
                    } else {
                        categories.isNotEmpty()
                    },
                ) {
                    Text(
                        text = stringResource(
                            if (allChecked) R.string.filter_clear_all
                            else R.string.filter_select_all
                        )
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .padding(top = 8.dp),
            ) {
                items(categories, key = { it.id }) { category ->
                    val checked = category.id in checkedIds
                    // The last checked category can't be unchecked: the filter
                    // must always show at least one.
                    val isLastChecked = checked && checkedIds.size == 1

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = checked,
                                enabled = !isLastChecked,
                                role = Role.Checkbox,
                                onValueChange = { nowChecked ->
                                    checkedIds = if (nowChecked) {
                                        checkedIds + category.id
                                    } else {
                                        checkedIds - category.id
                                    }
                                },
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = null, // row handles the toggle
                            enabled = !isLastChecked,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // "Clear all" can leave the provisional selection empty. Apply is
            // then disabled and this hint explains why, instead of leaving a
            // dead button with no feedback.
            if (checkedIds.isEmpty()) {
                Text(
                    text = stringResource(R.string.filter_keep_one),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            Button(
                onClick = {
                    onApply(
                        if (allChecked) CategoryFilter.All
                        else CategoryFilter.Selected(checkedIds)
                    )
                },
                // Impossible by construction, but read as a guard: nothing
                // gets applied if the provisional selection is empty.
                enabled = checkedIds.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
            ) {
                Text(text = stringResource(R.string.filter_apply))
            }
        }
    }
}

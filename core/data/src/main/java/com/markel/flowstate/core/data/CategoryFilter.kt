package com.markel.flowstate.core.data

/**
 * Which categories the calendar shows.
 *
 * Persisted as a plain preference (see [UserPreferencesRepository]) and read
 * by the calendar feature.
 *
 * The distinction between [All] and an explicit selection is a rule:
 *  - [All] automatically includes categories created later.
 *  - [Selected] includes exactly the chosen ids — a category created later is
 *    NOT included until the user adds it.
 *
 * INVARIANT: the filter always shows at least one category. There is no
 * "empty selection" state: an empty selection is simply not representable.
 * See [Selected] for how the invariant is guaranteed at the type level.
 */
sealed interface CategoryFilter {

    /** Every category, including future ones. The default. */
    data object All : CategoryFilter

    /**
     * Only the categories whose ids are in [ids]. Never empty.
     *
     * The non-empty invariant is enforced here, in the constructor.
     */
    data class Selected(val ids: Set<Int>) : CategoryFilter {
        init {
            require(ids.isNotEmpty()) {
                "CategoryFilter.Selected requires at least one category id; " +
                    "use CategoryFilter.All or keep the previous selection instead."
            }
        }
    }
}

/** Persisted representation of [CategoryFilter]. */
internal enum class CategoryFilterMode(val persistedName: String) {
    ALL("all"),
    SELECTED("selected");

    companion object {
        /**
         * Lenient, corruption-proof lookup: unknown or missing values fall
         * back to [ALL] (the default for fresh installs).
         */
        fun fromPersisted(name: String?): CategoryFilterMode =
            entries.firstOrNull { it.persistedName.equals(name, ignoreCase = true) } ?: ALL
    }
}

/**
 * Encoding/decoding of the calendar category filter.
 */
internal object CategoryFilterCodec {

    /**
     * Raw preference values for a filter:
     *  - [mode]: `"all"` or `"selected"`.
     *  - [ids]: the selected ids as strings. Only meaningful for
     *    [CategoryFilter.Selected]; null for [CategoryFilter.All] so the
     *    stored set can't leak stale ids into a later explicit selection.
     *
     * DataStore's `Set<String>` needs strings; keeping the conversion here
     * means the repository never deals with parsing.
     */
    data class Persisted(
        val mode: String,
        val ids: Set<String>?,
    )

    fun encode(filter: CategoryFilter): Persisted = when (filter) {
        CategoryFilter.All -> Persisted(
            mode = CategoryFilterMode.ALL.persistedName,
            ids = null,
        )
        is CategoryFilter.Selected -> Persisted(
            mode = CategoryFilterMode.SELECTED.persistedName,
            ids = filter.ids.map(Int::toString).toSet(),
        )
    }

    /**
     * Decodes the stored values.
     *
     * Rules:
     *  - Missing / unknown mode → [CategoryFilter.All] (fresh install and
     *    forward compatibility).
     *  - `selected` whose ids are missing, non-numeric or end up empty →
     *    [CategoryFilter.All].
     *  - Non-numeric ids are ignored instead of failing the whole read.
     */
    fun decode(mode: String?, ids: Set<String>?): CategoryFilter =
        when (CategoryFilterMode.fromPersisted(mode)) {
            CategoryFilterMode.ALL -> CategoryFilter.All
            CategoryFilterMode.SELECTED -> {
                val selected = ids.orEmpty()
                    .mapNotNull(String::toIntOrNull)
                    .toSet()
                if (selected.isEmpty()) {
                    CategoryFilter.All
                } else {
                    CategoryFilter.Selected(selected)
                }
            }
        }
}

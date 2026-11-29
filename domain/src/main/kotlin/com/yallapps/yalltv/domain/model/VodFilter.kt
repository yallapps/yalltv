package com.yallapps.yalltv.domain.model

/** Order of a Movies / Series grid; PROVIDER keeps the source's own order. */
enum class VodSort { PROVIDER, NAME, YEAR, RATING }

/**
 * Sort and filters of a Movies / Series grid. [decade] is the first year of a decade (2020 = 2020-2029), or [OLDER]
 * for anything before [OLDER_THAN]; [minRating] is on the 0-10 scale. Titles without a year or rating are left out
 * as soon as that filter is set.
 */
data class VodFilter(
    val sort: VodSort = VodSort.PROVIDER,
    val decade: Int? = null,
    val minRating: Int? = null,
) {
    val isDefault: Boolean get() = this == VodFilter()

    /** Filters only (the sort aside): an empty grid then means "nothing matches". */
    val narrows: Boolean get() = decade != null || minRating != null

    val yearFrom: Int? get() = when (decade) {
        null -> null
        OLDER -> 1
        else -> decade
    }

    val yearTo: Int? get() = when (decade) {
        null -> null
        OLDER -> OLDER_THAN - 1
        else -> decade + 9
    }

    /** "SORT|decade|minRating", for saved state. */
    fun encode(): String = "${sort.name}|${decade ?: ""}|${minRating ?: ""}"

    companion object {
        const val OLDER = 0
        const val OLDER_THAN = 1980
        val DECADES = listOf(2020, 2010, 2000, 1990, 1980, OLDER)
        val MIN_RATINGS = listOf(5, 6, 7, 8)

        fun decode(value: String?): VodFilter {
            val parts = value?.split('|') ?: return VodFilter()
            return VodFilter(
                sort = VodSort.entries.firstOrNull { it.name == parts.getOrNull(0) } ?: VodSort.PROVIDER,
                decade = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in DECADES },
                minRating = parts.getOrNull(2)?.toIntOrNull()?.takeIf { it in MIN_RATINGS },
            )
        }
    }
}

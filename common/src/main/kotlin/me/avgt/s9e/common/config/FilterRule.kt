package me.avgt.s9e.common.config

/** One text rule; [type] is one of [TYPES]. */
class FilterRule(
    var text: String,
    var type: String = CONTAINS,
    var enabled: Boolean = true,
) {
    companion object {
        const val EXACT = "exact"
        const val CONTAINS = "contains"
        const val REGEX = "regex"

        val TYPES = listOf(EXACT, CONTAINS, REGEX)
    }
}

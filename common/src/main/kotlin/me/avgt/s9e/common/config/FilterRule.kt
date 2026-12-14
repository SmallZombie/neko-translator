package me.avgt.s9e.common.config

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

package me.avgt.s9e.client.filter

import me.avgt.s9e.client.Neko
import me.avgt.s9e.client.chat.StyledText
import me.avgt.s9e.common.config.FilterRule

/**
 * Rules that keep matching text untranslated; the player can still request it by hand.
 * Markers and `§` codes are dropped first, so rules match what is on screen.
 */
object Filters {
    private const val MAX_CACHE = 512

    private class Rule(val type: String, val text: String, val regex: Regex?) {
        fun matches(visible: String): Boolean = when (type) {
            FilterRule.EXACT -> visible.equals(text, ignoreCase = true)
            FilterRule.REGEX -> regex?.containsMatchIn(visible) == true
            else -> visible.contains(text, ignoreCase = true)
        }
    }

    private var revision = -1
    private var rules: List<Rule> = emptyList()
    private val invalid = HashSet<FilterRule>()
    private val results = HashMap<String, Boolean>()

    /** True when [payload] hits an enabled rule. */
    fun blocked(payload: String): Boolean {
        if (Neko.config.filtersRevision != revision) rebuild()
        if (rules.isEmpty()) return false

        val visible = StyledText.plain(payload)
        results[visible]?.let { return it }

        var blocked = false
        for (rule in rules) {
            if (rule.matches(visible)) {
                blocked = true
                break
            }
        }

        if (results.size >= MAX_CACHE) results.clear()
        results[visible] = blocked
        return blocked
    }

    /** True for a rule that cannot be compiled; the config page marks it red. */
    fun invalid(rule: FilterRule): Boolean {
        if (Neko.config.filtersRevision != revision) rebuild()
        return invalid.contains(rule)
    }

    private fun rebuild() {
        val config = Neko.config
        revision = config.filtersRevision
        results.clear()
        invalid.clear()

        val compiled = ArrayList<Rule>(config.filters.size)
        for (rule in config.filters) {
            val text = rule.text.trim()
            if (text.isEmpty()) continue

            var regex: Regex? = null
            if (rule.type == FilterRule.REGEX) {
                regex = runCatching { Regex(text) }.getOrNull()
                if (regex == null) {
                    invalid.add(rule)
                    continue
                }
            }

            if (!rule.enabled) continue
            compiled.add(Rule(rule.type, text, regex))
        }
        rules = compiled
    }
}

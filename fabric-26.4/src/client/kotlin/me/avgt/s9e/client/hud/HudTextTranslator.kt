package me.avgt.s9e.client.hud

import java.util.WeakHashMap
import me.avgt.s9e.client.chat.StyledSegment
import me.avgt.s9e.client.chat.StyledText
import me.avgt.s9e.client.filter.Filters
import me.avgt.s9e.client.lang.LanguageKeys
import me.avgt.s9e.client.translate.LineGroup
import me.avgt.s9e.client.translate.ScriptSkip
import me.avgt.s9e.common.config.NekoConfig
import me.avgt.s9e.common.translate.TranslationCoordinator
import net.minecraft.network.chat.Component

/** Title, subtitle, action bar and boss bar translation. */
class HudTextTranslator(
    private val config: NekoConfig,
    private val coordinator: TranslationCoordinator,
    private val language: () -> String,
) {
    private class Unit(val entry: LineGroup, val segments: List<StyledSegment>)

    private val entries = object : LinkedHashMap<String, LineGroup>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LineGroup>): Boolean =
            size > MAX_ENTRIES
    }

    private val visibleBossbars = ArrayList<LineGroup>()

    /** Last time each unit was drawn; a pause between two draws means it is shown again. */
    private val shownAt = WeakHashMap<LineGroup, Long>()

    fun title(component: Component): Component {
        val unit = unitOf(component, config.translateTitles) ?: return component
        val now = System.currentTimeMillis()
        val last = shownAt.put(unit.entry, now)
        // shown again after a pause: retry a failed title
        if (unit.entry.state == LineGroup.State.FAILED && last != null && now - last > RETRY_GAP) {
            unit.entry.toggle(coordinator)
        }
        if (unit.entry.state == LineGroup.State.IDLE) unit.entry.start(coordinator)
        return decorated(component, unit)
    }

    fun bossbar(component: Component): Component {
        val unit = unitOf(component, config.translateBossbar) ?: return component
        visibleBossbars.add(unit.entry)
        if (config.autoTranslate && unit.entry.state == LineGroup.State.IDLE) unit.entry.start(coordinator)
        return decorated(component, unit)
    }

    fun beginBossbarFrame() {
        visibleBossbars.clear()
    }

    fun toggleBossbar(): Boolean {
        if (!config.enabled || !config.translateBossbar || visibleBossbars.isEmpty()) return false

        for (entry in visibleBossbars) entry.toggle(coordinator)
        return true
    }

    private fun unitOf(component: Component, enabled: Boolean): Unit? {
        if (!config.enabled || !enabled) return null

        val segments = StyledText.flatten(component)
        val payload = StyledText.payload(segments)
        if (!StyledText.isTranslatable(payload)) return null

        val language = language()
        val skipLocalized = language == LanguageKeys.clientLanguage()
        if (skipLocalized && !LanguageKeys.hasForeignText(component)) return null
        if (ScriptSkip.shouldSkip(payload, language)) return null

        val entry = entries.getOrPut(LineGroup.key(language, listOf(payload))) {
            LineGroup(listOf(payload), booleanArrayOf(true), Filters.blocked(payload))
        }
        return Unit(entry, segments)
    }

    private fun decorated(component: Component, unit: Unit): Component {
        val translated = unit.entry.translation(0)
        val text = if (translated == null) {
            component
        } else {
            // markers lost: plain text
            StyledText.rebuild(translated, unit.segments) ?: Component.literal(StyledText.stripMarkers(translated))
        }

        return text.copy().append(Component.literal(" ")).append(unit.entry.marker())
    }

    private companion object {
        const val MAX_ENTRIES = 256

        const val RETRY_GAP = 1000L
    }
}

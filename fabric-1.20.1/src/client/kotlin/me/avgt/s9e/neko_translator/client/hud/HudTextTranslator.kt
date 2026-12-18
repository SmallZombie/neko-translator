package me.avgt.s9e.neko_translator.client.hud

import java.util.WeakHashMap
import me.avgt.s9e.neko_translator.client.chat.StyledSegment
import me.avgt.s9e.neko_translator.client.chat.StyledText
import me.avgt.s9e.neko_translator.client.filter.Filters
import me.avgt.s9e.neko_translator.client.lang.LanguageKeys
import me.avgt.s9e.neko_translator.client.translate.LineGroup
import me.avgt.s9e.neko_translator.client.translate.ScriptSkip
import me.avgt.s9e.neko_translator.client.translate.TypewriterGate
import me.avgt.s9e.neko_translator.common.config.NekoConfig
import me.avgt.s9e.neko_translator.common.translate.TranslationCoordinator
import net.minecraft.network.chat.Component

class HudTextTranslator(
    private val config: NekoConfig,
    private val coordinator: TranslationCoordinator,
    private val language: () -> String,
) {
    enum class Slot { TITLE, SUBTITLE, ACTIONBAR, OTHER }

    private class Unit(val entry: LineGroup, val segments: List<StyledSegment>)

    private class Bar(val component: Component, val channel: Int)

    private val entries = object : LinkedHashMap<String, LineGroup>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LineGroup>): Boolean =
            size > MAX_ENTRIES
    }

    private val typewriter = TypewriterGate(config)

    private val visibleBars = ArrayList<Bar>()

    /** bar channel = frame render order */
    private var bossbarIndex = 0

    // vanilla measures and draws the name; same bar twice per frame
    private var lastBar: Component? = null
    private var lastBarChannel = -1

    /** Last draw time; a pause means it's shown again */
    private val shownAt = WeakHashMap<LineGroup, Long>()

    fun title(component: Component, slot: Slot): Component {
        val unit = unitOf(component, config.translateTitles, slot) ?: return component
        val now = System.currentTimeMillis()
        val last = shownAt.put(unit.entry, now)
        // shown again after a pause: retry failed title
        if (unit.entry.state == LineGroup.State.FAILED && last != null && now - last > RETRY_GAP) {
            unit.entry.toggle(coordinator)
        }
        if (unit.entry.state == LineGroup.State.IDLE) unit.entry.start(coordinator)
        return decorated(component, unit)
    }

    fun bossbar(component: Component): Component {
        val channel = if (component === lastBar) {
            lastBarChannel
        } else {
            lastBar = component
            lastBarChannel = bossbarIndex++
            lastBarChannel
        }
        if (visibleBars.lastOrNull()?.channel != channel) visibleBars.add(Bar(component, channel))
        val unit = unitOf(component, config.translateBossbar, channel) ?: return component
        if (config.autoTranslate && unit.entry.state == LineGroup.State.IDLE) unit.entry.start(coordinator)
        return decorated(component, unit)
    }

    fun beginBossbarFrame() {
        visibleBars.clear()
        bossbarIndex = 0
        lastBar = null
        lastBarChannel = -1
    }

    fun toggleBossbar(): Boolean {
        if (!config.enabled || !config.translateBossbar || visibleBars.isEmpty()) return false

        var toggled = false
        for (bar in visibleBars) {
            val unit = unitOf(bar.component, true, bar.channel, manual = true) ?: continue
            unit.entry.toggle(coordinator)
            toggled = true
        }
        return toggled
    }

    private fun unitOf(component: Component, enabled: Boolean, channel: Any, manual: Boolean = false): Unit? {
        if (!config.enabled || !enabled) return null

        val segments = StyledText.flatten(component)
        val payload = StyledText.payload(segments)
        if (!typewriter.allow(channel, payload, manual)) return null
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
            StyledText.rebuild(translated, unit.segments) ?: Component.literal(StyledText.stripMarkers(translated))
        }

        return text.copy().append(Component.literal(" ")).append(unit.entry.marker())
    }

    private companion object {
        const val MAX_ENTRIES = 256

        const val RETRY_GAP = 1000L
    }
}

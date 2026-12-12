package me.avgt.s9e.client.hover

import me.avgt.s9e.client.chat.StyledText
import me.avgt.s9e.client.filter.Filters
import me.avgt.s9e.client.lang.LanguageKeys
import me.avgt.s9e.client.translate.LineGroup
import me.avgt.s9e.client.translate.ScriptSkip
import me.avgt.s9e.common.config.NekoConfig
import me.avgt.s9e.common.translate.TranslationCoordinator
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.network.chat.Style

/** Hover text translation while the tooltip is shown. */
class HoverTextTranslator(
    private val config: NekoConfig,
    private val coordinator: TranslationCoordinator,
    private val language: () -> String,
) {
    private val entries = object : LinkedHashMap<String, LineGroup>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LineGroup>): Boolean =
            size > MAX_ENTRIES
    }

    private var shownAt: Long = 0

    /** Style with translated hover text + [T], or [style] when nothing to translate. */
    fun style(style: Style): Style {
        if (!config.enabled || !config.translateHovers) return style

        val event = style.hoverEvent as? HoverEvent.ShowText ?: return style
        val hovered = event.value()

        val segments = StyledText.flatten(hovered)
        val payload = StyledText.payload(segments)
        if (!StyledText.isTranslatable(payload)) return style

        val language = language()
        if (language == LanguageKeys.clientLanguage() && !LanguageKeys.hasForeignText(hovered)) return style
        if (ScriptSkip.shouldSkip(payload, language)) return style

        val entry = entries.getOrPut(LineGroup.key(language, listOf(payload))) {
            LineGroup(listOf(payload), booleanArrayOf(true), Filters.blocked(payload))
        }
        // same for hover text
        val now = System.currentTimeMillis()
        if (entry.state == LineGroup.State.FAILED && now - shownAt > HOVER_GAP) {
            entry.toggle(coordinator)
        }
        shownAt = now

        if (entry.state == LineGroup.State.IDLE) entry.start(coordinator)

        val translated = entry.translation(0)
        val body = if (translated == null) {
            hovered
        } else {
            // markers lost: plain text
            StyledText.rebuild(translated, segments)
                ?: Component.literal(StyledText.stripMarkers(translated))
        }

        val decorated = body.copy().append(Component.literal(" ")).append(entry.marker())
        return style.withHoverEvent(HoverEvent.ShowText(decorated))
    }

    private companion object {
        const val MAX_ENTRIES = 256

        const val HOVER_GAP = 1000L
    }
}

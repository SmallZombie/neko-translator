package me.avgt.s9e.neko_translator.client.hover

import me.avgt.s9e.neko_translator.client.chat.StyledText
import me.avgt.s9e.neko_translator.client.filter.Filters
import me.avgt.s9e.neko_translator.client.lang.LanguageKeys
import me.avgt.s9e.neko_translator.client.translate.LineGroup
import me.avgt.s9e.neko_translator.client.translate.ScriptSkip
import me.avgt.s9e.neko_translator.common.config.NekoConfig
import me.avgt.s9e.neko_translator.common.translate.TranslationCoordinator
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.network.chat.Style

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

    /** Unchanged style when nothing to translate */
    fun style(style: Style): Style {
        if (!config.enabled || !config.translateHovers) return style

        val event = style.hoverEvent ?: return style
        val hovered = event.getValue(HoverEvent.Action.SHOW_TEXT) ?: return style

        val segments = StyledText.flatten(hovered)
        val payload = StyledText.payload(segments)
        if (!StyledText.isTranslatable(payload)) return style

        val language = language()
        if (language == LanguageKeys.clientLanguage() && !LanguageKeys.hasForeignText(hovered)) return style
        if (ScriptSkip.shouldSkip(payload, language)) return style

        val entry = entries.getOrPut(LineGroup.key(language, listOf(payload))) {
            LineGroup(listOf(payload), booleanArrayOf(true), Filters.blocked(payload))
        }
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
            StyledText.rebuild(translated, segments)
                ?: Component.literal(StyledText.stripMarkers(translated))
        }

        val decorated = body.copy().append(Component.literal(" ")).append(entry.marker())
        return style.withHoverEvent(HoverEvent(HoverEvent.Action.SHOW_TEXT, decorated))
    }

    private companion object {
        const val MAX_ENTRIES = 256

        const val HOVER_GAP = 1000L
    }
}

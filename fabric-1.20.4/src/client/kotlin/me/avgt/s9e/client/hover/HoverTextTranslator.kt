package me.avgt.s9e.client.hover

import me.avgt.s9e.client.chat.StyledText
import me.avgt.s9e.client.lang.LanguageKeys
import me.avgt.s9e.client.translate.LineGroup
import me.avgt.s9e.common.config.NekoConfig
import me.avgt.s9e.common.translate.TranslationCoordinator
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.network.chat.Style

/**
 * Translation of the text a hover event shows.
 *
 * <p>The tooltip of the hovered text is drawn on every frame, so a hover text is translated while
 * it is shown: the first frames still show the original, the translation replaces it as soon as it
 * arrives. One hover text is one unit - its `[T]` describes only that text, never the message the
 * text belongs to (grey = original, yellow = working, green = translation shown, red = failed).
 *
 * <p>A tooltip cannot be clicked, so a text that failed is translated again the next time it is
 * hovered. The switch is [NekoConfig.translateHovers]; [NekoConfig.autoTranslate] has no effect.
 */
class HoverTextTranslator(
    private val config: NekoConfig,
    private val coordinator: TranslationCoordinator,
    private val language: () -> String,
) {
    private val entries = object : LinkedHashMap<String, LineGroup>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LineGroup>): Boolean =
            size > MAX_ENTRIES
    }

    /** When the last hover tooltip was drawn, to tell a new hover from the same one. */
    private var shownAt: Long = 0

    /**
     * The style with the translated hover text and its `[T]`, or [style] when there is nothing to
     * translate. Called by the GUI for the style under the mouse, on every frame it is hovered.
     */
    fun style(style: Style): Style {
        if (!config.enabled || !config.translateHovers) return style

        val event = style.hoverEvent ?: return style
        val hovered = event.getValue(HoverEvent.Action.SHOW_TEXT) ?: return style

        val segments = StyledText.flatten(hovered)
        val payload = StyledText.payload(segments)
        if (!StyledText.isTranslatable(payload)) return style

        val language = language()
        // A translation is only pointless when the target is what the client already shows.
        if (language == LanguageKeys.clientLanguage() && !LanguageKeys.hasForeignText(hovered)) return style

        val entry = entries.getOrPut(LineGroup.key(language, listOf(payload))) {
            LineGroup(listOf(payload), booleanArrayOf(true))
        }
        // A pause of a second means the tooltip was gone: a failed text is tried once more then.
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
            // The model did not keep the segment markers; show the plain text, like a chat line.
            StyledText.rebuild(translated, segments)
                ?: Component.literal(StyledText.stripMarkers(translated))
        }

        val decorated = body.copy().append(Component.literal(" ")).append(entry.marker())
        return style.withHoverEvent(HoverEvent(HoverEvent.Action.SHOW_TEXT, decorated))
    }

    private companion object {
        const val MAX_ENTRIES = 256

        /** How long a tooltip has to be gone before it counts as a new hover. */
        const val HOVER_GAP = 1000L
    }
}

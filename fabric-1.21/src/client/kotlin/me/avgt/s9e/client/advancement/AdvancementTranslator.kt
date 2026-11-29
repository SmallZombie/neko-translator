package me.avgt.s9e.client.advancement

import me.avgt.s9e.client.chat.StyledSegment
import me.avgt.s9e.client.chat.StyledText
import me.avgt.s9e.client.lang.LanguageKeys
import me.avgt.s9e.client.translate.LineGroup
import me.avgt.s9e.common.config.NekoConfig
import me.avgt.s9e.common.translate.TranslationCoordinator
import net.minecraft.advancements.DisplayInfo
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component

/**
 * Translation of the advancement screen and of the toast that announces an unlocked advancement.
 *
 * <p>The window title and the toast translate as soon as they are drawn while
 * [NekoConfig.translateAdvancements] is on; [NekoConfig.autoTranslate] has no effect on them.
 * The tooltip of an advancement is translated only while it is hovered: automatically when auto
 * translate is on, otherwise with the `translate advancement` key. Its title and its description
 * share one state and one `[T]`, which sits behind the title.
 *
 * <p>Vanilla lays the tooltip out from the original text, so the translation is only drawn in
 * place of the original and the box keeps the size of the original text. The title is a single
 * line in this version, so a longer translation simply overflows the box.
 */
class AdvancementTranslator(
    private val config: NekoConfig,
    private val coordinator: TranslationCoordinator,
    private val language: () -> String,
) {
    /** One advancement: its title and description, translated and switched together. */
    private class Unit(val entry: LineGroup, val title: List<StyledSegment>, val description: List<StyledSegment>)

    private val entries = object : LinkedHashMap<String, LineGroup>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LineGroup>): Boolean =
            size > MAX_ENTRIES
    }

    /** The advancement the mouse is on in this frame; the key switches exactly that one. */
    private var hovered: Unit? = null

    /** When a tooltip was last drawn, to tell a new hover from the same one. */
    private var hoveredAt: Long = 0

    /** Called at the start of every advancement screen frame. */
    fun beginFrame() {
        hovered = null
    }

    /** The window title and the toast title: translated as soon as they are drawn. */
    fun title(component: Component): Component {
        val unit = unitOf(component) ?: return component
        if (unit.entry.state == LineGroup.State.IDLE) unit.entry.start(coordinator)
        return decorated(component, unit, 0)
    }

    /** Called by the widget before its tooltip is drawn. */
    fun hover(display: DisplayInfo) {
        if (!config.enabled || !config.translateAdvancements) return

        val unit = unitOf(display) ?: return
        val now = System.currentTimeMillis()
        val entry = unit.entry

        if (config.autoTranslate) {
            // A failed tooltip is tried once more when it was gone for a second.
            if (entry.state == LineGroup.State.FAILED && now - hoveredAt > RETRY_GAP) entry.toggle(coordinator)
            if (entry.state == LineGroup.State.IDLE) entry.start(coordinator)
        }

        hovered = unit
        hoveredAt = now
    }

    /** Called by the `translate advancement` key: switches or retries the hovered tooltip. */
    fun toggleHovered(): Boolean {
        if (!config.enabled || !config.translateAdvancements) return false
        val entry = hovered?.entry ?: return false
        entry.toggle(coordinator)
        return true
    }

    /** Draws the one-line title of [display]; false leaves the original to vanilla. */
    fun drawTitle(display: DisplayInfo, graphics: GuiGraphics, x: Int, y: Int, color: Int): Boolean {
        if (!config.enabled || !config.translateAdvancements) return false

        val unit = unitOf(display) ?: return false
        val font = Minecraft.getInstance().font
        graphics.drawString(font, decorated(display.title, unit, 0), x, y, color, true)
        return true
    }

    /**
     * Draws the translated description at its first line; true suppresses the original line.
     * Only the first call draws, so the lines can be wrapped independently of the original.
     */
    fun drawDescription(
        display: DisplayInfo,
        first: Boolean,
        graphics: GuiGraphics,
        x: Int,
        y: Int,
        color: Int,
        width: Int,
    ): Boolean {
        if (!config.enabled || !config.translateAdvancements) return false

        val unit = unitOf(display) ?: return false
        val translated = unit.entry.translation(1) ?: return false
        if (!first) return true

        val font = Minecraft.getInstance().font
        val body = StyledText.rebuild(translated, unit.description)
            ?: Component.literal(StyledText.stripMarkers(translated))
        val lines = font.split(body, width - DESCRIPTION_PADDING)
        for ((index, line) in lines.withIndex()) {
            graphics.drawString(font, line, x, y + index * LINE_HEIGHT, color, false)
        }
        return true
    }

    /** The unit of an advancement, or null when neither its title nor its description can change. */
    private fun unitOf(display: DisplayInfo): Unit? {
        if (!config.enabled || !config.translateAdvancements) return null

        val title = display.title
        val description = display.description
        val titleSegments = StyledText.flatten(title)
        val descriptionSegments = StyledText.flatten(description)
        val titlePayload = StyledText.payload(titleSegments)
        val descriptionPayload = StyledText.payload(descriptionSegments)
        val language = language()
        // A translation is only pointless when the target is what the client already shows.
        val skipLocalized = language == LanguageKeys.clientLanguage()

        val requestable = booleanArrayOf(
            (!skipLocalized || LanguageKeys.hasForeignText(title)) && StyledText.isTranslatable(titlePayload),
            (!skipLocalized || LanguageKeys.hasForeignText(description)) && StyledText.isTranslatable(descriptionPayload),
        )
        if (!requestable.any { it }) return null

        val payloads = listOf(titlePayload, descriptionPayload)
        val entry = entries.getOrPut(LineGroup.key(language, payloads)) {
            LineGroup(payloads, requestable)
        }
        return Unit(entry, titleSegments, descriptionSegments)
    }

    /** The unit of a single title (the window title or the toast). */
    private fun unitOf(component: Component): Unit? {
        if (!config.enabled || !config.translateAdvancements) return null

        val segments = StyledText.flatten(component)
        val payload = StyledText.payload(segments)
        if (!StyledText.isTranslatable(payload)) return null

        val language = language()
        val skipLocalized = language == LanguageKeys.clientLanguage()
        if (skipLocalized && !LanguageKeys.hasForeignText(component)) return null

        val entry = entries.getOrPut(LineGroup.key(language, listOf(payload))) {
            LineGroup(listOf(payload), booleanArrayOf(true))
        }
        return Unit(entry, segments, emptyList())
    }

    /** The text as it is shown: its translation while there is one, else the original; plus `[T]`. */
    private fun decorated(component: Component, unit: Unit, index: Int): Component {
        val translated = unit.entry.translation(index)
        val body = if (translated == null) {
            component
        } else {
            // The model did not keep the segment markers; show the plain text, like a chat line.
            StyledText.rebuild(translated, if (index == 0) unit.title else unit.description)
                ?: Component.literal(StyledText.stripMarkers(translated))
        }

        return body.copy().append(Component.literal(" ")).append(unit.entry.marker())
    }

    private companion object {
        const val MAX_ENTRIES = 256

        /** Vanilla wraps the tooltip description at the widget width minus this padding. */
        const val DESCRIPTION_PADDING = 8

        const val LINE_HEIGHT = 9

        /** How long a tooltip has to be gone before a failed translation is tried again. */
        const val RETRY_GAP = 1000L
    }
}
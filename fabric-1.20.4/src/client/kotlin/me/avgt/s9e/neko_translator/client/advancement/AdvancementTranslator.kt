package me.avgt.s9e.neko_translator.client.advancement

import me.avgt.s9e.neko_translator.client.chat.StyledSegment
import me.avgt.s9e.neko_translator.client.chat.StyledText
import me.avgt.s9e.neko_translator.client.filter.Filters
import me.avgt.s9e.neko_translator.client.lang.LanguageKeys
import me.avgt.s9e.neko_translator.client.translate.LineGroup
import me.avgt.s9e.neko_translator.client.translate.ScriptSkip
import me.avgt.s9e.neko_translator.client.translate.TypewriterGate
import me.avgt.s9e.neko_translator.common.config.NekoConfig
import me.avgt.s9e.neko_translator.common.translate.TranslationCoordinator
import net.minecraft.advancements.DisplayInfo
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component

/** Tooltip title + description share one state */
class AdvancementTranslator(
    private val config: NekoConfig,
    private val coordinator: TranslationCoordinator,
    private val language: () -> String,
) {
    private class Unit(
        val entry: LineGroup,
        val title: List<StyledSegment>,
        val description: List<StyledSegment>,
        val requestable: BooleanArray? = null,
    )

    private val entries = object : LinkedHashMap<String, LineGroup>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LineGroup>): Boolean =
            size > MAX_ENTRIES
    }

    private val typewriter = TypewriterGate(config)

    private var hovered: DisplayInfo? = null

    private var hoveredAt: Long = 0

    fun beginFrame() {
        hovered = null
    }

    fun title(component: Component, channel: Any): Component {
        val unit = unitOf(component, channel) ?: return component
        if (unit.entry.state == LineGroup.State.IDLE) unit.entry.start(coordinator, requestable = unit.requestable)
        return decorated(component, unit, 0)
    }

    fun hover(display: DisplayInfo) {
        if (!config.enabled || !config.translateAdvancements) return

        hovered = display
        val unit = unitOf(display) ?: return
        val now = System.currentTimeMillis()
        val entry = unit.entry

        if (config.autoTranslate) {
            // retry a failed tooltip after 1s off-screen
            if (entry.state == LineGroup.State.FAILED && now - hoveredAt > RETRY_GAP) {
                entry.toggle(coordinator, unit.requestable)
            }
            if (entry.state == LineGroup.State.IDLE) entry.start(coordinator, requestable = unit.requestable)
        }

        hoveredAt = now
    }

    fun toggleHovered(): Boolean {
        if (!config.enabled || !config.translateAdvancements) return false
        val display = hovered ?: return false
        val unit = unitOf(display, manual = true) ?: return false
        unit.entry.toggle(coordinator, unit.requestable)
        return true
    }

    fun drawTitle(display: DisplayInfo, graphics: GuiGraphics, x: Int, y: Int, color: Int): Boolean {
        if (!config.enabled || !config.translateAdvancements) return false

        val unit = unitOf(display) ?: return false
        val font = Minecraft.getInstance().font
        graphics.drawString(font, decorated(display.title, unit, 0), x, y, color, true)
        return true
    }

    /** Description from first line; later calls skip */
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
        val translated = translated(unit, 1) ?: return false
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

    private fun unitOf(display: DisplayInfo, manual: Boolean = false): Unit? {
        if (!config.enabled || !config.translateAdvancements) return null

        val title = display.title
        val description = display.description
        val titleSegments = StyledText.flatten(title)
        val descriptionSegments = StyledText.flatten(description)
        val titlePayload = StyledText.payload(titleSegments)
        val descriptionPayload = StyledText.payload(descriptionSegments)
        val payloads = listOf(titlePayload, descriptionPayload)
        if (!typewriter.allow(display, payloads, manual)) return null
        val language = language()
        val skipLocalized = language == LanguageKeys.clientLanguage()

        val requestable = booleanArrayOf(
            (!skipLocalized || LanguageKeys.hasForeignText(title)) &&
                StyledText.isTranslatable(titlePayload) && !ScriptSkip.shouldSkip(titlePayload, language),
            (!skipLocalized || LanguageKeys.hasForeignText(description)) &&
                StyledText.isTranslatable(descriptionPayload) && !ScriptSkip.shouldSkip(descriptionPayload, language),
        )
        if (!requestable.any { it }) return null

        val entry = entries.getOrPut(LineGroup.key(language, payloads)) {
            LineGroup(payloads, Filters.blocked("$titlePayload $descriptionPayload"))
        }
        return Unit(entry, titleSegments, descriptionSegments, requestable)
    }

    private fun unitOf(component: Component, channel: Any): Unit? {
        if (!config.enabled || !config.translateAdvancements) return null

        val segments = StyledText.flatten(component)
        val payload = StyledText.payload(segments)
        if (!typewriter.allow(channel, payload)) return null
        if (!StyledText.isTranslatable(payload)) return null

        val language = language()
        val skipLocalized = language == LanguageKeys.clientLanguage()
        if (skipLocalized && !LanguageKeys.hasForeignText(component)) return null
        if (ScriptSkip.shouldSkip(payload, language)) return null

        val entry = entries.getOrPut(LineGroup.key(language, listOf(payload))) {
            LineGroup(listOf(payload), Filters.blocked(payload))
        }
        return Unit(entry, segments, emptyList())
    }

    private fun decorated(component: Component, unit: Unit, index: Int): Component {
        val translated = translated(unit, index)
        val body = if (translated == null) {
            component
        } else {
            StyledText.rebuild(translated, if (index == 0) unit.title else unit.description)
                ?: Component.literal(StyledText.stripMarkers(translated))
        }

        return body.copy().append(Component.literal(" ")).append(unit.entry.marker())
    }

    private fun translated(unit: Unit, index: Int): String? {
        if (unit.requestable?.get(index) == false) return null
        return unit.entry.translation(index)
    }

    private companion object {
        const val MAX_ENTRIES = 256

        const val DESCRIPTION_PADDING = 8

        const val LINE_HEIGHT = 9

        const val RETRY_GAP = 1000L
    }
}

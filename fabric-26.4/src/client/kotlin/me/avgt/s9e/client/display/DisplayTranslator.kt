package me.avgt.s9e.client.display

import java.util.WeakHashMap
import kotlin.math.abs
import me.avgt.s9e.client.chat.StyledSegment
import me.avgt.s9e.client.chat.StyledText
import me.avgt.s9e.client.filter.Filters
import me.avgt.s9e.client.lang.LanguageKeys
import me.avgt.s9e.client.translate.LineGroup
import me.avgt.s9e.client.translate.ScriptSkip
import me.avgt.s9e.common.config.NekoConfig
import me.avgt.s9e.common.translate.TranslationCoordinator
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.Display

/** Text display (hologram) translation, driven by the render pass. */
class DisplayTranslator(
    private val config: NekoConfig,
    private val coordinator: TranslationCoordinator,
    private val language: () -> String,
) {
    private class Entry {
        var source: Display.TextDisplay.TextRenderState? = null
        var lineWidth: Int = DEFAULT_LINE_WIDTH
        var segments: List<StyledSegment> = emptyList()
        var group: LineGroup? = null
        var info: Display.TextDisplay.CachedInfo? = null
        var infoText: String? = null
    }

    private val entries = WeakHashMap<Display.TextDisplay, Entry>()

    private val groups = object : LinkedHashMap<String, LineGroup>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LineGroup>): Boolean =
            size > MAX_GROUPS
    }

    /** Translated layout, or the vanilla one while untranslated. */
    fun info(
        entity: Display.TextDisplay,
        splitter: Display.TextDisplay.LineSplitter,
    ): Display.TextDisplay.CachedInfo {
        if (!config.enabled || !config.translateDisplays) return entity.cacheDisplay(splitter)

        val entry = entryOf(entity) ?: return entity.cacheDisplay(splitter)
        val text = entry.group?.translation(0) ?: return entity.cacheDisplay(splitter)

        val cached = entry.info
        if (cached != null && entry.infoText == text) return cached

        val info = layout(entry.segments, text, entry.lineWidth)
        entry.info = info
        entry.infoText = text
        return info
    }

    /** Parsed per display, started when first drawn close enough. */
    private fun entryOf(entity: Display.TextDisplay): Entry? {
        val source = entity.textRenderState() ?: return null

        val cached = entries[entity]
        if (cached != null && cached.source === source) return cached
        if (!reachable(entity)) return null

        val entry = cached ?: Entry().also { entries[entity] = it }
        entry.source = source
        entry.lineWidth = source.lineWidth()
        entry.segments = StyledText.flatten(source.text())
        entry.info = null
        entry.infoText = null
        entry.group = null

        val payload = StyledText.payload(entry.segments)
        val language = language()
        if (!StyledText.isTranslatable(payload) || ScriptSkip.shouldSkip(payload, language)) return entry

        // holograms have no [T]: a filtered text simply never gets translated
        if (Filters.blocked(payload)) return entry

        if (language == LanguageKeys.clientLanguage() && !LanguageKeys.hasForeignText(source.text())) return entry

        val group = groups.getOrPut(LineGroup.key(language, listOf(payload))) {
            LineGroup(listOf(payload), booleanArrayOf(true))
        }
        entry.group = group
        if (group.state == LineGroup.State.IDLE) group.start(coordinator)
        return entry
    }

    private fun reachable(entity: Display.TextDisplay): Boolean {
        val player = Minecraft.getInstance().player ?: return false
        val state = entity.renderState() ?: return false

        val scale = state.transformation().get(1.0f).scale().y()
        val range = abs(scale) * GLYPH_HEIGHT * RANGE_FACTOR
        if (range <= 0.0f) return false

        val limit = range.toDouble()
        return entity.distanceToSqr(player) <= limit * limit
    }

    private fun layout(segments: List<StyledSegment>, text: String, width: Int): Display.TextDisplay.CachedInfo {
        val component = StyledText.rebuild(text, segments) ?: Component.literal(StyledText.stripMarkers(text))
        val font = Minecraft.getInstance().font
        val lines = font.split(component, width)
        val cached = ArrayList<Display.TextDisplay.CachedLine>(lines.size)
        var maxWidth = 0

        for (line in lines) {
            val lineWidth = font.width(line)
            if (lineWidth > maxWidth) maxWidth = lineWidth
            cached.add(Display.TextDisplay.CachedLine(line, lineWidth))
        }

        return Display.TextDisplay.CachedInfo(cached, maxWidth)
    }

    private companion object {
        /** 10 px at the renderer's 0.025 scale. */
        const val GLYPH_HEIGHT = 0.25f

        /** Draw distance in glyph heights (20 blocks at scale 1). */
        const val RANGE_FACTOR = 80.0f

        const val DEFAULT_LINE_WIDTH = 200

        const val MAX_GROUPS = 256
    }
}

package me.avgt.s9e.neko_translator.client.display

import java.util.WeakHashMap
import kotlin.math.abs
import me.avgt.s9e.neko_translator.client.chat.StyledSegment
import me.avgt.s9e.neko_translator.client.chat.StyledText
import me.avgt.s9e.neko_translator.client.filter.Filters
import me.avgt.s9e.neko_translator.client.lang.LanguageKeys
import me.avgt.s9e.neko_translator.client.player.PlayerNames
import me.avgt.s9e.neko_translator.client.translate.LineGroup
import me.avgt.s9e.neko_translator.client.translate.ScriptSkip
import me.avgt.s9e.neko_translator.client.translate.TypewriterGate
import me.avgt.s9e.neko_translator.common.config.NekoConfig
import me.avgt.s9e.neko_translator.common.translate.TranslationCoordinator
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.Display

class DisplayTranslator(
    private val config: NekoConfig,
    private val coordinator: TranslationCoordinator,
    private val language: () -> String,
) {
    private class Entry {
        var source: Display.TextDisplay.TextRenderState? = null
        var lineWidth: Int = DEFAULT_LINE_WIDTH
        var segments: List<StyledSegment> = emptyList()
        var payload: String = ""
        var key: String = ""
        var eligible: Boolean = false
        var group: LineGroup? = null
        var info: Display.TextDisplay.CachedInfo? = null
        var infoText: String? = null
        var players: Int = -1
    }

    private val entries = WeakHashMap<Display.TextDisplay, Entry>()

    private val typewriter = TypewriterGate(config)

    private val groups = object : LinkedHashMap<String, LineGroup>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LineGroup>): Boolean =
            size > MAX_GROUPS
    }

    /** Vanilla layout until translated */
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

    /** Parsed per display; starts when first drawn in range */
    private fun entryOf(entity: Display.TextDisplay): Entry? {
        val source = entity.textRenderState() ?: return null
        val players = PlayerNames.currentGeneration()

        val cached = entries[entity]
        if (cached != null && cached.source === source && cached.players == players) {
            resolve(entity, cached)
            return cached
        }
        if (!reachable(entity)) return null

        val entry = cached ?: Entry().also { entries[entity] = it }
        entry.source = source
        entry.players = players
        entry.lineWidth = source.lineWidth()
        entry.segments = StyledText.flatten(source.text())
        entry.payload = StyledText.payload(entry.segments)
        entry.info = null
        entry.infoText = null
        entry.group = null
        entry.eligible = false
        entry.key = ""

        val language = language()
        if (!StyledText.isTranslatable(entry.payload) || ScriptSkip.shouldSkip(entry.payload, language)) return entry

        // holograms have no [T]: filtered text stays untranslated
        if (Filters.blocked(entry.payload)) return entry

        if (language == LanguageKeys.clientLanguage() && !LanguageKeys.hasForeignText(source.text())) return entry

        entry.eligible = true
        entry.key = LineGroup.key(language, listOf(entry.payload))
        resolve(entity, entry)
        return entry
    }

    private fun resolve(entity: Display.TextDisplay, entry: Entry) {
        if (!entry.eligible) return

        if (!typewriter.allow(entity, entry.payload)) {
            entry.group = null
            return
        }

        val group = entry.group ?: groups.getOrPut(entry.key) {
            LineGroup(listOf(entry.payload))
        }
        entry.group = group
        if (group.state == LineGroup.State.IDLE) group.start(coordinator)
    }

    private fun reachable(entity: Display.TextDisplay): Boolean {
        val player = Minecraft.getInstance().player ?: return false
        val state = entity.renderState() ?: return false

        val scale = state.transformation().get(1.0f).getScale().y()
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
        /** 10 px at 0.025 render scale */
        const val GLYPH_HEIGHT = 0.25f

        /** Glyph heights (20 blocks at scale 1) */
        const val RANGE_FACTOR = 80.0f

        const val DEFAULT_LINE_WIDTH = 200

        const val MAX_GROUPS = 256
    }
}

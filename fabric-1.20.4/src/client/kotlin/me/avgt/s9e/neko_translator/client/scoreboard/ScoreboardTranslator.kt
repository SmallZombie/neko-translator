package me.avgt.s9e.neko_translator.client.scoreboard

import me.avgt.s9e.neko_translator.client.chat.StyledSegment
import me.avgt.s9e.neko_translator.client.chat.StyledText
import me.avgt.s9e.neko_translator.client.lang.LanguageKeys
import me.avgt.s9e.neko_translator.client.translate.LineGroup
import me.avgt.s9e.neko_translator.client.translate.ScriptSkip
import me.avgt.s9e.neko_translator.client.translate.TypewriterGate
import me.avgt.s9e.neko_translator.common.config.NekoConfig
import me.avgt.s9e.neko_translator.common.translate.TranslationCoordinator
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.numbers.StyledFormat
import net.minecraft.world.scores.Objective
import net.minecraft.world.scores.PlayerScoreEntry
import net.minecraft.world.scores.PlayerTeam

/** Panel width depends on translated text: drawn here */
class ScoreboardTranslator(
    private val config: NekoConfig,
    private val coordinator: TranslationCoordinator,
    private val language: () -> String,
) {
    private class Text(
        val component: Component,
        val segments: List<StyledSegment>,
        val payload: String,
        needsTranslation: Boolean,
    ) {
        val requestable: Boolean = needsTranslation && StyledText.isTranslatable(payload)
    }

    private class Row(val name: Text, val score: Component)

    private class Parsed(val title: Text, val rows: List<Row>, language: String) {
        val payloads: List<String> = listOf(title.payload) + rows.map { it.name.payload }
        val requestable: BooleanArray = BooleanArray(payloads.size) {
            if (it == 0) title.requestable else rows[it - 1].name.requestable
        }
        val key: String = LineGroup.key(language, payloads)
        val hasWork: Boolean = requestable.any { it }
    }

    private val groups = object : LinkedHashMap<String, LineGroup>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LineGroup>): Boolean =
            size > MAX_GROUPS
    }

    private val typewriter = TypewriterGate(config)

    /** false: vanilla draws */
    fun display(graphics: GuiGraphics, objective: Objective): Boolean {
        if (!config.enabled || !config.translateScoreboard) return false

        val parsed = parse(objective)
        if (!parsed.hasWork) return false
        if (!typewriter.allow(objective, parsed.payloads)) return false

        val group = groups.getOrPut(parsed.key) { LineGroup(parsed.payloads) }
        if (group.state == LineGroup.State.IDLE) group.start(coordinator, requestable = parsed.requestable)

        graphics.drawManaged { draw(graphics, parsed, group) }
        return true
    }

    private fun parse(objective: Objective): Parsed {
        val language = language()
        val skipLocalized = language == LanguageKeys.clientLanguage()
        val scoreboard = objective.scoreboard
        val format = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT)

        val title = text(objective.displayName, skipLocalized, language)
        val rows = scoreboard.listPlayerScores(objective)
            .filter { !it.isHidden() }
            .sortedWith(DISPLAY_ORDER)
            .take(MAX_ROWS)
            .map { entry ->
                val team = scoreboard.getPlayersTeam(entry.owner())
                Row(
                    text(PlayerTeam.formatNameForTeam(team, entry.ownerName()), skipLocalized, language),
                    entry.formatValue(format),
                )
            }

        return Parsed(title, rows, language)
    }

    private fun text(component: Component, skipLocalized: Boolean, language: String): Text {
        val segments = StyledText.flatten(component)
        val payload = StyledText.payload(segments)
        val needsTranslation = (!skipLocalized || LanguageKeys.hasForeignText(component)) &&
            !ScriptSkip.shouldSkip(payload, language)
        return Text(component, segments, payload, needsTranslation)
    }

    private fun draw(graphics: GuiGraphics, parsed: Parsed, group: LineGroup) {
        val minecraft = Minecraft.getInstance()
        val font = minecraft.font
        val rows = parsed.rows

        val title = show(parsed.title, group, 0).copy()
            .append(Component.literal(" "))
            .append(group.marker())
        val titleWidth = font.width(title)
        val spacerWidth = font.width(": ")

        val names = ArrayList<Component>(rows.size)
        val scoreWidths = IntArray(rows.size)
        var width = titleWidth

        for ((index, row) in rows.withIndex()) {
            val name = show(row.name, group, index + 1)
            val scoreWidth = font.width(row.score)
            names.add(name)
            scoreWidths[index] = scoreWidth

            val lineWidth = font.width(name) + if (scoreWidth > 0) spacerWidth + scoreWidth else 0
            if (lineWidth > width) width = lineWidth
        }

        val count = rows.size
        val height = count * LINE_HEIGHT
        val bottom = graphics.guiHeight() / 2 + height / 3
        val left = graphics.guiWidth() - width - 3
        val right = graphics.guiWidth() - 3 + 2
        val headerY = bottom - height
        val background = minecraft.options.getBackgroundColor(0.3F)
        val headerBackground = minecraft.options.getBackgroundColor(0.4F)

        graphics.fill(left - 2, headerY - LINE_HEIGHT - 1, right, headerY - 1, headerBackground)
        graphics.fill(left - 2, headerY - 1, right, bottom, background)
        graphics.drawString(font, title, left + width / 2 - titleWidth / 2, headerY - LINE_HEIGHT, -1, false)

        for (index in 0 until count) {
            val y = bottom - (count - index) * LINE_HEIGHT
            graphics.drawString(font, names[index], left, y, -1, false)
            graphics.drawString(font, rows[index].score, right - scoreWidths[index], y, -1, false)
        }
    }

    private fun show(text: Text, group: LineGroup, index: Int): Component {
        if (!text.requestable) return text.component
        val translated = group.translation(index) ?: return text.component

        return StyledText.rebuild(translated, text.segments)
            ?: Component.literal(StyledText.stripMarkers(translated))
    }

    private companion object {
        /** Vanilla order: highest score first, ties by owner */
        val DISPLAY_ORDER: Comparator<PlayerScoreEntry> =
            compareByDescending<PlayerScoreEntry> { it.value() }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.owner() }

        const val MAX_ROWS = 15

        const val LINE_HEIGHT = 9

        const val MAX_GROUPS = 256
    }
}

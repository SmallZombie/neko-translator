package me.avgt.s9e.neko_translator.client.chat

import java.util.Optional
import me.avgt.s9e.neko_translator.client.player.PlayerNames
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style

data class StyledSegment(val text: String, val style: Style)

object StyledText {
    private const val OPEN = '\u27E6'
    private const val CLOSE = '\u27E7'
    private const val FORMATTING = '\u00a7'
    private val MARKER = Regex("\\u27E6(\\d+)\\u27E7")

    private data class Atom(val text: String, val style: Style, val opaque: Boolean)

    /** Vanilla <Name> prefix; never translated */
    private val PLAYER_PREFIX = Regex("^<[^<>\\s]{1,40}> ?")

    data class Parts(val prefix: List<StyledSegment>, val body: List<StyledSegment>, val raw: String)

    fun split(component: Component): Parts {
        val segments = flatten(component)
        val raw = join(segments)
        val match = PLAYER_PREFIX.find(raw)

        if (match == null) {
            return Parts(emptyList(), segments, raw)
        }

        val cut = match.value.length
        return Parts(slice(segments, 0, cut), slice(segments, cut, raw.length), raw)
    }

    fun flatten(component: Component): List<StyledSegment> {
        val segments = ArrayList<StyledSegment>()
        component.visitUnbounded<Unit>(
            { style, text ->
                segments += StyledSegment(text, style)
                Optional.empty()
            },
            Style.EMPTY,
        )
        return segments
    }

    fun join(segments: List<StyledSegment>): String = buildString {
        for (segment in segments) append(segment.text)
    }

    /** Visible text only; ⟦n⟧ per segment when needed */
    fun payload(segments: List<StyledSegment>): String {
        if (hasOpaque(segments)) return opaquePayload(segments)
        if (segments.size <= 1) return join(segments)

        return buildString {
            segments.forEachIndexed { index, segment ->
                append(OPEN).append(index).append(CLOSE)
                append(segment.text)
            }
        }
    }

    /** Letters only; detection copy, never render/send */
    fun clean(payload: String): String {
        val visible = PlayerNames.withoutNames(plain(payload))
        return buildString(visible.length) {
            var index = 0
            while (index < visible.length) {
                val codePoint = visible.codePointAt(index)
                if (Character.isLetter(codePoint)) appendCodePoint(codePoint)
                index += Character.charCount(codePoint)
            }
        }
    }

    fun isTranslatable(payload: String): Boolean {
        val text = clean(payload)
        if (text.isEmpty()) return false
        val first = text.codePointAt(0)
        var index = Character.charCount(first)
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            if (codePoint != first) return true
            index += Character.charCount(codePoint)
        }
        return false
    }

    fun toComponent(segments: List<StyledSegment>): Component {
        val result = Component.empty()
        for (segment in segments) {
            result.append(Component.literal(segment.text).withStyle(segment.style))
        }
        return result
    }

    /** Drop markers and opaque controls */
    fun stripMarkers(text: String): String = stripOpaque(MARKER.replace(text, ""))

    fun plain(payload: String): String = stripFormatting(stripMarkers(payload))

    /** Drop § codes; their letters aren't text */
    fun stripFormatting(text: String): String {
        if (text.indexOf(FORMATTING) < 0) return text

        val result = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            if (text[index] == FORMATTING) {
                index += 2
            } else {
                result.append(text[index])
                index++
            }
        }
        return result.toString()
    }

    /** null: no valid marker mapping */
    fun rebuild(text: String, segments: List<StyledSegment>): Component? {
        val clean = stripOpaque(text)
        if (hasOpaque(segments)) return rebuildOpaque(clean, segments)

        if (segments.isEmpty()) return Component.literal(clean)
        if (segments.size == 1) return Component.literal(clean).withStyle(segments[0].style)

        val matches = MARKER.findAll(clean).toList()
        if (matches.size != segments.size) return null
        if (clean.substring(0, matches.first().range.first).isNotBlank()) return null

        val used = BooleanArray(segments.size)
        val result = Component.empty()

        for ((position, match) in matches.withIndex()) {
            val index = match.groupValues[1].toIntOrNull() ?: return null
            if (index !in segments.indices || used[index]) return null
            used[index] = true

            val start = match.range.last + 1
            val end = if (position + 1 < matches.size) matches[position + 1].range.first else clean.length
            result.append(Component.literal(clean.substring(start, end)).withStyle(segments[index].style))
        }

        return result
    }

    private fun opaquePayload(segments: List<StyledSegment>): String {
        val visible = atoms(segments).filterNot { it.opaque }
        if (visible.size <= 1) return visible.firstOrNull()?.text ?: ""

        return buildString {
            visible.forEachIndexed { index, atom ->
                append(OPEN).append(index).append(CLOSE)
                append(atom.text)
            }
        }
    }

    private fun rebuildOpaque(clean: String, segments: List<StyledSegment>): Component? {
        val atoms = atoms(segments)
        val visible = atoms.filterNot { it.opaque }
        if (visible.isEmpty()) return null
        val pieces = arrayOfNulls<String>(visible.size)

        if (visible.size == 1) {
            pieces[0] = clean
        } else {
            val matches = MARKER.findAll(clean).toList()
            if (matches.size != visible.size) return null
            if (clean.substring(0, matches.first().range.first).isNotBlank()) return null

            val used = BooleanArray(visible.size)
            for ((position, match) in matches.withIndex()) {
                val index = match.groupValues[1].toIntOrNull() ?: return null
                if (index !in visible.indices || used[index]) return null
                used[index] = true

                val start = match.range.last + 1
                val end = if (position + 1 < matches.size) matches[position + 1].range.first else clean.length
                pieces[index] = clean.substring(start, end)
            }
        }

        val result = Component.empty()
        var visibleIndex = 0
        for (atom in atoms) {
            val piece = if (atom.opaque) atom.text else pieces[visibleIndex++]!!
            result.append(Component.literal(piece).withStyle(atom.style))
        }

        return result
    }

    /** Printable text + line whitespace; other ISO controls are glyph tokens */
    private fun isOpaque(ch: Char): Boolean =
        Character.isISOControl(ch) && ch != '\n' && ch != '\r' && ch != '\t'

    private fun hasOpaque(segments: List<StyledSegment>): Boolean =
        segments.any { hasOpaque(it.text) }

    private fun hasOpaque(text: String): Boolean = text.any(::isOpaque)

    private fun stripOpaque(text: String): String {
        if (!hasOpaque(text)) return text
        return buildString(text.length) {
            for (ch in text) {
                if (!isOpaque(ch)) append(ch)
            }
        }
    }

    private fun atoms(segments: List<StyledSegment>): List<Atom> {
        val atoms = ArrayList<Atom>()
        for (segment in segments) {
            val text = segment.text
            if (!hasOpaque(text)) {
                atoms.add(Atom(text, segment.style, false))
                continue
            }

            var start = 0
            for (index in text.indices) {
                if (!isOpaque(text[index])) continue
                if (start < index) atoms.add(Atom(text.substring(start, index), segment.style, false))
                atoms.add(Atom(text.substring(index, index + 1), segment.style, true))
                start = index + 1
            }
            if (start < text.length) atoms.add(Atom(text.substring(start), segment.style, false))
        }
        return atoms
    }

    private fun slice(segments: List<StyledSegment>, from: Int, to: Int): List<StyledSegment> {
        val result = ArrayList<StyledSegment>()
        var position = 0

        for (segment in segments) {
            val start = position
            val end = position + segment.text.length
            position = end

            if (end <= from || start >= to) continue

            val localStart = maxOf(from, start) - start
            val localEnd = minOf(to, end) - start
            if (localEnd > localStart) {
                result.add(StyledSegment(segment.text.substring(localStart, localEnd), segment.style))
            }
        }

        return result
    }
}

package me.avgt.s9e.client.chat

import java.util.Optional
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style

/** Text with one style. */
data class StyledSegment(val text: String, val style: Style)

/** Splits text into styled segments, translates marked payloads, rebuilds styles. */
object StyledText {
    private const val OPEN = '\u27E6'
    private const val CLOSE = '\u27E7'
    private const val FORMATTING = '\u00a7'
    private val MARKER = Regex("\\u27E6(\\d+)\\u27E7")

    /** Vanilla `<Name> ` prefix; never translated. */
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

    /** Plain when single style, marked segments otherwise. */
    fun payload(segments: List<StyledSegment>): String {
        if (segments.size <= 1) return join(segments)

        return buildString {
            segments.forEachIndexed { index, segment ->
                append(OPEN).append(index).append(CLOSE)
                append(segment.text)
            }
        }
    }

    /** False for text a translation cannot change; formatting codes are not text. */
    fun isTranslatable(payload: String): Boolean {
        val text = plain(payload).trim()
        if (text.length <= 1) return false
        if (text.none { it.isLetter() }) return false
        return text.any { it != text[0] }
    }

    fun toComponent(segments: List<StyledSegment>): Component {
        val result = Component.empty()
        for (segment in segments) {
            result.append(Component.literal(segment.text).withStyle(segment.style))
        }
        return result
    }

    fun stripMarkers(text: String): String = MARKER.replace(text, "")

    /** Markers and legacy formatting codes gone: what the player actually reads. */
    fun plain(payload: String): String = stripFormatting(stripMarkers(payload))

    /** Drops `§` formatting codes; their letters (a-f, k-o, r) are not text. */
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

    /** Rebuilds styles; null when the markers do not map back. */
    fun rebuild(text: String, segments: List<StyledSegment>): Component? {
        if (segments.isEmpty()) return Component.literal(text)
        if (segments.size == 1) return Component.literal(text).withStyle(segments[0].style)

        val matches = MARKER.findAll(text).toList()
        if (matches.size != segments.size) return null
        if (text.substring(0, matches.first().range.first).isNotBlank()) return null

        val used = BooleanArray(segments.size)
        val result = Component.empty()

        for ((position, match) in matches.withIndex()) {
            val index = match.groupValues[1].toIntOrNull() ?: return null
            if (index !in segments.indices || used[index]) return null
            used[index] = true

            val start = match.range.last + 1
            val end = if (position + 1 < matches.size) matches[position + 1].range.first else text.length
            result.append(Component.literal(text.substring(start, end)).withStyle(segments[index].style))
        }

        return result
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

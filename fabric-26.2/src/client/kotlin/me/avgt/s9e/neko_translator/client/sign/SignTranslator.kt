package me.avgt.s9e.neko_translator.client.sign

import java.util.IdentityHashMap
import me.avgt.s9e.neko_translator.client.chat.StyledSegment
import me.avgt.s9e.neko_translator.client.chat.StyledText
import me.avgt.s9e.neko_translator.client.filter.Filters
import me.avgt.s9e.neko_translator.client.lang.LanguageKeys
import me.avgt.s9e.neko_translator.client.player.PlayerNames
import me.avgt.s9e.neko_translator.client.translate.LineGroup
import me.avgt.s9e.neko_translator.client.translate.LineGroup.State
import me.avgt.s9e.neko_translator.client.translate.ScriptSkip
import me.avgt.s9e.neko_translator.client.translate.TypewriterGate
import me.avgt.s9e.neko_translator.client.util.Feed
import me.avgt.s9e.neko_translator.common.config.NekoConfig
import me.avgt.s9e.neko_translator.common.text.NekoText
import me.avgt.s9e.neko_translator.common.translate.TranslationCoordinator
import me.avgt.s9e.neko_translator.common.translate.TranslationResult
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import net.minecraft.util.FormattedCharSequence
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.block.entity.SignBlockEntity
import net.minecraft.world.level.block.entity.SignText
import net.minecraft.world.phys.BlockHitResult

class SignTranslator(
    private val config: NekoConfig,
    private val coordinator: TranslationCoordinator,
    private val language: () -> String,
) {
    private class Line(
        val component: Component,
        val segments: List<StyledSegment>,
        needsTranslation: Boolean,
        language: String,
    ) {
        val payload: String = StyledText.payload(segments)
        val requestable: Boolean = needsTranslation && StyledText.isTranslatable(payload) &&
            !ScriptSkip.shouldSkip(payload, language)
    }

    private class Parsed(
        val lines: List<Line>,
        val payloads: List<String>,
        val blocked: Boolean,
        val key: String,
        val language: String,
    ) {
        val hasWork: Boolean = lines.any { it.requestable }
    }

    private class Cached(
        val filtered: Boolean,
        val generation: Int,
        val scriptSkip: Boolean,
        val filters: Int,
        val players: Int,
        val parsed: Parsed,
    )

    private data class SignChannel(val pos: BlockPos, val front: Boolean)

    private val typewriter = TypewriterGate(config)

    private val renderChannel = ThreadLocal<SignChannel?>()

    private val entries = object : LinkedHashMap<String, SignGroup>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SignGroup>): Boolean =
            size > MAX_ENTRIES
    }

    private val parsed = IdentityHashMap<SignText, Cached>()

    private var aimed: SignText? = null
    private var dwell = 0

    fun beginRender(pos: BlockPos, front: Boolean) {
        renderChannel.set(SignChannel(pos, front))
    }

    fun endRender() {
        renderChannel.remove()
    }

    fun display(
        signText: SignText,
        filtered: Boolean,
        original: Array<FormattedCharSequence>,
        prepare: (Component) -> FormattedCharSequence,
    ): Array<FormattedCharSequence> {
        if (!config.enabled) return original

        val parsed = parse(signText, filtered)
        if (!parsed.hasWork) return original

        val channel = renderChannel.get()
        if (channel != null && !typewriter.allow(channel, parsed.payloads)) return original

        val entry = entries[parsed.key]
        val result = original.copyOf()

        for ((index, line) in parsed.lines.withIndex()) {
            val shown = translated(entry, line, index) ?: continue
            result[index] = prepare(shown)
        }

        // [T] on the last non-empty line; one requestable line always exists here
        val last = parsed.lines.indexOfLast { it.requestable || it.component.string.isNotBlank() }
        val style = entry?.markerStyle() ?: if (parsed.blocked) LineGroup.BLOCKED_STYLE else LineGroup.IDLE_STYLE
        result[last] = FormattedCharSequence.composite(
            result[last],
            FormattedCharSequence.forward(" " + LineGroup.MARKER, style),
        )
        return result
    }

    fun tick() {
        val minecraft = Minecraft.getInstance()
        val player = minecraft.player
        if (!config.enabled || player == null || minecraft.gui.screen() != null) {
            clearAim()
            return
        }

        val sign = aimedSign(minecraft) ?: run {
            clearAim()
            return
        }
        val text = textOf(sign, player)

        if (text !== aimed) {
            aimed = text
            dwell = 0
        }
        dwell++

        if (!config.autoTranslate || dwell < DWELL) return

        val parsed = parse(text, minecraft.isTextFilteringEnabled())
        if (!parsed.hasWork) return

        val channel = SignChannel(sign.blockPos, sign.isFacingFrontText(player))
        if (!typewriter.allow(channel, parsed.payloads)) return

        val entry = entryOf(parsed)
        if (entry.state == State.IDLE) entry.start(coordinator)
    }

    fun toggleAimed(): Boolean {
        if (!config.enabled) return false

        val minecraft = Minecraft.getInstance()
        val player = minecraft.player ?: return false
        if (minecraft.gui.screen() != null) return false

        val sign = aimedSign(minecraft) ?: return false
        val parsed = parse(textOf(sign, player), minecraft.isTextFilteringEnabled())
        if (!parsed.hasWork) return false

        val channel = SignChannel(sign.blockPos, sign.isFacingFrontText(player))
        typewriter.allow(channel, parsed.payloads, manual = true)
        entryOf(parsed).toggle(coordinator)
        return true
    }

    fun copyAimed(): Boolean {
        if (!config.enabled) return false

        val minecraft = Minecraft.getInstance()
        val player = minecraft.player ?: return false
        if (minecraft.gui.screen() != null) return false

        val sign = aimedSign(minecraft) ?: return false
        val content = textOf(sign, player)
            .getMessages(minecraft.isTextFilteringEnabled())
            .map { it.string }
            .filter { it.isNotBlank() }
            .joinToString(" ")

        if (content.isEmpty()) return false

        minecraft.keyboardHandler.setClipboard(content)
        Feed.info(NekoText.of("neko-translator.sign.copied"))
        return true
    }

    private fun textOf(sign: SignBlockEntity, player: Player): SignText =
        if (sign.isFacingFrontText(player)) sign.frontText else sign.backText

    private fun clearAim() {
        aimed = null
        dwell = 0
    }

    private fun aimedSign(minecraft: Minecraft): SignBlockEntity? {
        val pos = (minecraft.hitResult as? BlockHitResult)?.blockPos ?: return null
        return minecraft.level?.getBlockEntity(pos) as? SignBlockEntity
    }

    private fun entryOf(parsed: Parsed): SignGroup = entries.getOrPut(parsed.key) {
        SignGroup(parsed.payloads, parsed.language, parsed.blocked)
    }

    private fun parse(signText: SignText, filtered: Boolean): Parsed {
        val language = language()
        val generation = LanguageKeys.generation
        val players = PlayerNames.currentGeneration()

        parsed[signText]?.let {
            if (it.filtered == filtered && it.parsed.language == language && it.generation == generation &&
                it.scriptSkip == config.scriptSkip && it.filters == config.filtersRevision && it.players == players
            ) {
                return it.parsed
            }
        }

        val skipLocalized = language == LanguageKeys.clientLanguage()
        val lines = signText.getMessages(filtered).map { component ->
            Line(component, StyledText.flatten(component), !skipLocalized || LanguageKeys.hasForeignText(component), language)
        }
        val payloads = lines.map { it.payload }
        val blocked = Filters.blocked(payloads.joinToString(" "))
        val result = Parsed(lines, payloads, blocked, LineGroup.key(language, payloads), language)

        if (parsed.size >= MAX_PARSED) parsed.clear()
        parsed[signText] = Cached(filtered, generation, config.scriptSkip, config.filtersRevision, players, result)
        return result
    }

    /** null: show original */
    private fun translated(entry: SignGroup?, line: Line, index: Int): Component? {
        if (!line.requestable) return null
        val text = entry?.translation(index) ?: return null

        return StyledText.rebuild(text, line.segments) ?: Component.literal(StyledText.stripMarkers(text))
    }

    private class SignGroup(
        private val payloads: List<String>,
        private val language: String,
        private val blocked: Boolean,
    ) {
        private val translations = arrayOfNulls<String>(payloads.size)

        /** Non-blank lines only; models drop blank lines and shift the rest */
        private val active = payloads.indices.filter { StyledText.plain(payloads[it]).isNotBlank() }
        private val request = active.joinToString("\n") { payloads[it] }

        var state = State.IDLE
            private set

        private var showingOriginal = false

        fun translation(index: Int): String? {
            if (state != State.DONE || showingOriginal) return null
            return translations[index]
        }

        fun markerStyle(): Style = Style.EMPTY.withColor(when (state) {
            State.TRANSLATING -> ChatFormatting.YELLOW
            State.DONE -> when {
                !showingOriginal -> ChatFormatting.GREEN
                blocked -> ChatFormatting.BLUE
                else -> ChatFormatting.GRAY
            }
            State.FAILED -> ChatFormatting.RED
            State.REJECTED -> ChatFormatting.BLUE
            State.IDLE -> if (blocked) ChatFormatting.BLUE else ChatFormatting.GRAY
        })

        fun toggle(coordinator: TranslationCoordinator) {
            when (state) {
                State.IDLE -> start(coordinator, manual = true)
                State.TRANSLATING -> Unit
                State.DONE -> showingOriginal = !showingOriginal
                State.FAILED -> {
                    coordinator.forgetFailure(request, language)
                    start(coordinator, manual = true)
                }
                State.REJECTED -> start(coordinator, manual = true)
            }
        }

        fun start(coordinator: TranslationCoordinator, manual: Boolean = false) {
            // filtered: wait for manual request
            if (blocked && !manual) return

            translations.fill(null)
            showingOriginal = false
            state = State.TRANSLATING
            coordinator.requestForChat(request).whenComplete { result, _ ->
                Minecraft.getInstance().execute {
                    when (result) {
                        is TranslationResult.Ok -> {
                            val lines = result.text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
                            for ((position, index) in active.withIndex()) {
                                translations[index] = lines.getOrElse(position) { "" }
                            }
                            state = State.DONE
                        }
                        is TranslationResult.Rejected -> {
                            state = State.REJECTED
                            Feed.error(result.message)
                        }
                        is TranslationResult.Err -> {
                            state = State.FAILED
                            Feed.error(result.message)
                        }
                        null -> {
                            state = State.FAILED
                            Feed.error(NekoText.of("neko-translator.error.translate_failed"))
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val DWELL = 4
        const val MAX_ENTRIES = 256
        const val MAX_PARSED = 512
    }
}

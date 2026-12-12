package me.avgt.s9e.client.translate

import me.avgt.s9e.client.Neko
import me.avgt.s9e.client.lang.LanguageKeys
import me.avgt.s9e.client.util.Feed
import me.avgt.s9e.common.text.NekoText
import me.avgt.s9e.common.translate.TranslationCoordinator
import me.avgt.s9e.common.translate.TranslationResult
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style

/** State of a multi-line unit (tooltip, sign): one [T], per-line requests. */
class LineGroup(
    private val payloads: List<String>,
    private val requestable: BooleanArray,
    /** Filtered: no automatic request, blue [T] until the player asks. */
    private val blocked: Boolean = false,
) {
    enum class State { IDLE, TRANSLATING, DONE, FAILED }

    private val translations = arrayOfNulls<String>(payloads.size)

    var state: State = State.IDLE
        private set

    var showingOriginal: Boolean = false
        private set

    /** null: show the original. */
    fun translation(index: Int): String? {
        if (state != State.DONE || showingOriginal) return null
        if (!requestable[index]) return null
        return translations[index]?.takeIf { it.isNotBlank() }
    }

    fun toggle(coordinator: TranslationCoordinator) {
        when (state) {
            State.IDLE -> start(coordinator, manual = true)
            // click during translation does nothing
            State.TRANSLATING -> Unit
            State.DONE -> showingOriginal = !showingOriginal
            State.FAILED -> retry(coordinator)
        }
    }

    fun start(coordinator: TranslationCoordinator, manual: Boolean = false) {
        // filtered units wait for the player
        if (blocked && !manual) return

        val indexes = requestable.indices.filter { requestable[it] }
        translations.fill(null)
        showingOriginal = false

        if (indexes.isEmpty()) {
            state = State.DONE
            return
        }

        state = State.TRANSLATING
        var remaining = indexes.size
        var failure: NekoText? = null

        for (index in indexes) {
            coordinator.requestForChat(payloads[index]).whenComplete { result, _ ->
                Minecraft.getInstance().execute {
                    when (result) {
                        is TranslationResult.Ok -> translations[index] = result.text
                        is TranslationResult.Err -> if (failure == null) failure = result.message
                        null -> if (failure == null) failure = NekoText.of("neko-translator.error.translate_failed")
                    }

                    remaining--
                    if (remaining == 0) {
                        val message = failure
                        state = if (message == null) State.DONE else State.FAILED
                        if (message != null) Feed.error(message)
                    }
                }
            }
        }
    }

    fun marker(): Component = Component.literal(MARKER).withStyle(markerStyle())

    fun markerStyle(): Style = Style.EMPTY.withColor(color())

    private fun retry(coordinator: TranslationCoordinator) {
        for (index in requestable.indices) {
            if (requestable[index]) coordinator.forgetFailure(payloads[index])
        }
        start(coordinator, manual = true)
    }

    private fun color(): ChatFormatting = when (state) {
        State.TRANSLATING -> ChatFormatting.YELLOW
        State.DONE -> when {
            !showingOriginal -> ChatFormatting.GREEN
            blocked -> ChatFormatting.BLUE
            else -> ChatFormatting.GRAY
        }
        State.FAILED -> ChatFormatting.RED
        State.IDLE -> if (blocked) ChatFormatting.BLUE else ChatFormatting.GRAY
    }

    companion object {
        const val MARKER = "[T]"

        /** Grey: original. */
        val IDLE_STYLE: Style = Style.EMPTY.withColor(ChatFormatting.GRAY)

        /** Blue: filtered, waiting for the player. */
        val BLOCKED_STYLE: Style = Style.EMPTY.withColor(ChatFormatting.BLUE)

        fun idleMarker(blocked: Boolean = false): Component =
            Component.literal(MARKER).withStyle(if (blocked) BLOCKED_STYLE else IDLE_STYLE)

        /** Identity: generation + filters + language + lines. */
        fun key(language: String, payloads: List<String>): String = buildString {
            append(LanguageKeys.generation)
            append('\u0000')
            append(Neko.config.filtersRevision)
            append('\u0000')
            append(language)
            for (payload in payloads) {
                append('\u0000')
                append(payload)
            }
        }
    }
}

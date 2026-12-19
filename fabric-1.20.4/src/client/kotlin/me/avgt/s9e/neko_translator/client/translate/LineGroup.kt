package me.avgt.s9e.neko_translator.client.translate

import me.avgt.s9e.neko_translator.client.Neko
import me.avgt.s9e.neko_translator.client.lang.LanguageKeys
import me.avgt.s9e.neko_translator.client.util.Feed
import me.avgt.s9e.neko_translator.common.text.NekoText
import me.avgt.s9e.neko_translator.common.translate.TranslationCoordinator
import me.avgt.s9e.neko_translator.common.translate.TranslationResult
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style

/** Multi-line unit: one [T], per-line requests */
class LineGroup(
    private val payloads: List<String>,
    /** Filtered: manual request only */
    private val blocked: Boolean = false,
) {
    enum class State { IDLE, TRANSLATING, DONE, FAILED, REJECTED }

    private val translations = arrayOfNulls<String>(payloads.size)

    var state: State = State.IDLE
        private set

    var showingOriginal: Boolean = false
        private set

    /** null: show original */
    fun translation(index: Int): String? {
        if (state != State.DONE || showingOriginal) return null
        return translations[index]?.takeIf { it.isNotBlank() }
    }

    fun toggle(coordinator: TranslationCoordinator, requestable: BooleanArray? = null) {
        when (state) {
            State.IDLE -> start(coordinator, manual = true, requestable = requestable)
            State.TRANSLATING -> Unit
            State.DONE -> showingOriginal = !showingOriginal
            State.FAILED -> retry(coordinator, requestable)
            State.REJECTED -> start(coordinator, manual = true, requestable = requestable)
        }
    }

    fun start(coordinator: TranslationCoordinator, manual: Boolean = false, requestable: BooleanArray? = null) {
        if (blocked && !manual) return

        val indexes = payloads.indices.filter { requestable == null || requestable[it] }
        translations.fill(null)
        showingOriginal = false

        if (indexes.isEmpty()) {
            state = State.DONE
            return
        }

        state = State.TRANSLATING
        var remaining = indexes.size
        var failure: NekoText? = null
        var rejection: NekoText? = null

        for (index in indexes) {
            coordinator.requestForChat(payloads[index]).whenComplete { result, _ ->
                Minecraft.getInstance().execute {
                    when (result) {
                        is TranslationResult.Ok -> translations[index] = result.text
                        is TranslationResult.Rejected -> if (rejection == null) rejection = result.message
                        is TranslationResult.Err -> if (failure == null) failure = result.message
                        null -> if (failure == null) failure = NekoText.of("neko-translator.error.translate_failed")
                    }

                    remaining--
                    if (remaining == 0) {
                        val message = rejection ?: failure
                        state = when {
                            rejection != null -> State.REJECTED
                            message != null -> State.FAILED
                            else -> State.DONE
                        }
                        if (message != null) Feed.error(message)
                    }
                }
            }
        }
    }

    fun marker(): Component = Component.literal(MARKER).withStyle(markerStyle())

    fun markerStyle(): Style = Style.EMPTY.withColor(color())

    private fun retry(coordinator: TranslationCoordinator, requestable: BooleanArray?) {
        for (index in payloads.indices) {
            if (requestable == null || requestable[index]) coordinator.forgetFailure(payloads[index])
        }
        start(coordinator, manual = true, requestable = requestable)
    }

    private fun color(): ChatFormatting = when (state) {
        State.TRANSLATING -> ChatFormatting.YELLOW
        State.DONE -> when {
            !showingOriginal -> ChatFormatting.GREEN
            blocked -> ChatFormatting.BLUE
            else -> ChatFormatting.GRAY
        }
        State.FAILED -> ChatFormatting.RED
        State.REJECTED -> ChatFormatting.BLUE
        State.IDLE -> if (blocked) ChatFormatting.BLUE else ChatFormatting.GRAY
    }

    companion object {
        const val MARKER = "[T]"

        val IDLE_STYLE: Style = Style.EMPTY.withColor(ChatFormatting.GRAY)

        val BLOCKED_STYLE: Style = Style.EMPTY.withColor(ChatFormatting.BLUE)

        fun idleMarker(blocked: Boolean = false): Component =
            Component.literal(MARKER).withStyle(if (blocked) BLOCKED_STYLE else IDLE_STYLE)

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

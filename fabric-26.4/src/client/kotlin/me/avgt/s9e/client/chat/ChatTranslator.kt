package me.avgt.s9e.client.chat

import java.util.Optional
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import me.avgt.s9e.client.filter.Filters
import me.avgt.s9e.client.mixin.ChatComponentAccess
import me.avgt.s9e.client.translate.ScriptSkip
import me.avgt.s9e.client.util.Feed
import me.avgt.s9e.common.config.NekoConfig
import me.avgt.s9e.common.log.NekoLog
import me.avgt.s9e.common.text.NekoText
import me.avgt.s9e.common.translate.TranslationCoordinator
import me.avgt.s9e.common.translate.TranslationResult
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.ChatComponent
import net.minecraft.client.multiplayer.chat.GuiMessage
import net.minecraft.client.multiplayer.chat.GuiMessageSource
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.network.chat.Style
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.Identifier

/** Tracks chat lines, appends [T], swaps original and translation. */
class ChatTranslator(
    private val config: NekoConfig,
    private val coordinator: TranslationCoordinator,
    private val language: () -> String,
) {
    enum class State { IDLE, TRANSLATING, DONE, FAILED }

    private class Entry(
        val id: Long,
        val original: Component,
        val prefix: List<StyledSegment>,
        val body: List<StyledSegment>,
        val rawText: String,
        val translateText: String,
        val filtered: Boolean,
        var source: GuiMessageSource,
        var state: State = State.IDLE,
        var translation: String? = null,
        var showingOriginal: Boolean = false,
        var gui: GuiMessage? = null,
    )

    private val entries = ConcurrentHashMap<Long, Entry>()
    private val nextId = AtomicLong(1)
    private var pendingEntry: Entry? = null
    private var pendingContent: Component? = null

    fun decorate(contents: Component): Component {
        pruneIfNeeded()
        val parts = StyledText.split(contents)
        val bodyText = StyledText.join(parts.body)

        if (!StyledText.isTranslatable(bodyText) || parts.raw.trim().startsWith(PREFIX) ||
            ScriptSkip.shouldSkip(bodyText, language())
        ) {
            pendingEntry = null
            pendingContent = null
            return contents
        }

        val entry = Entry(
            id = nextId.incrementAndGet(),
            original = contents,
            prefix = parts.prefix,
            body = parts.body,
            rawText = parts.raw,
            translateText = StyledText.payload(parts.body),
            filtered = Filters.blocked(bodyText),
            source = GuiMessageSource.SYSTEM_SERVER,
        )

        entries[entry.id] = entry
        pendingEntry = entry

        val decorated = buildContent(entry)
        pendingContent = decorated
        return decorated
    }

    fun afterAdd(chat: ChatComponent, source: GuiMessageSource) {
        val entry = pendingEntry
        val content = pendingContent
        pendingEntry = null
        pendingContent = null

        if (entry == null || content == null) return
        if (entry.rawText.trim().startsWith(PREFIX)) {
            entries.remove(entry.id)
            return
        }

        entry.source = source
        val access = chat as? ChatComponentAccess
        val messages = access?.nekoAllMessages()
        val gui = messages?.firstOrNull { it.content() === content }

        if (gui == null) {
            entries.remove(entry.id)
            return
        }

        entry.gui = gui

        if (config.enabled && config.autoTranslate && !entry.filtered && source != GuiMessageSource.SYSTEM_CLIENT) {
            start(entry)
        }
    }

    fun onClick(id: Long) {
        NekoLog.info("Translate marker clicked (entry=$id)")
        val entry = entries[id]
        if (entry == null) {
            Feed.error(NekoText.of("neko-translator.chat.gone"))
            return
        }

        when (entry.state) {
            State.DONE -> {
                entry.showingOriginal = !entry.showingOriginal
                refresh(entry)
            }

            State.FAILED -> {
                coordinator.forgetFailure(entry.translateText)
                start(entry)
            }

            State.IDLE -> start(entry)
            // click during translation does nothing
            State.TRANSLATING -> Unit
        }
    }

    fun rebuildAll() {
        for (entry in entries.values.toList()) {
            refresh(entry)
        }
    }

    private fun start(entry: Entry) {
        if (entry.state == State.TRANSLATING) return
        entry.state = State.TRANSLATING
        entry.showingOriginal = false
        refresh(entry)

        coordinator.requestForChat(entry.translateText).whenComplete { result, _ ->
            Minecraft.getInstance().execute {
                when (result) {
                    is TranslationResult.Ok -> {
                        entry.translation = result.text
                        entry.state = State.DONE
                        entry.showingOriginal = false
                    }

                    is TranslationResult.Err -> {
                        entry.state = State.FAILED
                        Feed.error(result.message)
                    }

                    null -> {
                        entry.state = State.FAILED
                        Feed.error(NekoText.of("neko-translator.error.translate_failed"))
                    }
                }
                refresh(entry)
            }
        }
    }

    private fun refresh(entry: Entry) {
        val minecraft = Minecraft.getInstance()
        if (!minecraft.isSameThread) {
            minecraft.execute { refresh(entry) }
            return
        }

        val gui = entry.gui ?: return
        val chat = minecraft.gui.hud.chat
        val access = chat as? ChatComponentAccess ?: return
        val messages = access.nekoAllMessages()
        val index = messages.indexOfFirst { it === gui }

        if (index < 0) {
            entries.remove(entry.id)
            entry.gui = null
            return
        }

        val previous = messages[index]
        val replacement = GuiMessage(previous.addedTime(), buildContent(entry), previous.signature(), previous.source(), previous.tag())
        messages[index] = replacement
        entry.gui = replacement

        // re-splitting counts rebuilt lines as new arrivals while scrolled up; keep the scroll position around it
        val scroll = access.nekoChatScrollbarPos()
        val unseen = access.nekoNewMessageSinceScroll()
        access.nekoRefresh()
        access.nekoSetChatScrollbarPos(scroll)
        access.nekoSetNewMessageSinceScroll(unseen)
        // clamp like a normal scroll
        chat.scrollChat(0)
    }

    private fun buildContent(entry: Entry): Component {
        val body = if (entry.state == State.DONE && !entry.showingOriginal && entry.translation != null) {
            translatedBody(entry)
        } else {
            entry.original
        }

        val result = body.copy()
        if (config.enabled) {
            result.append(Component.literal(" "))
            result.append(marker(entry))
        }
        return result
    }

    private fun translatedBody(entry: Entry): Component {
        val translation = entry.translation ?: return entry.original
        val body = StyledText.rebuild(translation, entry.body)
            ?: Component.literal(StyledText.stripMarkers(translation))

        if (entry.prefix.isEmpty()) return body

        return Component.empty()
            .append(StyledText.toComponent(entry.prefix))
            .append(body)
    }

    private fun marker(entry: Entry): Component {
        // colour = what is on screen: grey original, blue filtered, green translation
        val color = when (entry.state) {
            State.IDLE -> if (entry.filtered) ChatFormatting.BLUE else ChatFormatting.GRAY
            State.TRANSLATING -> ChatFormatting.YELLOW
            State.DONE -> when {
                !entry.showingOriginal -> ChatFormatting.GREEN
                entry.filtered -> ChatFormatting.BLUE
                else -> ChatFormatting.GRAY
            }
            State.FAILED -> ChatFormatting.RED
        }

        val hover = when (entry.state) {
            State.IDLE -> Component.translatable("neko-translator.chat.hover.idle")
            State.TRANSLATING -> Component.translatable("neko-translator.chat.hover.translating")
            State.DONE -> if (entry.showingOriginal) {
                Component.translatable("neko-translator.chat.hover.show_translation")
            } else {
                Component.translatable("neko-translator.chat.hover.show_original")
            }
            State.FAILED -> Component.translatable("neko-translator.chat.hover.retry")
        }

        val style = Style.EMPTY
            .withColor(color)
            .withClickEvent(ClickEvent.Custom(TRANSLATE_CLICK_ID, Optional.of<Tag>(StringTag.valueOf(entry.id.toString()))))
            .withHoverEvent(HoverEvent.ShowText(hover))

        return Component.literal("[T]").withStyle(style)
    }

    private fun pruneIfNeeded() {
        if (entries.size < MAX_ENTRIES) return
        val sorted = entries.values.sortedBy { it.id }
        for (index in 0 until sorted.size - MAX_ENTRIES + 32) {
            entries.remove(sorted[index].id)
        }
    }

    companion object {
        const val PREFIX = "[Neko Translator]"
        private const val MAX_ENTRIES = 400

        @JvmField
        val TRANSLATE_CLICK_ID: Identifier = Identifier.fromNamespaceAndPath("neko-translator", "translate_marker")
    }
}

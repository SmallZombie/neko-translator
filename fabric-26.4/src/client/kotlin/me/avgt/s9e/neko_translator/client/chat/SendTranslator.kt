package me.avgt.s9e.neko_translator.client.chat

import java.util.Optional
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import me.avgt.s9e.neko_translator.client.mixin.ChatComponentAccess
import me.avgt.s9e.neko_translator.client.util.Feed
import me.avgt.s9e.neko_translator.common.text.NekoText
import me.avgt.s9e.neko_translator.common.translate.TranslationCoordinator
import me.avgt.s9e.neko_translator.common.translate.TranslationResult
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.ChatScreen
import net.minecraft.client.multiplayer.chat.GuiMessage
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.network.chat.Style
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.Identifier
import net.minecraft.util.StringUtil
import org.apache.commons.lang3.StringUtils

class SendTranslator(
    private val coordinator: TranslationCoordinator,
) {
    private enum class State { TRANSLATING, DONE, FAILED }

    private class Entry(
        val id: Long,
        val source: String,
        var gui: GuiMessage? = null,
        var state: State = State.TRANSLATING,
        var translation: String? = null,
    )

    private val entries = ConcurrentHashMap<Long, Entry>()
    private val nextId = AtomicLong(1)

    fun submit(source: String) {
        val minecraft = Minecraft.getInstance()
        if (!minecraft.isSameThread) {
            minecraft.execute { submit(source) }
            return
        }

        pruneIfNeeded()
        val entry = Entry(
            id = nextId.incrementAndGet(),
            source = source,
        )
        entries[entry.id] = entry

        val chat = minecraft.gui.hud.chat
        val content = buildContent(entry)
        chat.addClientSystemMessage(content)
        val gui = (chat as? ChatComponentAccess)?.nekoAllMessages()?.firstOrNull { it.content() === content }
        if (gui == null) {
            entries.remove(entry.id)
            return
        }

        entry.gui = gui
        request(entry)
    }

    fun onMarkerClick(id: Long) {
        val entry = entry(id) ?: return
        when (entry.state) {
            State.DONE -> send(entry)
            State.FAILED -> {
                coordinator.forgetFailureForSend(entry.source)
                entry.state = State.TRANSLATING
                entry.translation = null
                refresh(entry)
                request(entry)
            }
            State.TRANSLATING -> Unit
        }
    }

    fun onFillClick(id: Long, screen: ChatScreen) {
        val entry = entry(id) ?: return
        if (entry.state != State.DONE) return
        val translation = entry.translation ?: return
        if (!sendable(translation)) return
        screen.insertText(translation, true)
    }

    private fun entry(id: Long): Entry? {
        val entry = entries[id]
        if (entry == null) Feed.error(NekoText.of("neko-translator.chat.gone"))
        return entry
    }

    private fun request(entry: Entry) {
        coordinator.requestForSend(entry.source).whenComplete { result, _ ->
            Minecraft.getInstance().execute {
                if (entries[entry.id] !== entry) return@execute
                when (result) {
                    is TranslationResult.Ok -> {
                        val translation = normalizeChat(result.text)
                        if (translation.isEmpty()) {
                            entry.state = State.FAILED
                            Feed.error(NekoText.of("neko-translator.error.empty_result"))
                        } else {
                            entry.translation = translation
                            entry.state = State.DONE
                        }
                    }
                    is TranslationResult.Err -> {
                        entry.state = State.FAILED
                        Feed.error(result.message)
                    }
                    is TranslationResult.Rejected -> {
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

    private fun send(entry: Entry) {
        val translation = entry.translation ?: return
        if (!sendable(translation)) return
        val minecraft = Minecraft.getInstance()
        val player = minecraft.player ?: return
        player.connection.sendChat(translation)
        minecraft.gui.hud.chat.addRecentChat(translation)
    }

    private fun sendable(translation: String): Boolean {
        if (translation.length <= MAX_MESSAGE_LENGTH) return true
        Feed.error(NekoText.of("neko-translator.error.too_long", MAX_MESSAGE_LENGTH))
        return false
    }

    private fun normalizeChat(text: String): String =
        StringUtil.filterText(StringUtils.normalizeSpace(text.trim()), false)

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
        val replacement = GuiMessage(
            previous.addedTime(),
            buildContent(entry),
            previous.signature(),
            previous.source(),
            previous.tag(),
        )
        messages[index] = replacement
        entry.gui = replacement

        // refresh counts new arrivals; preserve scroll
        val scroll = access.nekoChatScrollbarPos()
        val unseen = access.nekoNewMessageSinceScroll()
        access.nekoRefresh()
        access.nekoSetChatScrollbarPos(scroll)
        access.nekoSetNewMessageSinceScroll(unseen)
        chat.scrollChat(0)
    }

    private fun buildContent(entry: Entry): Component {
        val translation = entry.translation
        val result = Component.empty()
            .append(Component.literal(ChatTranslator.PREFIX + " ").withStyle(ChatFormatting.AQUA))

        if (entry.state == State.DONE && translation != null) {
            result.append(Component.literal(translation).withStyle(fillStyle(entry)))
        } else {
            result.append(Component.literal(entry.source))
        }

        result.append(Component.literal(" "))
        result.append(marker(entry))
        return result
    }

    private fun fillStyle(entry: Entry): Style =
        Style.EMPTY.withClickEvent(ClickEvent.Custom(SEND_FILL_ID, Optional.of<Tag>(StringTag.valueOf(entry.id.toString()))))

    private fun marker(entry: Entry): Component {
        val text: String
        val color: ChatFormatting
        val hover: Component
        val clickable: Boolean

        when (entry.state) {
            State.DONE -> {
                text = "[√]"
                color = ChatFormatting.GREEN
                hover = Component.translatable("neko-translator.chat.hover.confirm_send")
                clickable = true
            }
            State.FAILED -> {
                text = "[T]"
                color = ChatFormatting.RED
                hover = Component.translatable("neko-translator.chat.hover.retry")
                clickable = true
            }
            State.TRANSLATING -> {
                text = "[T]"
                color = ChatFormatting.YELLOW
                hover = Component.translatable("neko-translator.chat.hover.translating")
                clickable = false
            }
        }

        var style = Style.EMPTY.withColor(color).withHoverEvent(HoverEvent.ShowText(hover))
        if (clickable) {
            style = style.withClickEvent(ClickEvent.Custom(SEND_MARKER_ID, Optional.of<Tag>(StringTag.valueOf(entry.id.toString()))))
        }
        return Component.literal(text).withStyle(style)
    }

    private fun pruneIfNeeded() {
        if (entries.size < MAX_ENTRIES) return
        val sorted = entries.values.sortedBy { it.id }
        for (index in 0 until sorted.size - MAX_ENTRIES + 32) {
            entries.remove(sorted[index].id)
        }
    }

    companion object {
        @JvmField
        val SEND_MARKER_ID: Identifier = Identifier.fromNamespaceAndPath("neko-translator", "send_marker")

        @JvmField
        val SEND_FILL_ID: Identifier = Identifier.fromNamespaceAndPath("neko-translator", "send_fill")

        private const val MAX_ENTRIES = 400
        private const val MAX_MESSAGE_LENGTH = 256
    }
}

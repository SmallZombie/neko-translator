package me.avgt.s9e.neko_translator.client.book

import java.util.WeakHashMap
import me.avgt.s9e.neko_translator.client.chat.StyledSegment
import me.avgt.s9e.neko_translator.client.chat.StyledText
import me.avgt.s9e.neko_translator.client.filter.Filters
import me.avgt.s9e.neko_translator.client.translate.ScriptSkip
import me.avgt.s9e.neko_translator.client.util.Feed
import me.avgt.s9e.neko_translator.common.config.NekoConfig
import me.avgt.s9e.neko_translator.common.log.NekoLog
import me.avgt.s9e.neko_translator.common.text.NekoText
import me.avgt.s9e.neko_translator.common.translate.TranslationCoordinator
import me.avgt.s9e.neko_translator.common.translate.TranslationResult
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.BookViewScreen
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.FormattedText

class BookTranslator(
    private val config: NekoConfig,
    private val coordinator: TranslationCoordinator,
    private val language: () -> String,
) {
    enum class State { IDLE, TRANSLATING, DONE, FAILED, REJECTED }

    private class Session {
        var page: Int = -1
        var plain: String = ""
        var segments: List<StyledSegment> = emptyList()
        var payload: String = ""
        var state: State = State.IDLE
        var translation: String? = null
        var showingOriginal: Boolean = false
        var filtered: Boolean = false

        /** Bumped on visible change; screen re-splits the page */
        var version: Int = 0

        /** Bumped on page change; drops stale answers */
        var generation: Int = 0
    }

    private val sessions: MutableMap<BookViewScreen, Session> = WeakHashMap()

    private fun session(screen: BookViewScreen): Session = sessions.getOrPut(screen) { Session() }

    fun version(screen: BookViewScreen): Int = session(screen).version

    fun visible(screen: BookViewScreen): Boolean = config.enabled && !skipped(screen)

    private fun skipped(screen: BookViewScreen): Boolean =
        ScriptSkip.shouldSkip(session(screen).payload, language())

    /** New page: reset state, auto-translate */
    fun onFrame(screen: BookViewScreen, page: Int, original: FormattedText) {
        // only components carry formatting; real pages are components
        val component = original as? Component ?: return

        val session = session(screen)
        val plain = component.string
        if (session.page == page && session.plain == plain) return

        session.page = page
        session.plain = plain
        session.segments = StyledText.flatten(component)
        session.payload = StyledText.payload(session.segments)
        session.filtered = Filters.blocked(session.payload)
        session.state = State.IDLE
        session.translation = null
        session.showingOriginal = false
        session.version++
        session.generation++

        if (config.enabled && config.autoTranslate && !session.filtered) start(screen, session)
    }

    fun display(screen: BookViewScreen, original: FormattedText): FormattedText {
        val session = session(screen)
        if (session.state != State.DONE || session.showingOriginal) return original
        val translation = session.translation ?: return original

        return StyledText.rebuild(translation, session.segments)
            ?: Component.literal(StyledText.stripMarkers(translation))
    }

    fun click(screen: BookViewScreen) {
        val session = session(screen)
        when (session.state) {
            State.IDLE, State.REJECTED -> start(screen, session)
            State.DONE -> {
                session.showingOriginal = !session.showingOriginal
                session.version++
            }
            State.FAILED -> {
                coordinator.forgetFailure(session.payload)
                start(screen, session)
            }
            State.TRANSLATING -> Unit
        }
    }

    fun markerColor(screen: BookViewScreen): Int {
        val session = session(screen)
        return when (session.state) {
            State.IDLE -> if (session.filtered) BLUE else GRAY
            State.TRANSLATING -> YELLOW
            State.DONE -> when {
                !session.showingOriginal -> GREEN
                session.filtered -> BLUE
                else -> GRAY
            }
            State.FAILED -> RED
            State.REJECTED -> BLUE
        }
    }

    private fun start(screen: BookViewScreen, session: Session) {
        if (ScriptSkip.shouldSkip(session.payload, language())) return
        if (session.state == State.TRANSLATING) return
        if (!StyledText.isTranslatable(session.payload)) return

        session.state = State.TRANSLATING
        session.showingOriginal = false
        session.version++
        session.generation++
        val generation = session.generation

        coordinator.requestForChat(session.payload).whenComplete { result, error ->
            Minecraft.getInstance().execute {
                // page may have turned or book closed during the request
                if (session.generation != generation) return@execute
                if (Minecraft.getInstance().screen !== screen) return@execute

                when (result) {
                    is TranslationResult.Ok -> {
                        session.translation = result.text
                        session.state = State.DONE
                    }

                    is TranslationResult.Rejected -> {
                        session.state = State.REJECTED
                        Feed.error(result.message)
                    }

                    is TranslationResult.Err -> {
                        session.state = State.FAILED
                        Feed.error(result.message)
                    }

                    null -> {
                        session.state = State.FAILED
                        NekoLog.warn("Book translation failed: ${error?.javaClass?.simpleName}")
                        Feed.error(NekoText.of("neko-translator.error.translate_failed"))
                    }
                }
                session.version++
            }
        }
    }

    private companion object {
        const val BLUE = 0xFF0000AA.toInt()
        const val GRAY = 0xFFAAAAAA.toInt()
        const val YELLOW = 0xFFFFFF55.toInt()
        const val GREEN = 0xFF55FF55.toInt()
        const val RED = 0xFFFF5555.toInt()
    }
}

package me.avgt.s9e.client.dialog

import java.util.WeakHashMap
import java.util.function.Function
import me.avgt.s9e.client.chat.StyledSegment
import me.avgt.s9e.client.chat.StyledText
import me.avgt.s9e.client.lang.LanguageKeys
import me.avgt.s9e.client.mixin.AbstractCycleButtonAccess
import me.avgt.s9e.client.mixin.AbstractWidgetAccess
import me.avgt.s9e.client.mixin.CheckboxAccess
import me.avgt.s9e.client.mixin.CycleButtonAccess
import me.avgt.s9e.client.mixin.ScreenAccess
import me.avgt.s9e.client.mixin.TooltipAccess
import me.avgt.s9e.client.translate.LineGroup
import me.avgt.s9e.client.translate.ScriptSkip
import me.avgt.s9e.common.config.NekoConfig
import me.avgt.s9e.common.translate.TranslationCoordinator
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.AbstractSliderButton
import net.minecraft.client.gui.components.AbstractStringWidget
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.Checkbox
import net.minecraft.client.gui.components.CycleButton
import net.minecraft.client.gui.components.ImageButton
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.components.events.ContainerEventHandler
import net.minecraft.client.gui.screens.dialog.DialogScreen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents

/** Dialog translation: every text shares one T button and one state. */
class DialogTranslator(
    private val config: NekoConfig,
    private val coordinator: TranslationCoordinator,
    private val language: () -> String,
) {
    private class Part(
        val original: Component,
        val segments: List<StyledSegment>,
        val payload: String,
        val requestable: Boolean,
    ) {
        var index: Int = -1

        fun shown(group: LineGroup): Component {
            val translated = group.translation(index) ?: return original
            // markers lost: plain text
            return StyledText.rebuild(translated, segments)
                ?: Component.literal(StyledText.stripMarkers(translated))
        }
    }

    /** Widget entry: compose/install the message; [current] detects a widget that rebuilt its own text. */
    private class Entry(
        val widget: AbstractWidget,
        val parts: List<Part>,
        val compose: (List<Component>) -> Component,
        val current: () -> Component? = { widget.message },
        val install: (Component) -> Unit,
    ) {
        var applied: Component? = null

        fun apply(group: LineGroup) {
            val message = compose(parts.map { it.shown(group) })
            install(message)
            applied = message
        }

        fun changed(): Boolean = current() !== applied
    }

    private class Session(val group: LineGroup, val entries: List<Entry>, val button: Button) {
        var state: LineGroup.State = group.state
        var showingOriginal: Boolean = group.showingOriginal
        var showingTranslation: Boolean = false
    }

    private val sessions: MutableMap<DialogScreen<*>, Session> = WeakHashMap()

    fun visible(): Boolean = config.enabled

    fun button(screen: DialogScreen<*>): Button =
        Button.builder(Component.literal("T").withStyle(LineGroup.IDLE_STYLE)) { click(screen) }
            .size(BUTTON_SIZE, BUTTON_SIZE)
            .build()

    /** After init: collect texts, auto-translate, hide the button when nothing to do. */
    fun onInit(screen: DialogScreen<*>, button: Button) {
        val entries = collect(screen, button)
        val parts = entries.flatMap { it.parts }
        if (!parts.any { it.requestable }) {
            // nothing to translate: a dead button would only confuse
            button.setVisible(false)
            button.active = false
            return
        }

        val group = LineGroup(parts.map { it.payload }, BooleanArray(parts.size) { parts[it].requestable })
        sessions[screen] = Session(group, entries, button)

        if (config.autoTranslate) group.start(coordinator)
    }

    fun onFrame(screen: DialogScreen<*>) {
        val session = sessions[screen] ?: return
        val group = session.group

        if (group.state != session.state || group.showingOriginal != session.showingOriginal) {
            session.state = group.state
            session.showingOriginal = group.showingOriginal
            session.button.message = Component.literal("T").withStyle(group.markerStyle())
        }

        val showingTranslation = group.state == LineGroup.State.DONE && !group.showingOriginal
        val switched = showingTranslation != session.showingTranslation
        session.showingTranslation = showingTranslation

        var changed = switched
        if (switched) {
            for (entry in session.entries) entry.apply(group)
        } else {
            // cycle button and slider rebuild their own text while used
            for (entry in session.entries) {
                if (entry.changed()) {
                    entry.apply(group)
                    changed = true
                }
            }
        }

        if (changed) (screen as ScreenAccess).nekoRepositionElements()
    }

    fun click(screen: DialogScreen<*>) {
        if (!config.enabled) return
        sessions[screen]?.group?.toggle(coordinator)
    }

    /** All texts in widget order; content sits in a scroll container, so walk it recursively. */
    private fun collect(screen: DialogScreen<*>, button: Button): List<Entry> {
        val skipLocalized = language() == LanguageKeys.clientLanguage()
        val entries = ArrayList<Entry>()

        for (widget in widgets(screen)) {
            if (widget === button) continue
            // warning button is an ImageButton; its message is narration only
            if (widget is ImageButton) continue

            val entry = when (widget) {
                is Checkbox -> checkboxEntry(widget, skipLocalized)
                is CycleButton<*> -> cycleEntry(widget, skipLocalized)
                is AbstractSliderButton -> sliderEntry(widget, skipLocalized)
                is Button, is AbstractStringWidget -> simpleEntry(widget, skipLocalized)
                else -> null
            }
            if (entry != null) entries.add(entry)

            // a button tooltip belongs to the same unit as its label
            if (widget is Button) {
                val tooltip = tooltipEntry(widget, skipLocalized)
                if (tooltip != null) entries.add(tooltip)
            }
        }

        var index = 0
        for (entry in entries) {
            for (part in entry.parts) part.index = index++
        }
        return entries
    }

    private fun widgets(screen: DialogScreen<*>): List<AbstractWidget> {
        val result = ArrayList<AbstractWidget>()

        fun walk(children: List<*>) {
            for (child in children) {
                if (child is AbstractWidget) result.add(child)
                if (child is ContainerEventHandler) walk(child.children())
            }
        }

        walk(screen.children())
        return result
    }

    private fun simpleEntry(widget: AbstractWidget, skipLocalized: Boolean): Entry? {
        val message = widget.message
        if (message.string.isBlank()) return null

        return Entry(widget, listOf(part(message, skipLocalized)), { it[0] }) { message ->
            widget.message = message
        }
    }

    private fun tooltipEntry(button: Button, skipLocalized: Boolean): Entry? {
        val message = tooltipMessage(button) ?: return null
        if (message.string.isBlank()) return null

        return Entry(
            widget = button,
            parts = listOf(part(message, skipLocalized)),
            compose = { it[0] },
            install = { shown -> button.setTooltip(Tooltip.create(shown)) },
            current = { tooltipMessage(button) },
        )
    }

    private fun tooltipMessage(widget: AbstractWidget): Component? {
        val tooltip = (widget as AbstractWidgetAccess).nekoTooltipHolder().get() ?: return null
        return (tooltip as TooltipAccess).nekoTitle()
    }

    private fun checkboxEntry(checkbox: Checkbox, skipLocalized: Boolean): Entry? {
        val message = checkbox.message
        if (message.string.isBlank()) return null

        val textWidget = (checkbox as CheckboxAccess).nekoTextWidget()
        return Entry(checkbox, listOf(part(message, skipLocalized)), { it[0] }) { shown ->
            val font = Minecraft.getInstance().font
            checkbox.message = shown
            textWidget.message = shown
            // checkbox was sized for the original label
            checkbox.adjustWidth(MAX_INPUT_WIDTH, font)
            checkbox.setHeight(maxOf(Checkbox.getBoxSize(font), textWidget.height))
        }
    }

    /** Cycle button: name + selected option display; all options pre-collected. */
    private fun cycleEntry(button: CycleButton<*>, skipLocalized: Boolean): Entry? {
        val access = button as AbstractCycleButtonAccess
        val displayState = (button as CycleButtonAccess).nekoDisplayState()
        if (displayState == CycleButton.DisplayState.HIDE) return null

        @Suppress("UNCHECKED_CAST")
        val stringifier = access.nekoValueStringifier() as Function<Any, Component>
        val values = access.nekoValues().selectedList.toList()
        if (values.isEmpty()) return null

        val name = if (displayState == CycleButton.DisplayState.NAME_AND_VALUE) {
            part(access.nekoName(), skipLocalized)
        } else {
            null
        }
        val displays = values.map { part(stringifier.apply(it), skipLocalized) }

        return Entry(
            widget = button,
            parts = listOfNotNull(name) + displays,
            compose = { shown ->
                val position = values.indexOf(button.value).coerceIn(0, displays.size - 1)
                val display = shown[if (name == null) position else position + 1]
                if (name == null) display else CommonComponents.optionNameValue(shown[0], display)
            },
            install = { message -> button.message = message },
        )
    }

    /** Slider: only the label is translated; the number comes from the message. */
    private fun sliderEntry(slider: AbstractSliderButton, skipLocalized: Boolean): Entry? {
        val label = (slider.message.contents as? TranslatableContents)?.args?.getOrNull(0) as? Component
            ?: return null

        return Entry(
            widget = slider,
            parts = listOf(part(label, skipLocalized)),
            compose = { shown -> replaceArgument(slider.message, 0, shown[0]) },
            install = { message -> slider.message = message },
        )
    }

    private fun part(component: Component, skipLocalized: Boolean): Part {
        val segments = StyledText.flatten(component)
        val payload = StyledText.payload(segments)
        val requestable =
            (!skipLocalized || LanguageKeys.hasForeignText(component)) &&
                StyledText.isTranslatable(payload) &&
                !ScriptSkip.shouldSkip(payload, language())
        return Part(component, segments, payload, requestable)
    }

    private fun replaceArgument(source: Component, position: Int, replacement: Component): Component {
        val contents = source.contents as? TranslatableContents ?: return replacement
        val args = contents.args
        if (position !in args.indices) return replacement

        val copy = args.copyOf()
        copy[position] = replacement
        return Component.translatable(contents.key, *copy)
    }

    private companion object {
        const val BUTTON_SIZE = 20

        /** Inputs are at most 1024 px wide. */
        const val MAX_INPUT_WIDTH = 1024
    }
}

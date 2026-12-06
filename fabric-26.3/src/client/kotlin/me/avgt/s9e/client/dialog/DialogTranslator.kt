package me.avgt.s9e.client.dialog

import java.util.WeakHashMap
import java.util.function.Function
import me.avgt.s9e.client.chat.StyledSegment
import me.avgt.s9e.client.chat.StyledText
import me.avgt.s9e.client.lang.LanguageKeys
import me.avgt.s9e.client.mixin.AbstractWidgetAccess
import me.avgt.s9e.client.mixin.CheckboxAccess
import me.avgt.s9e.client.mixin.CycleButtonAccess
import me.avgt.s9e.client.mixin.ScreenAccess
import me.avgt.s9e.client.mixin.TooltipAccess
import me.avgt.s9e.client.translate.LineGroup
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

/**
 * Translation of the dialog screens that 1.21.6 introduced.
 *
 * <p>One open dialog is one unit: its title, every body text, every option button, the tooltip
 * of an option button, the labels of the input controls and the value of a single-option button
 * share one `T` button and one state. The button sits next to the warning button and behaves like
 * the one on the book screen (grey = original, yellow = working, green = translation shown, red =
 * failed); a click translates, switches back or retries. While [NekoConfig.autoTranslate] is on
 * the request starts as soon as the dialog opens.
 *
 * <p>Vanilla builds the widgets from the original components, so the translation is put on the
 * widgets themselves once it is there. A translated title has a different width and a translated
 * body a different height, so the dialog lays itself out again after the texts were replaced.
 *
 * <p>The part of a widget that changes while the player interacts with it stays dynamic: the
 * text of a cycle button is rebuilt from its translated name and the translated display of the
 * selected option, and the label of a slider from its translated label and the current number.
 */
class DialogTranslator(
    private val config: NekoConfig,
    private val coordinator: TranslationCoordinator,
    private val language: () -> String,
) {
    /** One translatable text inside a widget, e.g. the name or one option of a cycle button. */
    private class Part(
        val original: Component,
        val segments: List<StyledSegment>,
        val payload: String,
        val requestable: Boolean,
    ) {
        var index: Int = -1

        /** The component this part shows right now: its translation while one is available. */
        fun shown(group: LineGroup): Component {
            val translated = group.translation(index) ?: return original
            // The model did not keep the segment markers; show the plain text, like a chat line.
            return StyledText.rebuild(translated, segments)
                ?: Component.literal(StyledText.stripMarkers(translated))
        }
    }

    /**
     * One widget with the parts it shows. [compose] builds the message from the shown parts and
     * [install] puts it on the widget; [current] is the text the widget shows for this entry,
     * which tells a widget that rebuilt its own text (cycle button, slider) from the installed one.
     */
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

        /** True when the widget shows something else than what this entry installed last. */
        fun changed(): Boolean = current() !== applied
    }

    /** Translation state of one open dialog: the texts, the shared [LineGroup] and the `T` button. */
    private class Session(val group: LineGroup, val entries: List<Entry>, val button: Button) {
        var state: LineGroup.State = group.state
        var showingOriginal: Boolean = group.showingOriginal
        var showingTranslation: Boolean = false
    }

    private val sessions: MutableMap<DialogScreen<*>, Session> = WeakHashMap()

    /** True while the global `[T]` switch is on; hides the dialog button when it is off. */
    fun visible(): Boolean = config.enabled

    /** The `T` button of a dialog, already wired to this translator. */
    fun button(screen: DialogScreen<*>): Button =
        Button.builder(Component.literal("T").withStyle(LineGroup.IDLE_STYLE)) { click(screen) }
            .size(BUTTON_SIZE, BUTTON_SIZE)
            .build()

    /**
     * Called once after a dialog built its widgets: collects the texts, starts the translation
     * when automatic translation is on, and hides the button when nothing can be translated.
     */
    fun onInit(screen: DialogScreen<*>, button: Button) {
        val entries = collect(screen, button)
        val parts = entries.flatMap { it.parts }
        if (!parts.any { it.requestable }) {
            // Nothing on this dialog can change; a button that does nothing would only confuse.
            button.visible = false
            button.active = false
            return
        }

        val group = LineGroup(parts.map { it.payload }, BooleanArray(parts.size) { parts[it].requestable })
        sessions[screen] = Session(group, entries, button)

        if (config.autoTranslate) group.start(coordinator)
    }

    /** Called once per frame before the dialog draws; keeps the widgets in sync with the state. */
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
            // A cycle button and a slider rebuild their own text while the player uses them.
            for (entry in session.entries) {
                if (entry.changed()) {
                    entry.apply(group)
                    changed = true
                }
            }
        }

        if (changed) (screen as ScreenAccess).nekoRepositionElements()
    }

    /** The `T` button: translate, show the original again, or retry after a failure. */
    fun click(screen: DialogScreen<*>) {
        if (!config.enabled) return
        sessions[screen]?.group?.toggle(coordinator)
    }

    /**
     * Every text a dialog shows, in widget order. The screen only holds the widgets of the header,
     * the footer and the scroll container of the content, so the content is walked recursively.
     */
    private fun collect(screen: DialogScreen<*>, button: Button): List<Entry> {
        // A translation is only pointless when the target is what the client already shows.
        val skipLocalized = language() == LanguageKeys.clientLanguage()
        val entries = ArrayList<Entry>()

        for (widget in widgets(screen)) {
            if (widget === button) continue
            // The warning button is an ImageButton; its message is only narration, never drawn.
            if (widget is ImageButton) continue

            val entry = when (widget) {
                is Checkbox -> checkboxEntry(widget, skipLocalized)
                is CycleButton<*> -> cycleEntry(widget, skipLocalized)
                is AbstractSliderButton -> sliderEntry(widget, skipLocalized)
                is Button, is AbstractStringWidget -> simpleEntry(widget, skipLocalized)
                else -> null
            }
            if (entry != null) entries.add(entry)

            // A dialog button can carry a tooltip; it belongs to the same unit as its label.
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

    /** All widgets of a dialog, including the ones inside the scroll container of the content. */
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

    /** The tooltip of an option button; it is shown while the mouse rests on the button. */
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
        return (tooltip as TooltipAccess).nekoMessage()
    }

    /** A checkbox shows its label twice: in the message and in the text widget it draws. */
    private fun checkboxEntry(checkbox: Checkbox, skipLocalized: Boolean): Entry? {
        val message = checkbox.message
        if (message.string.isBlank()) return null

        val textWidget = (checkbox as CheckboxAccess).nekoTextWidget()
        return Entry(checkbox, listOf(part(message, skipLocalized)), { it[0] }) { shown ->
            val font = Minecraft.getInstance().font
            checkbox.message = shown
            textWidget.message = shown
            // The checkbox was sized for the original label; let it grow or shrink with the shown one.
            checkbox.adjustWidth(MAX_INPUT_WIDTH, font)
            checkbox.setHeight(maxOf(Checkbox.getBoxSize(font), textWidget.height))
        }
    }

    /**
     * A cycle button shows its name and the display of the selected option. Every option is
     * collected up front, so switching the value does not need another request.
     */
    private fun cycleEntry(button: CycleButton<*>, skipLocalized: Boolean): Entry? {
        val access = button as CycleButtonAccess
        val displayState = access.nekoDisplayState()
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

    /**
     * A number slider shows a label and the current value. Only the label is translated; the
     * number is taken from the message the slider built for the current position.
     */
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
            (!skipLocalized || LanguageKeys.hasForeignText(component)) && StyledText.isTranslatable(payload)
        return Part(component, segments, payload, requestable)
    }

    /** Rebuilds a translatable component with one argument replaced, keeping the others. */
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

        /** Input controls are at most 1024 pixels wide, so the label of a checkbox may use that. */
        const val MAX_INPUT_WIDTH = 1024
    }
}

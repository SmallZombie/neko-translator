package me.avgt.s9e.client.item

import java.util.IdentityHashMap
import me.avgt.s9e.client.chat.StyledSegment
import me.avgt.s9e.client.chat.StyledText
import me.avgt.s9e.client.filter.Filters
import me.avgt.s9e.client.lang.LanguageKeys
import me.avgt.s9e.client.mixin.AbstractContainerScreenAccess
import me.avgt.s9e.client.translate.LineGroup
import me.avgt.s9e.client.translate.ScriptSkip
import me.avgt.s9e.common.config.NekoConfig
import me.avgt.s9e.common.translate.TranslationCoordinator
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.inventory.MerchantScreen
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.MerchantMenu
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack

/** Item name and tooltip translation; one item is one unit. */
class ItemTranslator(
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

    private class Parsed(val lines: List<Line>, val payloads: List<String>, val blocked: Boolean, val key: String) {
        val hasWork: Boolean = lines.any { it.requestable }
    }

    private class Snapshot(
        val parsed: Parsed,
        val advanced: Boolean,
        val language: String,
        val generation: Int,
        val scriptSkip: Boolean,
        val filters: Int,
    )

    private val entries = object : LinkedHashMap<String, LineGroup>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LineGroup>): Boolean =
            size > MAX_ENTRIES
    }

    private val snapshots = IdentityHashMap<ItemStack, Snapshot>()

    /** Set while building throw-away tooltips; the tooltip mixin must not decorate them. */
    private val synthetic = ThreadLocal.withInitial { false }

    private val hovering = ThreadLocal.withInitial { false }

    private var hoverAt: Long = 0

    fun beginHoverTooltip() {
        hovering.set(true)
    }

    fun endHoverTooltip() {
        hovering.set(false)
    }

    private var lastHeld: ItemStack? = null
    private var lastHeldSlot: Int = -1
    private var hoverSlot: Slot? = null
    private var hoverStack: ItemStack? = null

    private var merchant: MerchantScreen? = null
    private var merchantOffers = 0

    /** Adds the [T] marker and the translation to an item tooltip. */
    fun decorate(lines: List<Component>): List<Component> {
        if (synthetic.get() || !config.enabled || lines.isEmpty()) return lines

        val minecraft = Minecraft.getInstance()
        if (!minecraft.isSameThread) return lines

        val hover = hovering.get()
        if (hover) {
            if (!config.translateHovers) return lines
        } else if (minecraft.gui.screen() !is AbstractContainerScreen<*>) {
            return lines
        }

        val parsed = parse(lines, language())
        if (!parsed.hasWork) return lines

        val entry = if (hover) hoverEntry(parsed) else entries[parsed.key]
        val result = ArrayList<Component>(parsed.lines.size)

        for ((index, line) in parsed.lines.withIndex()) {
            result.add(translated(entry, line, index) ?: line.component)
        }

        result[0] = result[0].copy().append(Component.literal(" ")).append(entry?.marker() ?: LineGroup.idleMarker(parsed.blocked))
        return result
    }

    private fun hoverEntry(parsed: Parsed): LineGroup {
        val entry = entryOf(parsed)
        // tooltips cannot be clicked: retry on the next hover
        val now = System.currentTimeMillis()
        if (entry.state == LineGroup.State.FAILED && now - hoverAt > HOVER_GAP) {
            entry.toggle(coordinator)
        }
        hoverAt = now

        if (entry.state == LineGroup.State.IDLE) entry.start(coordinator)
        return entry
    }

    fun hudName(stack: ItemStack, original: Component): Component {
        if (!config.enabled || stack.isEmpty()) return original

        val parsed = snapshot(stack).parsed
        if (!parsed.hasWork) return original

        val entry = entries[parsed.key]
        val name = parsed.lines.firstOrNull()?.let { translated(entry, it, 0) } ?: original
        return name.copy().append(Component.literal(" ")).append(entry?.marker() ?: LineGroup.idleMarker(parsed.blocked))
    }

    fun tick() {
        val minecraft = Minecraft.getInstance()
        val player = minecraft.player
        if (player == null) {
            clearHover()
            return
        }

        if (!config.enabled) {
            clearHover()
            lastHeld = null
            lastHeldSlot = -1
            return
        }

        trackHeld(player)

        if (!config.autoTranslate) {
            clearHover()
            return
        }

        trackHover()
        preloadMerchant(minecraft, player)
    }

    fun toggleHovered(): Boolean {
        if (!config.enabled) return false

        val slot = hoveredSlot() ?: return false
        if (!slot.hasItem()) return false

        val stack = slot.item
        if (stack.isEmpty()) return false

        val parsed = snapshot(stack).parsed
        if (!parsed.hasWork) return false

        entryOf(parsed).toggle(coordinator)
        return true
    }

    private fun trackHeld(player: Player) {
        val inventory = player.inventory
        val slot = inventory.selectedSlot
        val stack = inventory.getItem(slot)
        if (stack === lastHeld && slot == lastHeldSlot) return

        lastHeld = stack
        lastHeldSlot = slot
        if (!config.autoTranslate || stack.isEmpty()) return

        startIfIdle(stack)
    }

    private fun trackHover() {
        val slot = hoveredSlot()
        val stack = slot?.item?.takeIf { !it.isEmpty() }
        if (stack == null) {
            clearHover()
            return
        }

        if (slot === hoverSlot && stack === hoverStack) return
        hoverSlot = slot
        hoverStack = stack

        startIfIdle(stack)
    }

    private fun startIfIdle(stack: ItemStack) {
        if (stack.isEmpty) return

        val parsed = snapshot(stack).parsed
        if (!parsed.hasWork) return

        val entry = entryOf(parsed)
        if (entry.state == LineGroup.State.IDLE) entry.start(coordinator)
    }

    private fun clearHover() {
        hoverSlot = null
        hoverStack = null
    }

    /** Queues merchant offers so the trade list translates without hovering. */
    private fun preloadMerchant(minecraft: Minecraft, player: Player) {
        val screen = minecraft.gui.screen()
        if (screen !is MerchantScreen) {
            merchant = null
            return
        }

        val menu = player.containerMenu as? MerchantMenu ?: return
        val offers = menu.offers
        if (screen === merchant && offers.size == merchantOffers) return

        merchant = screen
        merchantOffers = offers.size
        for (offer in offers) {
            startIfIdle(offer.costA)
            startIfIdle(offer.costB)
            startIfIdle(offer.result)
        }
    }

    private fun hoveredSlot(): Slot? {
        val screen = Minecraft.getInstance().gui.screen()
        if (screen !is AbstractContainerScreen<*>) return null
        return (screen as AbstractContainerScreenAccess).nekoHoveredSlot()?.slot()
    }

    private fun entryOf(parsed: Parsed): LineGroup = entries.getOrPut(parsed.key) {
        LineGroup(parsed.payloads, BooleanArray(parsed.lines.size) { parsed.lines[it].requestable }, parsed.blocked)
    }

    private fun parse(components: List<Component>, language: String): Parsed {
        val skipLocalized = language == LanguageKeys.clientLanguage()
        val lines = components.map { component ->
            Line(component, StyledText.flatten(component), !skipLocalized || LanguageKeys.hasForeignText(component), language)
        }
        val payloads = lines.map { it.payload }
        val blocked = Filters.blocked(payloads.joinToString(" "))
        return Parsed(lines, payloads, blocked, LineGroup.key(language, payloads))
    }

    private fun snapshot(stack: ItemStack): Snapshot {
        val minecraft = Minecraft.getInstance()
        val advanced = minecraft.options.advancedItemTooltips
        val language = language()
        val generation = LanguageKeys.generation

        snapshots[stack]?.let {
            if (it.advanced == advanced && it.language == language && it.generation == generation &&
                it.scriptSkip == config.scriptSkip && it.filters == config.filtersRevision
            ) {
                return it
            }
        }

        val parsed = withoutDecoration { parse(Screen.getTooltipFromItem(minecraft, stack), language) }
        if (snapshots.size >= MAX_SNAPSHOTS) snapshots.clear()
        return Snapshot(parsed, advanced, language, generation, config.scriptSkip, config.filtersRevision)
            .also { snapshots[stack] = it }
    }

    private fun <T> withoutDecoration(block: () -> T): T {
        val previous = synthetic.get()
        synthetic.set(true)
        try {
            return block()
        } finally {
            synthetic.set(previous)
        }
    }

    /** null: show the original. */
    private fun translated(entry: LineGroup?, line: Line, index: Int): Component? {
        val text = entry?.translation(index) ?: return null

        // markers lost: plain text
        return StyledText.rebuild(text, line.segments) ?: Component.literal(StyledText.stripMarkers(text))
    }

    private companion object {
        const val MAX_ENTRIES = 256
        const val MAX_SNAPSHOTS = 256

        const val HOVER_GAP = 1000L
    }
}

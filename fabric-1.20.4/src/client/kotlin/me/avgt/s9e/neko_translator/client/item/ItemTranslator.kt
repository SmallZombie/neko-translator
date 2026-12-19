package me.avgt.s9e.neko_translator.client.item

import java.util.IdentityHashMap
import me.avgt.s9e.neko_translator.client.chat.StyledSegment
import me.avgt.s9e.neko_translator.client.chat.StyledText
import me.avgt.s9e.neko_translator.client.filter.Filters
import me.avgt.s9e.neko_translator.client.lang.LanguageKeys
import me.avgt.s9e.neko_translator.client.mixin.AbstractContainerScreenAccess
import me.avgt.s9e.neko_translator.client.player.PlayerNames
import me.avgt.s9e.neko_translator.client.translate.LineGroup
import me.avgt.s9e.neko_translator.client.translate.ScriptSkip
import me.avgt.s9e.neko_translator.client.translate.TypewriterGate
import me.avgt.s9e.neko_translator.common.config.NekoConfig
import me.avgt.s9e.neko_translator.common.translate.TranslationCoordinator
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.inventory.MerchantScreen
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.MerchantMenu
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack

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
        val requestable: BooleanArray = BooleanArray(lines.size) { lines[it].requestable }
        val hasWork: Boolean = requestable.any { it }
    }

    private class Snapshot(
        val parsed: Parsed,
        val advanced: Boolean,
        val language: String,
        val generation: Int,
        val scriptSkip: Boolean,
        val filters: Int,
        val players: Int,
    )

    private val entries = object : LinkedHashMap<String, LineGroup>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LineGroup>): Boolean =
            size > MAX_ENTRIES
    }

    private val typewriter = TypewriterGate(config)

    private val snapshots = IdentityHashMap<ItemStack, Snapshot>()

    /** Guards throw-away tooltips from the tooltip mixin */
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

    fun decorate(lines: List<Component>, stack: ItemStack): List<Component> {
        if (synthetic.get() || !config.enabled || lines.isEmpty()) return lines

        val minecraft = Minecraft.getInstance()
        if (!minecraft.isSameThread) return lines
        val hover = hovering.get()
        if (hover) {
            if (!config.translateHovers) return lines
        } else if (minecraft.screen !is AbstractContainerScreen<*>) {
            return lines
        }

        val parsed = parse(lines, stack, language())
        if (!parsed.hasWork) return lines

        val channel = if (hover) stack else hoveredSlot() ?: stack
        if (!typewriter.allow(channel, parsed.payloads)) return lines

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
        // tooltips can't be clicked: retry on next hover
        val now = System.currentTimeMillis()
        if (entry.state == LineGroup.State.FAILED && now - hoverAt > HOVER_GAP) {
            entry.toggle(coordinator, parsed.requestable)
        }
        hoverAt = now

        if (entry.state == LineGroup.State.IDLE) entry.start(coordinator, requestable = parsed.requestable)
        return entry
    }

    fun hudName(stack: ItemStack, original: Component): Component {
        if (!config.enabled || stack.isEmpty()) return original

        val parsed = snapshot(stack).parsed
        if (!parsed.hasWork) return original

        val player = Minecraft.getInstance().player ?: return original
        if (!typewriter.allow(player.inventory.selected, parsed.payloads)) return original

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

        typewriter.allow(slot, parsed.payloads, manual = true)
        entryOf(parsed).toggle(coordinator, parsed.requestable)
        return true
    }

    private fun trackHeld(player: Player) {
        val inventory = player.inventory
        val slot = inventory.selected
        val stack = inventory.getItem(slot)
        if (stack === lastHeld && slot == lastHeldSlot) {
            if (config.autoTranslate && config.typewriterCompat) startIfIdle(stack, slot)
            return
        }

        lastHeld = stack
        lastHeldSlot = slot
        if (!config.autoTranslate || stack.isEmpty()) return

        startIfIdle(stack, slot)
    }

    private fun trackHover() {
        val slot = hoveredSlot()
        val stack = slot?.item?.takeIf { !it.isEmpty() }
        if (stack == null) {
            clearHover()
            return
        }

        if (slot === hoverSlot && stack === hoverStack) {
            if (config.typewriterCompat) startIfIdle(stack, slot)
            return
        }
        hoverSlot = slot
        hoverStack = stack

        startIfIdle(stack, slot)
    }

    private fun startIfIdle(stack: ItemStack, channel: Any? = null) {
        if (stack.isEmpty) return

        val parsed = snapshot(stack).parsed
        if (!parsed.hasWork) return

        if (channel != null && !typewriter.allow(channel, parsed.payloads)) return

        val entry = entryOf(parsed)
        if (entry.state == LineGroup.State.IDLE) entry.start(coordinator, requestable = parsed.requestable)
    }

    private fun clearHover() {
        hoverSlot = null
        hoverStack = null
    }

    /** Queue merchant offers so the trade list translates without hover */
    private fun preloadMerchant(minecraft: Minecraft, player: Player) {
        val screen = minecraft.screen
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
        val screen = Minecraft.getInstance().screen
        if (screen !is AbstractContainerScreen<*>) return null
        return (screen as AbstractContainerScreenAccess).nekoHoveredSlot()
    }

    private fun entryOf(parsed: Parsed): LineGroup = entries.getOrPut(parsed.key) {
        LineGroup(parsed.payloads, parsed.blocked)
    }

    private fun parse(components: List<Component>, stack: ItemStack, language: String): Parsed {
        val skipLocalized = language == LanguageKeys.clientLanguage()
        val itemId = BuiltInRegistries.ITEM.getKey(stack.item).toString()
        val lines = components.mapIndexed { index, component ->
            Line(
                component,
                StyledText.flatten(component),
                (!skipLocalized || LanguageKeys.hasForeignText(component)) &&
                    component.string != itemId &&
                    (index == 0 || !LanguageKeys.isModName(component.string)),
                language,
            )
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
        val players = PlayerNames.currentGeneration()

        snapshots[stack]?.let {
            if (it.advanced == advanced && it.language == language && it.generation == generation &&
                it.scriptSkip == config.scriptSkip && it.filters == config.filtersRevision &&
                it.players == players
            ) {
                return it
            }
        }

        val parsed = withoutDecoration { parse(Screen.getTooltipFromItem(minecraft, stack), stack, language) }
        if (snapshots.size >= MAX_SNAPSHOTS) snapshots.clear()
        return Snapshot(parsed, advanced, language, generation, config.scriptSkip, config.filtersRevision, players)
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

    /** null: show original */
    private fun translated(entry: LineGroup?, line: Line, index: Int): Component? {
        if (!line.requestable) return null
        val text = entry?.translation(index) ?: return null

        return StyledText.rebuild(text, line.segments) ?: Component.literal(StyledText.stripMarkers(text))
    }

    private companion object {
        const val MAX_ENTRIES = 256
        const val MAX_SNAPSHOTS = 256

        const val HOVER_GAP = 1000L
    }
}

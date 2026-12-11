package me.avgt.s9e.client

import me.avgt.s9e.client.command.NekoCommands
import me.avgt.s9e.client.gui.NekoScreens
import me.avgt.s9e.net.RelayPayloads
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.advancements.DisplayInfo
import net.minecraft.client.KeyMapping
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractTextAreaWidget
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.ChatComponent
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen
import net.minecraft.client.gui.screens.dialog.DialogScreen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.inventory.BookViewScreen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.multiplayer.chat.GuiMessageSource
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import net.minecraft.resources.Identifier
import net.minecraft.util.FormattedCharSequence
import net.minecraft.world.entity.Display
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.block.entity.SignText
import net.minecraft.world.scores.Objective

object NekoTranslatorClient : ClientModInitializer {
    private lateinit var translateItemKey: KeyMapping

    private lateinit var translateSignKey: KeyMapping

    private lateinit var copySignKey: KeyMapping

    private lateinit var translateBossbarKey: KeyMapping

    private lateinit var translateEntityNameKey: KeyMapping

    private lateinit var translateAdvancementKey: KeyMapping

    // key only works with a screen open; repeat and release tracked by hand
    private var itemKeyScreen: Screen? = null
    private var itemKeyDown = false
    private var advancementKeyDown = false

    private const val DEFAULT_ITEM_KEY = 23

    private const val DEFAULT_ADVANCEMENT_KEY = 23

    private const val DEFAULT_SIGN_KEY = 10

    private const val DEFAULT_ENTITY_NAME_KEY = 10

    private const val DEFAULT_COPY_KEY = 51

    private const val DEFAULT_BOSSBAR_KEY = 5

    override fun onInitializeClient() {
        Neko.init()

        val category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("neko-translator", "main"))

        translateItemKey = KeyMappingHelper.registerKeyMapping(
            KeyMapping("key.neko-translator.translate_item", DEFAULT_ITEM_KEY, category)
        )

        translateSignKey = KeyMappingHelper.registerKeyMapping(
            KeyMapping("key.neko-translator.translate_sign", DEFAULT_SIGN_KEY, category)
        )

        copySignKey = KeyMappingHelper.registerKeyMapping(
            KeyMapping("key.neko-translator.copy_sign", DEFAULT_COPY_KEY, category)
        )

        translateBossbarKey = KeyMappingHelper.registerKeyMapping(
            KeyMapping("key.neko-translator.translate_bossbar", DEFAULT_BOSSBAR_KEY, category)
        )

        translateEntityNameKey = KeyMappingHelper.registerKeyMapping(
            KeyMapping("key.neko-translator.translate_entity_name", DEFAULT_ENTITY_NAME_KEY, category)
        )

        translateAdvancementKey = KeyMappingHelper.registerKeyMapping(
            KeyMapping("key.neko-translator.translate_advancement", DEFAULT_ADVANCEMENT_KEY, category)
        )

        ClientPlayNetworking.registerGlobalReceiver(RelayPayloads.ToClient.TYPE) { payload, _ ->
            Neko.peers.handleIncoming(payload.from(), payload.data())
        }

        ClientPlayNetworking.registerGlobalReceiver(RelayPayloads.Failed.TYPE) { payload, _ ->
            Neko.peers.handleRelayFailure(payload.token())
        }

        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ -> NekoCommands.register(dispatcher) }

        ClientTickEvents.END_CLIENT_TICK.register {
            NekoScreens.tick()
            Neko.items.tick()
            Neko.signs.tick()
            Neko.names.tick()

            // screens eat keys, so the sign/entity keys cannot collide with the item key
            if (translateSignKey.consumeClick()) Neko.signs.toggleAimed()
            if (translateEntityNameKey.consumeClick()) Neko.names.toggleAimed()
            if (copySignKey.consumeClick()) Neko.signs.copyAimed()
            if (translateBossbarKey.consumeClick()) Neko.hud.toggleBossbar()
        }

        ClientLifecycleEvents.CLIENT_STOPPING.register { Neko.shutdown() }
    }

    @JvmStatic
    fun hudText(component: Component): Component =
        if (Neko.ready) Neko.hud.title(component) else component

    @JvmStatic
    fun bossbarText(component: Component): Component =
        if (Neko.ready) Neko.hud.bossbar(component) else component

    @JvmStatic
    fun beginBossbarFrame() {
        if (Neko.ready) Neko.hud.beginBossbarFrame()
    }

    @JvmStatic
    fun itemTooltip(lines: List<Component>): List<Component> =
        if (Neko.ready) Neko.items.decorate(lines) else lines

    @JvmStatic
    fun itemName(stack: ItemStack, original: Component): Component =
        if (Neko.ready) Neko.items.hudName(stack, original) else original

    @JvmStatic
    fun signLines(
        signText: SignText,
        filtered: Boolean,
        original: Array<FormattedCharSequence>,
        prepare: java.util.function.Function<Component, FormattedCharSequence>,
    ): Array<FormattedCharSequence> =
        if (Neko.ready) Neko.signs.display(signText, filtered, original) { prepare.apply(it) } else original

    @JvmStatic
    fun entityName(component: Component): Component =
        if (Neko.ready) Neko.names.nameTag(component) else component

    /** true: the mod drew the sidebar, vanilla must skip its own pass. */
    @JvmStatic
    fun scoreboard(graphics: GuiGraphicsExtractor, objective: Objective): Boolean =
        Neko.ready && Neko.scoreboards.display(graphics, objective)

    @JvmStatic
    fun hoverStyle(style: Style): Style =
        if (Neko.ready) Neko.hovers.style(style) else style

    @JvmStatic
    fun beginItemHover() {
        if (Neko.ready) Neko.items.beginHoverTooltip()
    }

    @JvmStatic
    fun endItemHover() {
        if (Neko.ready) Neko.items.endHoverTooltip()
    }

    @JvmStatic
    fun textDisplayInfo(
        entity: Display.TextDisplay,
        splitter: Display.TextDisplay.LineSplitter,
    ): Display.TextDisplay.CachedInfo =
        if (Neko.ready) Neko.displays.info(entity, splitter) else entity.cacheDisplay(splitter)

    /** true: key consumed. */
    @JvmStatic
    fun onItemKeyPress(screen: Screen, event: KeyEvent): Boolean {
        if (!Neko.ready) return false
        if (screen !== itemKeyScreen) {
            itemKeyScreen = screen
            itemKeyDown = false
        }

        if (screen !is AbstractContainerScreen<*>) return false
        if (!translateItemKey.matches(event)) return false
        // holding the key must not toggle on every auto-repeat
        if (itemKeyDown) return true

        val focused = screen.focused
        if (focused is EditBox || focused is AbstractTextAreaWidget) return false

        itemKeyDown = true
        return Neko.items.toggleHovered()
    }

    @JvmStatic
    fun onItemKeyRelease(event: KeyEvent) {
        if (!Neko.ready) return
        if (translateItemKey.matches(event)) itemKeyDown = false
    }

    // --- advancement screen ------------------------------------------------------------

    /** true: key consumed. */
    @JvmStatic
    fun onAdvancementKeyPress(screen: Screen, event: KeyEvent): Boolean {
        if (!Neko.ready) return false
        if (screen !is AdvancementsScreen) return false
        if (!translateAdvancementKey.matches(event)) return false
        // holding the key must not switch on every auto-repeat
        if (advancementKeyDown) return true

        advancementKeyDown = true
        return Neko.advancements.toggleHovered()
    }

    @JvmStatic
    fun onAdvancementKeyRelease(event: KeyEvent) {
        if (!Neko.ready) return
        if (translateAdvancementKey.matches(event)) advancementKeyDown = false
    }

    @JvmStatic
    fun advancementTitle(component: Component): Component =
        if (Neko.ready) Neko.advancements.title(component) else component

    @JvmStatic
    fun advancementHover(display: DisplayInfo) {
        if (Neko.ready) Neko.advancements.hover(display)
    }

    @JvmStatic
    fun advancementLines(
        display: DisplayInfo,
        title: Boolean,
        graphics: GuiGraphicsExtractor,
        x: Int,
        y: Int,
        color: Int,
        width: Int,
    ): Boolean = Neko.ready && Neko.advancements.drawLines(display, title, graphics, x, y, color, width)

    @JvmStatic
    fun beginAdvancementFrame() {
        if (Neko.ready) Neko.advancements.beginFrame()
    }

    @JvmStatic
    fun decorateChat(contents: Component): Component = Neko.chat.decorate(contents)

    @JvmStatic
    fun afterChatAdd(chat: ChatComponent, source: GuiMessageSource) {
        Neko.chat.afterAdd(chat, source)
    }

    @JvmStatic
    fun onMarkerClick(id: Long) {
        Neko.chat.onClick(id)
    }

    // --- book screen -------------------------------------------------------------------

    @JvmStatic
    fun bookVisible(screen: BookViewScreen): Boolean = Neko.books.visible(screen)

    @JvmStatic
    fun onBookFrame(screen: BookViewScreen, page: Int, original: Component) {
        Neko.books.onFrame(screen, page, original)
    }

    @JvmStatic
    fun bookVersion(screen: BookViewScreen): Int = Neko.books.version(screen)

    @JvmStatic
    fun bookPage(screen: BookViewScreen, original: Component): Component = Neko.books.display(screen, original)

    @JvmStatic
    fun onBookButton(screen: BookViewScreen) {
        Neko.books.click(screen)
    }

    @JvmStatic
    fun bookColor(screen: BookViewScreen): Int = Neko.books.markerColor(screen)

    // --- dialog screen -----------------------------------------------------------------

    @JvmStatic
    fun dialogVisible(): Boolean = Neko.ready && Neko.dialogs.visible()

    @JvmStatic
    fun dialogButton(screen: DialogScreen<*>): Button = Neko.dialogs.button(screen)

    @JvmStatic
    fun onDialogInit(screen: DialogScreen<*>, button: Button) {
        if (Neko.ready) Neko.dialogs.onInit(screen, button)
    }

    @JvmStatic
    fun onDialogFrame(screen: DialogScreen<*>) {
        if (Neko.ready) Neko.dialogs.onFrame(screen)
    }

    @JvmStatic
    fun onDialogButton(screen: DialogScreen<*>) {
        if (Neko.ready) Neko.dialogs.click(screen)
    }
}

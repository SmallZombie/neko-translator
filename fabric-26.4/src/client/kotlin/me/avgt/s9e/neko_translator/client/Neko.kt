package me.avgt.s9e.neko_translator.client

import java.nio.file.Path
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import me.avgt.s9e.neko_translator.client.advancement.AdvancementTranslator
import me.avgt.s9e.neko_translator.client.book.BookTranslator
import me.avgt.s9e.neko_translator.client.chat.ChatTranslator
import me.avgt.s9e.neko_translator.client.chat.SendTranslator
import me.avgt.s9e.neko_translator.client.dialog.DialogTranslator
import me.avgt.s9e.neko_translator.client.display.DisplayTranslator
import me.avgt.s9e.neko_translator.client.entity.EntityNameTranslator
import me.avgt.s9e.neko_translator.client.filter.Filters
import me.avgt.s9e.neko_translator.client.hover.HoverTextTranslator
import me.avgt.s9e.neko_translator.client.hud.HudTextTranslator
import me.avgt.s9e.neko_translator.client.item.ItemTranslator
import me.avgt.s9e.neko_translator.client.peer.FabricPeerTransport
import me.avgt.s9e.neko_translator.client.scoreboard.ScoreboardTranslator
import me.avgt.s9e.neko_translator.client.sign.SignTranslator
import me.avgt.s9e.neko_translator.client.util.Feed
import me.avgt.s9e.neko_translator.common.cache.TranslationCache
import me.avgt.s9e.neko_translator.common.config.NekoConfig
import me.avgt.s9e.neko_translator.common.log.NekoLog
import me.avgt.s9e.neko_translator.common.peer.PeerManager
import me.avgt.s9e.neko_translator.common.translate.OpenAiClient
import me.avgt.s9e.neko_translator.common.translate.TranslationCoordinator
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft

object Neko {
    private var initialized = false

    /** False until config loads; glyph fallback may ask earlier */
    @Volatile
    private var configLoaded = false

    /** False until [init] finishes; mixins fire during startup */
    val ready: Boolean
        get() = initialized
            && this::items.isInitialized
            && this::signs.isInitialized
            && this::hud.isInitialized
            && this::displays.isInitialized
            && this::names.isInitialized
            && this::scoreboards.isInitialized
            && this::hovers.isInitialized
            && this::advancements.isInitialized
            && this::dialogs.isInitialized

    lateinit var config: NekoConfig
        private set
    lateinit var cache: TranslationCache
        private set
    lateinit var http: OpenAiClient
        private set
    lateinit var coordinator: TranslationCoordinator
        private set
    lateinit var peers: PeerManager
        private set
    lateinit var chat: ChatTranslator
        private set
    lateinit var send: SendTranslator
        private set
    lateinit var books: BookTranslator
        private set
    lateinit var items: ItemTranslator
        private set
    lateinit var signs: SignTranslator
        private set
    lateinit var hud: HudTextTranslator
        private set
    lateinit var displays: DisplayTranslator
        private set
    lateinit var names: EntityNameTranslator
        private set
    lateinit var scoreboards: ScoreboardTranslator
        private set
    lateinit var hovers: HoverTextTranslator
        private set
    lateinit var advancements: AdvancementTranslator
        private set
    lateinit var dialogs: DialogTranslator
        private set

    @Volatile
    var availableModels: List<String> = emptyList()

    val executor: ScheduledExecutorService = Executors.newScheduledThreadPool(3) { runnable ->
        Thread(runnable, "Neko-Translator").apply { isDaemon = true }
    }

    private lateinit var configPath: Path
    private lateinit var cachePath: Path
    private var configSaveTask: ScheduledFuture<*>? = null
    private var cacheSaveTask: ScheduledFuture<*>? = null

    fun init() {
        if (initialized) return
        initialized = true

        val directory = FabricLoader.getInstance().configDir
        configPath = directory.resolve("neko-translator.json")
        cachePath = directory.resolve("neko-translator-cache.json")

        config = NekoConfig.load(configPath)
        configLoaded = true
        cache = TranslationCache(cachePath)
        cache.load()
        http = OpenAiClient()

        peers = PeerManager(config, FabricPeerTransport, { saveConfig() }, { Feed.error(it) }, { Filters.blocked(it) }) { coordinator }
        coordinator = TranslationCoordinator(
            config,
            cache,
            http,
            executor,
            { clientLanguage() },
            { scheduleCacheSave() },
        ) { peers }
        chat = ChatTranslator(config, coordinator) { language() }
        send = SendTranslator(coordinator)
        createTranslators()

        NekoLog.info("Neko Translator loaded (cache entries: ${cache.size()})")
    }

    /** Reset in-memory state after cache clear; chat keeps [T] */
    fun resetTranslators() {
        if (!initialized) return
        createTranslators()
    }

    private fun createTranslators() {
        books = BookTranslator(config, coordinator) { language() }
        items = ItemTranslator(config, coordinator) { language() }
        signs = SignTranslator(config, coordinator) { language() }
        hud = HudTextTranslator(config, coordinator) { language() }
        displays = DisplayTranslator(config, coordinator) { language() }
        names = EntityNameTranslator(config, coordinator) { language() }
        scoreboards = ScoreboardTranslator(config, coordinator) { language() }
        hovers = HoverTextTranslator(config, coordinator) { language() }
        advancements = AdvancementTranslator(config, coordinator) { language() }
        dialogs = DialogTranslator(config, coordinator) { language() }
    }

    fun language(): String = config.language(clientLanguage())

    val fontFallback: Boolean
        get() = configLoaded && config.fontFallback

    private fun clientLanguage(): String = Minecraft.getInstance().options.languageCode.lowercase()

    fun saveConfig(immediate: Boolean = false) {
        if (!initialized) return

        if (immediate) {
            synchronized(this) {
                configSaveTask?.cancel(false)
                configSaveTask = null
                NekoConfig.save(configPath, config)
            }
            return
        }

        synchronized(this) {
            if (configSaveTask != null) return
            configSaveTask = executor.schedule({
                synchronized(this) {
                    configSaveTask = null
                    NekoConfig.save(configPath, config)
                }
            }, 1L, TimeUnit.SECONDS)
        }
    }

    fun scheduleCacheSave() {
        if (!initialized) return
        synchronized(this) {
            if (cacheSaveTask != null) return
            cacheSaveTask = executor.schedule({
                synchronized(this) { cacheSaveTask = null }
                cache.save()
            }, 5L, TimeUnit.SECONDS)
        }
    }

    fun shutdown() {
        if (!initialized) return
        try {
            NekoConfig.save(configPath, config)
        } catch (t: Throwable) {
            NekoLog.warn("Failed to save config on shutdown: ${t.message}")
        }
        try {
            cache.save(force = true)
        } catch (t: Throwable) {
            NekoLog.warn("Failed to save cache on shutdown: ${t.message}")
        }
        executor.shutdownNow()
    }
}

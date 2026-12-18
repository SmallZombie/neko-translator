package me.avgt.s9e.neko_translator.client.gui

import me.avgt.s9e.neko_translator.client.Neko
import me.avgt.s9e.neko_translator.client.filter.Filters
import me.avgt.s9e.neko_translator.client.translate.ScriptSkip
import me.avgt.s9e.neko_translator.client.util.toComponent
import me.avgt.s9e.neko_translator.common.config.FilterRule
import me.avgt.s9e.neko_translator.common.config.NekoConfig
import me.avgt.s9e.neko_translator.common.lang.LanguageNames
import me.avgt.s9e.neko_translator.common.log.NekoLog
import me.avgt.s9e.neko_translator.common.text.NekoText
import me.avgt.s9e.neko_translator.common.translate.TranslationException
import net.minecraft.ChatFormatting
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.Checkbox
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import net.minecraft.util.FormattedCharSequence

class ConfigScreen(
    private val parent: Screen? = null,
    private var tab: Tab = Tab.FEATURES,
) : Screen(Component.translatable("neko-translator.config.title")) {
    enum class Tab { FEATURES, MODEL, FILTERS }

    private lateinit var baseUrlBox: EditBox
    private lateinit var apiKeyBox: EditBox
    private lateinit var modelButton: Button
    private lateinit var languageButton: Button
    private lateinit var sendLanguageButton: Button
    private lateinit var thinkingButton: Button
    private lateinit var sendThinkingButton: Button
    private lateinit var filterSearch: EditBox
    private lateinit var filterAdd: Button
    private lateinit var filterPrev: Button
    private lateinit var filterNext: Button

    private val rowEnable = arrayOfNulls<Button>(FILTER_ROWS)
    private val rowType = arrayOfNulls<Button>(FILTER_ROWS)
    private val rowDelete = arrayOfNulls<Button>(FILTER_ROWS)
    private val rowRules = arrayOfNulls<FilterRule>(FILTER_ROWS)
    private val cycleButtons = LinkedHashMap<Button, () -> Unit>()
    private var filterQuery = ""
    private var filterPage = 0
    private var filterPages = 1
    private var visibleRules: List<FilterRule> = emptyList()

    private var panelLeft = 0
    private var panelTop = 0
    private var panelWidth = 320
    private var status: NekoText? = null

    override fun init() {
        panelWidth = minOf(324, width - 8)
        panelLeft = (width - panelWidth) / 2
        panelTop = maxOf(2, (height - PANEL_HEIGHT) / 2)
        cycleButtons.clear()

        val left = panelLeft + 12
        val contentWidth = panelWidth - 24

        tabButtons()

        when (tab) {
            Tab.MODEL -> modelTab(left, contentWidth)
            Tab.FEATURES -> featuresTab(left, contentWidth)
            Tab.FILTERS -> filtersTab(left, contentWidth)
        }

        addRenderableWidget(
            Button.builder(Component.translatable("neko-translator.config.done"), Button.OnPress { onClose() })
                .bounds(left, panelTop + 256, contentWidth, 18)
                .build()
        )
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (event.button() == 1) {
            val cycle = cycleButtons.entries.firstOrNull { (button, _) ->
                button.active && button.visible && button.isMouseOver(event.x, event.y)
            }
            if (cycle != null) {
                cycle.key.playDownSound(minecraft.soundManager)
                cycle.value()
                return true
            }
        }
        return super.mouseClicked(event, doubleClick)
    }

    /** Current tab stays disabled */
    private fun tabButtons() {
        val x = maxOf(2, panelLeft - TAB_GAP - TAB_WIDTH)
        var y = panelTop + TAB_TOP

        for (value in Tab.entries) {
            val button = Button.builder(tabLabel(value), Button.OnPress { selectTab(value) })
                .bounds(x, y, TAB_WIDTH, TAB_HEIGHT)
                .build()
            button.active = value != tab
            addRenderableWidget(button)
            y += TAB_HEIGHT + TAB_SPACING
        }
    }

    private fun selectTab(next: Tab) {
        if (next == tab) return
        applyEditors()
        tab = next
        rebuildWidgets()
    }

    private fun tabLabel(value: Tab): Component = Component.translatable(
        when (value) {
            Tab.MODEL -> "neko-translator.config.tab.model"
            Tab.FEATURES -> "neko-translator.config.tab.features"
            Tab.FILTERS -> "neko-translator.config.tab.filters"
        }
    )

    private fun modelTab(left: Int, contentWidth: Int) {
        val config = Neko.config

        baseUrlBox = EditBox(font, left, panelTop + FIELD_API_BASE, contentWidth, 18, Component.translatable("neko-translator.config.api_base"))
        baseUrlBox.setMaxLength(1000)
        baseUrlBox.setHint(Component.literal("https://api.openai.com/v1"))
        baseUrlBox.value = config.apiBaseUrl
        addRenderableWidget(baseUrlBox)

        apiKeyBox = EditBox(font, left, panelTop + FIELD_API_KEY, contentWidth, 18, Component.translatable("neko-translator.config.api_key"))
        apiKeyBox.setMaxLength(1000)
        apiKeyBox.setHint(Component.literal("sk-..."))
        apiKeyBox.value = config.apiKey
        // one star per char keeps rendered width and cursor math equal
        apiKeyBox.addFormatter { text, _ ->
            if (apiKeyBox.isFocused) null
            else FormattedCharSequence.forward("*".repeat(text.length), Style.EMPTY)
        }
        addRenderableWidget(apiKeyBox)

        modelButton = addRenderableWidget(
            Button.builder(modelLabel(), Button.OnPress { openModelScreen() })
                .bounds(left, panelTop + FIELD_MODEL, contentWidth - 66, 18)
                .build()
        )

        addRenderableWidget(
            Button.builder(Component.translatable("neko-translator.config.refresh_models"), Button.OnPress { refreshModels() })
                .bounds(left + contentWidth - 62, panelTop + FIELD_MODEL, 62, 18)
                .build()
        )

        thinkingButton = addRenderableWidget(
            Button.builder(thinkingLabel(), Button.OnPress { cycleThinking(1) })
                .bounds(left, panelTop + FIELD_THINKING, contentWidth, 18)
                .build()
        )
        cycleButtons[thinkingButton] = { cycleThinking(-1) }

        sendThinkingButton = addRenderableWidget(
            Button.builder(sendThinkingLabel(), Button.OnPress { cycleSendThinking(1) })
                .bounds(left, panelTop + FIELD_SEND_THINKING, contentWidth, 18)
                .build()
        )
        cycleButtons[sendThinkingButton] = { cycleSendThinking(-1) }
    }

    private fun featuresTab(left: Int, contentWidth: Int) {
        val config = Neko.config
        val half = contentWidth / 2
        val right = left + half

        val masterLabel = Component.translatable("neko-translator.config.enabled")
        val masterWidth = minOf(half - 4, font.width(masterLabel) + 26)

        addRenderableWidget(
            Checkbox.builder(masterLabel, font)
                .pos(left, panelTop + 20)
                .maxWidth(masterWidth)
                .selected(config.enabled)
                .onValueChange { _, value ->
                    config.enabled = value
                    Neko.saveConfig()
                    Neko.chat.rebuildAll()
                }
                .build()
        )

        languageButton = addRenderableWidget(
            Button.builder(languageLabel(), Button.OnPress { cycleLanguage(1) })
                .bounds(left + masterWidth + 4, panelTop + 20, contentWidth - masterWidth - 4, 18)
                .build()
        )
        cycleButtons[languageButton] = { cycleLanguage(-1) }

        addRenderableWidget(
            Checkbox.builder(Component.translatable("neko-translator.config.allow_others"), font)
                .pos(left, panelTop + 42)
                .maxWidth(half)
                .selected(config.allowOthers)
                .onValueChange { _, value -> config.allowOthers = value; Neko.saveConfig() }
                .build()
        )

        addRenderableWidget(
            Checkbox.builder(Component.translatable("neko-translator.config.use_others"), font)
                .pos(right, panelTop + 42)
                .maxWidth(half)
                .selected(config.useOthers)
                .onValueChange { _, value -> config.useOthers = value; Neko.saveConfig() }
                .build()
        )

        addRenderableWidget(
            Checkbox.builder(Component.translatable("neko-translator.config.auto_translate"), font)
                .pos(left, panelTop + 64)
                .maxWidth(half)
                .selected(config.autoTranslate)
                .onValueChange { _, value -> config.autoTranslate = value; Neko.saveConfig() }
                .build()
        )

        addRenderableWidget(
            Checkbox.builder(Component.translatable("neko-translator.config.translate_displays"), font)
                .pos(right, panelTop + 64)
                .maxWidth(half)
                .selected(config.translateDisplays)
                .onValueChange { _, value -> config.translateDisplays = value; Neko.saveConfig() }
                .build()
        )

        addRenderableWidget(
            Checkbox.builder(Component.translatable("neko-translator.config.translate_titles"), font)
                .pos(left, panelTop + 84)
                .maxWidth(half)
                .selected(config.translateTitles)
                .onValueChange { _, value -> config.translateTitles = value; Neko.saveConfig() }
                .build()
        )

        addRenderableWidget(
            Checkbox.builder(Component.translatable("neko-translator.config.translate_bossbar"), font)
                .pos(right, panelTop + 84)
                .maxWidth(half)
                .selected(config.translateBossbar)
                .onValueChange { _, value -> config.translateBossbar = value; Neko.saveConfig() }
                .build()
        )

        addRenderableWidget(
            Checkbox.builder(Component.translatable("neko-translator.config.translate_scoreboard"), font)
                .pos(left, panelTop + 104)
                .maxWidth(half)
                .selected(config.translateScoreboard)
                .onValueChange { _, value -> config.translateScoreboard = value; Neko.saveConfig() }
                .build()
        )

        addRenderableWidget(
            Checkbox.builder(Component.translatable("neko-translator.config.translate_hovers"), font)
                .pos(right, panelTop + 104)
                .maxWidth(half)
                .selected(config.translateHovers)
                .onValueChange { _, value -> config.translateHovers = value; Neko.saveConfig() }
                .build()
        )

        addRenderableWidget(
            Checkbox.builder(Component.translatable("neko-translator.config.translate_advancements"), font)
                .pos(left, panelTop + 124)
                .maxWidth(half)
                .selected(config.translateAdvancements)
                .onValueChange { _, value -> config.translateAdvancements = value; Neko.saveConfig() }
                .build()
        )

        sendLanguageButton = addRenderableWidget(
            Button.builder(sendLanguageLabel(), Button.OnPress { cycleSendLanguage(1) })
                .bounds(left, panelTop + SEND_LANGUAGE_ROW, contentWidth, 18)
                .build()
        )
        cycleButtons[sendLanguageButton] = { cycleSendLanguage(-1) }

        val scriptBox = addRenderableWidget(
            Checkbox.builder(Component.translatable("neko-translator.config.script_skip"), font)
                .pos(left, panelTop + SCRIPT_ROW)
                .maxWidth(contentWidth)
                .selected(config.scriptSkip)
                .onValueChange { _, value -> config.scriptSkip = value; Neko.saveConfig() }
                .build()
        )
        scriptBox.active = ScriptSkip.supports(Neko.language())

        addRenderableWidget(
            Checkbox.builder(Component.translatable("neko-translator.config.font_fallback"), font)
                .pos(left, panelTop + FONT_ROW)
                .maxWidth(contentWidth)
                .selected(config.fontFallback)
                .onValueChange { _, value -> config.fontFallback = value; Neko.saveConfig() }
                .build()
        )

        addRenderableWidget(
            Checkbox.builder(Component.translatable("neko-translator.config.typewriter"), font)
                .pos(left, panelTop + TYPEWRITER_ROW)
                .maxWidth(contentWidth)
                .selected(config.typewriterCompat)
                .onValueChange { _, value -> config.typewriterCompat = value; Neko.saveConfig() }
                .build()
        )
    }

    private fun filtersTab(left: Int, contentWidth: Int) {
        val buttonX = left + contentWidth - FILTER_BUTTONS_WIDTH

        filterSearch = EditBox(
            font,
            left,
            panelTop + FILTER_SEARCH,
            contentWidth - FILTER_ADD_WIDTH - 4,
            18,
            Component.translatable("neko-translator.config.filter.search"),
        )
        filterSearch.setMaxLength(200)
        filterSearch.setHint(Component.translatable("neko-translator.config.filter.hint"))
        filterSearch.value = filterQuery
        filterSearch.setResponder { value ->
            filterQuery = value
            filterPage = 0
            refreshFilters()
        }
        addRenderableWidget(filterSearch)

        filterAdd = addRenderableWidget(
            Button.builder(Component.literal("+"), Button.OnPress { addFilterRule() })
                .bounds(left + contentWidth - FILTER_ADD_WIDTH, panelTop + FILTER_SEARCH, FILTER_ADD_WIDTH, 18)
                .build()
        )

        for (index in 0 until FILTER_ROWS) {
            val y = panelTop + FILTER_LIST_TOP + index * FILTER_ROW_HEIGHT

            rowEnable[index] = addRenderableWidget(
                Button.builder(Component.empty(), Button.OnPress { toggleFilterRow(index) })
                    .bounds(buttonX, y, FILTER_ENABLE_WIDTH, FILTER_BUTTON_HEIGHT)
                    .build()
            )
            val typeButton = addRenderableWidget(
                Button.builder(Component.empty(), Button.OnPress { cycleFilterRow(index) })
                    .bounds(buttonX + FILTER_ENABLE_WIDTH + 2, y, FILTER_TYPE_WIDTH, FILTER_BUTTON_HEIGHT)
                    .build()
            )
            rowType[index] = typeButton
            cycleButtons[typeButton] = { cycleFilterRow(index, -1) }
            rowDelete[index] = addRenderableWidget(
                Button.builder(Component.empty(), Button.OnPress { deleteFilterRow(index) })
                    .bounds(buttonX + FILTER_ENABLE_WIDTH + FILTER_TYPE_WIDTH + 4, y, FILTER_DELETE_WIDTH, FILTER_BUTTON_HEIGHT)
                    .build()
            )
        }

        filterPrev = addRenderableWidget(
            Button.builder(Component.literal("<"), Button.OnPress { turnFilterPage(-1) })
                .bounds(left + contentWidth - 42, panelTop + FILTER_PAGING, 20, 18)
                .build()
        )

        filterNext = addRenderableWidget(
            Button.builder(Component.literal(">"), Button.OnPress { turnFilterPage(1) })
                .bounds(left + contentWidth - 20, panelTop + FILTER_PAGING, 20, 18)
                .build()
        )

        refreshFilters()
    }

    /** Row widgets reused across pages */
    private fun refreshFilters() {
        val query = filterQuery.trim()
        visibleRules = Neko.config.filters.filter { query.isEmpty() || it.text.contains(query, ignoreCase = true) }
        filterPages = maxOf(1, (visibleRules.size + FILTER_ROWS - 1) / FILTER_ROWS)
        filterPage = filterPage.coerceIn(0, filterPages - 1)

        for (index in 0 until FILTER_ROWS) {
            val rule = visibleRules.getOrNull(filterPage * FILTER_ROWS + index)
            rowRules[index] = rule

            val enable = rowEnable[index] ?: continue
            val type = rowType[index] ?: continue
            val delete = rowDelete[index] ?: continue
            enable.visible = rule != null
            type.visible = rule != null
            delete.visible = rule != null
            if (rule == null) continue

            enable.message = Component.literal("E")
                .withStyle(Style.EMPTY.withColor(if (rule.enabled) ChatFormatting.GREEN else ChatFormatting.GRAY))
            enable.setTooltip(
                Tooltip.create(Component.translatable(if (rule.enabled) ENABLED_KEY else DISABLED_KEY))
            )
            type.message = Component.translatable(typeKey(rule.type))
            delete.message = Component.literal("X").withStyle(Style.EMPTY.withColor(ChatFormatting.RED))
            delete.setTooltip(Tooltip.create(Component.translatable(DELETE_KEY)))
        }

        filterAdd.active = filterSearch.value.isNotBlank()
        filterPrev.active = filterPage > 0
        filterNext.active = filterPage < filterPages - 1
    }

    private fun addFilterRule() {
        val text = filterSearch.value.trim()
        if (text.isEmpty()) return

        Neko.config.filters.add(FilterRule(text, FilterRule.CONTAINS, true))
        Neko.config.touchFilters()
        Neko.saveConfig()

        filterSearch.value = ""
        filterQuery = ""
        filterPage = (Neko.config.filters.size - 1) / FILTER_ROWS
        refreshFilters()
    }

    private fun toggleFilterRow(index: Int) {
        val rule = rowRules[index] ?: return
        rule.enabled = !rule.enabled
        Neko.config.touchFilters()
        Neko.saveConfig()
        refreshFilters()
    }

    private fun cycleFilterRow(index: Int, step: Int = 1) {
        val rule = rowRules[index] ?: return
        rule.type = FilterRule.TYPES[(FilterRule.TYPES.indexOf(rule.type) + step).mod(FilterRule.TYPES.size)]
        Neko.config.touchFilters()
        Neko.saveConfig()
        refreshFilters()
    }

    private fun deleteFilterRow(index: Int) {
        val rule = rowRules[index] ?: return
        Neko.config.filters.remove(rule)
        Neko.config.touchFilters()
        Neko.saveConfig()
        refreshFilters()
    }

    private fun turnFilterPage(delta: Int) {
        filterPage = (filterPage + delta).coerceIn(0, filterPages - 1)
        refreshFilters()
    }

    private fun typeKey(type: String): String = when (type) {
        FilterRule.EXACT -> "neko-translator.config.filter.type.exact"
        FilterRule.REGEX -> "neko-translator.config.filter.type.regex"
        else -> "neko-translator.config.filter.type.contains"
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        val left = panelLeft
        val top = panelTop
        val right = panelLeft + panelWidth
        val bottom = panelTop + PANEL_HEIGHT

        graphics.fill(left - 2, top - 2, right + 2, bottom + 2, 0x70000000)
        graphics.fill(left, top, right, bottom, 0xF0181818.toInt())
        graphics.fill(left, top, right, top + 1, 0xFF3A3A3A.toInt())
        graphics.fill(left, bottom - 1, right, bottom, 0xFF3A3A3A.toInt())

        super.extractRenderState(graphics, mouseX, mouseY, partialTick)

        graphics.text(font, title, left + 12, top + 6, 0xFFFFFFFF.toInt())

        if (tab == Tab.MODEL) {
            graphics.text(font, Component.translatable("neko-translator.config.api_base"), left + 12, top + FIELD_API_BASE - LABEL_OFFSET, 0xFFAAAAAA.toInt())
            graphics.text(font, Component.translatable("neko-translator.config.api_key"), left + 12, top + FIELD_API_KEY - LABEL_OFFSET, 0xFFAAAAAA.toInt())
            graphics.text(font, Component.translatable("neko-translator.config.model"), left + 12, top + FIELD_MODEL - LABEL_OFFSET, 0xFFAAAAAA.toInt())
            status?.let { graphics.text(font, it.toComponent(), left + 12, top + 245, 0xFF888888.toInt()) }
        } else if (tab == Tab.FILTERS) {
            drawFilters(graphics, panelLeft + 12, panelWidth - 24)
        } else if (!ScriptSkip.supports(Neko.language())) {
            graphics.text(
                font,
                Component.translatable("neko-translator.config.script_skip.unsupported"),
                left + 12,
                top + TYPEWRITER_ROW + 20,
                0xFF888888.toInt(),
            )
        }
    }

    private fun drawFilters(graphics: GuiGraphicsExtractor, left: Int, contentWidth: Int) {
        val width = contentWidth - FILTER_BUTTONS_WIDTH - 8

        for (index in 0 until FILTER_ROWS) {
            val rule = rowRules[index] ?: continue
            val y = panelTop + FILTER_LIST_TOP + index * FILTER_ROW_HEIGHT + 5
            val label = if (font.width(rule.text) > width) {
                font.plainSubstrByWidth(rule.text, width - 6) + "…"
            } else {
                rule.text
            }
            val color = when {
                Filters.invalid(rule) -> 0xFFFF6666.toInt()
                !rule.enabled -> 0xFF777777.toInt()
                else -> 0xFFDDDDDD.toInt()
            }
            graphics.text(font, Component.literal(label), left + 4, y, color)
        }

        if (visibleRules.isEmpty()) {
            graphics.text(
                font,
                Component.translatable("neko-translator.config.filter.empty"),
                left + 4,
                panelTop + FILTER_LIST_TOP + 4,
                0xFF888888.toInt(),
            )
        }

        val page = "${filterPage + 1}/$filterPages"
        graphics.text(
            font,
            Component.literal(page),
            left + contentWidth - 48 - font.width(page),
            panelTop + FILTER_PAGING + 5,
            0xFFAAAAAA.toInt(),
        )
    }

    override fun isPauseScreen(): Boolean = false

    override fun onClose() {
        applyEditors()
        Neko.saveConfig(immediate = true)
        minecraft.gui.setScreen(parent)
    }

    private fun applyEditors() {
        if (this::baseUrlBox.isInitialized) Neko.config.apiBaseUrl = baseUrlBox.value.trim()
        if (this::apiKeyBox.isInitialized) Neko.config.apiKey = apiKeyBox.value.trim()
    }

    private fun openModelScreen() {
        applyEditors()
        Neko.saveConfig(immediate = true)
        minecraft.gui.setScreen(ModelSelectScreen(parent))
    }

    private fun refreshModels() {
        applyEditors()
        status = NekoText.of("neko-translator.status.fetching")
        val baseUrl = Neko.config.apiBaseUrl
        val apiKey = Neko.config.apiKey

        Neko.executor.execute {
            val message = try {
                val models = Neko.http.listModels(baseUrl, apiKey)
                Neko.availableModels = models
                if (Neko.config.model.isBlank() && models.isNotEmpty()) Neko.config.model = models.first()
                NekoText.of("neko-translator.status.fetched", models.size)
            } catch (t: Throwable) {
                NekoLog.warn("Model list request failed: ${t.message}")
                if (t is TranslationException) t.text else NekoText.of("neko-translator.status.failed")
            }

            net.minecraft.client.Minecraft.getInstance().execute {
                status = message
                if (minecraft.gui.screen() === this && this::modelButton.isInitialized) {
                    modelButton.message = modelLabel()
                }
            }
        }
    }

    private fun modelLabel(): Component {
        val model = Neko.config.model
        return if (model.isBlank()) {
            Component.translatable("neko-translator.config.model_none")
        } else {
            Component.literal(model)
        }
    }

    private fun languageLabel(): Component {
        val code = Neko.config.targetLanguage
        return if (code == LanguageNames.AUTO) {
            Component.translatable("neko-translator.config.language.auto", Neko.language())
        } else {
            Component.translatable(
                "neko-translator.config.language",
                Component.literal(LanguageNames.nativeName(code)),
            )
        }
    }

    private fun thinkingLabel(): Component = Component.translatable(
        "neko-translator.config.thinking",
        Component.literal(Neko.config.reasoningEffort),
    )

    private fun sendThinkingLabel(): Component = Component.translatable(
        "neko-translator.config.send_thinking",
        Component.literal(Neko.config.sendReasoningEffort),
    )

    private fun sendLanguageLabel(): Component {
        val code = Neko.config.sendLanguage
        return if (code == LanguageNames.AUTO) {
            Component.translatable(
                "neko-translator.config.send_language.auto",
                minecraft.options.languageCode.lowercase(),
            )
        } else {
            Component.translatable(
                "neko-translator.config.send_language",
                Component.literal(LanguageNames.nativeName(code)),
            )
        }
    }

    private fun cycleThinking(step: Int) {
        val levels = NekoConfig.REASONING_LEVELS
        Neko.config.reasoningEffort = levels[(levels.indexOf(Neko.config.reasoningEffort) + step).mod(levels.size)]
        thinkingButton.message = thinkingLabel()
        Neko.saveConfig()
    }

    private fun cycleSendThinking(step: Int) {
        val levels = NekoConfig.REASONING_LEVELS
        Neko.config.sendReasoningEffort =
            levels[(levels.indexOf(Neko.config.sendReasoningEffort) + step).mod(levels.size)]
        sendThinkingButton.message = sendThinkingLabel()
        Neko.saveConfig()
    }

    private fun cycleSendLanguage(step: Int) {
        val current = Neko.config.sendLanguage
        Neko.config.sendLanguage = if (step > 0) LanguageNames.next(current) else LanguageNames.previous(current)
        sendLanguageButton.message = sendLanguageLabel()
        Neko.saveConfig()
    }

    private fun cycleLanguage(step: Int) {
        val current = Neko.config.targetLanguage
        Neko.config.targetLanguage = if (step > 0) LanguageNames.next(current) else LanguageNames.previous(current)
        Neko.saveConfig()
        rebuildWidgets()
    }

    companion object {
        private const val PANEL_HEIGHT = 280
        private const val TAB_WIDTH = 62
        private const val TAB_HEIGHT = 20
        private const val TAB_GAP = 6
        private const val TAB_SPACING = 4
        private const val TAB_TOP = 20

        private const val FIELD_API_BASE = 30
        private const val FIELD_API_KEY = 63
        private const val FIELD_MODEL = 96
        private const val FIELD_THINKING = 117
        private const val FIELD_SEND_THINKING = 138
        private const val LABEL_OFFSET = 10

        private const val SEND_LANGUAGE_ROW = 146
        private const val SCRIPT_ROW = 168
        private const val FONT_ROW = 190
        private const val TYPEWRITER_ROW = 212

        private const val FILTER_ROWS = 7
        private const val FILTER_SEARCH = 24
        private const val FILTER_LIST_TOP = 48
        private const val FILTER_ROW_HEIGHT = 22
        private const val FILTER_BUTTON_HEIGHT = 18
        private const val FILTER_PAGING = 232
        private const val FILTER_ENABLE_WIDTH = 20
        private const val FILTER_TYPE_WIDTH = 34
        private const val FILTER_DELETE_WIDTH = 20
        private const val FILTER_ADD_WIDTH = 20
        private const val FILTER_BUTTONS_WIDTH = FILTER_ENABLE_WIDTH + FILTER_TYPE_WIDTH + FILTER_DELETE_WIDTH + 4

        private const val ENABLED_KEY = "neko-translator.config.filter.enabled"
        private const val DISABLED_KEY = "neko-translator.config.filter.disabled"
        private const val DELETE_KEY = "neko-translator.config.filter.delete"
    }
}

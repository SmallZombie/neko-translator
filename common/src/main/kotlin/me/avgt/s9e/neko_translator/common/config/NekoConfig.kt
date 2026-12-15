package me.avgt.s9e.neko_translator.common.config

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

class NekoConfig {
    @Volatile
    var enabled: Boolean = true

    @Volatile
    var apiBaseUrl: String = ""

    @Volatile
    var model: String = ""

    @Volatile
    var apiKey: String = ""

    /** Let others translate via this client */
    @Volatile
    var allowOthers: Boolean = false

    /** Linked players instead of local API */
    @Volatile
    var useOthers: Boolean = false

    @Volatile
    var autoTranslate: Boolean = false

    /** Title/subtitle/action bar; no per-surface toggle */
    @Volatile
    var translateTitles: Boolean = false

    /** Boss bars; follow [autoTranslate] + bossbar key */
    @Volatile
    var translateBossbar: Boolean = false

    @Volatile
    var translateDisplays: Boolean = false

    /** Sidebar; independent of [autoTranslate] */
    @Volatile
    var translateScoreboard: Boolean = false

    @Volatile
    var translateHovers: Boolean = true

    /** Screen, tooltips, toast */
    @Volatile
    var translateAdvancements: Boolean = true

    /** Skip text already in target language; only some tables */
    @Volatile
    var scriptSkip: Boolean = true

    /** Missing glyphs fall back to default font; all rendered text */
    @Volatile
    var fontFallback: Boolean = true

    @Volatile
    var typewriterCompat: Boolean = false

    @Volatile
    var targetLanguage: String = AUTO_LANGUAGE

    @Volatile
    var sendLanguage: String = AUTO_LANGUAGE

    /** [REASONING_LEVELS] entry; sent as reasoning_effort */
    @Volatile
    var reasoningEffort: String = "none"

    @Volatile
    var sendReasoningEffort: String = "low"

    val allowed: LinkedHashMap<UUID, String> = LinkedHashMap()

    val linked: LinkedHashMap<UUID, String> = LinkedHashMap()

    /** Matched text waits for a manual request */
    val filters: MutableList<FilterRule> = ArrayList()

    /** Bumped on filter edit; compiled rules/caches follow */
    @Volatile
    var filtersRevision: Int = 0
        private set

    fun touchFilters() {
        filtersRevision++
    }

    fun hasLocalApi(): Boolean = apiBaseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()

    fun language(autoLanguage: String): String =
        if (targetLanguage == AUTO_LANGUAGE) autoLanguage else targetLanguage

    fun sendLanguage(autoLanguage: String): String =
        if (sendLanguage == AUTO_LANGUAGE) autoLanguage else sendLanguage

    fun toJson(): JsonObject {
        val root = JsonObject()
        root.addProperty("version", 1)
        root.addProperty("enabled", enabled)
        root.addProperty("apiBaseUrl", apiBaseUrl)
        root.addProperty("model", model)
        root.addProperty("apiKey", apiKey)
        root.addProperty("allowOthers", allowOthers)
        root.addProperty("useOthers", useOthers)
        root.addProperty("autoTranslate", autoTranslate)
        root.addProperty("translateTitles", translateTitles)
        root.addProperty("translateBossbar", translateBossbar)
        root.addProperty("translateDisplays", translateDisplays)
        root.addProperty("translateScoreboard", translateScoreboard)
        root.addProperty("translateHovers", translateHovers)
        root.addProperty("translateAdvancements", translateAdvancements)
        root.addProperty("scriptSkip", scriptSkip)
        root.addProperty("fontFallback", fontFallback)
        root.addProperty("typewriterCompat", typewriterCompat)
        root.addProperty("targetLanguage", targetLanguage)
        root.addProperty("sendLanguage", sendLanguage)
        root.addProperty("reasoningEffort", reasoningEffort)
        root.addProperty("sendReasoningEffort", sendReasoningEffort)
        root.add("allowed", playersToJson(allowed))
        root.add("linked", playersToJson(linked))
        root.add("filters", filtersToJson(filters))
        return root
    }

    fun applyJson(root: JsonObject) {
        enabled = root.bool("enabled", true)
        apiBaseUrl = root.string("apiBaseUrl", "")
        model = root.string("model", "")
        apiKey = root.string("apiKey", "")
        allowOthers = root.bool("allowOthers", false)
        useOthers = root.bool("useOthers", false)
        autoTranslate = root.bool("autoTranslate", false)
        translateTitles = root.bool("translateTitles", false)
        translateBossbar = root.bool("translateBossbar", false)
        translateDisplays = root.bool("translateDisplays", false)
        translateScoreboard = root.bool("translateScoreboard", false)
        translateHovers = root.bool("translateHovers", true)
        translateAdvancements = root.bool("translateAdvancements", true)
        scriptSkip = root.bool("scriptSkip", true)
        fontFallback = root.bool("fontFallback", true)
        typewriterCompat = root.bool("typewriterCompat", false)
        targetLanguage = root.string("targetLanguage", AUTO_LANGUAGE)
        sendLanguage = root.string("sendLanguage", AUTO_LANGUAGE)
        reasoningEffort = root.string("reasoningEffort", "none")
        sendReasoningEffort = root.string("sendReasoningEffort", "low")
        // legacy "off"
        if (reasoningEffort == "off") reasoningEffort = "none"
        playersFromJson(root.getAsJsonArray("allowed"), allowed)
        playersFromJson(root.getAsJsonArray("linked"), linked)
        filtersFromJson(root.getAsJsonArray("filters"), filters)
        touchFilters()
    }

    companion object {
        const val AUTO_LANGUAGE = "auto"

        val REASONING_LEVELS = listOf("none", "minimal", "low", "medium", "high", "xhigh", "max")

        fun load(path: Path): NekoConfig {
            val config = NekoConfig()
            if (!Files.isRegularFile(path)) return config

            try {
                val text = Files.readString(path)
                val parsed = JsonParser.parseString(text)
                if (parsed.isJsonObject) config.applyJson(parsed.asJsonObject)
            } catch (t: Throwable) {
                NekoConfigLog.warn("Failed to read $path: ${t.message}")
            }

            return config
        }

        fun save(path: Path, config: NekoConfig) {
            try {
                Files.createDirectories(path.parent)
                val tmp = path.resolveSibling(path.fileName.toString() + ".tmp")
                Files.writeString(tmp, config.toJson().toString())
                Files.move(tmp, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            } catch (t: Throwable) {
                NekoConfigLog.warn("Failed to write $path: ${t.message}")
            }
        }

        private fun playersToJson(players: Map<UUID, String>): JsonArray {
            val array = JsonArray()
            players.forEach { (uuid, name) ->
                val entry = JsonObject()
                entry.addProperty("uuid", uuid.toString())
                entry.addProperty("name", name)
                array.add(entry)
            }
            return array
        }

        private fun playersFromJson(array: JsonArray?, target: MutableMap<UUID, String>) {
            target.clear()
            if (array == null) return

            for (element in array) {
                if (!element.isJsonObject) continue
                val obj = element.asJsonObject
                val uuid = try {
                    UUID.fromString(obj.string("uuid", ""))
                } catch (t: Throwable) {
                    null
                } ?: continue
                target[uuid] = obj.string("name", uuid.toString().substring(0, 8))
            }
        }

        private fun filtersToJson(rules: List<FilterRule>): JsonArray {
            val array = JsonArray()
            for (rule in rules) {
                val entry = JsonObject()
                entry.addProperty("text", rule.text)
                entry.addProperty("type", rule.type)
                entry.addProperty("enabled", rule.enabled)
                array.add(entry)
            }
            return array
        }

        private fun filtersFromJson(array: JsonArray?, target: MutableList<FilterRule>) {
            target.clear()
            if (array == null) return

            for (element in array) {
                if (!element.isJsonObject) continue
                val obj = element.asJsonObject
                val text = obj.string("text", "").trim()
                if (text.isEmpty()) continue
                val type = obj.string("type", FilterRule.CONTAINS)
                    .takeIf { it in FilterRule.TYPES } ?: FilterRule.CONTAINS
                target.add(FilterRule(text, type, obj.bool("enabled", true)))
            }
        }
    }
}

internal object NekoConfigLog {
    private val logger = org.slf4j.LoggerFactory.getLogger("neko-translator")

    fun warn(message: String) = logger.warn(message)
}

internal fun JsonObject.string(key: String, fallback: String): String {
    val element = this.get(key) ?: return fallback
    return if (element.isJsonPrimitive) element.asString else fallback
}

internal fun JsonObject.bool(key: String, fallback: Boolean): Boolean {
    val element = this.get(key) ?: return fallback
    return if (element.isJsonPrimitive && element.asJsonPrimitive.isBoolean) element.asBoolean else fallback
}

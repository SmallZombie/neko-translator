package me.avgt.s9e.common.config

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

/** Local client settings; the API key never leaves this file. */
class NekoConfig {
    /** Master switch for [T] and auto translation. */
    @Volatile
    var enabled: Boolean = true

    @Volatile
    var apiBaseUrl: String = ""

    @Volatile
    var model: String = ""

    @Volatile
    var apiKey: String = ""

    /** Allow other players to translate through this client. */
    @Volatile
    var allowOthers: Boolean = false

    /** Use linked players instead of the local API. */
    @Volatile
    var useOthers: Boolean = false

    @Volatile
    var autoTranslate: Boolean = false

    /** Title/subtitle/action bar; cannot be toggled individually. */
    @Volatile
    var translateTitles: Boolean = false

    /** Boss bars; follow [autoTranslate] and the bossbar key. */
    @Volatile
    var translateBossbar: Boolean = false

    @Volatile
    var translateDisplays: Boolean = false

    /** Sidebar scoreboard; independent of [autoTranslate]. */
    @Volatile
    var translateScoreboard: Boolean = false

    /** Hover text; translated while shown. */
    @Volatile
    var translateHovers: Boolean = true

    /** Advancement screen, tooltips and toast. */
    @Volatile
    var translateAdvancements: Boolean = true

    /** Skip texts that are already written in the target language; only some languages have a table. */
    @Volatile
    var scriptSkip: Boolean = true

    @Volatile
    var targetLanguage: String = AUTO_LANGUAGE

    /** One of [REASONING_LEVELS]; sent as `reasoning_effort`. */
    @Volatile
    var reasoningEffort: String = "none"

    val allowed: LinkedHashMap<UUID, String> = LinkedHashMap()

    val linked: LinkedHashMap<UUID, String> = LinkedHashMap()

    fun hasLocalApi(): Boolean = apiBaseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()

    fun language(autoLanguage: String): String =
        if (targetLanguage == AUTO_LANGUAGE) autoLanguage else targetLanguage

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
        root.addProperty("targetLanguage", targetLanguage)
        root.addProperty("reasoningEffort", reasoningEffort)
        root.add("allowed", playersToJson(allowed))
        root.add("linked", playersToJson(linked))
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
        targetLanguage = root.string("targetLanguage", AUTO_LANGUAGE)
        reasoningEffort = root.string("reasoningEffort", "none")
        // old configs spelled "none" as "off"
        if (reasoningEffort == "off") reasoningEffort = "none"
        playersFromJson(root.getAsJsonArray("allowed"), allowed)
        playersFromJson(root.getAsJsonArray("linked"), linked)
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

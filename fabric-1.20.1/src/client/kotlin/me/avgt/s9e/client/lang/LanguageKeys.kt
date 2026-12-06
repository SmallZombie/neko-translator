package me.avgt.s9e.client.lang

import me.avgt.s9e.common.log.NekoLog
import net.minecraft.client.Minecraft
import net.minecraft.locale.Language
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentContents
import net.minecraft.network.chat.contents.LiteralContents
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager

/** Keys the client language really defines; vanilla's `en_us` fallback hides that. */
object LanguageKeys {
    @Volatile
    private var keys: Set<String> = emptySet()

    /** Bumped on reload; caches compare it. */
    @Volatile
    var generation: Int = 0
        private set

    /** Indexes `assets/<namespace>/lang/<code>.json` for every namespace the packs provide. */
    fun reload(resourceManager: ResourceManager, languageCode: String) {
        val loaded = HashSet<String>()
        val path = "lang/$languageCode.json"

        for (namespace in resourceManager.namespaces) {
            val id = ResourceLocation(namespace, path)
            for (resource in resourceManager.getResourceStack(id)) {
                try {
                    resource.open().use { stream ->
                        Language.loadFromJson(stream) { key, _ -> loaded.add(key) }
                    }
                } catch (t: Throwable) {
                    NekoLog.warn("Failed to read language file $id: ${t.message}")
                }
            }
        }

        keys = loaded
        generation++
        NekoLog.info("Indexed ${loaded.size} keys for client language $languageCode")
    }

    fun isLocalized(key: String): Boolean = keys.contains(key)

    fun clientLanguage(): String = Minecraft.getInstance().options.languageCode.lowercase()

    /** True when text is still outside the client language. */
    fun hasForeignText(component: Component): Boolean {
        when (val contents = component.contents) {
            is TranslatableContents -> {
                if (!isLocalized(contents.key)) return true
                for (arg in contents.args) {
                    if (arg is Component && hasForeignText(arg)) return true
                }
            }

            is LiteralContents -> if (contents.text().any { it.isLetter() }) return true

            // `Component.empty()` has no text of its own; judge its children
            ComponentContents.EMPTY -> Unit

            // score/selector/keybind/NBT text is never in a language file
            else -> if (component.string.any { it.isLetter() }) return true
        }

        for (sibling in component.siblings) {
            if (hasForeignText(sibling)) return true
        }

        return false
    }
}

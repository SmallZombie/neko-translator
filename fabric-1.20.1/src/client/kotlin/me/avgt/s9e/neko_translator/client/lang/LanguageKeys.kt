package me.avgt.s9e.neko_translator.client.lang

import me.avgt.s9e.neko_translator.client.chat.StyledText
import me.avgt.s9e.neko_translator.common.log.NekoLog
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.locale.Language
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentContents
import net.minecraft.network.chat.contents.LiteralContents
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager

/** Keys the client language really defines; vanilla en_us fallback hides gaps */
object LanguageKeys {
    @Volatile
    private var keys: Set<String> = emptySet()

    private val modNames: Set<String> by lazy {
        buildSet {
            for (mod in FabricLoader.getInstance().allMods) {
                add(mod.metadata.name)
                add(mod.metadata.id)
            }
        }
    }

    /** Bumped on reload; caches compare it */
    @Volatile
    var generation: Int = 0
        private set

    /** Index assets/<namespace>/lang/<code>.json in every namespace */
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

    /** Mod-name tooltip labels are metadata, not item content */
    fun isModName(text: String): Boolean = text in modNames

    fun clientLanguage(): String = Minecraft.getInstance().options.languageCode.lowercase()

    /** Text still outside the client language */
    fun hasForeignText(component: Component): Boolean {
        when (val contents = component.contents) {
            is TranslatableContents -> {
                if (!isLocalized(contents.key)) return true
                for (arg in contents.args) {
                    if (arg is Component && hasForeignText(arg)) return true
                }
            }

            is LiteralContents -> if (StyledText.clean(contents.text()).isNotEmpty()) return true

            // empty component has no text; judge children
            ComponentContents.EMPTY -> Unit

            // score/selector/keybind/NBT text isn't localized
            else -> if (StyledText.clean(component.string).isNotEmpty()) return true
        }

        for (sibling in component.siblings) {
            if (hasForeignText(sibling)) return true
        }

        return false
    }
}

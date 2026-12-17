package me.avgt.s9e.neko_translator.client.compat

import com.terraformersmc.modmenu.api.ConfigScreenFactory
import com.terraformersmc.modmenu.api.ModMenuApi
import me.avgt.s9e.neko_translator.client.gui.ConfigScreen

class ModMenuIntegration : ModMenuApi {
    override fun getModConfigScreenFactory(): ConfigScreenFactory<ConfigScreen> =
        ConfigScreenFactory { parent -> ConfigScreen(parent) }
}

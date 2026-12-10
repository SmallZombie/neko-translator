package me.avgt.s9e.client.compat

import com.terraformersmc.modmenu.api.ConfigScreenFactory
import com.terraformersmc.modmenu.api.ModMenuApi
import me.avgt.s9e.client.gui.ConfigScreen

/** Mod Menu entrypoint: its config button opens the settings page. */
class ModMenuIntegration : ModMenuApi {
    override fun getModConfigScreenFactory(): ConfigScreenFactory<ConfigScreen> =
        ConfigScreenFactory { parent -> ConfigScreen(parent) }
}

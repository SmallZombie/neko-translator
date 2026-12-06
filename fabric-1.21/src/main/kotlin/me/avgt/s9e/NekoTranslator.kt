package me.avgt.s9e

import me.avgt.s9e.net.ServerRelay
import net.fabricmc.api.ModInitializer
import net.minecraft.resources.ResourceLocation
import org.slf4j.LoggerFactory

object NekoTranslator : ModInitializer {
	const val MOD_ID: String = "neko-translator"

	private val LOGGER = LoggerFactory.getLogger(MOD_ID)

	override fun onInitialize() {
		// registers relay payloads and installs the server relay; payloads stay opaque
		ServerRelay.register()

		LOGGER.info("Neko Translator relay ready")
	}

	fun id(path: String): ResourceLocation
		= ResourceLocation.fromNamespaceAndPath(MOD_ID, path)
}

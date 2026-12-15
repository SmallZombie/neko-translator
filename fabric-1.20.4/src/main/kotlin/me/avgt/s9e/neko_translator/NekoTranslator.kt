package me.avgt.s9e.neko_translator

import me.avgt.s9e.neko_translator.net.ServerRelay
import net.fabricmc.api.ModInitializer
import net.minecraft.resources.ResourceLocation
import org.slf4j.LoggerFactory

object NekoTranslator : ModInitializer {
	const val MOD_ID: String = "neko-translator"

	private val LOGGER = LoggerFactory.getLogger(MOD_ID)

	override fun onInitialize() {
		// payloads stay opaque; relay only forwards bytes
		ServerRelay.register()

		LOGGER.info("Neko Translator relay ready")
	}

	fun id(path: String): ResourceLocation = ResourceLocation(MOD_ID, path)
}

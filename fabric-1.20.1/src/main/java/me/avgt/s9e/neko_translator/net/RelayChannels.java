package me.avgt.s9e.neko_translator.net;

import net.minecraft.resources.ResourceLocation;

/** Channel ids; server only forwards */
public final class RelayChannels {
	private RelayChannels() {
	}

	/** Well below packet limit */
	public static final int MAX_DATA = 16384;

	public static final ResourceLocation TO_SERVER = new ResourceLocation("neko-translator", "relay_c2s");
	public static final ResourceLocation TO_CLIENT = new ResourceLocation("neko-translator", "relay_s2c");
	public static final ResourceLocation STATUS = new ResourceLocation("neko-translator", "relay_status");
}

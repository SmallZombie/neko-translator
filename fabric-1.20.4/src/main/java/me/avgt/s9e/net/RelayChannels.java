package me.avgt.s9e.net;

import net.minecraft.resources.ResourceLocation;

/** Relay channel ids; the server only forwards opaque bytes. */
public final class RelayChannels {
	private RelayChannels() {
	}

	/** Stays well below packet limits. */
	public static final int MAX_DATA = 16384;

	public static final ResourceLocation TO_SERVER = new ResourceLocation("neko-translator", "relay_c2s");
	public static final ResourceLocation TO_CLIENT = new ResourceLocation("neko-translator", "relay_s2c");
	public static final ResourceLocation STATUS = new ResourceLocation("neko-translator", "relay_status");
}

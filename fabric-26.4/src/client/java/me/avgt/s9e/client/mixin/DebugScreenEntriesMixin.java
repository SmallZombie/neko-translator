package me.avgt.s9e.client.mixin;

import me.avgt.s9e.client.debug.NekoDebugEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.core.WritableRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds our entries to the debug screen registry. */
@Mixin(DebugScreenEntries.class)
public abstract class DebugScreenEntriesMixin {
	@Inject(method = "bootstrap", at = @At("TAIL"))
	private static void neko$registerEntries(final WritableRegistry<DebugScreenEntry> registry, final CallbackInfo info) {
		NekoDebugEntries.registerEntries(registry);
	}
}

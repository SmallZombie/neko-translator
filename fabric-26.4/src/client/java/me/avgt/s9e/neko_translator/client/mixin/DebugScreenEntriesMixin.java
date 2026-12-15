package me.avgt.s9e.neko_translator.client.mixin;

import me.avgt.s9e.neko_translator.client.debug.NekoDebugEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.core.WritableRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DebugScreenEntries.class)
public abstract class DebugScreenEntriesMixin {
	@Inject(method = "bootstrap", at = @At("TAIL"))
	private static void neko$registerEntries(final WritableRegistry<DebugScreenEntry> registry, final CallbackInfo info) {
		NekoDebugEntries.registerEntries(registry);
	}
}

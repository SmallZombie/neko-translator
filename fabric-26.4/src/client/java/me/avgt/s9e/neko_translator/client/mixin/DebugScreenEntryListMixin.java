package me.avgt.s9e.neko_translator.client.mixin;

import me.avgt.s9e.neko_translator.client.debug.NekoDebugEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntryList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DebugScreenEntryList.class)
public abstract class DebugScreenEntryListMixin {
	@Inject(method = "rebuildCurrentList", at = @At("TAIL"))
	private void neko$syncRequestLogging(final CallbackInfo info) {
		NekoDebugEntries.syncRequestLogging((DebugScreenEntryList) (Object) this);
	}
}

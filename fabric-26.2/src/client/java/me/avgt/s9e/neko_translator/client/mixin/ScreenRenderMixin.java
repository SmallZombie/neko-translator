package me.avgt.s9e.neko_translator.client.mixin;

import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs before widgets draw; finished translations land this frame */
@Mixin(Screen.class)
public abstract class ScreenRenderMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void neko$dialogFrame(
			final GuiGraphicsExtractor graphics,
			final int mouseX,
			final int mouseY,
			final float partialTick,
			final CallbackInfo callbackInfo) {
		if ((Object) this instanceof DialogScreen<?> screen) {
			NekoTranslatorClient.onDialogFrame(screen);
		}
	}
}

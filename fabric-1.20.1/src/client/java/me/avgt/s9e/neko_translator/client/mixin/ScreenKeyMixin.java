package me.avgt.s9e.neko_translator.client.mixin;

import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vanilla only feeds key mappings while no screen is open */
@Mixin(Screen.class)
public abstract class ScreenKeyMixin {
	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void neko$screenKeyPressed(
			final int keyCode,
			final int scanCode,
			final int modifiers,
			final CallbackInfoReturnable<Boolean> callbackInfo) {
		if (NekoTranslatorClient.onItemKeyPress((Screen) (Object) this, keyCode, scanCode)) {
			callbackInfo.setReturnValue(true);
			return;
		}

		if (NekoTranslatorClient.onAdvancementKeyPress((Screen) (Object) this, keyCode, scanCode)) {
			callbackInfo.setReturnValue(true);
		}
	}
}
package me.avgt.s9e.client.mixin;

import me.avgt.s9e.client.NekoTranslatorClient;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// screens see presses only; track release to tell auto-repeat apart
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
	@Inject(method = "keyPress", at = @At("HEAD"))
	private void neko$keyReleased(final long handle, final int action, final KeyEvent event, final CallbackInfo callbackInfo) {
		if (action == 0) {
			NekoTranslatorClient.onItemKeyRelease(event);
			NekoTranslatorClient.onAdvancementKeyRelease(event);
		}
	}
}

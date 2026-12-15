package me.avgt.s9e.neko_translator.client.mixin;

import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// screens only see presses; track release to filter auto-repeat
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

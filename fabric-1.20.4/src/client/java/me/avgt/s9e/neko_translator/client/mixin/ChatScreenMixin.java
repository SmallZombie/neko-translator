package me.avgt.s9e.neko_translator.client.mixin;

import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
	@Inject(method = "handleChatInput", at = @At("HEAD"), cancellable = true)
	private void neko$handleChatInput(final String message, final boolean addToHistory, final CallbackInfoReturnable<Boolean> callback) {
		if (message == null) return;

		ChatScreen screen = (ChatScreen) (Object) this;
		String normalized = screen.normalizeChatMessage(message);
		if (!NekoTranslatorClient.shouldInterceptSend(normalized)) return;

		callback.setReturnValue(true);
		NekoTranslatorClient.onSendMessage(normalized, addToHistory);
	}
}

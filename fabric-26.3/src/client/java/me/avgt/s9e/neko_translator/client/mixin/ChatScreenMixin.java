package me.avgt.s9e.neko_translator.client.mixin;

import java.util.Optional;

import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import me.avgt.s9e.neko_translator.client.chat.ChatTranslator;
import me.avgt.s9e.neko_translator.client.chat.SendTranslator;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Intercept send translation and marker clicks; never reach the server */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
	@Inject(method = "handleChatInput", at = @At("HEAD"), cancellable = true)
	private void neko$handleChatInput(final String message, final boolean addToHistory, final CallbackInfo callback) {
		if (message == null) return;

		ChatScreen screen = (ChatScreen) (Object) this;
		String normalized = screen.normalizeChatMessage(message);
		if (!NekoTranslatorClient.shouldInterceptSend(normalized)) return;

		callback.cancel();
		NekoTranslatorClient.onSendMessage(normalized, addToHistory);
	}

	@Inject(method = "handleComponentClicked", at = @At("HEAD"), cancellable = true)
	private void neko$handleComponentClicked(final Style style, final boolean allowInsertions, final CallbackInfoReturnable<Boolean> callback) {
		if (style == null) return;

		ClickEvent event = style.getClickEvent();
		if (!(event instanceof ClickEvent.Custom custom)) return;

		Identifier clickId = custom.id();
		boolean translateClick = clickId.equals(ChatTranslator.TRANSLATE_CLICK_ID);
		boolean sendMarkerClick = clickId.equals(SendTranslator.SEND_MARKER_ID);
		boolean sendFillClick = clickId.equals(SendTranslator.SEND_FILL_ID);
		if (!translateClick && !sendMarkerClick && !sendFillClick) return;

		Optional<Tag> payload = custom.payload();
		if (payload.isEmpty() || !(payload.get() instanceof StringTag tag)) return;

		long id;
		try {
			id = Long.parseLong(tag.value());
		} catch (NumberFormatException ignored) {
			return;
		}

		if (translateClick) {
			NekoTranslatorClient.onMarkerClick(id);
		} else if (sendMarkerClick) {
			NekoTranslatorClient.onSendMarkerClick(id);
		} else {
			NekoTranslatorClient.onSendFillClick(id, (ChatScreen) (Object) this);
		}
		callback.setReturnValue(true);
		callback.cancel();
	}
}

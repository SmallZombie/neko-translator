package me.avgt.s9e.neko_translator.client.mixin;

import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import me.avgt.s9e.neko_translator.client.chat.ChatTranslator;
import me.avgt.s9e.neko_translator.client.chat.SendTranslator;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 1.21 has no custom click action: consume here */
@Mixin(Screen.class)
public abstract class ScreenClickMixin {
	@Inject(method = "handleComponentClicked", at = @At("HEAD"), cancellable = true)
	private void neko$handleMarkerClick(final Style style, final CallbackInfoReturnable<Boolean> callback) {
		if (style == null) return;

		ClickEvent event = style.getClickEvent();
		if (event == null || event.getAction() != ClickEvent.Action.RUN_COMMAND) return;

		String value = event.getValue();
		boolean translate = value.startsWith(ChatTranslator.CLICK_COMMAND);
		boolean sendMarker = value.startsWith(SendTranslator.SEND_MARKER_COMMAND);
		boolean sendFill = value.startsWith(SendTranslator.SEND_FILL_COMMAND);
		if (!translate && !sendMarker && !sendFill) return;

		String prefix = translate
				? ChatTranslator.CLICK_COMMAND
				: sendMarker ? SendTranslator.SEND_MARKER_COMMAND : SendTranslator.SEND_FILL_COMMAND;

		long id;
		try {
			id = Long.parseLong(value.substring(prefix.length()));
		} catch (NumberFormatException ignored) {
			return;
		}

		if (translate) {
			NekoTranslatorClient.onMarkerClick(id);
		} else if (sendMarker) {
			NekoTranslatorClient.onSendMarkerClick(id);
		} else {
			NekoTranslatorClient.onSendFillClick(id, (ChatScreen) (Object) this);
		}
		callback.setReturnValue(true);
	}
}

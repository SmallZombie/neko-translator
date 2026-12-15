package me.avgt.s9e.neko_translator.client.mixin;

import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.21.11 can't tell system chat from client text: skip by prefix */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
	private static final String ADD_MESSAGE =
			"addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V";

	@ModifyVariable(method = ADD_MESSAGE, at = @At("HEAD"), argsOnly = true, index = 1)
	private Component neko$decorate(final Component contents) {
		return NekoTranslatorClient.decorateChat(contents);
	}

	@Inject(method = ADD_MESSAGE, at = @At("TAIL"))
	private void neko$afterAdd(
			final Component contents,
			final MessageSignature signature,
			final GuiMessageTag tag,
			final CallbackInfo callbackInfo) {
		NekoTranslatorClient.afterChatAdd((ChatComponent) (Object) this);
	}
}

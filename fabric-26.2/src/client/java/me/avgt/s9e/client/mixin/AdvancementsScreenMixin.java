package me.avgt.s9e.client.mixin;

import me.avgt.s9e.client.NekoTranslatorClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the window title of the advancement screen with its translation and forgets the
 * advancement that was hovered in the previous frame.
 */
@Mixin(AdvancementsScreen.class)
public abstract class AdvancementsScreenMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void neko$beginFrame(
			final GuiGraphicsExtractor graphics,
			final int mouseX,
			final int mouseY,
			final float partialTick,
			final CallbackInfo callbackInfo) {
		NekoTranslatorClient.beginAdvancementFrame();
	}

	@ModifyArg(
			method = "extractWindow",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"
			),
			index = 1
	)
	private Component neko$translatedWindowTitle(final Component title) {
		return NekoTranslatorClient.advancementTitle(title);
	}
}

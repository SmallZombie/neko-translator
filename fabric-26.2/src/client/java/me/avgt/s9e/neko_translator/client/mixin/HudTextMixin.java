package me.avgt.s9e.neko_translator.client.mixin;

import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import me.avgt.s9e.neko_translator.client.hud.HudTextTranslator.Slot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Re-centred after marker */
@Mixin(Hud.class)
public abstract class HudTextMixin {
	@Redirect(
			method = "extractTitle",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;textWithBackdrop(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIII)V",
					ordinal = 0
			)
	)
	private void neko$translatedTitle(
			final GuiGraphicsExtractor graphics,
			final Font font,
			final Component text,
			final int x,
			final int y,
			final int width,
			final int color) {
		neko$draw(graphics, font, text, y, color, Slot.TITLE);
	}

	@Redirect(
			method = "extractTitle",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;textWithBackdrop(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIII)V",
					ordinal = 1
			)
	)
	private void neko$translatedSubtitle(
			final GuiGraphicsExtractor graphics,
			final Font font,
			final Component text,
			final int x,
			final int y,
			final int width,
			final int color) {
		neko$draw(graphics, font, text, y, color, Slot.SUBTITLE);
	}

	@Redirect(
			method = "extractOverlayMessage",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;textWithBackdrop(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIII)V"
			)
	)
	private void neko$translatedActionBar(
			final GuiGraphicsExtractor graphics,
			final Font font,
			final Component text,
			final int x,
			final int y,
			final int width,
			final int color) {
		neko$draw(graphics, font, text, y, color, Slot.ACTIONBAR);
	}

	private static void neko$draw(
			final GuiGraphicsExtractor graphics,
			final Font font,
			final Component text,
			final int y,
			final int color,
			final Slot slot) {
		Component shown = NekoTranslatorClient.hudText(text, slot);
		int shownWidth = font.width(shown);
		graphics.textWithBackdrop(font, shown, -shownWidth / 2, y, shownWidth, color);
	}
}

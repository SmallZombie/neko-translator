package me.avgt.s9e.neko_translator.client.mixin;

import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import me.avgt.s9e.neko_translator.client.hud.HudTextTranslator.Slot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Re-centred after marker */
@Mixin(Gui.class)
public abstract class HudTextMixin {
	@Redirect(
			method = "renderTitle",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphics;drawStringWithBackdrop(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIII)I",
					ordinal = 0
			)
	)
	private int neko$translatedTitle(
			final GuiGraphics graphics,
			final Font font,
			final Component text,
			final int x,
			final int y,
			final int width,
			final int color) {
		return neko$draw(graphics, font, text, y, color, Slot.TITLE);
	}

	@Redirect(
			method = "renderTitle",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphics;drawStringWithBackdrop(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIII)I",
					ordinal = 1
			)
	)
	private int neko$translatedSubtitle(
			final GuiGraphics graphics,
			final Font font,
			final Component text,
			final int x,
			final int y,
			final int width,
			final int color) {
		return neko$draw(graphics, font, text, y, color, Slot.SUBTITLE);
	}

	@Redirect(
			method = "renderOverlayMessage",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphics;drawStringWithBackdrop(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIII)I"
			)
	)
	private int neko$translatedActionBar(
			final GuiGraphics graphics,
			final Font font,
			final Component text,
			final int x,
			final int y,
			final int width,
			final int color) {
		return neko$draw(graphics, font, text, y, color, Slot.ACTIONBAR);
	}

	private static int neko$draw(
			final GuiGraphics graphics,
			final Font font,
			final Component text,
			final int y,
			final int color,
			final Slot slot) {
		Component shown = NekoTranslatorClient.hudText(text, slot);
		int shownWidth = font.width(shown);
		return graphics.drawStringWithBackdrop(font, shown, -shownWidth / 2, y, shownWidth, color);
	}
}

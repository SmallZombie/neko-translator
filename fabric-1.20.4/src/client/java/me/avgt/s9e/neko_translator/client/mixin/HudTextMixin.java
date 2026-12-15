package me.avgt.s9e.neko_translator.client.mixin;

import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import me.avgt.s9e.neko_translator.client.hud.HudTextTranslator.Slot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Width and line replaced to re-centre */
@Mixin(Gui.class)
public abstract class HudTextMixin {
	@Shadow private Component overlayMessageString;
	@Shadow private Component title;
	@Shadow private Component subtitle;

	private Slot slotOf(final Component text) {
		if (text == this.overlayMessageString) return Slot.ACTIONBAR;
		if (text == this.title) return Slot.TITLE;
		if (text == this.subtitle) return Slot.SUBTITLE;
		return Slot.OTHER;
	}

	@Redirect(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/Font;width(Lnet/minecraft/network/chat/FormattedText;)I"
			)
	)
	private int neko$translatedWidth(final Font font, final FormattedText text) {
		Component component = (Component) text;
		return font.width(NekoTranslatorClient.hudText(component, slotOf(component)));
	}

	@Redirect(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)I"
			)
	)
	private int neko$translatedText(
			final GuiGraphics graphics,
			final Font font,
			final Component text,
			final int x,
			final int y,
			final int color) {
		return graphics.drawString(font, NekoTranslatorClient.hudText(text, slotOf(text)), x, y, color);
	}
}

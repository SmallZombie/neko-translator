package me.avgt.s9e.client.mixin;

import java.util.List;
import me.avgt.s9e.client.NekoTranslatorClient;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.advancements.AdvancementWidget;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the translated title and description of a hovered advancement and remembers which
 * advancement the mouse is on, so the key can switch it. The title is a single line in this
 * version, so it is replaced at its own draw call; the description lines share one draw call.
 */
@Mixin(AdvancementWidget.class)
public abstract class AdvancementWidgetMixin {
	@Shadow @Final private DisplayInfo display;
	@Shadow @Final private List<FormattedCharSequence> description;

	@Inject(method = "drawHover", at = @At("HEAD"))
	private void neko$hover(
			final GuiGraphics graphics,
			final int xo,
			final int yo,
			final float fade,
			final int screenxo,
			final int screenyo,
			final CallbackInfo callbackInfo) {
		NekoTranslatorClient.advancementHover(this.display);
	}

	@Redirect(
			method = "drawHover",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)I"
			)
	)
	private int neko$translatedTitle(
			final GuiGraphics graphics,
			final Font font,
			final FormattedCharSequence text,
			final int x,
			final int y,
			final int color) {
		if (NekoTranslatorClient.advancementTitleLine(this.display, graphics, x, y, color)) {
			return 0;
		}

		return graphics.drawString(font, text, x, y, color);
	}

	@Redirect(
			method = "drawHover",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)I"
			)
	)
	private int neko$translatedDescription(
			final GuiGraphics graphics,
			final Font font,
			final FormattedCharSequence text,
			final int x,
			final int y,
			final int color,
			final boolean shadow) {
		final AdvancementWidget widget = (AdvancementWidget) (Object) this;
		final boolean first = !this.description.isEmpty() && text == this.description.get(0);
		if (NekoTranslatorClient.advancementDescription(this.display, first, graphics, x, y, color, widget.getWidth())) {
			return 0;
		}

		return graphics.drawString(font, text, x, y, color, shadow);
	}
}
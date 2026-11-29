package me.avgt.s9e.client.mixin;

import java.util.List;
import me.avgt.s9e.client.NekoTranslatorClient;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.advancements.AdvancementWidget;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the translated title and description of a hovered advancement and remembers which
 * advancement the mouse is on, so the key can switch it.
 */
@Mixin(AdvancementWidget.class)
public abstract class AdvancementWidgetMixin {
	@Shadow @Final private DisplayInfo display;
	@Shadow @Final private List<FormattedCharSequence> titleLines;

	@Inject(method = "extractHover", at = @At("HEAD"))
	private void neko$hover(
			final GuiGraphicsExtractor graphics,
			final int xo,
			final int yo,
			final float fade,
			final int screenxo,
			final int screenyo,
			final int screenWidth,
			final CallbackInfo callbackInfo) {
		NekoTranslatorClient.advancementHover(this.display);
	}

	@Inject(method = "extractMultilineText", at = @At("HEAD"), cancellable = true)
	private void neko$translatedLines(
			final GuiGraphicsExtractor graphics,
			final List<FormattedCharSequence> lines,
			final int x,
			final int y,
			final int color,
			final CallbackInfo callbackInfo) {
		final AdvancementWidget widget = (AdvancementWidget) (Object) this;
		final boolean title = lines == this.titleLines;
		if (NekoTranslatorClient.advancementLines(this.display, title, graphics, x, y, color, widget.getWidth())) {
			callbackInfo.cancel();
		}
	}
}

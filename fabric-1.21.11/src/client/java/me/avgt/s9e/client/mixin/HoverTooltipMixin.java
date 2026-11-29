package me.avgt.s9e.client.mixin;

import me.avgt.s9e.client.NekoTranslatorClient;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Swaps the text behind a hover event for its translation and marks the tooltip of a hovered item,
 * so the item translator can decorate it outside an inventory.
 */
@Mixin(GuiGraphics.class)
public abstract class HoverTooltipMixin {
	@ModifyVariable(method = "renderComponentHoverEffect", at = @At("HEAD"), argsOnly = true, index = 2)
	private Style neko$translatedHoverText(final Style style) {
		return style == null ? null : NekoTranslatorClient.hoverStyle(style);
	}

	@Redirect(
			method = "renderComponentHoverEffect",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphics;setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V"
			)
	)
	private void neko$itemHover(
			final GuiGraphics graphics,
			final Font font,
			final ItemStack stack,
			final int x,
			final int y) {
		NekoTranslatorClient.beginItemHover();
		try {
			graphics.setTooltipForNextFrame(font, stack, x, y);
		} finally {
			NekoTranslatorClient.endItemHover();
		}
	}
}

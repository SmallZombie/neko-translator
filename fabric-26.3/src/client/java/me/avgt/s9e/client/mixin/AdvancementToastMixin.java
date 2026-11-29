package me.avgt.s9e.client.mixin;

import me.avgt.s9e.client.NekoTranslatorClient;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Replaces the advancement name in a toast with its translation and the `[T]` marker.
 */
@Mixin(AdvancementToast.class)
public abstract class AdvancementToastMixin {
	@ModifyArg(
			method = "extractRenderState",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/Font;split(Lnet/minecraft/network/chat/FormattedText;I)Ljava/util/List;"
			),
			index = 0
	)
	private FormattedText neko$translatedTitle(final FormattedText title) {
		return NekoTranslatorClient.advancementTitle((Component) title);
	}
}

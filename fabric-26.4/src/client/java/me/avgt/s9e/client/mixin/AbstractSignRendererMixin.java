package me.avgt.s9e.client.mixin;

import java.util.function.Function;
import me.avgt.s9e.client.NekoTranslatorClient;
import net.minecraft.client.renderer.blockentity.AbstractSignRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.entity.SignText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Sign render: translated lines + [T] on the last; each side is its own unit. */
@Mixin(AbstractSignRenderer.class)
public abstract class AbstractSignRendererMixin {
	@Redirect(
			method = "submitSignText",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/block/entity/SignText;getRenderMessages(ZLjava/util/function/Function;)[Lnet/minecraft/util/FormattedCharSequence;"
			)
	)
	private FormattedCharSequence[] neko$decorateSignText(
			final SignText signText,
			final boolean filtered,
			final Function<Component, FormattedCharSequence> prepare) {
		FormattedCharSequence[] original = signText.getRenderMessages(filtered, prepare);
		return NekoTranslatorClient.signLines(signText, filtered, original, prepare);
	}
}

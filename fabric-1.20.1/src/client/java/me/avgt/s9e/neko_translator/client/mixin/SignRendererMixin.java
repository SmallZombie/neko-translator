package me.avgt.s9e.neko_translator.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.Function;
import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.SignRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.entity.SignText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hanging signs extend this renderer */
@Mixin(SignRenderer.class)
public abstract class SignRendererMixin {
	@Inject(method = "renderSignText", at = @At("HEAD"))
	private void neko$beginSignRender(
			final BlockPos blockPos,
			final SignText signText,
			final PoseStack poseStack,
			final MultiBufferSource multiBufferSource,
			final int i,
			final int j,
			final int k,
			final boolean front,
			final CallbackInfo callbackInfo) {
		NekoTranslatorClient.beginSignRender(blockPos, front);
	}

	@Inject(method = "renderSignText", at = @At("RETURN"))
	private void neko$endSignRender(
			final BlockPos blockPos,
			final SignText signText,
			final PoseStack poseStack,
			final MultiBufferSource multiBufferSource,
			final int i,
			final int j,
			final int k,
			final boolean front,
			final CallbackInfo callbackInfo) {
		NekoTranslatorClient.endSignRender();
	}

	@Redirect(
			method = "renderSignText",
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

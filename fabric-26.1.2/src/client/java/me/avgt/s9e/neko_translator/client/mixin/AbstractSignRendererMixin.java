package me.avgt.s9e.neko_translator.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.Function;
import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.AbstractSignRenderer;
import net.minecraft.client.renderer.blockentity.state.SignRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.entity.SignText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSignRenderer.class)
public abstract class AbstractSignRendererMixin {
	@Inject(method = "submitSignText", at = @At("HEAD"))
	private void neko$beginSignText(
			final SignRenderState state,
			final PoseStack poseStack,
			final SubmitNodeCollector submitNodeCollector,
			final SignText signText,
			final CallbackInfo callbackInfo) {
		NekoTranslatorClient.beginSignRender(state.blockPos, state.frontText == signText);
	}

	@Inject(method = "submitSignText", at = @At("RETURN"))
	private void neko$endSignText(
			final SignRenderState state,
			final PoseStack poseStack,
			final SubmitNodeCollector submitNodeCollector,
			final SignText signText,
			final CallbackInfo callbackInfo) {
		NekoTranslatorClient.endSignRender();
	}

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

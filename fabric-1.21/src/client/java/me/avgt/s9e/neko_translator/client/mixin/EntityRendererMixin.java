package me.avgt.s9e.neko_translator.client.mixin;

import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Swap only this frame's component */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
	@ModifyArgs(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;renderNameTag(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V"
			)
	)
	private void neko$translatedNameTag(final Args args) {
		// player names are proper nouns
		if (args.get(0) instanceof Player) return;

		Component original = args.get(1);
		args.set(1, NekoTranslatorClient.entityName((Entity) args.get(0), original));
	}
}

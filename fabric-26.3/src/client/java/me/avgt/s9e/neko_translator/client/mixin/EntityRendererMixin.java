package me.avgt.s9e.neko_translator.client.mixin;

import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Swap only this frame's component */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
	@Inject(method = "getNameTag", at = @At("RETURN"), cancellable = true)
	private void neko$translatedNameTag(final Entity entity, final CallbackInfoReturnable<Component> callback) {
		// player names are proper nouns
		if (entity instanceof Player) return;

		final Component original = callback.getReturnValue();
		if (original != null) {
			callback.setReturnValue(NekoTranslatorClient.entityName(entity, original));
		}
	}
}

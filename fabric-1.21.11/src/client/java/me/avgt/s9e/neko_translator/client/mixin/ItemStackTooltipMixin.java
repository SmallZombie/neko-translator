package me.avgt.s9e.neko_translator.client.mixin;

import java.util.List;
import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vanilla may return an immutable list: replace it */
@Mixin(ItemStack.class)
public abstract class ItemStackTooltipMixin {
	@Inject(method = "getTooltipLines", at = @At("RETURN"), cancellable = true)
	private void neko$decorateTooltip(
			final Item.TooltipContext context,
			final Player player,
			final TooltipFlag flag,
			final CallbackInfoReturnable<List<Component>> callbackInfo) {
		List<Component> lines = callbackInfo.getReturnValue();
		List<Component> decorated = NekoTranslatorClient.itemTooltip((ItemStack) (Object) this, lines);
		if (decorated != lines) {
			callbackInfo.setReturnValue(decorated);
		}
	}
}

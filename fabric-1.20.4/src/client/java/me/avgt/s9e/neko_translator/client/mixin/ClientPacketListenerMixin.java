package me.avgt.s9e.neko_translator.client.mixin;

import me.avgt.s9e.neko_translator.client.player.PlayerNames;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep the player-name snapshot in sync with roster updates */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	@Inject(method = "handlePlayerInfoUpdate", at = @At("TAIL"))
	private void neko$refreshPlayerNames(final CallbackInfo callbackInfo) {
		PlayerNames.INSTANCE.refresh();
	}

	@Inject(method = "handlePlayerInfoRemove", at = @At("TAIL"))
	private void neko$refreshPlayerNamesOnRemove(final CallbackInfo callbackInfo) {
		PlayerNames.INSTANCE.refresh();
	}
}

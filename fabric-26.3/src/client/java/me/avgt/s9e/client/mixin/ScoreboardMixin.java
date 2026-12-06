package me.avgt.s9e.client.mixin;

import me.avgt.s9e.client.NekoTranslatorClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the translated sidebar: the panel is sized from its own text. */
@Mixin(Hud.class)
public abstract class ScoreboardMixin {
	@Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
	private void neko$translatedSidebar(
			final GuiGraphicsExtractor graphics, final Objective objective, final CallbackInfo info) {
		if (NekoTranslatorClient.scoreboard(graphics, objective)) info.cancel();
	}
}

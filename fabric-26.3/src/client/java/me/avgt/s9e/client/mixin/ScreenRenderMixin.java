package me.avgt.s9e.client.mixin;

import me.avgt.s9e.client.NekoTranslatorClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Gives the dialog translator a point before the widgets of a dialog are drawn: a finished
 * translation can then be put on the widgets for this frame. Only dialogs are touched.
 */
@Mixin(Screen.class)
public abstract class ScreenRenderMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void neko$dialogFrame(
			final GuiGraphicsExtractor graphics,
			final int mouseX,
			final int mouseY,
			final float partialTick,
			final CallbackInfo callbackInfo) {
		if ((Object) this instanceof DialogScreen<?> screen) {
			NekoTranslatorClient.onDialogFrame(screen);
		}
	}
}

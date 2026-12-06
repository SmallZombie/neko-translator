package me.avgt.s9e.client.mixin;

import me.avgt.s9e.client.NekoTranslatorClient;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds the T button to the title row, behind the warning button. */
@Mixin(DialogScreen.class)
public abstract class DialogScreenMixin {
	@Unique private Button neko$translateButton;

	@Inject(method = "createTitleWithWarningButton", at = @At("RETURN"))
	private void neko$addTranslateButton(final CallbackInfoReturnable<LayoutElement> callbackInfo) {
		if (!NekoTranslatorClient.dialogVisible()) return;
		if (!(callbackInfo.getReturnValue() instanceof LinearLayout layout)) return;

		DialogScreen<?> screen = (DialogScreen<?>) (Object) this;
		Button button = NekoTranslatorClient.dialogButton(screen);
		this.neko$translateButton = button;
		layout.addChild(button);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void neko$initTranslateState(final CallbackInfo callbackInfo) {
		if (this.neko$translateButton == null) return;

		NekoTranslatorClient.onDialogInit((DialogScreen<?>) (Object) this, this.neko$translateButton);
	}
}

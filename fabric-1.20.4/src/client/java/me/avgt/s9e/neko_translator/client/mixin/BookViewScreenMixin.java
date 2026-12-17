package me.avgt.s9e.neko_translator.client.mixin;

import me.avgt.s9e.neko_translator.client.NekoTranslatorClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BookViewScreen.class)
public abstract class BookViewScreenMixin {
	@Unique private static final int NEKO_BUTTON_SIZE = 20;
	@Unique private static final int NEKO_BUTTON_GAP = 4;
	@Unique private static final int NEKO_DONE_WIDTH = 200;
	@Unique private static final int NEKO_BUTTON_Y = 196;

	@Shadow private int cachedPage;
	@Shadow private int currentPage;
	@Shadow private BookViewScreen.BookAccess bookAccess;

	@Unique private int neko$seenVersion = -1;
	@Unique private Button neko$translateButton;

	@Inject(method = "init", at = @At("TAIL"))
	private void neko$addTranslateButton(final CallbackInfo callbackInfo) {
		BookViewScreen screen = (BookViewScreen) (Object) this;
		if (!NekoTranslatorClient.bookVisible(screen)) return;

		this.neko$translateButton = Button.builder(Component.empty(), clicked -> NekoTranslatorClient.onBookButton(screen))
				.bounds(neko$buttonX(screen.width), NEKO_BUTTON_Y, NEKO_BUTTON_SIZE, NEKO_BUTTON_SIZE)
				.build();

		((ScreenAccess) this).nekoAddRenderableWidget(this.neko$translateButton);
	}

	@Inject(method = "render", at = @At("HEAD"))
	private void neko$pageFrame(
			final GuiGraphics graphics,
			final int mouseX,
			final int mouseY,
			final float partialTick,
			final CallbackInfo callbackInfo) {
		BookViewScreen screen = (BookViewScreen) (Object) this;
		NekoTranslatorClient.onBookFrame(screen, this.currentPage, this.bookAccess.getPage(this.currentPage));
		if (this.neko$translateButton != null) {
			this.neko$translateButton.visible = NekoTranslatorClient.bookVisible(screen);
		}

		/** Re-split vanilla page after state change */
		int version = NekoTranslatorClient.bookVersion(screen);
		if (version != this.neko$seenVersion) {
			this.neko$seenVersion = version;
			this.cachedPage = -1;
		}
	}

	@Inject(method = "render", at = @At("TAIL"))
	private void neko$drawMarker(
			final GuiGraphics graphics,
			final int mouseX,
			final int mouseY,
			final float partialTick,
			final CallbackInfo callbackInfo) {
		BookViewScreen screen = (BookViewScreen) (Object) this;
		if (!NekoTranslatorClient.bookVisible(screen)) return;

		int x = neko$buttonX(screen.width) + 7;
		graphics.drawString(Minecraft.getInstance().font, Component.literal("T"), x, NEKO_BUTTON_Y + 6, NekoTranslatorClient.bookColor(screen));
	}

	@Redirect(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/screens/inventory/BookViewScreen$BookAccess;getPage(I)Lnet/minecraft/network/chat/FormattedText;"
			)
	)
	private FormattedText neko$translatedPage(final BookViewScreen.BookAccess access, final int page) {
		return NekoTranslatorClient.bookPage((BookViewScreen) (Object) this, access.getPage(page));
	}

	@Unique
	private static int neko$buttonX(final int screenWidth) {
		return (screenWidth - NEKO_DONE_WIDTH) / 2 - NEKO_BUTTON_GAP - NEKO_BUTTON_SIZE;
	}
}

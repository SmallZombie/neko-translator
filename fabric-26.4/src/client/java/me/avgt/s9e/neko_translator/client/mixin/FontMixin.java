package me.avgt.s9e.neko_translator.client.mixin;

import java.util.IdentityHashMap;
import me.avgt.s9e.neko_translator.client.font.FallbackGlyphSource;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.network.chat.FontDescription;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Font.class)
public abstract class FontMixin {
	@Shadow private Font.Provider provider;

	/** Wrapper per source; dropped with the Font on reload */
	@Unique private IdentityHashMap<GlyphSource, GlyphSource> neko$sources;

	@Inject(method = "getGlyphSource", at = @At("RETURN"), cancellable = true)
	private void neko$fallback(final FontDescription description, final CallbackInfoReturnable<GlyphSource> callbackInfo) {
		if (FontDescription.DEFAULT.equals(description)) return;

		final GlyphSource raw = callbackInfo.getReturnValue();
		if (neko$sources == null) neko$sources = new IdentityHashMap<>();

		GlyphSource wrapped = neko$sources.get(raw);
		if (wrapped == null) {
			wrapped = new FallbackGlyphSource(raw, () -> provider.glyphs(FontDescription.DEFAULT));
			neko$sources.put(raw, wrapped);
		}

		callbackInfo.setReturnValue(wrapped);
	}
}

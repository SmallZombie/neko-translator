package me.avgt.s9e.neko_translator.client.font

import java.util.function.Supplier
import me.avgt.s9e.neko_translator.client.Neko
import net.minecraft.client.gui.GlyphSource
import net.minecraft.client.gui.font.glyphs.BakedGlyph
import net.minecraft.client.gui.font.glyphs.SpecialGlyphs
import net.minecraft.util.RandomSource

/** Missing glyphs come from the default font */
class FallbackGlyphSource(
    private val primary: GlyphSource,
    private val fallback: Supplier<GlyphSource>,
) : GlyphSource {
    private var resolved: GlyphSource? = null

    override fun getGlyph(codepoint: Int): BakedGlyph {
        val glyph = primary.getGlyph(codepoint)
        if (!Neko.fontFallback || glyph.info() !== SpecialGlyphs.MISSING) return glyph

        // both missing: keep the original
        val alternative = (resolved ?: fallback.get().also { resolved = it }).getGlyph(codepoint)
        return if (alternative.info() !== SpecialGlyphs.MISSING) alternative else glyph
    }

    override fun getRandomGlyph(random: RandomSource, width: Int): BakedGlyph =
        primary.getRandomGlyph(random, width)
}

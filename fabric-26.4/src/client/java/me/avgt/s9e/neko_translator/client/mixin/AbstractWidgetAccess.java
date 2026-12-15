package me.avgt.s9e.neko_translator.client.mixin;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.WidgetTooltipHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractWidget.class)
public interface AbstractWidgetAccess {
	@Accessor("tooltip")
	WidgetTooltipHolder nekoTooltipHolder();
}

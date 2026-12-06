package me.avgt.s9e.client.mixin;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.WidgetTooltipHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Lets the dialog translator read the tooltip a widget currently carries, so the tooltip of a
 * dialog button can be translated together with the rest of the dialog.
 */
@Mixin(AbstractWidget.class)
public interface AbstractWidgetAccess {
	@Accessor("tooltip")
	WidgetTooltipHolder nekoTooltipHolder();
}

package me.avgt.s9e.client.mixin;

import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Lets the dialog translator reach the text widget a checkbox draws next to its box. The
 * checkbox keeps the label twice (message and text widget), so both have to be updated.
 */
@Mixin(Checkbox.class)
public interface CheckboxAccess {
	@Accessor("textWidget")
	MultiLineTextWidget nekoTextWidget();
}

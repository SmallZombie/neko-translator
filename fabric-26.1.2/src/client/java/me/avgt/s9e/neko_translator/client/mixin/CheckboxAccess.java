package me.avgt.s9e.neko_translator.client.mixin;

import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Checkbox stores its label twice (message + text widget) */
@Mixin(Checkbox.class)
public interface CheckboxAccess {
	@Accessor("textWidget")
	MultiLineTextWidget nekoTextWidget();
}

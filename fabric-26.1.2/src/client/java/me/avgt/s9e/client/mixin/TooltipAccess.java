package me.avgt.s9e.client.mixin;

import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the dialog translator read the text of a widget tooltip that it has to translate. */
@Mixin(Tooltip.class)
public interface TooltipAccess {
	@Accessor("message")
	Component nekoMessage();
}

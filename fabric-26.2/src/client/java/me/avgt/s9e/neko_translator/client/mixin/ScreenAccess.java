package me.avgt.s9e.neko_translator.client.mixin;

import net.minecraft.client.gui.components.events.GuiEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(net.minecraft.client.gui.screens.Screen.class)
public interface ScreenAccess {
	@Invoker("addRenderableWidget")
	GuiEventListener nekoAddRenderableWidget(GuiEventListener widget);

	@Invoker("repositionElements")
	void nekoRepositionElements();
}

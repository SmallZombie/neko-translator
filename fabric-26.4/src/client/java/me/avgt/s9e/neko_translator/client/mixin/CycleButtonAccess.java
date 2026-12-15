package me.avgt.s9e.neko_translator.client.mixin;

import net.minecraft.client.gui.components.CycleButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CycleButton.class)
public interface CycleButtonAccess {
	@Accessor("displayState")
	CycleButton.DisplayState nekoDisplayState();
}

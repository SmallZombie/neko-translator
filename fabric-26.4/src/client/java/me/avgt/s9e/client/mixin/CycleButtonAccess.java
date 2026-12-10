package me.avgt.s9e.client.mixin;

import net.minecraft.client.gui.components.CycleButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether the button shows its name, the value, or both. */
@Mixin(CycleButton.class)
public interface CycleButtonAccess {
	@Accessor("displayState")
	CycleButton.DisplayState nekoDisplayState();
}

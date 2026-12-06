package me.avgt.s9e.client.mixin;

import java.util.function.Function;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Cycle button parts: name, value displays, how they are combined. */
@Mixin(CycleButton.class)
public interface CycleButtonAccess {
	@Accessor("name")
	Component nekoName();

	@Accessor("values")
	CycleButton.ValueListSupplier nekoValues();

	@Accessor("valueStringifier")
	Function nekoValueStringifier();

	@Accessor("displayState")
	CycleButton.DisplayState nekoDisplayState();
}

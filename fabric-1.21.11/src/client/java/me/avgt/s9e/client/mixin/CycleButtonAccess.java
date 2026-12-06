package me.avgt.s9e.client.mixin;

import java.util.function.Function;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Lets the dialog translator read the parts a cycle button draws: its name, the display text of
 * every value and the way both are combined. With that the translator can rebuild the button
 * text from translated parts whenever the selected value changes.
 */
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

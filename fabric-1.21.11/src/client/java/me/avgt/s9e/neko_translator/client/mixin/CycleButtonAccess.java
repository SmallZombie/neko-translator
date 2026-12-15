package me.avgt.s9e.neko_translator.client.mixin;

import java.util.function.Function;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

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

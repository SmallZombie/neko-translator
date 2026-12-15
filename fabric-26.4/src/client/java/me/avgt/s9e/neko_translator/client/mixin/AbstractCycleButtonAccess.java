package me.avgt.s9e.neko_translator.client.mixin;

import java.util.function.Function;
import net.minecraft.client.gui.components.AbstractCycleButton;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractCycleButton.class)
public interface AbstractCycleButtonAccess {
	@Accessor("name")
	Component nekoName();

	@Accessor("values")
	AbstractCycleButton.ValueListSupplier nekoValues();

	@Accessor("valueStringifier")
	Function nekoValueStringifier();
}

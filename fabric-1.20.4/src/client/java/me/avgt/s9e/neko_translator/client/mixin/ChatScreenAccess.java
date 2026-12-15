package me.avgt.s9e.neko_translator.client.mixin;

import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChatScreen.class)
public interface ChatScreenAccess {
	@Invoker("insertText")
	void nekoInsertText(String text, boolean replace);
}

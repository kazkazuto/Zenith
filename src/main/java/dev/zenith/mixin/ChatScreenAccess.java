package dev.zenith.mixin;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The chat screen's text box, for emoji autocomplete. */
@Mixin(ChatScreen.class)
public interface ChatScreenAccess {
	@Accessor("input")
	EditBox zenith$input();
}

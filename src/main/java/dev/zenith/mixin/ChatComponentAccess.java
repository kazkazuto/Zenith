package dev.zenith.mixin;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** The chat's messages and drawn lines, for copying a line and stacking repeats. */
@Mixin(ChatComponent.class)
public interface ChatComponentAccess {
	@Accessor("allMessages")
	List<GuiMessage> zenith$messages();

	@Accessor("trimmedMessages")
	List<GuiMessage.Line> zenith$lines();

	@Invoker("refreshTrimmedMessages")
	void zenith$refresh();
}

package dev.zenith.mixin;

import java.util.List;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessage.Line;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin({ChatComponent.class})
public interface ChatComponentAccess {
   @Accessor("allMessages")
   List<GuiMessage> zenith$messages();

   @Accessor("trimmedMessages")
   List<Line> zenith$lines();

   @Accessor("chatScrollbarPos")
   int zenith$scroll();

   @Invoker("refreshTrimmedMessages")
   void zenith$refresh();
}

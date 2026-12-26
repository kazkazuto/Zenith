package dev.zenith.core;

import dev.zenith.Zenith;
import dev.zenith.testmode.TestMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;

public final class ServerCommand {
   private ServerCommand() {
   }

   public static void send(String command) {
      Minecraft mc = Minecraft.getInstance();
      ClientPacketListener connection = mc.getConnection();
      if (connection != null) {
         String c = command.startsWith("/") ? command.substring(1) : command;
         if (c.startsWith("zenith ") || !TestMode.blocks("/" + c)) {
            String from = StackWalker.getInstance()
               .walk(
                  frames -> frames.filter(f -> f.getClassName().startsWith("dev.zenith.") && !f.getClassName().equals(ServerCommand.class.getName()))
                     .findFirst()
                     .map(f -> f.getClassName().substring(f.getClassName().lastIndexOf(46) + 1) + "." + f.getMethodName() + ":" + f.getLineNumber())
                     .orElse("?")
               );
            Zenith.LOG.info("[Zenith] Sent command /{} (from {})", c, from);
            connection.send(new ServerboundChatCommandPacket(c));
         }
      }
   }
}

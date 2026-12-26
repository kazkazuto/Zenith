package dev.zenith.channel;

import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.core.Chat;
import dev.zenith.core.DragSimOnly;
import dev.zenith.core.Say;
import dev.zenith.core.ServerCommand;
import dev.zenith.testmode.TestMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Join;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

public final class ZenithChannel {
   public static final List<String> READS = List.of("info", "sacks", "slayer", "area", "profile", "advent");
   private static final long SHOWN = 5000L;
   private static final long APART = 10000L;
   private static final Link LINK = new Link();
   private static final Map<String, List<Consumer<ZenithLine>>> LISTENERS = new HashMap<>();
   private static final Map<String, Long> ASKED = new HashMap<>();
   private static String typed = "";
   private static long typedAt;

   private ZenithChannel() {
   }

   public static void init() {
      ClientPlayConnectionEvents.JOIN.register((Join)(handler, sender, mc) -> {
         ASKED.clear();
         LINK.join(wanted(mc), System.currentTimeMillis());
      });
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, mc) -> LINK.leave());
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         if (mc.player != null && LINK.ask(System.currentTimeMillis())) {
            ServerCommand.send("zenith on");
         }
      });
      Chat.listen(line -> read(line.text()));
      Chat.hide(line -> hides(line.text()));
   }

   static boolean automatic(boolean chosen, String address) {
      return chosen && DragSimOnly.isDragSim(address);
   }

   private static boolean wanted(Minecraft mc) {
      ServerData server = mc.getCurrentServer();
      String var10001 = server == null ? null : server.ip;
      return automatic(Config.get().zenithChannel, var10001);
   }

   private static void read(String text) {
      ZenithLine line = ZenithLine.parse(text);
      if (line != null) {
         if (line.type().equals("status") && LINK.status(line)) {
            ServerCommand.send("zenith area");
         }

         for (Consumer<ZenithLine> listener : LISTENERS.getOrDefault(line.type(), List.of())) {
            try {
               listener.accept(line);
            } catch (RuntimeException var5) {
               Zenith.LOG.error("Zenith channel listener failed on '{}'", text, var5);
            }
         }
      }
   }

   private static boolean hides(String text) {
      long now = System.currentTimeMillis();
      return !ZenithLine.marked(text) ? LINK.refused(text, now) : now - typedAt > 5000L || !text.startsWith("[Zenith] " + typed + " ");
   }

   public static void listen(String type, Consumer<ZenithLine> listener) {
      LISTENERS.computeIfAbsent(type, key -> new ArrayList<>()).add(listener);
   }

   public static void choose(boolean on) {
      Config.get().zenithChannel = on;
      Config.save();
      LINK.choose(on, System.currentTimeMillis());
      ServerCommand.send(on ? "zenith on" : "zenith off");
      Say.say(
         on ? "§7Zenith data is §aon§7. It comes on by itself when you join DragSim." : "§7Zenith data is §coff§7 and stays off until you type §f/zenith on§7."
      );
   }

   public static void type(String command) {
      typed = command.startsWith("export") ? "export_wait" : command;
      typedAt = System.currentTimeMillis();
      ServerCommand.send("zenith " + command);
   }

   public static boolean request(String kind) {
      long now = System.currentTimeMillis();
      if (!TestMode.running() && LINK.on() && now - ASKED.getOrDefault(kind, 0L) >= 10000L) {
         ASKED.put(kind, now);
         ServerCommand.send("zenith " + kind);
         return true;
      } else {
         return false;
      }
   }

   public static boolean on() {
      return TestMode.running() || LINK.on();
   }

   public static boolean bossDrops() {
      return TestMode.running() || LINK.bossDrops();
   }

   public static boolean dungeon() {
      return TestMode.running() || LINK.dungeon();
   }
}

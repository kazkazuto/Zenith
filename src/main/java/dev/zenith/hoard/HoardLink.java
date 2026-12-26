package dev.zenith.hoard;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import dev.zenith.Zenith;
import dev.zenith.core.Chat;
import dev.zenith.core.DragSimOnly;
import dev.zenith.core.Say;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Join;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

public final class HoardLink {
   static final Gson GSON = new Gson();
   private static final int PROTOCOL = 2;
   private static final String LOCAL = "localhost";
   static Catalog catalog;
   static Snap state;
   static Book book;
   static boolean away;
   private static boolean greeted;
   static Consumer<JsonObject> sender = message -> ClientPlayNetworking.send(HoardPayload.of(message));
   private static String hash = "";
   private static int number;

   private HoardLink() {
   }

   public static void init() {
      PayloadTypeRegistry.serverboundPlay().register(HoardPayload.TYPE, HoardPayload.CODEC);
      PayloadTypeRegistry.clientboundPlay().registerLarge(HoardPayload.TYPE, HoardPayload.CODEC, 1048576);
      ClientPlayNetworking.registerGlobalReceiver(HoardPayload.TYPE, (payload, context) -> {
         if (greeted) {
            receive(payload.json());
         }
      });
      ClientPlayConnectionEvents.JOIN.register((Join)(handler, packets, mc) -> {
         forget();
         ServerData server = mc.getCurrentServer();
         if (speaks(server == null ? null : server.ip)) {
            JsonObject hello = new JsonObject();
            hello.addProperty("a", "hello");
            hello.addProperty("v", 2);
            hello.addProperty("hash", hash);
            greeted = true;
            sender.accept(hello);
         }
      });
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, mc) -> forget());
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         if (state != null && !away && mc.player != null && mc.screen == null) {
            mc.setScreen(new HoardScreen());
         }
      });
      Chat.listen(line -> HoardScreen.heard(line.text()));
   }

   static boolean speaks(String address) {
      return DragSimOnly.isDragSim(address)
         || address != null && (address.equals("localhost") || address.startsWith("localhost:") || address.startsWith("127.0.0.1"));
   }

   private static void forget() {
      state = null;
      book = null;
      away = false;
      greeted = false;
   }

   static void broke(RuntimeException failed) {
      Zenith.LOG.error("The Hoard could not draw", failed);
      away = true;
      Minecraft mc = Minecraft.getInstance();
      mc.schedule(() -> {
         mc.setScreen(null);
         Say.say("The Hoard ran into a problem and closed. Your game is saved. Type §e/hoard§r to open it again.");
      });
   }

   static void receive(JsonObject message) {
      Minecraft mc = Minecraft.getInstance();

      try {
         String failed = message.get("t").getAsString();
         switch (failed) {
            case "catalog":
               catalog = ((Catalog)GSON.fromJson(message.get("catalog"), Catalog.class)).index();
               hash = message.get("hash").getAsString();
               break;
            case "open":
               take(message);
               away = false;
               if (mc.screen instanceof HoardScreen screen) {
                  screen.reset();
               } else {
                  mc.setScreen(new HoardScreen());
               }
               break;
            case "up":
               if (message.has("book")) {
                  book = (Book)GSON.fromJson(message.get("book"), Book.class);
               }

               Snap next = (Snap)GSON.fromJson(message.get("state"), Snap.class);
               state = next;
               if (mc.screen instanceof HoardScreen screen) {
                  screen.update(message, next);
               }
               break;
            case "close":
               state = null;
               book = null;
               if (mc.screen instanceof HoardScreen) {
                  mc.setScreen(null);
               }
         }
      } catch (RuntimeException var7) {
         Zenith.LOG.error("The Hoard sent something Zenith could not read", var7);
      }
   }

   private static void take(JsonObject message) {
      state = (Snap)GSON.fromJson(message.get("state"), Snap.class);
      if (message.has("book")) {
         book = (Book)GSON.fromJson(message.get("book"), Book.class);
      }
   }

   static JsonObject message(String action, Object... pairs) {
      JsonObject out = new JsonObject();
      out.addProperty("a", action);
      out.addProperty("n", ++number);

      for (int i = 0; i < pairs.length; i += 2) {
         if (pairs[i + 1] instanceof Number value) {
            out.addProperty((String)pairs[i], value);
         } else if (pairs[i + 1] instanceof Boolean value) {
            out.addProperty((String)pairs[i], value);
         } else {
            out.addProperty((String)pairs[i], (String)pairs[i + 1]);
         }
      }

      return out;
   }

   static void send(String action, Object... pairs) {
      sender.accept(message(action, pairs));
   }
}

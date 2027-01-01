package dev.zenith.core;

import dev.zenith.Config;
import dev.zenith.api.Ext;
import dev.zenith.feature.Cosmetics;
import dev.zenith.testmode.TestMode;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Join;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

public final class DragSimOnly {
   private static final String[] SWITCHES = new String[]{
      "clickerEnabled",
      "chatCommandsEnabled",
      "portalWaypoint",
      "freelook",
      "scytheEffects",
      "ownNameTag",
      "badges",
      "statusOn",
      "offhandBlock",
      "emojiEnabled",
      "customNamesEnabled",
      "gradientNames",
      "chatFilterOn",
      "autoWEnabled",
      "dropScenes",
      "storagePreview",
      "storageOverview",
      "storageSearch",
      "invPreview",
      "rarityMarks",
      "damageNumbers",
      "adventTracker",
      "meowMode",
      "pirateToken",
      "jumpscares",
      "firesaleAuto",
      "autoBoopBack",
      "highFive",
      "seeOtherCapes",
      "fxOthers",
      "fullbright",
      "arrayList",
      "mediaPlayer",
      "dopamine",
      "meowmere",
      "hotbarScrollLock",
      "statusHud",
      "enchantOutlines",
      "glintTint",
      "hudPing",
      "hudTps",
      "hudCoords",
      "hudFacing",
      "hudClock",
      "hudSession"
   };
   /** Also off while Zenith itself is locked. */
   private static final String[] LOCKED = new String[]{
      "autoReconnect", "quickJoinButton", "discordPresence", "rainbowRank", "seeThrough", "eggPlatform", "dopamineMax", "accessoryGrid", "storageCapture"
   };
   private static final Map<String, Object> held = new HashMap<>();
   private static final List<Feature> heldFeatures = new ArrayList<>();
   private static boolean holding;
   private static final List<DragSimOnly.Extra> extras = new ArrayList<>();
   private static final Map<DragSimOnly.Extra, Object> heldExtras = new HashMap<>();

   public static void also(Object owner, String... switches) {
      for (String name : switches) {
         try {
            extras.add(new DragSimOnly.Extra(owner, owner.getClass().getField(name)));
         } catch (NoSuchFieldException var7) {
            throw new IllegalStateException(var7);
         }
      }
   }

   private DragSimOnly() {
   }

   public static void init() {
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> update(mc));
      ClientPlayConnectionEvents.JOIN.register((Join)(handler, sender, mc) -> mc.execute(() -> update(mc)));
   }

   public static boolean isDragSim(String address) {
      String host = host(address);
      return host.equals("dragsim.co") || host.endsWith(".dragsim.co");
   }

   /** An address in lower case, without its port. */
   public static String host(String address) {
      if (address == null) {
         return "";
      } else {
         String host = address.trim().toLowerCase(Locale.ROOT);
         int port = host.lastIndexOf(58);
         if (port >= 0) {
            host = host.substring(0, port);
         }

         if (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
         }

         return host;
      }
   }

   public static boolean hidden() {
      return holding;
   }

   public static void refresh() {
      update(Minecraft.getInstance());
   }

   private static void update(Minecraft mc) {
      boolean ownScreen = mc.screen != null && mc.screen.getClass().getName().startsWith("dev.zenith.");
      ServerData server = mc.getCurrentServer();
      boolean want = Gate.locked() || Config.get().onlyDragSim && mc.level != null && !ownScreen && !TestMode.running() && !isDragSim(server == null ? null : server.ip);
      if (!want) {
         release();
      } else {
         hold();
         if (Ext.freecam()) {
            Ext.freecamOff();
         }
      }
   }

   private static void hold() {
      boolean first = !holding;
      holding = true;
      Config c = Config.get();

      for (String name : SWITCHES) {
         set(c, name, false, first);
      }

      if (Gate.locked()) {
         for (String name : LOCKED) {
            set(c, name, false, !held.containsKey(name));
         }
      }

      for (DragSimOnly.Extra e : extras) {
         try {
            if (first) {
               heldExtras.put(e, e.field().get(e.owner()));
            }

            e.field().set(e.owner(), false);
         } catch (IllegalAccessException var6) {
            throw new IllegalStateException(var6);
         }
      }

      set(c, "hideArmor", Config.ArmorHide.OFF, first);
      set(c, "itemDesign", Config.ItemDesign.SERVER, first);
      set(c, "playerSize", Config.PlayerSize.OFF, first);
      set(c, "capeId", "", first);
      set(c, "witherSound", 0, first);
      set(c, "growlSound", 0, first);
      set(c, "commandBinds", new ArrayList(), first);
      set(c, "aliases", new ArrayList(), first);
      set(c, "petBinds", new ArrayList(), first);
      set(c, "customCommands", new ArrayList(), first);
      ArrayList<String> off = new ArrayList<>(c.cosmeticsOff);

      for (Cosmetics.Item item : Cosmetics.ITEMS) {
         if (!off.contains(item.key())) {
            off.add(item.key());
         }
      }

      set(c, "cosmeticsOff", off, first);
      if (first) {
         held.put("fx", new String[]{c.fxHead.style, c.fxBack.style, c.fxAura.style});

         for (Feature f : Features.all()) {
            if (f.enabled()) {
               heldFeatures.add(f);
            }
         }
      }

      c.fxHead.style = c.fxBack.style = c.fxAura.style = "";

      for (Feature fx : heldFeatures) {
         fx.setEnabled(false);
      }
   }

   static void release() {
      if (holding) {
         holding = false;
         Config c = Config.get();
         if (held.remove("fx") instanceof String[] fx) {
            c.fxHead.style = fx[0];
            c.fxBack.style = fx[1];
            c.fxAura.style = fx[2];
         }

         held.forEach((name, value) -> write(c, name, value));
         held.clear();
         heldExtras.forEach((e, value) -> {
            try {
               e.field().set(e.owner(), value);
            } catch (IllegalAccessException var3) {
               throw new IllegalStateException(var3);
            }
         });
         heldExtras.clear();

         for (Feature f : heldFeatures) {
            f.setEnabled(true);
         }

         heldFeatures.clear();
      }
   }

   public static <T> T withReal(Supplier<T> action) {
      if (!holding) {
         return TestMode.withReal(action);
      } else {
         release();

         Object var1;
         try {
            var1 = action.get();
         } finally {
            hold();
         }

         return (T)var1;
      }
   }

   private static void set(Config c, String name, Object value, boolean remember) {
      if (remember) {
         held.put(name, read(c, name));
      }

      write(c, name, value);
   }

   private static Object read(Config c, String name) {
      try {
         return field(name).get(c);
      } catch (IllegalAccessException var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static void write(Config c, String name, Object value) {
      try {
         field(name).set(c, value);
      } catch (IllegalAccessException var4) {
         throw new IllegalStateException(var4);
      }
   }

   private static Field field(String name) {
      try {
         return Config.class.getField(name);
      } catch (NoSuchFieldException var2) {
         throw new IllegalStateException(var2);
      }
   }

   private record Extra(Object owner, Field field) {
   }
}

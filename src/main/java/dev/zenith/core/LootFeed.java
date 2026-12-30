package dev.zenith.core;

import dev.zenith.Zenith;
import dev.zenith.channel.ZenithChannel;
import dev.zenith.channel.ZenithLine;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

public final class LootFeed {
   public static final String ORDINARY = "NONE";
   private static final List<LootFeed.Listener> LISTENERS = new ArrayList<>();
   private static final List<Listener> PRESENTERS = new ArrayList<>();
   private static final List<Listener> CONFIRMED = new ArrayList<>();
   public static void confirmed(Listener listener) { CONFIRMED.add(listener); }
   private static final NihilRewards NIHIL = new NihilRewards();
   private static final LootMerge MERGE = new LootMerge();

   private LootFeed() {
   }

   public static void clearPending() {
      MERGE.clear();
      NIHIL.clear();
   }

   public static void init() {
      ZenithChannel.listen("drop", LootFeed::told);
      ZenithChannel.listen("kill", kill -> {
         if (dev.zenith.feature.price.DropTable.nihil(kill.text("mob")) || dev.zenith.feature.price.DropTable.nihil(kill.text("name")))
            NIHIL.kill(System.currentTimeMillis());
      });
      Chat.listen(l -> {
         long now = System.currentTimeMillis();
         String legacy = legacy(l.component());

         for (String raw : l.text().split("\\R")) {
            line(raw.trim(), legacy, now);
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         long now = System.currentTimeMillis();
         MERGE.due(now).forEach(LootFeed::tell);
         NIHIL.due(now).forEach(loot -> dispatch(PRESENTERS,loot));
      });
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, client) -> {
         MERGE.clear();
         NIHIL.clear();
      });
   }

   private static void told(ZenithLine line) {
      long now = System.currentTimeMillis();
      String name = ChatPicks.dropName(line.text("name"));
      if (name.equals("Goop") && !line.text("item").isBlank() && !line.text("item").equals("goop")) name = "Goop Pet";
      String mob = line.text("mob");
      String tier = line.text("drop").replaceFirst("_DROP$", "").replace("DYE", "RNGESUS").replace('_', ' ');
      if (!name.isEmpty() && line.count("count") > 0) {
         tier = Drops.channelTier(mob, name, tier);
         if (!tier.equals("NONE")) {
            MERGE.told(name, now);
         }

         tell(new LootFeed.Loot(new Drops.Drop(name, line.count("count")), mob.isEmpty() ? null : mob, now, tier));
      }
   }

   public static String legacy(Component message) {
      StringBuilder out = new StringBuilder();
      message.visit((style, text) -> {
         ChatFormatting f = style.getColor() == null ? null : ChatFormatting.getByName(style.getColor().serialize());
         if (f != null) {
            out.append('§').append(f.getChar());
         }

         out.append(text);
         return Optional.empty();
      }, Style.EMPTY);
      return out.toString();
   }

   public static void listen(LootFeed.Listener listener) {
      LISTENERS.add(listener);
   }

   static void verbose(String text) {
      NIHIL.chat(text,System.currentTimeMillis());
      dev.zenith.feature.price.DropHistory.debug(text);
   }

   public static void present(Listener listener) {
      PRESENTERS.add(listener);
   }

   private static String lastItem = "";
   private static boolean lastNamed;
   private static long lastAt;

   private static boolean twice(String item, boolean named, long now) {
      boolean same = named != lastNamed && item.equalsIgnoreCase(lastItem) && now - lastAt < 3000;
      lastItem = same ? "" : item;
      lastNamed = named;
      lastAt = now;
      return same;
   }

   static void line(String line, String legacy, long now) {
      NIHIL.chat(line,now);
      dev.zenith.feature.price.DropHistory.debug(line);
      Drops.Drop d = Drops.parse(line);
      // Your own drop can arrive both as your line and as the server's announcement of it: that is one drop.
      if (d != null && d.source() == Drops.Source.ANNOUNCEMENT && twice(d.item(), Drops.broadcast(line), now)) {
         d = null;
      }
      if (d != null) {
         DropColours.learn(legacy, d.item());
         LootFeed.Loot loot = new LootFeed.Loot(d, null, now, d.source() == Drops.Source.ADVENT ? advent(d) : Drops.tier(line));
         if (ZenithChannel.on() && d.source() == Drops.Source.ANNOUNCEMENT) {
            MERGE.hold(loot);
         } else {
            tell(loot);
         }
      }
   }

   /**
    * The tier an Advent Calendar prize alerts as. The server tells none, so a prize is rated by the item: a single named
    * prize by its rarity (the common ones and stacks stay quiet), and one the catalog doesn't know counts as a rare drop.
    */
   private static String advent(Drops.Drop d) {
      if (d.count() > 1) {
         return "";
      }

      String id = dev.zenith.feature.price.ItemValue.id(d.item());
      dev.zenith.profile.Catalog.Item known = id == null ? null : dev.zenith.profile.Catalog.item(id);
      String rarity = known == null || known.tier() == null ? "" : known.tier().toUpperCase(java.util.Locale.ROOT);
      return switch (rarity) {
         case "EPIC" -> "EPIC";
         case "LEGENDARY" -> "LEGENDARY";
         case "MYTHIC", "DIVINE", "SPECIAL", "VERY_SPECIAL" -> "RNGESUS";
         case "COMMON", "UNCOMMON" -> "";
         default -> "RARE";
      };
   }

   private static void tell(LootFeed.Loot loot) {
      Loot shown = NIHIL.confirm(loot);
      if (shown != null) dispatch(PRESENTERS,shown);
      // Only confirmed rewards belong in history. NIHIL.due is a visual hint without a stack size.
      dispatch(CONFIRMED, shown == null ? loot : shown);
      dispatch(LISTENERS,loot);
   }

   private static void dispatch(List<Listener> listeners, Loot loot) {
      for (LootFeed.Listener l : listeners) {
         try {
            l.loot(loot);
         } catch (RuntimeException var4) {
            Zenith.LOG.error("Loot listener failed on {}", loot, var4);
         }
      }
   }

   @FunctionalInterface
   public interface Listener {
      void loot(LootFeed.Loot var1);
   }

   public record Loot(Drops.Drop drop, String mob, long at, String tier) {
      public Loot(Drops.Drop drop, String mob, long at) {
         this(drop, mob, at, "");
      }
   }
}

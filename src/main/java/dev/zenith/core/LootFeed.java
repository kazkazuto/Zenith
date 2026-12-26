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
   private static boolean pet;
   private static final LootMerge MERGE = new LootMerge();

   public static boolean pet() {
      return pet;
   }

   private LootFeed() {
   }

   public static void init() {
      ZenithChannel.listen("drop", LootFeed::told);
      Chat.listen(l -> {
         long now = System.currentTimeMillis();
         String legacy = legacy(l.component());

         for (String raw : l.text().split("\\R")) {
            line(raw.trim(), legacy, now);
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> MERGE.due(System.currentTimeMillis()).forEach(LootFeed::tell));
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, client) -> MERGE.clear());
   }

   private static void told(ZenithLine line) {
      long now = System.currentTimeMillis();
      String name = line.text("name").replaceFirst("^\\[Lvl \\d+\\]\\s*", "");
      String mob = line.text("mob");
      String tier = line.text("drop").replaceFirst("_DROP$", "").replace("DYE", "RNGESUS").replace('_', ' ');
      if (!name.isEmpty() && line.count("count") > 0) {
         if (!tier.equals("NONE")) {
            MERGE.told(name, now);
         }

         pet = name.equals("Goop") && !line.text("item").equals("goop");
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

   static void line(String line, String legacy, long now) {
      Drops.Drop d = Drops.parse(line);
      if (d != null) {
         DropColours.learn(legacy, d.item());
         LootFeed.Loot loot = new LootFeed.Loot(d, null, now, d.source() == Drops.Source.ADVENT ? advent(d) : Drops.tier(line));
         if (ZenithChannel.on() && d.source() == Drops.Source.ANNOUNCEMENT) {
            MERGE.hold(loot);
         } else {
            pet = line.matches(".*\\[Lvl \\d+\\].*");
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
      for (LootFeed.Listener l : LISTENERS) {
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

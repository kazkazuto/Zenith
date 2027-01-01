package dev.zenith.core;

import dev.zenith.feature.rift.Rift;
import dev.zenith.testmode.TestMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

public final class Area {
   private static Area.Place place = Area.Place.UNKNOWN;
   private static List<String> sidebar = List.of();
   private static List<String> colored = List.of();
   private static int ticks;

   private Area() {
   }

   public static void init() {
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         if (mc.level == null) {
            place = Area.Place.UNKNOWN;
            sidebar = List.of();
            colored = List.of();
         } else if (++ticks % 20 == 0) {
            sidebar = readSidebar(mc);
            Area.Place found = Area.Place.UNKNOWN;

            for (String line : sidebar) {
               Area.Place p = classify(line);
               if (p != Area.Place.UNKNOWN) {
                  found = p;
                  break;
               }
            }

            place = found;
         }
      });
   }

   public static Area.Place place() {
      if (TestMode.place() != null) {
         return TestMode.place();
      } else {
         return Rift.clock() != null ? Area.Place.RIFT : place;
      }
   }

   public static boolean inEnd() {
      return place() == Area.Place.END || place() == Area.Place.VOID_SEPULTURE || place() == Area.Place.UNKNOWN;
   }

   public static boolean inCrypts() {
      return place() == Area.Place.CRYPTS;
   }

   public static boolean inDungeon() {
      return place() == Area.Place.DUNGEON;
   }

   public static String server() {
      return switch (place()) {
         case END, VOID_SEPULTURE -> "end";
         case CRYPTS -> "crypts";
         case DUNGEON -> "dungeons";
         case HUB, RUINS -> "hub";
         case RIFT -> "rift";
         case UNKNOWN -> null;
      };
   }

   public static List<String> sidebarColored() {
      return colored;
   }

   public static List<String> sidebar() {
      return sidebar;
   }

   static Area.Place classify(String line) {
      String s = line.replaceAll("^[^\\p{L}]+", "").trim().toLowerCase(Locale.ROOT);
      if (s.startsWith("the catacombs") || s.startsWith("catacombs")) {
         return Area.Place.DUNGEON;
      } else if (s.equals("crypts") || s.startsWith("crypts ")) {
         return Area.Place.CRYPTS;
      } else if (s.equals("ruins") || s.equals("the ruins")) {
         return Area.Place.RUINS;
      } else if (s.startsWith("void sepulture")) {
         return Area.Place.VOID_SEPULTURE;
      } else if (s.equals("dragon's den") || s.equals("dragons den") || s.equals("the end")) {
         return Area.Place.END;
      } else {
         return !s.equals("village") && !s.equals("hub") && !s.equals("spawn") ? Area.Place.UNKNOWN : Area.Place.HUB;
      }
   }

   private static List<String> readSidebar(Minecraft mc) {
      List<String> out = new ArrayList<>();
      List<String> codes = new ArrayList<>();
      colored = codes;

      try {
         Scoreboard board = mc.level.getScoreboard();
         Objective obj = board.getDisplayObjective(DisplaySlot.SIDEBAR);
         if (obj == null) {
            for (DisplaySlot slot : DisplaySlot.values()) {
               if (slot.name().startsWith("TEAM_") && (obj = board.getDisplayObjective(slot)) != null) {
                  break;
               }
            }
         }

         if (obj == null) {
            return out;
         }

         for (PlayerScoreEntry e : board.listPlayerScores(obj)) {
            PlayerTeam team = board.getPlayersTeam(e.owner());
            MutableComponent line = PlayerTeam.formatNameForTeam(team, e.ownerName());
            out.add(Text.plain(line));
            codes.add(LootFeed.legacy(line));
         }
      } catch (RuntimeException var9) {
      }

      return out;
   }

   public static enum Place {
      END,
      CRYPTS,
      VOID_SEPULTURE,
      DUNGEON,
      HUB,
      RUINS,
      RIFT,
      UNKNOWN;
   }
}

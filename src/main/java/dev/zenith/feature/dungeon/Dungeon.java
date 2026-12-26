package dev.zenith.feature.dungeon;

import dev.zenith.core.Area;
import dev.zenith.core.Entities;
import dev.zenith.testmode.TestMode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Dungeon {
   private static boolean ready;
   private static DungeonLayout layout;
   private static final MapFit fit = new MapFit();
   private static Object level;
   private static int ticks;
   private static int mapHash;
   private static Vec3 was;
   private static int still;
   private static final Map<String, String> puzzles = new HashMap<>();
   private static final Set<String> cleared = new HashSet<>();
   private static final Set<String> hadStars = new HashSet<>();
   private static int emptyChecks;

   private Dungeon() {
   }

   static void init() {
      if (!ready) {
         ready = true;
         ClientTickEvents.END_CLIENT_TICK.register(Dungeon::tick);
      }
   }

   private static void tick(Minecraft mc) {
      if (mc.level != null && mc.player != null && Area.inDungeon()) {
         if (mc.level != level) {
            forget();
            level = mc.level;
         }

         ticks++;
         MapItemSavedData data = data(mc);
         if (data != null) {
            int pixels = ticks % 5 == 0 ? Arrays.hashCode(data.colors) : mapHash;
            if (ticks % 5 == 0 && (pixels != mapHash || layout == null)) {
               mapHash = pixels;
               int[] argb = new int[16384];

               for (int i = 0; i < argb.length && i < data.colors.length; i++) {
                  int packed = data.colors[i] & 255;
                  argb[i] = packed / 4 == 0 ? 0 : MapColor.getColorFromPackedId(packed) | 0xFF000000;
               }

               DungeonLayout read = DungeonLayout.read(argb);
               if (read != null) {
                  layout = read;
                  fit.pitch(read.pitch);
               }
            }

            if (ticks % 5 == 0) {
               checkCleared(mc);
            }

            Vec3 here = mc.player.position();
            still = was != null && was.distanceToSqr(here) < 4.0E-4 ? still + 1 : 0;
            was = here;
            if (layout != null && (still >= 10 || !fit.ready()) && ticks % 2 == 0) {
               MapDecoration mine = mine(mc, data);
               if (mine != null) {
                  fit.saw(pixel(mine.x()), pixel(mine.y()), here.x, here.z);
               }
            }
         }
      } else {
         forget();
      }
   }

   private static void forget() {
      layout = null;
      mapHash = 0;
      level = null;
      was = null;
      fit.clear();
      puzzles.clear();
      cleared.clear();
      hadStars.clear();
      emptyChecks = 0;
   }

   private static void checkCleared(Minecraft mc) {
      DungeonLayout.Room here = roomHere();
      if (here != null && mc.level != null) {
         String key = key(here);
         if (!cleared.contains(key)) {
            int stars = 0;

            for (Entity e : mc.level.entitiesForRendering()) {
               if (Entities.name(e).contains("✯")) {
                  DungeonLayout.Room in = layout.roomAt(fit.mapX(e.getX()), fit.mapY(e.getZ()));
                  if (in != null && key(in).equals(key)) {
                     stars++;
                  }
               }
            }

            if (stars > 0) {
               hadStars.add(key);
               emptyChecks = 0;
            } else if (hadStars.contains(key) && ++emptyChecks >= 3) {
               cleared.add(key);
            }
         }
      }
   }

   static boolean clearedHere(DungeonLayout.Room r) {
      return cleared.contains(key(r));
   }

   static RunScore score() {
      if (layout == null) {
         return RunScore.read(Area.sidebar(), 0, 0);
      } else {
         int done = (int)layout.rooms.stream().filter(r -> r.state() == DungeonLayout.State.CLEARED).count();
         return RunScore.read(Area.sidebar(), done, layout.rooms.size());
      }
   }

   static double pixel(byte b) {
      return (b + 128) / 2.0;
   }

   static MapDecoration mine(Minecraft mc, MapItemSavedData data) {
      List<MapDecoration> all = new ArrayList<>();
      data.getDecorations().forEach(all::add);
      if (all.isEmpty()) {
         return null;
      } else if (all.size() == 1) {
         return all.getFirst();
      } else {
         List<MapDecoration> frames = all.stream()
            .filter(dx -> dx.type().equals(MapDecorationTypes.FRAME) || dx.type().equals(MapDecorationTypes.PLAYER))
            .toList();
         if (frames.size() == 1) {
            return frames.getFirst();
         } else if (fit.ready() && mc.player != null) {
            double x = fit.mapX(mc.player.getX());
            double y = fit.mapY(mc.player.getZ());
            MapDecoration best = null;
            double bestD = 100.0;

            for (MapDecoration d : all) {
               double dd = Math.pow(pixel(d.x()) - x, 2.0) + Math.pow(pixel(d.y()) - y, 2.0);
               if (dd < bestD) {
                  bestD = dd;
                  best = d;
               }
            }

            return best;
         } else {
            return null;
         }
      }
   }

   static MapId mapId(Minecraft mc) {
      if (TestMode.map() != null) {
         return TestMode.map();
      } else if (mc.player == null) {
         return null;
      } else {
         Inventory inv = mc.player.getInventory();

         for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            MapId id = (MapId)s.get(DataComponents.MAP_ID);
            if (id != null) {
               return id;
            }
         }

         return null;
      }
   }

   static MapItemSavedData data(Minecraft mc) {
      MapId id = mapId(mc);
      return id != null && mc.level != null ? mc.level.getMapData(id) : null;
   }

   static DungeonLayout layout() {
      return layout;
   }

   static MapFit fit() {
      return fit;
   }

   static boolean placed() {
      return layout != null && fit.ready();
   }

   static DungeonLayout.Room roomHere() {
      Minecraft mc = Minecraft.getInstance();
      return placed() && mc.player != null ? layout.roomAt(fit.mapX(mc.player.getX()), fit.mapY(mc.player.getZ())) : null;
   }

   static String key(DungeonLayout.Room r) {
      int[] c = r.cells().getFirst();

      for (int[] o : r.cells()) {
         if (o[0] < c[0] || o[0] == c[0] && o[1] < c[1]) {
            c = o;
         }
      }

      return c[0] + "," + c[1];
   }

   static String puzzle(DungeonLayout.Room r) {
      return puzzles.get(key(r));
   }

   static void name(DungeonLayout.Room r, String puzzle) {
      puzzles.put(key(r), puzzle);
   }

   static AABB doorBox(Level level, BlockPos about, Block block) {
      BlockPos seed = null;
      double best = Double.MAX_VALUE;

      for (BlockPos p : BlockPos.betweenClosed(about.offset(-7, -12, -7), about.offset(7, 12, 7))) {
         if (level.getBlockState(p).is(block)) {
            double far = Math.pow(p.getX() - about.getX(), 2.0) + Math.pow(p.getZ() - about.getZ(), 2.0) + Math.abs(p.getY() - about.getY()) * 0.01;
            if (far < best) {
               best = far;
               seed = p.immutable();
            }
         }
      }

      if (seed == null) {
         return null;
      } else {
         AABB box = new AABB(seed);
         Set<BlockPos> seen = new HashSet<>(List.of(seed));
         ArrayDeque<BlockPos> spread = new ArrayDeque<>(List.of(seed));

         while (!spread.isEmpty()) {
            BlockPos px = spread.poll();
            box = box.minmax(new AABB(px));

            for (Direction side : Direction.values()) {
               BlockPos n = px.relative(side);
               if (Math.abs(n.getX() - seed.getX()) <= 4
                  && Math.abs(n.getZ() - seed.getZ()) <= 4
                  && Math.abs(n.getY() - seed.getY()) <= 5
                  && level.getBlockState(n).is(block)
                  && seen.add(n)) {
                  spread.add(n);
               }
            }
         }

         return box;
      }
   }

   static double[] bounds(DungeonLayout.Room r) {
      double x0 = Double.MAX_VALUE;
      double z0 = Double.MAX_VALUE;
      double x1 = -Double.MAX_VALUE;
      double z1 = -Double.MAX_VALUE;

      for (int[] c : r.cells()) {
         double px = layout.originX + c[0] * layout.pitch;
         double py = layout.originY + c[1] * layout.pitch;
         x0 = Math.min(x0, fit.worldX(px));
         z0 = Math.min(z0, fit.worldZ(py));
         x1 = Math.max(x1, fit.worldX(px + layout.roomSize));
         z1 = Math.max(z1, fit.worldZ(py + layout.roomSize));
      }

      return new double[]{x0, z0, x1, z1};
   }
}

package dev.zenith.feature.dungeon.puzzle;

import dev.zenith.core.Entities;
import dev.zenith.core.World;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

final class BlazeSolver {
   private static final Pattern HEALTH = Pattern.compile("Blaze\\D*[\\d,]+/([\\d,]+)❤");
   private static final int[] COLOURS = new int[]{-11141291, -171, -26052};
   private static final double RANGE = 4900.0;
   private final Map<Integer, Integer> healths = new HashMap<>();
   private List<Integer> order = List.of();
   private Boolean highestFirst;
   private int ticks;

   void reset() {
      this.healths.clear();
      this.order = List.of();
      this.highestFirst = null;
   }

   static int health(String tag) {
      Matcher m = HEALTH.matcher(tag);
      return m.find() ? Integer.parseInt(m.group(1).replace(",", "")) : 0;
   }

   static Boolean highestFirst(List<BlazeSolver.Blaze> blazes, double eyes) {
      if (blazes.size() < 2) {
         return null;
      } else {
         int most = blazes.stream().mapToInt(BlazeSolver.Blaze::health).max().orElse(0);
         int least = blazes.stream().mapToInt(BlazeSolver.Blaze::health).min().orElse(0);

         for (BlazeSolver.Blaze blaze : blazes) {
            if (blaze.marked() && blaze.health() == most) {
               return true;
            }

            if (blaze.marked() && blaze.health() == least) {
               return false;
            }
         }

         return blazes.stream().mapToDouble(BlazeSolver.Blaze::y).average().orElse(0.0) < eyes;
      }
   }

   static List<Integer> order(List<BlazeSolver.Blaze> blazes, boolean highestFirst) {
      Comparator<BlazeSolver.Blaze> byHealth = Comparator.comparingInt(BlazeSolver.Blaze::health);
      return blazes.stream().sorted(highestFirst ? byHealth.reversed() : byHealth).map(BlazeSolver.Blaze::id).toList();
   }

   void tick(Minecraft mc) {
      if (++this.ticks % 4 == 0) {
         List<BlazeSolver.Blaze> alive = new ArrayList<>();

         for (Entity tag : mc.level.entitiesForRendering()) {
            if (!(tag.distanceToSqr(mc.player) > 4900.0)) {
               int health = health(Entities.name(tag));
               Entity blaze = health == 0 ? null : Entities.owner(tag, e -> e.getType() == EntityType.BLAZE);
               if (blaze != null) {
                  this.healths.put(blaze.getId(), health);
               }
            }
         }

         this.healths.keySet().removeIf(id -> mc.level.getEntity(id) == null || !mc.level.getEntity(id).isAlive());
         this.healths.forEach((id, healthx) -> {
            Entity blazex = mc.level.getEntity(id);
            alive.add(new BlazeSolver.Blaze(id, healthx, blazex.isCurrentlyGlowing(), blazex.getY()));
         });
         if (alive.isEmpty()) {
            this.reset();
         } else {
            if (this.highestFirst == null) {
               this.highestFirst = highestFirst(alive, mc.player.getEyeY());
            }

            this.order = this.highestFirst == null ? alive.stream().map(BlazeSolver.Blaze::id).toList() : order(alive, this.highestFirst);
         }
      }
   }

   void paint(Minecraft mc) {
      Vec3 from = null;

      for (int i = 0; i < this.order.size(); i++) {
         Entity blaze = mc.level.getEntity(this.order.get(i));
         if (blaze != null) {
            int colour = COLOURS[Math.min(i, COLOURS.length - 1)];
            Vec3 middle = blaze.getBoundingBox().getCenter();
            if (i < COLOURS.length) {
               World.box(blaze.getBoundingBox().inflate(0.1), colour, true, true, true);
            }

            World.text(middle.add(0.0, 1.6, 0.0), Integer.toString(i + 1), i < COLOURS.length ? colour : -5592406);
            if (from != null && i < COLOURS.length) {
               World.line(from, middle, colour, 3.0F, true);
            }

            from = middle;
         }
      }
   }

   record Blaze(int id, int health, boolean marked, double y) {
   }
}

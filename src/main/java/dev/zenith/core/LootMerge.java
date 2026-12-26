package dev.zenith.core;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

final class LootMerge {
   static final long WAIT = 150L;
   static final long SAME = 1500L;
   private final List<LootMerge.Told> told = new ArrayList<>();
   private final List<LootFeed.Loot> held = new ArrayList<>();

   void told(String item, long now) {
      this.told.add(new LootMerge.Told(item, now));
   }

   void hold(LootFeed.Loot announced) {
      this.held.add(announced);
   }

   List<LootFeed.Loot> due(long now) {
      List<LootFeed.Loot> out = new ArrayList<>();
      Iterator<LootFeed.Loot> each = this.held.iterator();

      while (each.hasNext()) {
         LootFeed.Loot loot = each.next();
         if (now - loot.at() >= 150L) {
            each.remove();
            if (!this.claimed(loot)) {
               out.add(loot);
            }
         }
      }

      this.told.removeIf(t -> now - t.at > 3000L);
      return out;
   }

   private boolean claimed(LootFeed.Loot loot) {
      Iterator<LootMerge.Told> each = this.told.iterator();

      while (each.hasNext()) {
         LootMerge.Told t = each.next();
         if (Math.abs(t.at - loot.at()) <= 1500L && (Drops.isDrop(t.item, loot.drop().item()) || Drops.isDrop(loot.drop().item(), t.item))) {
            each.remove();
            return true;
         }
      }

      return false;
   }

   void clear() {
      this.told.clear();
      this.held.clear();
   }

   private record Told(String item, long at) {
   }
}

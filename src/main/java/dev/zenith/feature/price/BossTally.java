package dev.zenith.feature.price;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

final class BossTally {
   private final Map<String, int[]> told = new HashMap<>();

   int add(BossTally.Told by, String item, int count) {
      int[] sums = this.told.computeIfAbsent(item.toLowerCase(Locale.ROOT), key -> new int[BossTally.Told.values().length]);
      int before = highest(sums);
      sums[by.ordinal()] += count;
      return highest(sums) - before;
   }

   private static int highest(int[] sums) {
      int most = 0;

      for (int sum : sums) {
         most = Math.max(most, sum);
      }

      return most;
   }

   void clear() {
      this.told.clear();
   }

   static enum Told {
      CHANNEL,
      GROUND,
      CHAT;
   }
}

package dev.zenith.hoard;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class Book {
   Map<String, Integer> tree = new HashMap<>();
   Set<String> known = new HashSet<>();
   Set<String> feats = new HashSet<>();
   Set<String> tips = new HashSet<>();
   Map<String, Long> count = new HashMap<>();
   Map<String, Long> petXp = new HashMap<>();

   int tree(String id) {
      return this.tree.getOrDefault(id, 0);
   }

   long count(String key) {
      return this.count.getOrDefault(key, 0L);
   }

   int petLevel(String pet) {
      return petLevel(this.petXp.getOrDefault(pet, 0L));
   }

   static int petLevel(long xp) {
      return (int)Math.min(100.0, 1.0 + Math.floor(Math.pow(xp / 60.0, 0.55)));
   }

   float petProgress(String pet) {
      int level = this.petLevel(pet);
      if (level >= 100) {
         return 1.0F;
      } else {
         double from = 60.0 * Math.pow(level - 1, 1.8181818181818181);
         double to = 60.0 * Math.pow(level, 1.8181818181818181);
         return (float)Math.clamp((this.petXp.getOrDefault(pet, 0L).longValue() - from) / (to - from), 0.0, 1.0);
      }
   }
}

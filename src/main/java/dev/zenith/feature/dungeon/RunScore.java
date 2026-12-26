package dev.zenith.feature.dungeon;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

record RunScore(int score, int cleared, int rooms) {
   static final int BEST = 300;
   private static final Pattern CLEARED = Pattern.compile("^Cleared: ([\\d.]+)% \\(([\\d,]+)\\)$");

   static RunScore read(List<String> sidebar, int clearedOnMap, int roomsOnMap) {
      for (String line : sidebar) {
         Matcher m = CLEARED.matcher(line.strip());
         if (m.matches()) {
            double percent = Double.parseDouble(m.group(1));
            int score = Integer.parseInt(m.group(2).replace(",", ""));
            if (percent >= 100.0) {
               return new RunScore(score, Math.max(clearedOnMap, roomsOnMap), Math.max(clearedOnMap, roomsOnMap));
            }

            int expected = !(percent <= 0.0) && clearedOnMap != 0 ? (int)Math.round(clearedOnMap * 100 / percent) : 0;
            return new RunScore(score, clearedOnMap, Math.max(expected, roomsOnMap));
         }
      }

      return null;
   }

   int left() {
      return Math.max(0, this.rooms - this.cleared);
   }

   int missing() {
      return Math.max(0, 300 - this.score);
   }

   String grade() {
      return this.score >= 300
         ? "§6§lS+"
         : (this.score >= 270 ? "§eS" : (this.score >= 230 ? "§5A" : (this.score >= 160 ? "§aB" : (this.score >= 100 ? "§9C" : "§cD"))));
   }
}

package dev.zenith.feature.price;

import java.util.List;

public final class WardenProfit extends BossProfit {
   public WardenProfit() {
      super(
         "wardenProfit",
         "Warden Profit",
         "Your Warden kills, what they dropped and the profit, by session and all time.",
         "warden-profit.json",
         "^\\W*THE WARDEN DOWN!",
         List.of(
            "Golem Upgrader",
            "Lament",
            "Warden",
            "Wither Shield Scroll",
            "Warden Core",
            "Golem",
            "Giant's Core",
            "Tier Boost Core",
            "Mysterious Handle",
            "Hot Potato Book",
            "Endstone Rose Bush",
            "End Stone Rose",
            "Livid Dagger"
         )
      );
   }

   @Override
   boolean from(String mob) {
      return mob.equals("warden");
   }

   @Override
   List<Tracker.Row> sample() {
      return List.of(
         new Tracker.Row("Kills", "8", -1),
         new Tracker.Row("Warden", "120M", -10163, "Warden", 1),
         new Tracker.Row("Lament", "35M", -10163, "Lament", 1),
         Tracker.Row.divider(),
         new Tracker.Row("Profit", "+160M", -10688932),
         new Tracker.Row("Per kill", "+20M", -10688932),
         new Tracker.Row("Per hour", "+90M", -10688932)
      );
   }

   @Override
   public float defaultY() {
      return 0.22F;
   }
}

package dev.zenith.feature.price;

import java.util.List;

public final class ProtectorProfit extends BossProfit {
   public ProtectorProfit() {
      super(
         "protectorProfit",
         "Protector Profit",
         "Your Endstone Protector kills, what they dropped and the profit, by session and all time.",
         "protector-profit.json",
         "^\\W*ENDSTONE PROTECTOR DOWN!",
         List.of(
            "Hot Potato Book",
            "Endstone Rose Bush",
            "End Stone Rose",
            "Livid Dagger",
            "Precursor Gear",
            "Golem",
            "Tier Boost Core",
            "Mysterious Handle",
            "Giant's Core"
         )
      );
   }

   @Override
   boolean from(String mob) {
      return mob.equals("endstone_protector");
   }

   @Override
   List<Tracker.Row> sample() {
      return List.of(
         new Tracker.Row("Kills", "24", -1),
         new Tracker.Row("Giant's Core", "38M", -10163, "Giant's Core", 1),
         new Tracker.Row("Hot Potato Book", "2.1M", -10163, "Hot Potato Book", 14),
         Tracker.Row.divider(),
         new Tracker.Row("Profit", "+52M", -10688932),
         new Tracker.Row("Per kill", "+2.2M", -10688932),
         new Tracker.Row("Per hour", "+110M", -10688932)
      );
   }
}

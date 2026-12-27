package dev.zenith.feature.price;

import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.Area;
import dev.zenith.core.LootFeed;
import java.util.ArrayList;
import java.util.List;

public final class ZealotProfit extends Tracker {
   public ZealotProfit() {
      super(
         "zealotTracker",
         "Zealot Profit",
         "Zealot kills, how long since a special one, your drops and the profit. Shows while you're killing zealots in the End or the Rift.",
         "zealots.json"
      );
      this.resets(() -> {});
   }

   @Override
   public void init() {
      super.init();
      ZenithChannel.listen("kill", kill -> {
         String mob = kill.text("mob");
         if (this.enabled() && mob.contains("zealot")) {
            this.touch(System.currentTimeMillis());
            this.count("kills", 1);
            if (mob.contains("special")) {
               this.since(0);
            } else {
               this.count("since", 1);
            }
         }
      });
      LootFeed.listen(loot -> {
         if (this.enabled() && from(loot.mob(), loot.drop().item(), this.recent())) {
            this.drop(loot.drop().item(), loot.drop().count(), System.currentTimeMillis());
         }
      });
   }

   static boolean from(String mob, String item, boolean farming) {
      return mob == null ? false : mob.contains("zealot") || item.equalsIgnoreCase("Goop") && farming && !mob.equals("the_disturbed");
   }

   private static boolean farmland() {
      return Area.inEnd() || Area.place() == Area.Place.RIFT;
   }

   private void since(int kills) {
      for (Tracker.Stats s : this.both()) {
         s.counts.put("since", kills);
      }
   }

   @Override
   List<String> known() {
      return List.of(
         "Summoning Eye",
         "Golden Eye",
         "Warden Catalyst",
         "Rift Pass",
         "Divine Golden Eye",
         "Lustrous Orb",
         "Null Ovoid",
         "Enderman",
         "Warped Stone",
         "InfiniEye",
         "Goop",
         "Spicy Wart",
         "Wolf",
         "Crypt Cache"
      );
   }

   @Override
   boolean countsUnknown() {
      return true;
   }

   @Override
   boolean active() {
      return farmland() && this.recent();
   }

   @Override
   String title() {
      return "Zealots §8· §7" + this.view.get().label;
   }

   @Override
   List<Tracker.Row> rows() {
      Tracker.Stats s = this.shown();
      var valuation = valueDrops(s.drops);
      double profit = valuation.total();
      List<Tracker.Row> out = new ArrayList<>();
      out.add(new Tracker.Row("Kills", Integer.toString(s.count("kills")), -1));
      this.addActivityRate(out, "Kills per hour", s.count("kills"), s.activeMs);
      out.add(new Tracker.Row("Since special", Integer.toString(s.count("since")), -1));
      out.addAll(valuation.rows());
      out.add(Tracker.Row.divider());
      out.add(new Tracker.Row("Profit", signed(profit), -10688932));
      out.add(new Tracker.Row("Per hour", hourly(profit, s.activeMs), -10688932));
      out.add(new Tracker.Row("Time farmed", time(s.activeMs), -1));
      return out;
   }

   @Override
   List<Tracker.Row> sample() {
      return List.of(
         new Tracker.Row("Kills", "842", -1),
         new Tracker.Row("Since special", "96", -1),
         new Tracker.Row("Summoning Eye", "8.4M", -10163, "Summoning Eye", 7),
         new Tracker.Row("Golden Eye", "3.1M", -10163, "Golden Eye", 1),
         Tracker.Row.divider(),
         new Tracker.Row("Profit", "+11.5M", -10688932),
         new Tracker.Row("Per hour", "+46M", -10688932),
         new Tracker.Row("Time farmed", "15m 0s", -1)
      );
   }
}

package dev.zenith.feature.price;

import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.Area;
import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.starfall.OrionMob;
import dev.zenith.core.Chat;
import dev.zenith.core.Drops;
import dev.zenith.feature.starfall.StarfallBook;
import dev.zenith.core.LootFeed;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class OrionProfit extends Tracker {
   private static final String FROM = "starfall_";
   private static final String DUST = "Stardust";
   private static final long TOGETHER = 2000L;
   private static final Pattern STAR = Pattern.compile("^✦ The star held (\\d+)x (.+?) and (\\d+)x Stardust\\.$");
   private static final Pattern BONUS = Pattern.compile("^✦ BONUS! .+ also dropped (\\d+)x (.+)\\.$");
   private static final Pattern SHARE = Pattern.compile("^✦ Your share of the hoard: (.+?)\\.?$");
   private static final Pattern PART = Pattern.compile("([\\d,]+)x ([^,.]+)");
   private static final Pattern RARE = Pattern.compile(
      "^(?:STARFALL DROP!|CRAZY RARE DROP!|OPHION DROP!|RARE DYE!) (.+?)(?: \\((?:guaranteed|\\+.*Magic Find)\\))?$"
   );
   private static final Pattern FALLEN = Pattern.compile("^✦ (?:The star cracks open: |.+ erupts from the star!)");
   public static final List<String> MOBS = dev.zenith.feature.starfall.OrionMob.ALL.stream().map(m -> m.name()).toList();
   private static final Map<String, String> MATERIALS = Map.ofEntries(
      Map.entry("dragons_tooth", "Dragon's Tooth"),
      Map.entry("starhound_fang", "Starhound Fang"),
      Map.entry("bronze_horn", "Bronze Horn"),
      Map.entry("earthborn_sinew", "Earthborn Sinew"),
      Map.entry("talos_ichor", "Talos Ichor"),
      Map.entry("nemean_pelt", "Nemean Pelt"),
      Map.entry("ariadnes_thread", "Ariadne's Thread"),
      Map.entry("scorpius_stinger", "Scorpius Stinger"),
      Map.entry("lernaean_scale", "Lernaean Scale"),
      Map.entry("chimeric_flame", "Chimeric Flame"),
      Map.entry("pythian_laurel", "Pythian Laurel"),
      Map.entry("storm_core", "Storm Core"),
      Map.entry("heart_of_draco", "Heart of Draco"),
      Map.entry("stardust", "Stardust")
   );
   private final BossTally tally = new BossTally();
   private long told;

   private static OrionProfit instance;

   /** The Starfall materials and rare drops a recipe can consume. */
   public static boolean ingredient(String name) {
      return MATERIALS.containsValue(name) || name.equals("Talos Ichur") || name.equals("Fallen Star") || name.equals("Starbreaker Pick")
            || Drops.ORION_REWARDS.contains(name);
   }

   public static OrionProfit get() {
      return instance;
   }

   /** What this session or all time has dropped, for the Starfall journal. */
   public Map<String, Integer> journalDrops(boolean all) {
      return java.util.Collections.unmodifiableMap((all ? this.total : this.session).drops);
   }

   public OrionProfit() {
      super(
         "orionProfit",
         "Orion Profit",
         "Stars cracked, monsters slain and what Orion's Starfall dropped, with the profit. Shows while you're hunting.",
         "orion-profit.json"
      );
      this.resets(() -> {});
      instance = this;
   }

   @Override
   public void init() {
      super.init();
      Chat.listen(line -> {
         if (this.enabled() || DropHistory.active() || DropAlerts.active()) {
            this.line(line.text(), System.currentTimeMillis());
         }
      });
      ZenithChannel.listen("kill", kill -> {
         if (this.enabled() && MOBS.contains(kill.text("name"))) {
            this.touch(System.currentTimeMillis());
            this.count("kills", 1);
         }
      });
      ZenithChannel.listen("sack", sack -> {
         String material = MATERIALS.get(sack.text("item"));
         if ((this.enabled() || DropHistory.active() || DropAlerts.active()) && !ZenithChannel.bossDrops() && material != null && sack.text("source").equals("loot_drop")) {
            this.take(BossTally.Told.CHANNEL, material, sack.count("count"), System.currentTimeMillis());
         }
      });
      LootFeed.listen(loot -> {
         if (this.enabled() && loot.mob() != null && loot.mob().startsWith("starfall_")) {
            this.drop(loot.drop().item(), loot.drop().count(), System.currentTimeMillis());
         }
      });
   }

   @Override
   void swap(boolean on) {
      super.swap(on);
      this.tally.clear();
      this.told = 0L;
   }

   void line(String text, long now) {
      text = StarfallBook.unstack(text);
      Matcher m = STAR.matcher(text);
      boolean star = m.matches();
      if (enabled() && (star || FALLEN.matcher(text).find())) {
         this.touch(now);
         this.count("stars", 1);
      }

      if (!ZenithChannel.bossDrops()) {
         if (star) {
            this.take(BossTally.Told.CHAT, m.group(2), Integer.parseInt(m.group(1)), now);
            this.take(BossTally.Told.CHAT, "Stardust", Integer.parseInt(m.group(3)), now);
         } else if ((m = BONUS.matcher(text)).matches()) {
            this.take(BossTally.Told.CHAT, m.group(2), Integer.parseInt(m.group(1)), now);
         } else if ((m = SHARE.matcher(text)).matches()) {
            Matcher part = PART.matcher(m.group(1));

            while (part.find()) {
               this.take(BossTally.Told.CHAT, part.group(2).strip(), Integer.parseInt(part.group(1).replace(",", "")), now);
            }
         } else if ((m = RARE.matcher(text)).matches() && !m.group(1).contains(" found ")) {
            this.take(BossTally.Told.CHAT, m.group(1), 1, now);
         }
      }
   }

   void take(BossTally.Told by, String item, int count, long now) {
      if (now - this.told > 2000L) {
         this.tally.clear();
      }

      this.told = now;
      int more = this.tally.add(by, item, count);
      if (more > 0) {
         if (OrionMob.COMMON.contains(item) && DropAlerts.active()) {
            DropAlerts.replay(new LootFeed.Loot(new Drops.Drop(item, more), "starfall_material", now, LootFeed.ORDINARY), true);
         }
         DropHistory.fallback("Orion", item, more, now);
         this.drop(item, more, now);
      }
   }

   @Override
   List<String> known() {
      List<String> out = new ArrayList<>(MATERIALS.values());
      out.add("Fallen Star");
      out.addAll(Drops.ORION_REWARDS);
      return out;
   }

   @Override
   boolean countsUnknown() {
      return true;
   }

   @Override
   boolean active() {
      return Area.inEnd() && this.recent();
   }

   @Override
   String title() {
      return "Orion §8· §7" + this.view.get().label;
   }

   @Override
   List<Tracker.Row> rows() {
      Tracker.Stats s = this.shown();
      var valuation = valueDrops(s.drops);
      double profit = valuation.total();
      List<Tracker.Row> out = new ArrayList<>();
      out.add(new Tracker.Row("Stars", Integer.toString(s.count("stars")), -1));
      this.addActivityRate(out, "Stars per hour", s.count("stars"), s.activeMs);
      if (s.count("kills") > 0) {
         out.add(new Tracker.Row("Monsters slain", Integer.toString(s.count("kills")), -1));
      }

      out.addAll(valuation.rows());
      out.add(Tracker.Row.divider());
      out.add(new Tracker.Row("Profit", signed(profit), -10688932));
      out.add(new Tracker.Row("Per star", s.count("stars") == 0 ? "..." : signed(profit / s.count("stars")), -10688932));
      out.add(new Tracker.Row("Per hour", hourly(profit, s.activeMs), -10688932));
      return out;
   }

   @Override
   List<Tracker.Row> sample() {
      return List.of(
         new Tracker.Row("Stars", "64", -1),
         new Tracker.Row("Monsters slain", "41", -1),
         new Tracker.Row("Daedalus Blade", "3B", -10163, "Daedalus Blade", 1),
         new Tracker.Row("Stardust", "18M", -10163, "Stardust", 420),
         Tracker.Row.divider(),
         new Tracker.Row("Profit", "+3.02B", -10688932),
         new Tracker.Row("Per star", "+47M", -10688932),
         new Tracker.Row("Per hour", "+2.1B", -10688932)
      );
   }

   @Override
   public float defaultX() {
      return 0.23F;
   }

   @Override
   public float defaultY() {
      return 0.04F;
   }
}

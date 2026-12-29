package dev.zenith.feature.price;

import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import dev.zenith.setting.DecimalSetting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class CacheProfit extends Tracker {
   private static final Pattern OPENED = Pattern.compile("^[✦☠]\\s*(?:Porier's Present|Crypt Cache)(?: \\(x\\d+\\))?$");
   private static final Pattern SET_DOWN = Pattern.compile("^[✦☠]\\s*You set down (?:a Crypt Cache|Porier's Present)\\b");
   private static final Pattern REWARD = Pattern.compile("^ {2,}(.+?)(?: \\(x\\d+\\))?$");
   private boolean reading;
   private final DecimalSetting cacheCost = this.add(
      new DecimalSetting(
         "cacheCost",
         "Average cache cost (coins)",
         "What you paid per Crypt Cache or Porier's Present. Zero uses the current buy price. Costs apply to opened caches in both session and all-time profit.",
         0.0,
         0.0,
         1.0E12
      )
   );
   private static final List<String> SLAYER_LOOT = List.of(
      "Revenant Flesh",
      "Revenant Viscera",
      "Undead Catalyst",
      "Revenant Catalyst",
      "Zombie Talisman",
      "Beheaded Horror",
      "Rose of Lies",
      "Crypt Cache",
      "Flesh Fang",
      "Shard of the Shredded",
      "Scythe Blade",
      "Warden Heart",
      "Voidgloom Fragment",
      "Null Ovoid",
      "Summoning Eye",
      "Null Atom",
      "Twilight Arrow Poison",
      "Void Talisman",
      "Golden Eye",
      "Seraph Plating",
      "Etherwarp Conduit",
      "Etherwarp Merger",
      "Transmission Tuner",
      "Whetstone",
      "Riftstring",
      "Streak Anchor",
      "Soulflow Pile",
      "Void Fang",
      "High Class Archfiend Dice",
      "Seraph's Tally",
      "Ender Artifact",
      "Void Upgrade Stone",
      "Seraph's Halo",
      "Black Hole Fragment",
      "Magical Scroll",
      "Shadow Warp Scroll",
      "Seraph Quill",
      "The Art of War",
      "Judgement Core"
   );
   private static final List<String> LOOT = List.of(
      "Frozen Fragment",
      "Frozen Core",
      "Crystal Fragment",
      "Ender Dragon",
      "Tiger",
      "Sheep",
      "Enderman",
      "Black Cat",
      "Dragon Scale",
      "Dragon Claw",
      "Aspect of the Dragons",
      "Mysterious Handle",
      "Mythic Carrot",
      "Hot Potato Book",
      "Draconic Talisman",
      "Ancestral Scale",
      "Maxor's Wand",
      "Storm's Wand",
      "Dwarf Turtle Shelmet",
      "Jolly Pink Rock",
      "Pure Seeds",
      "Hardened Scales",
      "Fierce Feather",
      "Suspicious Vial",
      "Travel Scroll to Dragon Nest",
      "Spirit Stone",
      "Optical Lens",
      "Rapid Cannon",
      "Necron's Aegis",
      "Iron Claws",
      "Sharpened Claws",
      "Heroic Stone",
      "Textbook",
      "Crown of Greed",
      "Necromancer's Brooch",
      "Golden Gun",
      "Lucky Clover",
      "Dragon Horn",
      "Golden Egg",
      "Golden Droplet",
      "Midas Jewel",
      "Recombobulator 3000",
      "Golden Hot Potato Book",
      "Arcane Heart",
      "Chaotic Stinger",
      "Berserk Fang",
      "Enderman Cortex Rewriter",
      "Magical Wool Coat",
      "Canned Cat Food",
      "Swallowed Pickaxe"
   );

   public CacheProfit() {
      super(
         "cacheTracker",
         "Cache Profit",
         "Crypt Caches (Porier's Presents for now) opened, everything they gave and what it's worth. Shows while you're opening them.",
         "caches.json"
      );
      this.resets(() -> {});
   }

   @Override
   public void init() {
      super.init();
      Chat.listen(l -> {
         if (this.enabled() || DropHistory.active()) {
            for (String raw : l.component().getString().replaceAll("§.", "").split("\\R")) {
               this.line(raw, System.currentTimeMillis());
            }
         }
      });
   }

   public void importTotals(int opened, Map<String, Integer> drops) {
      this.addTotals(Map.of("opened", opened), drops, 0L);
   }

   @Override
   void swap(boolean on) {
      super.swap(on);
      this.reading = false;
   }

   void line(String raw, long now) {
      String line = raw.strip();
      Matcher reward = REWARD.matcher(raw.stripTrailing());
      if (this.reading && reward.matches()) {
         Loot.add(this, reward.group(1), now);
      } else {
         this.reading = false;
         if (OPENED.matcher(line).matches()) {
            this.reading = true;
            SessionRecap.spent(this.cacheCost.get() > 0.0 ? this.cacheCost.get() : ItemValue.of("Crypt Cache", true));
            if (!enabled()) return;
            this.touch(now);
            this.count("opened", 1);
            this.save();
         } else if (enabled() && SET_DOWN.matcher(line).find()) {
            this.touch(now);
         }
      }
   }

   @Override
   List<String> known() {
      return Stream.concat(SLAYER_LOOT.stream(), LOOT.stream()).filter(item -> !item.endsWith("Dragon Fragment")).distinct().toList();
   }

   @Override
   public List<String> choices() {
      List<String> out = new ArrayList<>(super.choices());
      HashMap<String, Double> prices = new HashMap<>();

      for (String item : out) {
         prices.put(item, this.price(item));
      }

      out.sort(Comparator.<String>comparingDouble(itemx -> prices.get(itemx)).reversed());
      return out;
   }

   @Override
   boolean countsUnknown() {
      return true;
   }

   @Override
   boolean active() {
      return !Area.inDungeon() && this.recent();
   }

   @Override
   String title() {
      return "Caches §8· §7" + this.view.get().label;
   }

   @Override
   List<Tracker.Row> rows() {
      Tracker.Stats s = this.shown();
      var valuation = valueDrops(s.drops);
      double earned = valuation.total();
      int opened = s.count("opened");
      double each = this.cacheCost.get() > 0.0 ? this.cacheCost.get() : ItemValue.of("Crypt Cache", true);
      double spent = each * opened;
      double value = earned - spent;
      int color = value < 0.0 ? -38037 : -10688932;
      List<Tracker.Row> out = new ArrayList<>();
      out.add(new Tracker.Row("Opened", Integer.toString(opened), -1));
      this.addActivityRate(out, "Opens per hour", opened, s.activeMs);
      out.addAll(valuation.rows());
      out.add(Tracker.Row.divider());
      out.add(new Tracker.Row("Cache costs", each > 0.0 ? signed(-spent) : "Unknown", -38037));
      out.add(new Tracker.Row("Profit", each > 0.0 ? signed(value) : "Cost unknown", color));
      out.add(new Tracker.Row("Per cache", opened != 0 && !(each <= 0.0) ? signed(value / opened) : "...", color));
      out.add(new Tracker.Row("Per hour", each > 0.0 ? hourly(value, s.activeMs) : "...", color));
      return out;
   }

   @Override
   List<Tracker.Row> sample() {
      return List.of(
         new Tracker.Row("Opened", "64", -1),
         new Tracker.Row("Dragon Claw", "21M", -10163, "Dragon Claw", 9),
         new Tracker.Row("Summoning Eye", "8.4M", -10163, "Summoning Eye", 7),
         Tracker.Row.divider(),
         new Tracker.Row("Cache costs", "-32M", -38037),
         new Tracker.Row("Profit", "-2.6M", -38037),
         new Tracker.Row("Per cache", "-40.6k", -38037),
         new Tracker.Row("Per hour", "-10.4M", -38037)
      );
   }
}

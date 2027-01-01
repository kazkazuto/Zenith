package dev.zenith.feature.price;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import dev.zenith.core.LootFeed;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.ClientStopping;
import net.fabricmc.loader.api.FabricLoader;

public final class SlayerProfit extends Tracker {
   private static final long AFTER_KILL = 10000L;
   private static final long PAUSE_AFTER = 180000L;
   /** "» Slay 250 Combat XP worth of Wolves. They live in the Ruins. /warp ruins" */
   private static final Pattern WOLVES = Pattern.compile("^» Slay ([\\d,]+) Combat XP worth of Wolves\\.");
   private static final Gson GSON = new Gson();
   private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("slayer.json");
   private final Map<SlayerProfit.Slayer, SlayerProfit.Quests> mine = new EnumMap<>(SlayerProfit.Slayer.class);
   private final Map<SlayerProfit.Slayer, SlayerProfit.Quests> ever = new EnumMap<>(SlayerProfit.Slayer.class);
   private final Map<String, SlayerProfit.Quests> mineTier = new LinkedHashMap<>();
   private final Map<String, SlayerProfit.Quests> everTier = new LinkedHashMap<>();
   private final BoolSetting byTier = this.add(
      new BoolSetting(
         "byTier",
         "Split by tier",
         "The panel counts only the tier you're doing. All time per tier starts from now; switch this off to see every tier together.",
         true
      )
   );
   private SlayerProfit.Slayer slayer = SlayerProfit.Slayer.REVENANT;
   private int tier = 5;
   private boolean started;
   private boolean inQuest;
   private long questEvent;
   private long spawnedAt;
   private long endedAt;
   private long cancelledAt;
   private String boss = "";
   private boolean cancelled;
   private SlayerProfit.Real real;
   private final BoolSetting hideInHub = this.add(
      new BoolSetting("hideInHub", "Hide in the hub", "Only wolves can be fought near the hub, in the Ruins. The panel stays out of it unless you're on a wolf quest.", true)
   );

   public SlayerProfit() {
      super(
         "slayerProfit",
         "Slayer Profit",
         "Drops at market prices minus quest costs, per hour too. Shows while you're doing that slayer, where it's done.",
         "slayer-panel.json"
      );
      this.resets(() -> {
         this.mine.clear();
         this.ever.clear();
         this.mineTier.clear();
         this.everTier.clear();
         this.started = false;
         this.keep();
      });
      this.add(new ActionSetting("resetQuests", "Reset this session's slayers", "Start this session's bosses, costs and drops again.", "Reset", () -> {
         this.mine.clear();
         this.mineTier.clear();
         this.started = false;
      }));
   }

   @Override
   public void init() {
      this.load();
      super.init();
      Chat.listen(l -> {
         if (this.enabled() || DropHistory.active() || dev.zenith.feature.fx.KillEffects.on()) {
            for (String raw : l.text().split("\\R")) {
               if (raw.contains("SLAYER BOSS SLAIN") && !Chat.fromPlayer(raw.strip()))
                  DropHistory.slayerSlain(System.currentTimeMillis());
               if (enabled()) this.line(raw.trim(), System.currentTimeMillis());
            }
         }
      });
      LootFeed.listen(loot -> {
         long now = System.currentTimeMillis();
         if (this.enabled() && from(loot.mob(), this.boss, this.counting(now))) {
            this.loot(loot.drop().item(), loot.drop().count(), now);
         }
      });
      ZenithChannel.listen("slayer_quest", quest -> {
         SlayerProfit.Slayer started = SlayerProfit.Slayer.of(quest.text("type"));
         if (this.enabled() && started != null) {
            this.slayer = started;
            this.tier = quest.count("tier");
            this.begin(System.currentTimeMillis(), Math.round(quest.number("cost")));
         }
      });
      ZenithChannel.listen("slayer", quest -> {
         SlayerProfit.Slayer doing = SlayerProfit.Slayer.of(quest.text("type"));
         if (this.enabled() && quest.flag("active") && doing != null) {
            this.slayer = doing;
            this.tier = quest.count("tier");
            this.inQuest = true;
            this.cancelled = false;
            this.quested(System.currentTimeMillis());
         }
      });
      ZenithChannel.listen("area", area -> {
         if (this.enabled()) {
            ZenithChannel.request("slayer");
         }
      });
      ZenithChannel.listen("slayer_boss", spawned -> {
         if (this.enabled()) {
            this.boss = spawned.text("mob");
            this.spawnedAt = System.currentTimeMillis();
            this.quested(this.spawnedAt);
         }
      });
      ClientLifecycleEvents.CLIENT_STOPPING.register((ClientStopping)mc -> {
         if (this.started) {
            this.keep();
         }
      });
   }

   static boolean from(String mob, String boss, boolean fighting) {
      return mob == null ? fighting : mob.equals(boss) || DropTable.nihil(mob) && DropTable.nihil(boss);
   }

   @Override
   void swap(boolean on) {
      super.swap(on);
      if (on) {
         this.real = new SlayerProfit.Real(
            Map.copyOf(this.mine),
            Map.copyOf(this.ever),
            new LinkedHashMap<>(this.mineTier),
            new LinkedHashMap<>(this.everTier),
            this.slayer,
            this.tier,
            this.started,
            this.inQuest,
            this.questEvent,
            this.spawnedAt,
            this.endedAt,
            this.cancelledAt,
            this.boss,
            this.cancelled
         );
      }

      this.mine.clear();
      this.ever.clear();
      this.mineTier.clear();
      this.everTier.clear();
      this.started = this.inQuest = this.cancelled = false;
      this.questEvent = this.spawnedAt = this.endedAt = this.cancelledAt = 0L;
      if (!on) {
         this.mine.putAll(this.real.mine);
         this.ever.putAll(this.real.ever);
         this.mineTier.putAll(this.real.mineTier);
         this.everTier.putAll(this.real.everTier);
         this.slayer = this.real.slayer;
         this.tier = this.real.tier;
         this.started = this.real.started;
         this.inQuest = this.real.inQuest;
         this.questEvent = this.real.questEvent;
         this.spawnedAt = this.real.spawnedAt;
         this.endedAt = this.real.endedAt;
         this.cancelledAt = this.real.cancelledAt;
         this.boss = this.real.boss;
         this.cancelled = this.real.cancelled;
      }
   }

   private boolean counting(long now) {
      return this.inQuest || now - this.endedAt < 10000L;
   }

   private void line(String line, long now) {
      if (!Chat.fromPlayer(line)) {
         Matcher wolves = WOLVES.matcher(line);
         if (wolves.find()) {
            // Says which slayer it is even if the server's own quest message didn't.
            this.slayer = SlayerProfit.Slayer.SVEN;
            int at = List.of("250", "650", "1650", "3300", "5000").indexOf(wolves.group(1).replace(",", ""));
            if (at >= 0) this.tier = at + 1;
            this.inQuest = true;
            this.cancelled = false;
            this.quested(now);
         } else if (line.startsWith("☠ SLAYER BOSS SPAWNING")) {
            this.spawnedAt = now;
            this.quested(now);
         } else if (line.contains("SLAYER BOSS SLAIN")) {
            this.quested(now);

            for (SlayerProfit.Quests s : this.quests()) {
               s.bosses++;
               if (this.spawnedAt > 0L) {
                  s.killMs = s.killMs + (now - this.spawnedAt);
                  s.timed++;
               }
            }

            this.spawnedAt = 0L;
            this.inQuest = false;
            this.endedAt = now;
            this.keep();
         } else if (line.startsWith("SLAYER QUEST FAILED") || line.contains("Slayer quest cancelled")) {
            if (line.contains("cancelled")) {
               this.cancelled = true;
               this.cancelledAt = now;
            }

            this.inQuest = false;
            this.spawnedAt = 0L;
         }
      }
   }

   private void begin(long now, long fee) {
      this.quested(now);
      this.inQuest = true;
      this.cancelled = false;
      this.cancelledAt = 0L;

      for (SlayerProfit.Quests s : this.quests()) {
         s.quests++;
         s.fees += fee;
      }

      this.keep();
   }

   private void loot(String item, int count, long now) {
      item = canonical(item);
      if (has(dropsOf(this.slayer.label), item)) {
         this.quested(now);

         for (SlayerProfit.Quests s : this.quests()) {
            s.drops.merge(item, count, Integer::sum);
         }
      }
   }

   public void importTotals(String slayerName, int kills, int starts, long coins, long ms, Map<String, Integer> items) {
      SlayerProfit.Slayer which = null;

      for (SlayerProfit.Slayer s : SlayerProfit.Slayer.values()) {
         if (s.label.equals(slayerName)) {
            which = s;
         }
      }

      if (which != null) {
         SlayerProfit.Quests q = of(this.ever, which);
         q.quests += starts;
         q.bosses += kills;
         q.fees += coins;
         q.activeMs += ms;
         items.forEach((item, n) -> q.drops.merge(canonical(item), n, Integer::sum));
         this.keep();
      }
   }

   private List<SlayerProfit.Quests> quests() {
      return List.of(of(this.mine, this.slayer), of(this.ever, this.slayer), this.of(this.mineTier), this.of(this.everTier));
   }

   private static SlayerProfit.Quests of(Map<SlayerProfit.Slayer, SlayerProfit.Quests> map, SlayerProfit.Slayer slayer) {
      return map.computeIfAbsent(slayer, k -> new SlayerProfit.Quests());
   }

   private SlayerProfit.Quests of(Map<String, SlayerProfit.Quests> map) {
      return map.computeIfAbsent(this.slayer.name() + ":" + this.tier, k -> new SlayerProfit.Quests());
   }

   private SlayerProfit.Quests current() {
      boolean session = this.view.get() == Tracker.View.SESSION;
      return this.byTier.on() ? this.of(session ? this.mineTier : this.everTier) : of(session ? this.mine : this.ever, this.slayer);
   }

   long historicalBosses() {
      return ever.values().stream().mapToLong(q -> q.bosses).sum();
   }

   @Override
   void previous(java.util.function.BiConsumer<String,Integer> add) {
      // everTier is a breakdown of the same totals.
      ever.values().forEach(q -> q.drops.forEach(add));
   }

   private void load() {
      try {
         if (!Files.exists(FILE)) {
            return;
         }

         JsonObject saved = (JsonObject)GSON.fromJson(readSaved(FILE), JsonObject.class);
         if (saved == null) {
            return;
         }

         if (saved.has("drops")) {
            SlayerProfit.Quests all = (SlayerProfit.Quests)GSON.fromJson(saved, SlayerProfit.Quests.class);
            long eman = all.drops
               .keySet()
               .stream()
               .filter(item -> has(dropsOf(SlayerProfit.Slayer.VOIDGLOOM.label), item) && !has(dropsOf(SlayerProfit.Slayer.REVENANT.label), item))
               .count();
            SlayerProfit.Slayer main = eman * 2L > all.drops.size() ? SlayerProfit.Slayer.VOIDGLOOM : SlayerProfit.Slayer.REVENANT;
            SlayerProfit.Slayer side = main == SlayerProfit.Slayer.REVENANT ? SlayerProfit.Slayer.VOIDGLOOM : SlayerProfit.Slayer.REVENANT;
            Iterator<Entry<String, Integer>> it = all.drops.entrySet().iterator();

            while (it.hasNext()) {
               Entry<String, Integer> d = it.next();
               if (has(dropsOf(side.label), d.getKey()) && !has(dropsOf(main.label), d.getKey())) {
                  of(this.ever, side).drops.put(d.getKey(), d.getValue());
                  it.remove();
               }
            }

            all.drops.putAll(of(this.ever, main).drops);
            this.ever.put(main, all);
            return;
         }

         if (saved.get("tiers") instanceof JsonObject tiers) {
            for (Entry<String, JsonElement> e : tiers.entrySet()) {
               this.everTier.put(e.getKey(), (SlayerProfit.Quests)GSON.fromJson(e.getValue(), SlayerProfit.Quests.class));
            }
         }

         for (SlayerProfit.Slayer one : SlayerProfit.Slayer.values()) {
            SlayerProfit.Quests q = (SlayerProfit.Quests)GSON.fromJson(saved.get(one.name()), SlayerProfit.Quests.class);
            if (q != null && q.drops != null) {
               this.ever.put(one, q);
            }
         }
      } catch (RuntimeException | IOException var9) {
         Zenith.LOG.warn("Could not read the slayer totals", var9);
      }
   }

   private void quested(long now) {
      if (this.started && now - this.questEvent < 180000L) {
         for (SlayerProfit.Quests s : this.quests()) {
            s.activeMs = s.activeMs + (now - this.questEvent);
         }
      }

      this.started = true;
      this.questEvent = now;
   }

   @Override
   void flush() {
      if (this.started) {
         this.keep();
      }
   }

   private void keep() {
      if (!trial()) {
         try {
            JsonObject out = GSON.toJsonTree(this.ever).getAsJsonObject();
            out.add("tiers", GSON.toJsonTree(this.everTier));
            writeSaved(FILE, GSON.toJson(out));
         } catch (IOException var2) {
            Zenith.LOG.warn("Could not save the slayer totals", var2);
         }
      }
   }

   @Override
   public String id() {
      return "slayer";
   }

   @Override
   public String name() {
      return "Slayer profit";
   }

   /** The boss of the quest you're on or just finished ("Sven Packmaster IV"), or "". */
   public static String questNow() {
      for (var f : dev.zenith.core.Features.all()) if (f instanceof SlayerProfit p) return p.slayer == null ? "" : questBoss(p.slayer.type, p.tier);
      return "";
   }

   static String questBoss(String type, int tier) {
      Slayer group = Slayer.of(type);
      if (group == null || tier < 1 || tier > 5) return "";
      List<String> tiers = tiersOf(group.label);
      int index = tiers.size() + tier - 6;
      return index < 0 ? "" : tiers.get(index);
   }

   private static List<String> tiersOf(String group) {
      if (group.equals(SlayerProfit.Slayer.REVENANT.label)) {
         return List.of("Revenant Horror I", "Revenant Horror II", "Revenant Horror III", "Revenant Horror IV", "Atoned Horror");
      } else if (group.equals(SlayerProfit.Slayer.VOIDGLOOM.label)) {
         return List.of("Voidgloom Seraph II", "Voidgloom Seraph III", "Voidgloom Seraph IV", "Riftborn Seraph");
      } else if (group.equals(SlayerProfit.Slayer.SVEN.label)) {
         return List.of("Sven Packmaster I", "Sven Packmaster II", "Sven Packmaster III", "Sven Packmaster IV", "Fenrir");
      } else {
         return group.equals(SlayerProfit.Slayer.VOIDBOUND.label)
            ? List.of("Umbral Wyrmling", "Dreadfang Drake", "Abyssal Harbinger", "Endermauler", DropTable.NIHIL)
            : List.of();
      }
   }

   // The bundled drop table is immutable for the lifetime of the client. User choices stay live.
   private static final Map<String, List<String>> DROPS = new LinkedHashMap<>();
   static {
      for (Slayer group : Slayer.values()) {
         DROPS.put(group.label, List.copyOf(DropTable.of(tiersOf(group.label)::contains)));
      }
   }

   private static List<String> dropsOf(String group) {
      return DROPS.getOrDefault(group, List.of());
   }

   private static boolean has(List<String> list, String item) {
      for (String name : list) if (name.equalsIgnoreCase(item)) return true;
      return false;
   }

   @Override
   Set<String> seen() {
      return Set.of();
   }

   @Override
   List<String> known() {
      return Arrays.stream(SlayerProfit.Slayer.values()).flatMap(s -> dropsOf(s.label).stream()).distinct().toList();
   }

   @Override
   public Map<String, List<String>> groups() {
      LinkedHashMap<String, List<String>> out = new LinkedHashMap<>();

      for (SlayerProfit.Slayer s : SlayerProfit.Slayer.values()) {
         for (String boss : tiersOf(s.label)) {
            out.put(s.label + "|" + boss, DropTable.of(boss::equals));
         }
      }

      return out;
   }

   @Override
   public boolean counted(String group, String item) {
      int separator = group.indexOf('|');
      if (separator >= 0) group = group.substring(0, separator);
      Boolean chosen = Config.get().trackerDrops.getOrDefault(this.id(), Map.of()).get((group + ":" + item).toLowerCase(Locale.ROOT));
      return chosen != null ? chosen : has(dropsOf(group), item);
   }

   @Override
   public void setCounted(String group, String item, boolean on) {
      int separator = group.indexOf('|');
      if (separator >= 0) group = group.substring(0, separator);
      Config.get().trackerDrops.computeIfAbsent(this.id(), k -> new LinkedHashMap<>()).put((group + ":" + item).toLowerCase(Locale.ROOT), on);
   }

   @Override
   public boolean counted(String item) {
      String group = this.slayer.label;
      if (!has(dropsOf(group), item)) return false;
      var choices = Config.get().trackerDrops.get(this.id());
      return choices == null || !Boolean.FALSE.equals(choices.get((group + ":" + item).toLowerCase(Locale.ROOT)));
   }

   @Override
   boolean active() {
      if (this.started && !this.cancelled) {
         // Wolves live in the Ruins, a part of the hub.
         if (this.hideInHub.on() && Area.place() == Area.Place.HUB && !(this.slayer == SlayerProfit.Slayer.SVEN && this.inQuest)) {
            return false;
         } else {
            Area.Place at = Area.place();

            boolean here = switch (this.slayer) {
               case REVENANT -> at != Area.Place.END && at != Area.Place.VOID_SEPULTURE && at != Area.Place.DUNGEON && at != Area.Place.RIFT;
               case VOIDGLOOM -> Area.inEnd() || at == Area.Place.RIFT;
               case VOIDBOUND -> at == Area.Place.RIFT || at == Area.Place.UNKNOWN;
               case SVEN -> at == Area.Place.RUINS || at == Area.Place.HUB || at == Area.Place.UNKNOWN;
            };
            return here && (this.idle.get() == 0 || this.inQuest || System.currentTimeMillis() - this.questEvent < this.idle.get().intValue() * 60000L);
         }
      } else {
         return false;
      }
   }

   @Override
   boolean empty() {
      return this.view.get() == Tracker.View.SESSION && this.current().quests == 0;
   }

   @Override
   String title() {
      return this.slayer.label + (this.byTier.on() ? " " + this.tier : "") + " §8· §7" + this.view.get().label;
   }

   @Override
   List<Tracker.Row> rows() {
      SlayerProfit.Quests s = this.current();
      var valuation = valueDrops(s.drops);
      double earned = valuation.total();
      double profit = earned - s.fees;
      List<Tracker.Row> out = new ArrayList<>();
      out.add(new Tracker.Row("Bosses", Integer.toString(s.bosses), -1));
      this.addActivityRate(out, "Kills per hour", s.bosses, s.activeMs);
      out.add(new Tracker.Row("Drops", signed(earned), -10688932));
      out.add(new Tracker.Row("Quest costs", signed(-s.fees), -38037));
      out.add(new Tracker.Row("Profit", signed(profit), profit < 0.0 ? -38037 : -10688932));
      out.add(new Tracker.Row("Time", time(s.activeMs), -1));
      out.add(new Tracker.Row("Per hour", hourly(profit, s.activeMs), profit < 0.0 ? -38037 : -10688932));
      out.add(new Tracker.Row("Avg kill", s.timed == 0 ? "..." : String.format(Locale.ROOT, "%.1fs", s.killMs / 1000.0 / s.timed), -1));
      List<Tracker.Row> best = valuation.rows();
      if (!best.isEmpty()) {
         out.add(Tracker.Row.divider());
      }

      out.addAll(best);
      return out;
   }

   @Override
   List<Tracker.Row> sample() {
      return List.of(
         new Tracker.Row("Bosses", "24", -1),
         new Tracker.Row("Drops", "+182.4M", -10688932),
         new Tracker.Row("Quest costs", "-108M", -38037),
         new Tracker.Row("Profit", "+74.4M", -10688932),
         new Tracker.Row("Time", "21m 4s", -1),
         new Tracker.Row("Per hour", "+212M", -10688932),
         new Tracker.Row("Avg kill", "4.2s", -1),
         Tracker.Row.divider(),
         new Tracker.Row("Revenant Viscera", "96M", -10163, "Revenant Viscera", 24)
      );
   }

   private static final class Quests {
      int quests;
      int bosses;
      int timed;
      long fees;
      long activeMs;
      long killMs;
      Map<String, Integer> drops = new LinkedHashMap<>();
   }

   private record Real(
      Map<SlayerProfit.Slayer, SlayerProfit.Quests> mine,
      Map<SlayerProfit.Slayer, SlayerProfit.Quests> ever,
      Map<String, SlayerProfit.Quests> mineTier,
      Map<String, SlayerProfit.Quests> everTier,
      SlayerProfit.Slayer slayer,
      int tier,
      boolean started,
      boolean inQuest,
      long questEvent,
      long spawnedAt,
      long endedAt,
      long cancelledAt,
      String boss,
      boolean cancelled
   ) {
   }

   private static enum Slayer {
      REVENANT("Revenant", "ZOMBIE"),
      VOIDGLOOM("Voidgloom", "ENDERMAN"),
      VOIDBOUND("Voidbound", "VOIDBOUND_DRAGON"),
      SVEN("Sven", "WOLF");

      final String label;
      final String type;

      private Slayer(String label, String type) {
         this.label = label;
         this.type = type;
      }

      static SlayerProfit.Slayer of(String type) {
         for (SlayerProfit.Slayer slayer : values()) {
            if (slayer.type.equalsIgnoreCase(type) || slayer == SVEN && type != null && type.toUpperCase(Locale.ROOT).matches("WOLF.*|SVEN.*|FENRIR")) {
               return slayer;
            }
         }

         return null;
      }
   }
}

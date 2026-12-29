package dev.zenith.feature.price;

import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import dev.zenith.core.LootFeed;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public abstract class BossProfit extends Tracker {
   private static final Pattern DAMAGE = Pattern.compile("^Your Damage: ([\\d,.]+)[KMB]?\\b");
   private static final long BEFORE = 3000L;
   private static final long AFTER = 30000L;
   private final Pattern down;
   private final List<String> loot;
   private final List<BossProfit.Early> early = new ArrayList<>();
   private final BossTally tally = new BossTally();
   private String defeated = "";
   private long titled;
   private long open;

   BossProfit(String id, String name, String description, String fileName, String down, List<String> loot) {
      super(id, name, description, fileName);
      this.down = Pattern.compile(down);
      this.loot = loot;
      this.resets(() -> {});
   }

   @Override
   public void init() {
      super.init();
      Chat.listen(l -> {
         if (this.enabled() || DropHistory.active() || dev.zenith.feature.fx.KillEffects.on()) {
            for (String raw : l.component().getString().replaceAll("§.", "").split("\\R")) {
               this.line(raw.strip(), System.currentTimeMillis());
            }
         }
      });
      LootFeed.listen(l -> {
         if (this.enabled()) {
            this.told(l.mob(), l.drop().item(), l.drop().count(), System.currentTimeMillis());
         }
      });
   }

   @Override
   void swap(boolean on) {
      super.swap(on);
      this.titled = this.open = 0L;
      this.early.clear();
      this.tally.clear();
   }

   abstract boolean from(String var1);

   void told(String mob, String item, int count, long now) {
      if (mob != null) {
         if (this.from(mob)) {
            this.reward(item, count, now);
         }
      } else if (this.tracks(item) && !ZenithChannel.bossDrops()) {
         this.take(BossTally.Told.CHANNEL, item, count, now);
      }
   }

   final void take(BossTally.Told by, String item, int count, long now) {
      if (now >= this.open) {
         this.early.removeIf(e -> now - e.at >= 3000L);
         this.early.add(new BossProfit.Early(by, item, count, now));
      } else {
         int more = this.tally.add(by, canonical(item), count);
         if (more > 0) {
            if (this instanceof DragonProfit) DropHistory.fallback(defeated, item, more, now);
            this.reward(item, more, now);
         }
      }
   }

   void line(String line, long now) {
      if (this.down.matcher(line).find()) {
         this.titled = now;
         defeated = this instanceof DragonProfit ? line.replaceFirst("^\\W*", "").split(" DOWN!")[0]
            : this instanceof WardenProfit ? "Warden" : "Endstone Protector";
      } else {
         Matcher m = DAMAGE.matcher(line);
         if (m.find()) {
            if (this.titled != 0L && now - this.titled < 2000L && this.qualifies(m.group(1))) {
               this.open = now + 30000L;
               this.tally.clear();
               DropHistory.summary(defeated, now);
               if (enabled()) {
                  this.touch(now);
                  this.completed(now);
                  this.save();
               }
               List<BossProfit.Early> waiting = List.copyOf(this.early);
               this.early.clear();

               for (BossProfit.Early e : waiting) {
                  if (now - e.at < 3000L) {
                     this.take(e.by, e.item, e.count, now);
                  }
               }
            }

            this.titled = 0L;
         }
      }
   }

   boolean tracks(String item) {
      return this.loot.stream().anyMatch(canonical(item)::equalsIgnoreCase);
   }

   boolean qualifies(String damage) {
      return !damage.matches("[0.,]+");
   }

   void completed(long now) {
      this.count("kills", 1);
   }

   void reward(String item, int count, long now) {
      this.drop(item, count, now);
   }

   @Override
   List<String> known() {
      return this.loot;
   }

   @Override
   boolean countsUnknown() {
      return true;
   }

   @Override
   boolean active() {
      if (!this.recent()) return false;
      return Area.inEnd() || (Area.place() == Area.Place.RIFT
         && (this instanceof ProtectorProfit || this instanceof WardenProfit));
   }

   @Override
   String title() {
      return this.name() + " §8· §7" + this.view.get().label;
   }

   @Override
   List<Tracker.Row> rows() {
      Tracker.Stats s = this.shown();
      var valuation = valueDrops(s.drops);
      double profit = valuation.total();
      List<Tracker.Row> out = new ArrayList<>();
      out.add(new Tracker.Row("Kills", Integer.toString(s.count("kills")), -1));
      this.addActivityRate(out, "Kills per hour", s.count("kills"), s.activeMs);
      out.addAll(valuation.rows());
      out.add(Tracker.Row.divider());
      out.add(new Tracker.Row("Profit", signed(profit), -10688932));
      out.add(new Tracker.Row("Per kill", s.count("kills") == 0 ? "..." : signed(profit / s.count("kills")), -10688932));
      out.add(new Tracker.Row("Per hour", hourly(profit, s.activeMs), -10688932));
      return out;
   }

   @Override
   public float defaultX() {
      return 0.57F;
   }

   private record Early(BossTally.Told by, String item, int count, long at) {
   }
}

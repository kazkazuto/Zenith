package dev.zenith.feature.price;

import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.Chat;
import dev.zenith.core.LootFeed;
import dev.zenith.feature.rift.Rift;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class DisturbedProfit extends Tracker {
   private static final Pattern DROPPED = Pattern.compile("^(?:THE DISTURBED DROPPED|RNG METER)(?: \\(x\\d+\\))?$");
   private static final Pattern REWARD = Pattern.compile("^ {2,}(.+?)(?: \\(x\\d+\\))?$");
   static final Pattern TOP = Pattern.compile("^(?:\\+([\\d,]+) [^,]+, )?([\\d,]+) Rift Goo and ([\\d,]+) Gelatinous Membranes?(?: \\(top three\\))?");
   private static final String BOSS = "the_disturbed";
   private static final Pattern PLACED = Pattern.compile("^(?:✦ )?(?:\\[[^\\]]+] )?(\\w{1,16}) squeezes the goop into the altar\\.");
   private static final Pattern DAMAGE = Pattern.compile("^Your Damage: [\\d,.]+ \\(");
   private boolean reading;
   private long wokeAt;

   public DisturbedProfit() {
      super(
         "disturbedTracker",
         "Disturbed Profit",
         "Goop placed, the Disturbed's drops and rewards, and the profit after the goop. Shows while you're fighting it.",
         "disturbed.json"
      );
      this.resets(() -> {});
   }

   @Override
   public void init() {
      super.init();
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         if (this.enabled() && Rift.disturbedActive()) {
            this.wokeAt = System.currentTimeMillis();
            this.touch(this.wokeAt);
         }
      });
      Chat.listen(l -> {
         if (this.enabled() || DropHistory.active() || dev.zenith.feature.fx.KillEffects.on()) {
            for (String raw : l.component().getString().replaceAll("§.", "").split("\\R")) {
               this.line(raw, System.currentTimeMillis());
            }
         }
      });
      LootFeed.listen(loot -> {
         if (this.enabled() && "the_disturbed".equals(loot.mob())) {
            this.drop(loot.drop().item(), loot.drop().count(), System.currentTimeMillis());
         }
      });
   }

   @Override
   void swap(boolean on) {
      super.swap(on);
      this.reading = false;
      this.wokeAt = 0L;
   }

   void line(String raw, long now) {
      String line = raw.strip();
      Matcher m = REWARD.matcher(raw.stripTrailing());
      if (this.reading && m.matches()) {
         if (!ZenithChannel.bossDrops() && !m.group(1).startsWith("RNG METER")) {
            Loot.add(this, m.group(1), now);
         }
      } else {
         this.reading = false;
         if (!DROPPED.matcher(line).matches() || !line.startsWith("THE") && now - this.lastEvent >= 10000L) {
            if ((m = TOP.matcher(line)).find()) {
               if (ZenithChannel.bossDrops()) {
                  return;
               }

               if (m.group(1) != null) {
                  Loot.add(this, m.group(1) + " Crypt Cache", now);
               }

               Loot.add(this, m.group(2) + " Rift Goo", now);
               Loot.add(this, m.group(3) + " Gelatinous Membrane", now);
            } else if ((m = PLACED.matcher(line)).find()) {
               this.wokeAt = now;
               LocalPlayer player = Minecraft.getInstance().player;
               if (player == null || !player.getGameProfile().name().equalsIgnoreCase(m.group(1))) {
                  return;
               }

               if (!enabled()) return;
               this.touch(now);
               this.count("goop", 1);
               this.save();
            } else if (line.contains("has woken something under the altar") && !Chat.said(line)) {
               this.wokeAt = now;
            } else if (DAMAGE.matcher(line).find() && now - this.wokeAt < 600000L) {
               this.wokeAt = 0L;
               DropHistory.summary("The Disturbed", now);
               if (!enabled()) return;
               this.touch(now);
               this.count("fights", 1);
               this.save();
            }
         } else {
            this.reading = true;
            if (enabled()) this.touch(now);
         }
      }
   }

   @Override
   List<String> known() {
      return List.of(
         "Rift Goo",
         "Gelatinous Membrane",
         "Crypt Cache",
         "Goop",
         "Habanero Pepper",
         "Training Weights",
         "Rift Shard",
         "Spicy Wart",
         "Primordial Ooze",
         "Heart of the Disturbed",
         "Rift Hourglass",
         "Corrupted Core",
         "The Art of War",
         "Implosion Scroll",
         "Necron's Handle"
      );
   }

   @Override
   boolean countsUnknown() {
      return true;
   }

   @Override
   boolean active() {
      return Rift.clock() != null && (Rift.disturbedActive() || this.recent());
   }

   @Override
   String title() {
      return "Disturbed §8· §7" + this.view.get().label;
   }

   @Override
   List<Tracker.Row> rows() {
      Tracker.Stats s = this.shown();
      double goop = this.price("Goop") * s.count("goop");
      var valuation = valueDrops(s.drops);
      double profit = valuation.total() - goop;
      List<Tracker.Row> out = new ArrayList<>();
      out.add(new Tracker.Row("Fights", Integer.toString(s.count("fights")), -1));
      this.addActivityRate(out, "Fights per hour", s.count("fights"), s.activeMs);
      out.add(new Tracker.Row("Goop placed", Integer.toString(s.count("goop")), -1));
      out.addAll(valuation.rows());
      out.add(Tracker.Row.divider());
      out.add(new Tracker.Row("Goop cost", signed(-goop), -38037));
      out.add(new Tracker.Row("Profit", signed(profit), profit < 0.0 ? -38037 : -10688932));
      out.add(new Tracker.Row("Per hour", hourly(profit, s.activeMs), profit < 0.0 ? -38037 : -10688932));
      return out;
   }

   @Override
   List<Tracker.Row> sample() {
      return List.of(
         new Tracker.Row("Fights", "12", -1),
         new Tracker.Row("Goop placed", "5", -1),
         new Tracker.Row("Necron's Handle", "100B", -10163, "Necron's Handle", 1),
         new Tracker.Row("Rift Goo", "6.2M", -10163, "Rift Goo", 168),
         Tracker.Row.divider(),
         new Tracker.Row("Goop cost", "-20M", -38037),
         new Tracker.Row("Profit", "+100B", -10688932),
         new Tracker.Row("Per hour", "+200B", -10688932)
      );
   }
}

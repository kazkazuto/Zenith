package dev.zenith.feature.price;

import dev.zenith.core.LootFeed;
import dev.zenith.core.DropColours;
import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.Chat;
import dev.zenith.core.Drops;
import dev.zenith.core.GroundLoot;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public class DragonProfit extends BossProfit {
   private static final Pattern PLACED = Pattern.compile("^» You placed an? (Summoning Eye|Golden Eye)\\b");
   private static final String DRAGON_DOWN = "^\\W*[A-Z]+ DRAGON DOWN!";
   private static final Pattern DOWN = Pattern.compile("^\\W*[A-Z]+ DRAGON DOWN!");
   private static final Pattern GOLDEN_DOWN = Pattern.compile("^\\W*GOLDEN DRAGON DOWN!");
   private static final Pattern OBTAINED = Pattern.compile("^(?:\\[[^]]+]\\s+)*(\\w{1,16})(?:\\s+♲)? has obtained (.+)!$");
   private static final String SUMMARY = "Here is your loot from the last dragon:";
   private static final String EYE = "Summoning Eye";
   private static final String GOLDEN_EYE = "Golden Eye";
   private boolean golden;
   private boolean readingSummary;
   private boolean awaitingDamage;
   private int eyesThisDragon;

   public DragonProfit() {
      super(
         "dragonProfit",
         "Dragon Profit",
         "Your dragon kills, what they dropped and the profit after your Summoning Eyes and Golden Eyes, by session and all time.",
         "dragon-profit.json",
         "^\\W*[A-Z]+ DRAGON DOWN!",
         DropTable.of(mob -> mob.endsWith(" Dragon"))
      );
   }

   @Override
   void line(String line, long now) {
      Matcher placed = PLACED.matcher(line);
      if (placed.find()) {
         this.eyesThisDragon++;
         if (!enabled()) return;
         this.touch(now);
         this.count(placed.group(1).equals("Golden Eye") ? "goldenEyes" : "eyes", 1);
         this.save();
      } else {
         if (DOWN.matcher(line).find()) {
            this.golden = GOLDEN_DOWN.matcher(line).find();
            this.awaitingDamage = true;
            this.readingSummary = false;
         }

         if (ZenithChannel.bossDrops() || !this.read(line, now)) {
            if (!Chat.said(line)) {
               super.line(line, now);
               if (this.awaitingDamage && line.startsWith("Your Damage:") || line.contains("Dragon Egg has respawned") || line.contains("The Egg has Spawned")) {
                  this.awaitingDamage = false;
                  this.eyesThisDragon = 0;
               }
            }
         }
      }
   }

   @Override
   void swap(boolean on) {
      super.swap(on);
      this.golden = this.readingSummary = this.awaitingDamage = false;
      this.eyesThisDragon = 0;
   }

   private boolean read(String line, long now) {
      if (line.equals("Here is your loot from the last dragon:")) {
         this.readingSummary = true;
         return true;
      } else {
         Drops.Drop item = null;
         Matcher obtained = OBTAINED.matcher(line);
         if (this.readingSummary && line.startsWith("- ")) {
            item = Drops.item(line.substring(2), Drops.Source.SUMMARY);
         } else {
            this.readingSummary = false;
            if (obtained.matches() && this.personalReward(obtained.group(1))) {
               item = Drops.item(obtained.group(2));
            }
         }

         if (item == null) {
            return false;
         } else {
            this.take(BossTally.Told.CHAT, item.item(), item.count(), now);
            return true;
         }
      }
   }

   /** The rarity of the pet you were just told about, and a pet counted before that line arrived. */
   private String petColour;
   private long petColourAt, unnamedAt;
   private boolean summaryShown;

   /** Reads the colour of the pet's name off your own reward lines. */
   private void rarity(String legacy, long now) {
      String plain = legacy.replaceAll("§.", "").strip();
      if (plain.equals("Here is your loot from the last dragon:")) {
         this.summaryShown = true;
         return;
      }

      Matcher obtained = OBTAINED.matcher(plain);
      boolean listed = this.summaryShown && plain.startsWith("- ");
      this.summaryShown = listed;
      if (!listed && !(obtained.matches() && this.personalReward(obtained.group(1)))) return;
      String colour = DropColours.colourOf(legacy, "Ender Dragon");
      if (colour == null) return;
      this.petColour = colour;
      this.petColourAt = now;
      if (now - this.unnamedAt < 10_000L) {
         this.unnamedAt = 0L;
         String named = PetRarity.named("Ender Dragon", colour);
         if (!named.equals("Ender Dragon")) {
            for (Tracker.Stats s : this.both()) {
               if (s.drops.getOrDefault("Ender Dragon", 0) > 0) {
                  s.drops.merge("Ender Dragon", -1, (a, b) -> a + b == 0 ? null : a + b);
                  s.drops.merge(named, 1, Integer::sum);
               }
            }

            this.save();
         }
      }
   }

   @Override
   void reward(String item, int count, long now) {
      if (item.equalsIgnoreCase("Ender Dragon") || item.endsWith("] Ender Dragon")) {
         item = "Ender Dragon";
         if (now - this.petColourAt < 10_000L) item = PetRarity.named(item, this.petColour);
         else this.unnamedAt = now;
      }

      super.reward(item, count, now);
   }

   @Override
   public void init() {
      Chat.listen(l -> {
         if (this.enabled() && !Chat.said(l.text())) this.rarity(LootFeed.legacy(l.component()), System.currentTimeMillis());
      });
      super.init();
      GroundLoot.listen(found -> {
         if ((this.enabled() || DropHistory.active()) && !ZenithChannel.bossDrops()) {
            this.take(BossTally.Told.GROUND, found.drop().item(), found.drop().count(), System.currentTimeMillis());
         }
      });
   }

   @Override
   boolean from(String mob) {
      return mob.endsWith("_dragon") && !DropTable.nihil(mob);
   }

   @Override
   boolean tracks(String item) {
      return false;
   }

   boolean personalReward(String name) {
      LocalPlayer player = Minecraft.getInstance().player;
      return player != null && name.equalsIgnoreCase(player.getGameProfile().name());
   }

   @Override
   boolean qualifies(String damage) {
      return super.qualifies(damage) || this.golden && this.eyesThisDragon > 0;
   }

   @Override
   void completed(long now) {
      super.completed(now);
      if (this.golden) {
         this.count("goldenKills", 1);
      }
   }

   @Override
   List<Tracker.Row> rows() {
      Tracker.Stats s = this.shown();
      var valuation = valueDrops(s.drops);
      double earned = valuation.total();
      double spent = this.price("Summoning Eye") * s.count("eyes");
      double goldenSpent = s.count("goldenEyes") == 0 ? 0.0 : this.price("Golden Eye") * s.count("goldenEyes");
      double profit = earned - spent - goldenSpent;
      List<Tracker.Row> out = new ArrayList<>();
      out.add(new Tracker.Row("Kills", Integer.toString(s.count("kills")), -1));
      this.addActivityRate(out, "Kills per hour", s.count("kills"), s.activeMs);
      if (s.count("goldenKills") > 0) {
         out.add(new Tracker.Row("Golden Dragon kills", Integer.toString(s.count("goldenKills")), -1));
      }

      out.addAll(valuation.rows());
      out.add(Tracker.Row.divider());
      out.add(new Tracker.Row("Eyes placed (" + s.count("eyes") + ")", signed(-spent), -38037));
      if (s.count("goldenEyes") > 0) {
         out.add(new Tracker.Row("Golden Eyes placed (" + s.count("goldenEyes") + ")", signed(-goldenSpent), -38037));
      }

      out.add(new Tracker.Row("Profit", signed(profit), profit < 0.0 ? -38037 : -10688932));
      out.add(new Tracker.Row("Per kill", s.count("kills") == 0 ? "..." : signed(profit / s.count("kills")), profit < 0.0 ? -38037 : -10688932));
      out.add(new Tracker.Row("Per hour", hourly(profit, s.activeMs), profit < 0.0 ? -38037 : -10688932));
      return out;
   }

   @Override
   List<Tracker.Row> sample() {
      return List.of(
         new Tracker.Row("Kills", "12", -1),
         new Tracker.Row("Dragon Claw", "18M", -10163, "Dragon Claw", 1),
         Tracker.Row.divider(),
         new Tracker.Row("Eyes placed (48)", "-48M", -38037),
         new Tracker.Row("Profit", "+31M", -10688932),
         new Tracker.Row("Per kill", "+2.6M", -10688932),
         new Tracker.Row("Per hour", "+90M", -10688932)
      );
   }

   @Override
   public float defaultY() {
      return 0.66F;
   }
}

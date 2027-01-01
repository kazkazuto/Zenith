package dev.zenith.feature.price;

import dev.zenith.core.LootFeed;
import dev.zenith.core.DropColours;
import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.Chat;
import dev.zenith.core.Drops;
import dev.zenith.core.GroundLoot;
import dev.zenith.setting.BoolSetting;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public class DragonProfit extends BossProfit {
   private static final Pattern PLACED = Pattern.compile("^» You placed an? (Summoning Eye|Golden Eye|Astral Eye)\\b");
   private static final String DRAGON_DOWN = "^\\W*[A-Z]+ DRAGON DOWN!";
   private static final Pattern DOWN = Pattern.compile("^\\W*[A-Z]+ DRAGON DOWN!");
   private static final Pattern GOLDEN_DOWN = Pattern.compile("^\\W*GOLDEN DRAGON DOWN!");
   private static final Pattern OBTAINED = Pattern.compile("^(?:\\[[^]]+]\\s+)*(\\w{1,16})(?:\\s+♲)? has obtained (.+)!$");
   private static final String SUMMARY = "Here is your loot from the last dragon:";
   private static final String EYE = "Summoning Eye";
   private static final String GOLDEN_EYE = "Golden Eye";
   private final BoolSetting npcPrices = add(new BoolSetting("npcPrices", "NPC prices", "Count drops for what an NPC pays, not their auction or bazaar price. A price you set yourself still counts.", true));
   private boolean golden;
   private boolean readingSummary;
   private boolean awaitingDamage;
   private int eyesThisDragon;

   public DragonProfit() {
      super(
         "dragonProfit",
         "Dragon Profit",
         "Your dragon kills, what they dropped and the profit after your Summoning, Golden and Astral Eyes, by session and all time.",
         "dragon-profit.json",
         "^\\W*[A-Z]+ DRAGON DOWN!",
         DropTable.of(mob -> mob.endsWith(" Dragon"))
      );
   }

   @Override
   boolean npcOnly() {
      return this.npcPrices.on();
   }

   /** Golden Eyes are bought, and an NPC has no price for them, so what you paid is their market price. */
   private double eyePrice(String eye) {
      double price = this.price(eye);
      return price > 0.0 ? price : this.marketPrice(eye);
   }

   @Override
   void line(String line, long now) {
      Matcher placed = PLACED.matcher(line);
      if (placed.find()) {
         this.eyesThisDragon++;
         if (!enabled()) return;
         this.touch(now);
         this.count(switch (placed.group(1)) { case "Golden Eye" -> "goldenEyes"; case "Astral Eye" -> "astralEyes"; default -> "eyes"; }, 1);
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
   private String petColour, petNamed = "", unnamed = "";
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
      String pet = null, colour = null;
      for (String one : PetRarity.PETS) {
         colour = DropColours.colourOf(legacy, one);
         if (colour != null) {
            pet = one;
            break;
         }
      }

      if (pet == null) return;
      this.petNamed = pet;
      this.petColour = colour;
      this.petColourAt = now;
      if (now - this.unnamedAt < 10_000L && pet.equals(this.unnamed)) {
         this.unnamedAt = 0L;
         String named = PetRarity.named(pet, colour);
         if (!named.equals(pet)) {
            for (Tracker.Stats s : this.both()) {
               if (s.drops.getOrDefault(pet, 0) > 0) {
                  s.drops.merge(pet, -1, (a, b) -> a + b == 0 ? null : a + b);
                  s.drops.merge(named, 1, Integer::sum);
               }
            }

            this.save();
         }
      }
   }

   @Override
   void reward(String item, int count, long now) {
      String pet = PetRarity.pet(item);
      if (pet != null) {
         item = pet;
         if (now - this.petColourAt < 10_000L && pet.equals(this.petNamed)) item = PetRarity.named(item, this.petColour);
         else {
            this.unnamed = pet;
            this.unnamedAt = now;
         }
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
      double spent = this.eyePrice("Summoning Eye") * s.count("eyes");
      double goldenSpent = s.count("goldenEyes") == 0 ? 0.0 : this.eyePrice("Golden Eye") * s.count("goldenEyes");
      double astralSpent = s.count("astralEyes") == 0 ? 0.0 : this.eyePrice("Astral Eye") * s.count("astralEyes");
      double profit = earned - spent - goldenSpent - astralSpent;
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

      if (s.count("astralEyes") > 0) {
         out.add(new Tracker.Row("Astral Eyes placed (" + s.count("astralEyes") + ")", signed(-astralSpent), -38037));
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

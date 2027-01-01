package dev.zenith.testmode;

import com.google.gson.JsonObject;
import dev.zenith.arcade.ArcadeScreen;
import dev.zenith.core.Area;
import dev.zenith.feature.Afk;
import dev.zenith.feature.dungeon.TerminalSimScreen;
import dev.zenith.ui.DropPreviewScreen;
import dev.zenith.ui.HudEditorScreen;
import dev.zenith.ui.LeaderboardScreen;
import dev.zenith.ui.ZenithScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class Tests {
   static final String SCREENS = "Screens";
   static final String AFK = Afk.presence(37, 134L);
   private static final String SCENES = "Drop scenes";
   private static final String ALERTS = "Drops and chat";
   private static final String GAMBLE = "Drop Gamble";
   private static final String BARS = "Boss bars";
   private static final String PROFIT = "Profit trackers";
   private static final String FIGHTS = "Fight alerts";
   private static final String DUNGEON = "Dungeons";
   private static final String ORION = "Orion";
   private static final String[] DRAGONS = new String[]{
      "Protector", "Old", "Unstable", "Young", "Strong", "Wise", "Superior", "Golden", "Arcane", "Chaotic", "Berserk"
   };
   static final int STARS = 4;
   private static final Map<String, Integer> SACK = Map.of(
      "Talos Ichor", 37, "Stardust", 4200, "Rift Goo", 910, "Null Atom", 64, "Summoning Eye", 12, "Revenant Viscera", 1480
   );
   static final List<Test> ALL = new ArrayList<>();
   static Vec3 star;
   static int starNumber;

   private Tests() {
   }

   private static void add(String id, String group, String name, String look, Consumer<Script> body) {
      ALL.add(new Test(id, group, name, look, body));
   }

   private static void scene(String id, String item, String sceneSwitch, String tier) {
      add(
         id,
         "Drop scenes",
         item,
         "The screen darkens, then the " + item + " scene plays once with its sound and price. The item's own pop-up must not show first.",
         s -> scenes(s, sceneSwitch).drop("test", item, 1, tier).lasts(12000)
      );
   }

   private static void ground(String id, String item, String sceneSwitch, String mob) {
      add(
         id,
         "Drop scenes",
         item + " on the ground",
         "At once: a dark screen with a white pulse and nothing that says which item it is. Then the scene, once. The item on the ground, its label and the chat line stay hidden until the scene shows it.",
         s -> scenes(s, sceneSwitch)
            .at(Area.Place.END)
            .run(() -> Props.ground(item))
            .pause(900)
            .chat("§d§l✦ §f" + item + " §7fell from the dragon.")
            .pause(4000)
            .run(Props::clearEntities)
            .drop(mob, item, 1)
            .lasts(12000)
      );
   }

   private static void meter(String id, String item, String sceneSwitch, String boss) {
      add(
         id,
         "Drop scenes",
         item + " from the RNG meter",
         "The same dark screen and pulse start on the RNG meter line. Nothing names the item until the scene does, and the scene plays once.",
         s -> scenes(s, sceneSwitch)
            .chat("§r   §5§lRNG METER §r§7- §dGuaranteed §f" + item + " §dfrom the " + boss + "!")
            .pause(700)
            .drop("superior_dragon", item, 1, "RNGESUS_DROP")
            .lasts(12000)
      );
   }

   private static Script scenes(Script s, String sceneSwitch) {
      return s.config("dropScenes", "dropSceneSounds", sceneSwitch).use("dropAlerts", "price").set("gamble", "enabled", false);
   }

   private static Script gamble(Script s, String event, String style) {
      return s.use("dropAlerts", "popup").use("gamble").set("gamble", event, style).set("gamble", "busts", "FULL").set("gamble", "least", "0").set("gamble", "rarity", "ANY").set("gamble", "guard", false).lasts(9000);
   }

   private static Script tracker(Script s, String id) {
      return s.set("gamble", "enabled", false).use(id).set(id, "view", "SESSION");
   }

   private static Script summary(Script s, String title, String damage) {
      return s.chat(
         "§5§m                                        \n              §6§l"
            + title
            + "\n\n       §eYour Damage: §a"
            + damage
            + " §7(Position #1)\n§5§m                                        "
      );
   }

   private static void slayer(String id, String name, String type, int tier, long cost, Area.Place place, String mob, String boss, Consumer<Script> loot) {
      add(
         id,
         "Profit trackers",
         name,
         "The slayer panel: 1 boss, a "
            + String.format("%,d", cost)
            + " coin cost, the drops, and profit = drops minus the cost. The 9 Dragon Claws from another mob must not be on it. Also a spawn alert.",
         s -> {
            tracker(s, "slayerProfit")
               .use("slayerSpawn", "alert")
               .at(place)
               .data("slayer_quest", "type", type, "tier", tier, "cost", cost)
               .chat("  §5§lSLAYER QUEST STARTED!")
               .pause(1500)
               .data("slayer_boss", "mob", mob, "name", boss, "tier", tier)
               .chat("§4☠ §lSLAYER BOSS SPAWNING!")
               .pause(4000)
               .drop("test", "Dragon Claw", 9)
               .kill(mob, boss);
            loot.accept(s);
            s.chat("§6☠ §lNICE! SLAYER BOSS SLAIN!");
         }
      );
   }

   private static JsonObject sacks() {
      JsonObject out = new JsonObject();
      SACK.forEach((name, count) -> out.addProperty(name.toLowerCase().replace(' ', '_'), count));
      return out;
   }

   private static void walk() {
      if (star != null && starNumber < 4 && !(Minecraft.getInstance().player.position().distanceToSqr(star) > 16.0)) {
         star = Props.star(++starNumber, 4);
      }
   }

   static {
      add("emote-wheel", PROFIT, "Emote wheel", "Preview the dance. Esc closes without playing it.",
         s -> s.open(()->new dev.zenith.ui.EmoteWheel(true)));
      add("emotes", PROFIT, "Emote studio", "Rotate and scrub through the motion test.",
         s -> s.open(dev.zenith.ui.EmoteScreen::preview));
      add("achievements", PROFIT, "Achievements", "Preview the book without granting anything.",
         s -> s.open(dev.zenith.ui.AchievementScreen::preview));
      add("achievement", PROFIT, "Achievement toast", "Sample unlock, no points or rewards.",
         s -> s.run(dev.zenith.feature.price.Achievements::preview).lasts(4000));
      add("collection", PROFIT, "Collection Log", "Browse sample finds, filters and history. Nothing is saved.",
         s -> s.open(dev.zenith.ui.CollectionScreen::preview));
      add("dry", PROFIT, "Dry Streaks", "A sample drought and a first find. Nothing is saved.",
         s -> s.use("dryStreaks").run(dev.zenith.feature.price.DryStreaks::preview).lasts(6000));
      add("recap", PROFIT, "Session Recap", "Two sample sessions to browse, compare, copy and save. Nothing is kept.",
         s -> s.open(dev.zenith.ui.RecapScreen::preview));
      add("recap-panel", PROFIT, "Session panel", "A sample of the small panel. Nothing is kept.",
         s -> s.use("sessionRecap", "panel").run(dev.zenith.feature.price.SessionRecap::preview).lasts(6000));
      for (var kind : dev.zenith.feature.fx.KillEffects.Kind.values())
         add("kill-" + kind.name().toLowerCase(), "Kill effects", kind.label, "Your effect for this kind of kill, a few steps ahead of you, three times.",
            s -> s.use("killEffects").run(() -> dev.zenith.feature.fx.KillEffects.demo(kind)).pause(3000).run(() -> dev.zenith.feature.fx.KillEffects.demo(kind)).pause(3000).run(() -> dev.zenith.feature.fx.KillEffects.demo(kind)).lasts(3500));
      add("kill-all", "Kill effects", "Every kill effect", "All of them one after another, in the colors they come in.", s -> {
         s.use("killEffects");
         for (var style : dev.zenith.feature.fx.KillStyles.ALL) s.run(() -> dev.zenith.feature.fx.KillEffects.demo(style)).pause(2600);
         s.lasts(2000);
      });
      add("kill-menu", "Kill effects", "Kill Effects menu", "Pick, color and play them.", s -> s.open(dev.zenith.ui.KillEffectsScreen::preview));
      add("party", "Party finder", "Party Finder", "Sample parties to browse. Nothing is sent or kept.",
         s -> s.open(dev.zenith.feature.party.PartyScreen::preview));
      add("party-panel", "Party finder", "Party panel", "A sample party on screen. Open chat and right-click someone. Nothing is sent.",
         s -> s.use("partyPanel").run(dev.zenith.feature.party.PartyPanel::preview).lasts(20000));
      scene("necron", "Necron's Handle", "sceneNecron", "CRAZY_RARE_DROP");
      scene("phoenix", "Phoenix", "scenePhoenix", "RNGESUS_DROP");
      scene("egg", "Golden Egg", "sceneEgg", "RNGESUS_DROP");
      scene("frozen", "Frozen Core", "sceneFrozen", "RNGESUS_DROP");
      scene("voidcore", "Void Core", "sceneVoid", "RNGESUS_DROP");
      scene("heart", "Warden Heart", "sceneHeart", "CRAZY_RARE_DROP");
      scene("judgement", "Judgement Core", "sceneJudgement", "CRAZY_RARE_DROP");
      scene("wardencore", "Warden Core", "sceneWarden", "LEGENDARY_DROP");
      ground("egg-ground", "Golden Egg", "sceneEgg", "golden_dragon");
      ground("frozen-ground", "Frozen Core", "sceneFrozen", "superior_dragon");
      meter("egg-meter", "Golden Egg", "sceneEgg", "§6Golden Dragon");
      meter("frozen-meter", "Frozen Core", "sceneFrozen", "§cDragons");
      add(
         "alerts",
         "Drops and chat",
         "Drop alerts by rarity",
         "Four pop-ups 4 seconds apart: rare, epic, legendary, then a rainbow RNGesus one. After those, 5 ordinary drops that must not pop up.",
         s -> s.set("gamble", "enabled", false)
            .use("dropAlerts", "popup", "flash", "toast", "price")
            .set("dropAlerts", "from", "RARE")
            .set("dropAlerts", "popupFrom", "RARE")
            .rare("test", "Dragon Claw", "RARE_DROP", "§9")
            .pause(4000)
            .rare("test", "Null Ovoid", "EPIC_DROP", "§5")
            .pause(4000)
            .rare("test", "Summoning Eye", "LEGENDARY_DROP", "§6")
            .pause(4000)
            .rare("test", "The Art of War", "RNGESUS_DROP", "§6")
            .pause(4000)
            .drop("test", "Mythic Carrot", 1)
            .drop("test", "Crystal Fragment", 3)
            .drop("test", "Hot Potato Book", 1)
            .drop("test", "Frozen Fragment", 2)
            .drop("test", "Dragon Scale", 1)
            .lasts(4000)
      );
      add(
         "stack",
         "Drops and chat",
         "Stack Messages",
         "300 chat lines in 15 seconds. Repeats become one line with a count, and the game must not stutter.",
         s -> {
            s.use("chatStack", "every");

            for (int i = 0; i < 300; i++) {
               s.chat(i % 3 == 0 ? "§7Your Implosion hit §c3 §7enemies." : (i % 3 == 1 ? "§cThis ability is on cooldown for 2s." : "§7Test line number §f" + i))
                  .pause(50);
            }

            s.lasts(6000);
         }
      );
      add(
         "gamble-wormhole",
         "Drop Gamble",
         "Wormhole Core: prize wheel",
         "A wheel opens with every core prize on it, spins and stops on Void Fragment. A wormhole swallows the wheel and Void Fragment comes out with its price, and the rest of the core in a row below. The chat lines come when it lands.",
         s -> gamble(s, "wormhole", "WHEEL")
            .at(Area.Place.RIFT)
            .chat("§d§lWORMHOLE RUN §7• §d+50,000 Rift Powder")
            .chat("§7  6× Flawed Voidglass")
            .chat("§7  2× Fine Umbrite")
            .chat("§7  4× Refined End Stone")
            .chat("§7  2× Refined Obsidian")
            .chat("§7  2× Void Fragment")
      );
      add(
         "gamble-cores",
         "Drop Gamble",
         "Wormhole Cores in a row",
         "Three cores opened one after the other. The first spins, the other two wait and share the next spin, which stops on Soul of the Void: a jackpot.",
         s -> gamble(s, "wormhole", "WHEEL")
            .set("gamble", "seconds", 2)
            .at(Area.Place.RIFT)
            .chat("§d§lWORMHOLE RUN §7• §d+50,000 Rift Powder")
            .chat("§7  3× Refined End Stone")
            .chat("§7  1× Wormhole Cell")
            .pause(1200)
            .chat("§d§lWORMHOLE RUN §7• §d+50,000 Rift Powder")
            .chat("§7  2× Refined End Stone")
            .chat("§7  1× Soul of the Void")
            .chat("§d§lWORMHOLE! §r§6You §efound §6Soul of the Void§e!")
            .pause(1200)
            .chat("§d§lWORMHOLE RUN §7• §d+50,000 Rift Powder")
            .chat("§7  5× Refined End Stone")
            .chat("§7  1× Refined Obsidian")
            .lasts(12000)
      );
      add(
         "gamble-dragon",
         "Drop Gamble",
         "Dragon: reel",
         "A reel spins about 4 seconds and lands on Dragon Claw. The item on the ground stays hidden until it lands. Then Dragon Claw comes out with its price, with no second pop-up after it.",
         s -> gamble(s, "dragon", "REEL")
            .at(Area.Place.END)
            .run(() -> Props.ground("Dragon Claw"))
            .pause(6000)
            .run(Props::clearEntities)
            .rare("superior_dragon", "Dragon Claw", "RARE_DROP", "§9")
      );
      add(
         "gamble-warden",
         "Drop Gamble",
         "Warden: slots",
         "The lever drops and three slot reels stop one after the other. An RNGesus drop, so all three show Giant's Core: smaller drops show two alike. The chat line comes then, and the core comes out of the machine.",
         s -> gamble(s, "warden", "SLOTS")
            .at(Area.Place.END)
            .kill("warden", "Warden")
            .rare("warden", "Giant's Core", "RNGESUS_DROP", "§d")
            .drop("warden", "Hot Potato Book", 2)
      );
      add(
         "gamble-protector",
         "Drop Gamble",
         "Protector: cards",
         "Five cards show what you could get, turn face down and shuffle. A light runs along them and stops on one, which turns over on Giant's Core. Then the others turn over too.",
         s -> gamble(s, "protector", "CARDS")
            .at(Area.Place.END)
            .kill("endstone_protector", "Endstone Protector")
            .rare("endstone_protector", "Giant's Core", "EPIC_DROP", "§5")
            .drop("endstone_protector", "End Stone Rose", 1)
      );
      add(
         "gamble-disturbed",
         "Drop Gamble",
         "Disturbed: reel",
         "A reel that lands on Implosion Scroll.",
         s -> gamble(s, "disturbed", "REEL")
            .drop("the_disturbed", "Implosion Scroll", 1, "RNGESUS_DROP")
            .chat("§5§lTHE DISTURBED DROPPED\n  §6Implosion Scroll")
            .drop("the_disturbed", "Rift Goo", 14)
      );
      add(
         "gamble-slayer",
         "Drop Gamble",
         "Slayer: slots",
         "A normal win: two reels stop on Null Ovoid and one on something else.",
         s -> gamble(s, "slayer", "SLOTS")
            .kill("voidgloom_seraph_mob", "Voidgloom Seraph IV")
            .rare("voidgloom_seraph_mob", "Null Ovoid", "RARE_DROP", "§5")
            .drop("voidgloom_seraph_mob", "Null Atom", 1)
      );
      add(
         "gamble-fenrir",
         "Drop Gamble",
         "Fenrir: reel",
         "A reel of Fenrir's own drops that lands on Red Claw Egg.",
         s -> gamble(s, "slayer", "REEL")
            .kill("fenrir", "Fenrir")
            .rare("fenrir", "Red Claw Egg", "EPIC_DROP", "§5")
            .drop("fenrir", "Wolf Tooth", 52)
      );
      add(
         "gamble-zealot",
         "Drop Gamble",
         "Special Zealot: cards",
         "The card the light stops on turns over on Summoning Eye.",
         s -> gamble(s, "zealot", "CARDS")
            .at(Area.Place.END)
            .kill("special_zealot", "Special Zealot")
            .rare("special_zealot", "Summoning Eye", "RARE_DROP", "§5")
      );
      add(
         "gamble-orion",
         "Drop Gamble",
         "Orion boss: reel",
         "A reel that lands on Eye of Typhon.",
         s -> gamble(s, "orion", "REEL")
            .at(Area.Place.END)
            .kill("starfall_monster", "Typhon, Father of Monsters")
            .rare("starfall_typhon", "Eye of Typhon", "RNGESUS_DROP", "§d")
            .drop("starfall_typhon", "Stardust", 40)
      );
      add(
         "gamble-bust",
         "Drop Gamble",
         "Bust",
         "The slots stop on three different items, the lights go out and a low sound plays. What you got shows small, for a moment. No pop-up.",
         s -> gamble(s, "warden", "SLOTS").set("gamble", "least", "50m").at(Area.Place.END).kill("warden", "Warden").drop("warden", "Hot Potato Book", 1)
      );
      add(
         "gamble-egg",
         "Drop Gamble",
         "Golden Egg after the spin",
         "Slots spin first and give nothing away. When they land, the Golden Egg scene plays, once.",
         s -> gamble(s, "dragon", "SLOTS")
            .config("dropScenes", "sceneEgg")
            .at(Area.Place.END)
            .run(() -> Props.ground("Golden Egg"))
            .pause(9000)
            .run(Props::clearEntities)
            .drop("golden_dragon", "Golden Egg", 1)
            .lasts(8000)
      );
      add(
         "bars-dragons",
         "Boss bars",
         "Every dragon's boss bar",
         "11 bars, one per dragon, each with its own art and name color. The health runs down smoothly.",
         s -> {
            s.use("topBar", "dragonColors").at(Area.Place.END);

            for (String dragon : DRAGONS) {
               s.run(() -> Props.onlyBar("§c" + dragon + " Dragon", BossBarColor.PINK, 1.0F));

               for (int hp = 4; hp >= 0; hp--) {
                  float left = hp / 5.0F + 0.02F;
                  s.pause(450).run(() -> Props.bar("§c" + dragon + " Dragon", left));
               }

               s.pause(500);
            }

            s.lasts(1000);
         }
      );
      add(
         "bars-disturbed",
         "Boss bars",
         "The Disturbed's slime bar",
         "One slime bar with dripping goo that changes: green, gold while the seam is open, pink and cut up for the pieces, green again, red at the end, gold for FINISH IT.",
         s -> s.use("topBar", "dragonColors")
            .run(() -> Props.onlyBar("§5§lRift Slime §d3.00B §8| §c0:12", BossBarColor.PURPLE, 1.0F))
            .pause(1500)
            .run(() -> Props.bar("§5§lRift Slime §d2.40B §8| §c0:31", 0.8F))
            .pause(1500)
            .run(() -> Props.bar("§5§lRift Slime §d2.10B §8| §c0:44 §8| §7goo seam NE", BossBarColor.YELLOW))
            .pause(2500)
            .run(() -> Props.bar("§5§lRift Colony §d9 pieces left §8| §e14s", BossBarColor.PINK))
            .run(() -> Props.bar("§5§lRift Colony §d9 pieces left §8| §e14s", 0.75F))
            .pause(1500)
            .run(() -> Props.bar("§5§lRift Colony §d4 pieces left §8| §e9s", 0.33F))
            .pause(2000)
            .run(() -> Props.bar("§8§lSubmerged... §74s", BossBarColor.PURPLE))
            .pause(2500)
            .run(() -> Props.bar("§5§lRift Corruptor §d1.35B §8| §c1:52 §8| §7tide W", 0.45F))
            .pause(2500)
            .run(() -> Props.bar("§5§l? ? ?", BossBarColor.WHITE))
            .pause(1500)
            .run(() -> Props.bar("§4§lThe Disturbed §d900M §8| §c2:41 §8| §7⌛ 38s", BossBarColor.RED))
            .run(() -> Props.bar("§4§lThe Disturbed §d900M §8| §c2:41 §8| §7⌛ 38s", 0.9F))
            .pause(2500)
            .run(() -> Props.bar("§4§lThe Disturbed §d210M §8| §c3:04 §8| §7⌛ 15s", 0.2F))
            .pause(2500)
            .run(() -> Props.bar("§e§lFINISH IT §74s §8| §e12M", BossBarColor.YELLOW))
            .run(() -> Props.bar("§e§lFINISH IT §74s §8| §e12M", 0.04F))
            .lasts(3000)
      );
      add(
         "rift",
         "Boss bars",
         "Rift timer and Phoenix alert",
         "The rift timer panel counts down from 0:14 in place of the boss bar. At 10 seconds: USE PHOENIX in big text and three pings.",
         s -> {
            s.use("riftTimer", "hideBar").use("phoenixAlert").run(() -> Props.onlyBar("§5§lTHE RIFT §7closes in §d0:14", BossBarColor.PURPLE, 0.23333333F));

            for (int left = 13; left >= 1; left--) {
               int seconds = left;
               s.pause(1000).run(() -> Props.bar("§5§lTHE RIFT §7closes in §d0:" + String.format("%02d", seconds), seconds / 60.0F));
            }

            s.lasts(1000);
         }
      );
      add(
         "dragon",
         "Profit trackers",
         "Dragon Profit",
         "1 kill, 3 Summoning Eyes used, and 4 kinds of drops with their prices. The 64 Null Ovoids came from another mob and must not be on it.",
         s -> summary(
               tracker(s, "dragonProfit")
                  .at(Area.Place.END)
                  .chat("§5» §dYou placed a Summoning Eye§d! §7(§e1§7/§a8§7)")
                  .chat("§5» §dYou placed a Summoning Eye§d! §7(§e2§7/§a8§7)")
                  .chat("§5» §dYou placed a Summoning Eye§d! §7(§e3§7/§a8§7)")
                  .pause(1500),
               "SUPERIOR DRAGON DOWN!",
               "1,234,567,890"
            )
            .drop("enderman", "Null Ovoid", 64)
            .pause(1000)
            .drop("superior_dragon", "Superior Dragon Fragment", 6)
            .drop("superior_dragon", "Superior Dragon Chestplate", 1)
            .drop("superior_dragon", "Dragon Claw", 1)
            .drop("superior_dragon", "Crystal Fragment", 4)
      );
      add(
         "warden",
         "Profit trackers",
         "Warden Profit",
         "1 kill and 3 kinds of drops. The 64 Null Ovoids from another mob must not be on it.",
         s -> summary(tracker(s, "wardenProfit").at(Area.Place.END), "§5✦ §d§lTHE WARDEN DOWN!", "842.5M")
            .drop("enderman", "Null Ovoid", 64)
            .kill("warden", "Warden")
            .drop("warden", "Tier Boost Core", 1)
            .drop("warden", "Hot Potato Book", 3)
            .drop("warden", "Lament", 1)
      );
      add(
         "protector",
         "Profit trackers",
         "Protector Profit",
         "1 kill and 3 kinds of drops. The 64 Null Ovoids from another mob must not be on it.",
         s -> summary(tracker(s, "protectorProfit").at(Area.Place.END), "ENDSTONE PROTECTOR DOWN!", "12.4M")
            .drop("enderman", "Null Ovoid", 64)
            .kill("endstone_protector", "Endstone Protector")
            .drop("endstone_protector", "End Stone Rose", 2)
            .drop("endstone_protector", "Giant's Core", 1)
            .drop("endstone_protector", "Precursor Gear", 1)
      );
      add(
         "disturbed",
         "Profit trackers",
         "Disturbed Profit",
         "1 fight, 1 Goop placed, the drops, a Goop cost line, and profit = drops minus the Goop.",
         s -> summary(
               tracker(s, "disturbedTracker")
                  .run(() -> Props.bar("§5§lTHE RIFT §7closes in §d24:53", BossBarColor.PURPLE, 0.6F))
                  .chat(() -> "§5§l" + Minecraft.getInstance().player.getGameProfile().name() + " §dsqueezes the goop into the altar.")
                  .pause(1500),
               "THE DISTURBED DOWN!",
               "48,213,004,118"
            )
            .drop("the_disturbed", "Rift Goo", 14)
            .drop("the_disturbed", "Gelatinous Membrane", 2)
            .drop("the_disturbed", "Primordial Ooze", 1)
      );
      slayer(
         "slayer-revenant",
         "Slayer: Revenant 4",
         "ZOMBIE",
         4,
         50000L,
         Area.Place.CRYPTS,
         "revenant_horror_mob",
         "Revenant Horror IV",
         s -> s.drop("revenant_horror_mob", "Revenant Viscera", 4).drop("revenant_horror_mob", "Undead Catalyst", 1)
      );
      slayer(
         "slayer-voidgloom",
         "Slayer: Voidgloom 4",
         "ENDERMAN",
         4,
         100000L,
         Area.Place.END,
         "voidgloom_seraph_mob",
         "Voidgloom Seraph IV",
         s -> s.drop("voidgloom_seraph_mob", "Null Atom", 2).drop("voidgloom_seraph_mob", "Transmission Tuner", 1)
      );
      slayer(
         "slayer-voidbound",
         "Slayer: Voidbound 3",
         "VOIDBOUND_DRAGON",
         3,
         1000000L,
         Area.Place.RIFT,
         "abyssal_harbinger",
         "Abyssal Harbinger",
         s -> s.drop("abyssal_harbinger", "Riftspirit", 3).drop("abyssal_harbinger", "Worldshard", 1)
      );
      slayer(
         "slayer-sven",
         "Slayer: Sven 4",
         "WOLF",
         4,
         50000L,
         Area.Place.RUINS,
         "sven_packmaster",
         "Sven Packmaster IV",
         s -> s.drop("sven_packmaster", "Wolf Tooth", 24).drop("sven_packmaster", "Hamster Wheel", 3)
      );
      add("zealot", "Profit trackers", "Zealot Profit", "13 kills, since special 0, one Summoning Eye and one Null Ovoid.", s -> {
         tracker(s, "zealotTracker").at(Area.Place.END);

         for (int i = 0; i < 12; i++) {
            s.kill("zealot", "Zealot").pause(200);
         }

         s.drop("zealot", "Null Ovoid", 1).kill("special_zealot", "Special Zealot").drop("special_zealot", "Summoning Eye", 1);
      });
      add(
         "cache",
         "Profit trackers",
         "Cache Profit",
         "2 caches opened, four drops, the cache costs and the profit after them.",
         s -> tracker(s, "cacheTracker")
            .chat("§6✦ §d§lCrypt Cache\n  §9Dragon Claw\n  §52x Summoning Eye")
            .pause(1500)
            .chat("§6✦ §d§lCrypt Cache\n  §5Null Atom\n  §6Golden Droplet")
      );
      add(
         "satchel",
         "Profit trackers",
         "Satchel Loot",
         "Four finds, 7 items in all, then 3 of them lost.",
         s -> tracker(s, "satchelLoot")
            .chat("§6§lRARE DROP! §7(§fCorrupted Carapace§7) §8➜ §dSatchel")
            .chat("§6§lRARE DROP! §7(§f4x Obsidian Shard§7) §8➜ §dSatchel")
            .pause(700)
            .chat("§6§lRARE DROP! §7(§fEnder Fossil§7) §8➜ §dSatchel")
            .chat("§5§lVERY RARE DROP! §7(§6Dimensional Core§7) §8➜ §dSatchel")
            .pause(1500)
            .chat("  §8▸ §c3 items lost")
      );
      add(
         "coreloot",
         "Profit trackers",
         "Wormhole Core Loot",
         "2 cores opened, with their gemstones, what they're worth and the average per core.",
         s -> tracker(s, "coreLoot")
            .chat("§d§lWORMHOLE RUN §7• §d+50,000 Rift Powder")
            .chat("§7  9× Flawed Amethyst")
            .chat("§7  1× Flawless Amethyst")
            .pause(1500)
            .chat("§d§lWORMHOLE RUN §7• §d+50,000 Rift Powder")
            .chat("§7  4× Flawed Voidglass")
            .chat("§7  2× Fine Voidglass")
      );
      add(
         "orion",
         "Orion",
         "Orion Profit",
         "2 stars, 1 monster slain, Talos Ichor, Stardust and a Daedalus Blade, with the profit per star.",
         s -> tracker(s, "orionProfit")
            .at(Area.Place.END)
            .drop("starfall_star", "Talos Ichor", 3)
            .drop("starfall_star", "Stardust", 12)
            .chat("§d✦ §7The star held §63x §6Talos Ichor §7and §612x Stardust§7.")
            .pause(2500)
            .drop("starfall_star", "Stardust", 9)
            .chat("§d✦ §7The star held §61x §6Talos Ichor §7and §69x Stardust§7.")
            .pause(1500)
            .kill("starfall_monster", "Asterion, the Starborn Minotaur")
            .drop("starfall_asterion", "Daedalus Blade", 1, "RNGESUS_DROP")
      );
      add(
         "starfall",
         "Orion",
         "Starfall panel, cue and journal",
         "A full constellation: the panel fills star by star, Dragonfall counts down and the sky ready banner plays. Then open /z starfall.",
         s -> s.use("starfall").at(Area.Place.END)
            .chat("\u00a7d\u2726 \u00a77You read the night sky. A constellation of 4 stars falls around you.")
            .pause(1500)
            .chat("\u00a7d\u2726 \u00a7d\u00a7lDRAGONFALL! \u00a77The dragon's star shatters over the island: \u00a7b+25 \u272f Magic Find\u00a77 on Starfall drops for 5 minutes.")
            .pause(1500)
            .chat("\u00a7d\u2726 \u00a77The star held \u00a763x \u00a76Talos Ichor \u00a77and \u00a7612x Stardust\u00a77.")
            .pause(1500)
            .chat("\u00a7d\u2726 \u00a77The star cracks open: \u00a7cSpartoi Hoplite\u00a77!")
            .pause(1500)
            .chat("\u00a7d\u2726 \u00a7cTalos, the Bronze Sentinel \u00a77erupts from the star!")
            .pause(2500)
            .chat("\u00a7d\u2726 \u00a77The star held \u00a761x \u00a76Talos Ichor \u00a77and \u00a769x Stardust\u00a77.")
            .pause(1500)
            .chat("\u00a7d\u2726 \u00a77You defeated \u00a7cTalos, the Bronze Sentinel\u00a77!")
            .lasts(8000)
      );
      add(
         "stars",
         "Orion",
         "Star waypoint and path",
         "A mark, a beam and a line along the ground to a glowing star. Walk to it: the next star shows up and the line moves with it, 4 times.",
         s -> s.use("starfallTrail", "mark", "path").at(Area.Place.END).run(() -> {
            starNumber = 1;
            star = Props.star(1, 4);
         }).always(Tests::walk).lasts(120000)
      );
      add(
         "dragon-timer",
         "Fight alerts",
         "Dragon Timer",
         "Eyes 1/8 up to 8/8 with who placed them, then the dragon's time, then a 10 second egg countdown once it is down, then Egg: ready.",
         s -> {
            s.use("dragonTimer", "who").use("killTimes", "dragons").at(Area.Place.END);

            for (int eye = 1; eye <= 8; eye++) {
               s.chat("§5» §e" + (eye % 3 == 0 ? "Alex" : "Steve") + " §dplaced a Summoning Eye! §7(§e" + eye + "§7/§a8§7)").pause(500);
            }

            s.chat("§5☠ §d§lThe §c§lSuperior Dragon §d§lhas spawned!").pause(5000);
            summary(s, "SUPERIOR DRAGON DOWN!", "0")
               .chat("§5The Dragon Egg is respawning in 10 seconds.")
               .pause(10000)
               .chat("§5✦ §dThe Egg has Spawned!")
               .lasts(4000);
         }
      );
      add(
         "dragon-alerts",
         "Fight alerts",
         "Dragon Alerts",
         "A big fireball warning, then 4 seconds later a big \"don't move\" warning.",
         s -> s.use("dragonAlerts", "fireball", "still")
            .at(Area.Place.END)
            .chat("§5[BOSS] §cStrong Dragon§f: You are weak young padowan, you will never kill me. §lFIREBALL!!")
            .pause(4000)
            .chat("§5[BOSS] §6Golden Dragon§f: My brothers, keep an eye on the weak, kill anyone who moves..")
            .lasts(5000)
      );
      add(
         "dragon-math",
         "Fight alerts",
         "Golden Dragon Math",
         "84 in the middle of the screen. It is also on your clipboard, in place of what you had copied.",
         s -> s.use("dragonMath", "clipboard", "popup")
            .at(Area.Place.END)
            .chat("§5[BOSS] §6Golden Dragon§f: You think you have the knowledge to defeat me? Find the answer to §612 * 7§f?")
            .lasts(6000)
      );
      add(
         "protector-alert",
         "Fight alerts",
         "Protector Alert",
         "PROTECTOR in big text, fully on screen, a ping and a pop-up.",
         s -> s.use("protectorAlert").at(Area.Place.END).chat("§5☠ §dThe §eEndstone Protector §dhas emerged from the ground! §8(Tier 5/5)").lasts(5000)
      );
      add(
         "goop",
         "Fight alerts",
         "Disturbed Timers",
         "A countdown to the Rift Slime, then to the Corruptor, then to the Disturbed, then to when Goop can be placed again.",
         s -> s.use("goopTimers", "form", "place")
            .run(() -> Props.bar("§5§lTHE RIFT §7closes in §d24:53", BossBarColor.PURPLE, 0.6F))
            .chat("§5§lThe ground is shaking...")
            .pause(5000)
            .chat("§5§l??? §7§o...under you...")
            .pause(4000)
            .chat("§7§oIt stops moving.")
            .pause(5000)
            .chat("§5§lThe rift falls silent.")
            .lasts(8000)
      );
      add(
         "score",
         "Dungeons",
         "Score and 300 message",
         "The score panel climbs from 120 to 300 while the rooms left go down. At 300: 300 SCORE in big text, once. Chat says what your party would get.",
         s -> {
            s.use("dungeonScore", "panel", "message", "party").at(Area.Place.DUNGEON);

            for (int score = 120; score <= 300; score += 20) {
               s.data("dungeon", "floor", "F7", "state", "CLEARING", "score", score, "cleared", 4 + (score - 120) / 12, "rooms", 24).pause(900);
            }

            s.lasts(10000);
         }
      );
      add("map", "Dungeons", "Dungeon map ticks", "The dungeon map with 25 rooms. A green tick (not white) lands on one more room every half second.", s -> {
         s.use("dungeonmap", "clean", "marks").at(Area.Place.DUNGEON);

         for (int cleared = 0; cleared < Props.rooms(); cleared++) {
            int done = cleared;
            s.run(() -> Props.dungeon(done)).pause(500);
         }

         s.lasts(6000);
      });
      add(
         "keys",
         "Dungeons",
         "Key pickup alerts",
         "Big text when Steve picks up the Wither Key, then when Alex picks up the Blood Key.",
         s -> s.use("keyAlerts", "pickup")
            .at(Area.Place.DUNGEON)
            .chat("§eSteve §ehas obtained §8Wither Key§e!")
            .pause(4000)
            .chat("§eAlex §ehas obtained §4Blood Key§e!")
            .lasts(5000)
      );
      add(
         "blaze",
         "Dungeons",
         "Blaze puzzle",
         "6 blazes ahead of you. The one to kill next is boxed green, then yellow, then orange, with a line between them. One dies every 2.5 seconds and the boxes move on in order of health.",
         s -> {
            List<Entity> blazes = new ArrayList<>();
            s.use("puzzleSolvers", "blaze").at(Area.Place.DUNGEON).run(() -> blazes.addAll(Props.blazes(4000, 1000, 6000, 2000, 5000, 3000))).pause(5000);

            for (int next : new int[]{1, 3, 5, 0, 4}) {
               s.run(() -> Props.remove(blazes.get(next))).pause(2500);
            }

            s.lasts(3000);
         }
      );
      add(
         "sacks",
         "Screens",
         "Sack Value",
         "A panel beside the sack with the total. Try its NPC, BZ and AH buttons: the prices change with each. Click Revenant Viscera to find it on page two. Try Settings, drag, resize and fold.",
         s -> s.use("sackPrices")
            .data("sacks", "sacks", sacks())
            .open(() -> new FakeSackScreen(Minecraft.getInstance().player.getInventory(), SACK.keySet()))
            .after(() -> Script.tell("sacks", "sacks", new JsonObject()))
      );
      add(
         "terminals",
         "Screens",
         "Terminal simulator",
         "Every terminal to click through with a made-up ping. Pick the kind at the top.",
         s -> s.open(() -> new TerminalSimScreen(null))
      );
      add(
         "hud",
         "Screens",
         "Edit HUD",
         "Drag every panel, scale it, and check that nothing overlaps at your window size. What you move here is saved.",
         s -> s.open(() -> new HudEditorScreen(null))
      );
      add("menu", "Screens", "Zenith menu", "Open every page. New things carry a dot. What you change here is saved.", s -> s.open(ZenithScreen::new));
      add(
         "popups",
         "Screens",
         "Pop-up preview",
         "Left-click replays, right-click goes to the next rarity.",
         s -> s.open(() -> new DropPreviewScreen(null, DropPreviewScreen.Kind.POPUP))
      );
      add(
         "scenes",
         "Screens",
         "Scene preview",
         "Left-click replays, right-click goes to the next scene.",
         s -> s.open(() -> new DropPreviewScreen(null, DropPreviewScreen.Kind.SCENE))
      );
      add("leaderboard", "Screens", "Pirate token leaderboard", "The list loads and scrolls.", s -> s.open(LeaderboardScreen::new));
      add("arcade", "Screens", "Arcade", "Every game opens and plays.", s -> s.open(() -> new ArcadeScreen(null)));
      add(
         "discord",
         "Screens",
         "Discord activity",
         "Look at your own Discord profile within a minute. It must say: " + AFK + ".",
         s -> s.config("discordPresence", "rpcAfk").lasts(75000)
      );
   }
}

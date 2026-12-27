package dev.zenith.feature.price;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public final class DropTable {
   private static final Map<String, List<String>> ALL = new LinkedHashMap<>();

   public static final String NIHIL = "Nihil, the Eclipsed One";
   private static final java.util.regex.Pattern NIHIL_SOURCE = java.util.regex.Pattern.compile(
      "(?i)^(?:\\[lvl \\d+]\\s*)?(?:nihil(?:,?[ _]+the[ _]+eclipsed[ _]+one)?|voidbound[ _]+dragon)(?:[ _]+(?:mob|v|5|tier[ _]+5))*$");

   /** The bestiary, kill and drop channels use different names for the same Tier V slayer. */
   public static boolean nihil(String source) {
      return source != null && NIHIL_SOURCE.matcher(source.strip()).matches();
   }

   public static List<String> nihilDrops() {
      return ALL.get("Slayers|" + NIHIL);
   }

   private DropTable() {
   }

   private static void put(String key, String items) {
      ALL.put(key, List.of(items.split("; ")));
   }

   private static void dragon(String name, String own) {
      String d = name + " Dragon ";
      put(
         "Bosses|" + name + " Dragon",
         d
            + "Fragment; "
            + d
            + "Helmet; "
            + d
            + "Chestplate; "
            + d
            + "Leggings; "
            + d
            + "Boots; "
            + own
            + "; [Lvl 1] Ender Dragon; Mysterious Handle; Mythic Carrot; Dragon Scale; Dragon Claw; Aspect of the Dragons; Crystal Fragment; Frozen Fragment; Frozen Core; Porier's Present"
      );
   }

   public static Map<String, List<String>> all() {
      return ALL;
   }

   public static List<String> of(Predicate<String> mob) {
      List<String> out = new ArrayList<>();
      ALL.forEach((key, items) -> {
         if (mob.test(key.substring(key.indexOf(124) + 1))) {
            for (String item : items) {
               String name = Tracker.canonical(item);
               if (!out.contains(name)) {
                  out.add(name);
               }
            }
         }
      });
      return out;
   }

   static {
      String viscera = "Revenant Viscera";
      String catalysts = viscera + "; Revenant Catalyst; Undead Catalyst";
      String revFour = catalysts + "; Beheaded Horror; Porier's Present; Flesh Fang; Shard of the Shredded; Scythe Blade";
      put("Slayers|Revenant Horror I", viscera);
      put("Slayers|Revenant Horror II", catalysts);
      put("Slayers|Revenant Horror III", catalysts + "; Beheaded Horror");
      put("Slayers|Revenant Horror IV", revFour);
      put("Slayers|Atoned Horror", revFour + "; Rose of Lies; Warden Heart");
      String three = "Summoning Eye; Null Atom; Void Talisman; Golden Eye; Porier's Present; Transmission Tuner";
      String four = three
         + "; Etherwarp Conduit; Soulflow Pile; High Class Archfiend Dice; Void Fang; Void Upgrade Stone; Judgement Core; Twilight Arrow Poison";
      put("Slayers|Voidgloom Seraph II", "Summoning Eye");
      put("Slayers|Voidgloom Seraph III", three);
      put("Slayers|Voidgloom Seraph IV", four);
      put(
         "Slayers|Riftborn Seraph",
         four
            + "; Seraph Plating; Voidgloom Fragment; Riftstring; Whetstone; Streak Anchor; Flesh Fang; Seraph's Tally; Ender Artifact; Seraph's Halo; Magical Scroll; Black Hole Fragment; Seraph Quill; The Art of War; Shadow Warp Scroll; Etherwarp Merger"
      );
      String low = "Rift Coagulant; Cystblob; Riftspirit";
      String meter = "Voidbound Wormhole Cell; Voidstalker Cell; Mana Soulstone; Enquickening; Slimy Engraving; Rune-etched Blade; Riftspirit; Voidstalker Carapace; Soul of the Forgotten; Rift Apex; Void Knight Skin";
      put("Slayers|Umbral Wyrmling", low);
      put("Slayers|Dreadfang Drake", low + "; End Sludgestone");
      put("Slayers|Abyssal Harbinger", low + "; End Sludgestone; Worldshard; Mana Soulstone; Enquickening");
      put("Slayers|Endermauler", "Rift Coagulant; Cystblob; End Sludgestone; Worldshard; " + meter);
      put(
         "Slayers|" + NIHIL,
         "Rift Coagulant; Worldshard; Cystblob; End Sludgestone; Voidbound Wormhole Cell; Voidstalker Cell; Empyrean; Mana Soulstone; Enquickening; Slimy Engraving; Rune-etched Blade; Riftspirit; Voidstalker Carapace; Soul of the Forgotten; Eye of Nihility; Singularity Core; Crown of the Eclipsed; Peak of the Void; Rift Apex; Void Knight Skin; Eclipsed Knight Skin"
      );
      put(
         "Bosses|Endstone Protector",
         "Hot Potato Book; Endstone Rose Bush; End Stone Rose; Livid Dagger; Precursor Gear; [Lvl 1] Golem; Defender Talisman; Mysterious Handle; Giant's Core; Tier Boost Core"
      );
      put(
         "Bosses|Warden",
         "Hot Potato Book; Endstone Rose Bush; End Stone Rose; Livid Dagger; Precursor Gear; [Lvl 1] Golem; Defender Talisman; Mysterious Handle; Giant's Core; Tier Boost Core; Golem Upgrader; Lament; [Lvl 1] Warden; Warden Core; Wither Shield Scroll"
      );
      dragon("Protector", "Dwarf Turtle Shelmet; Jolly Pink Rock; Pure Seeds; Hardened Scales; Hot Potato Book");
      dragon("Old", "Fierce Feather; Hot Potato Book");
      dragon("Unstable", "Maxor's Wand; Suspicious Vial; Travel Scroll to Dragon Nest");
      dragon("Young", "Spirit Stone; Optical Lens; Rapid Cannon");
      dragon("Strong", "Necron Aegis; Iron Claws; Sharpened Claws; [Lvl 1] Tiger");
      dragon("Wise", "Heroic Stone; Storm's Wand; [Lvl 1] Sheep; Textbook; Crown of Greed; Necromancer's Brooch");
      dragon("Superior", "Golden Gun; Lucky Clover; [Lvl 1] Black Cat; Dragon Horn");
      put(
         "Bosses|Golden Dragon",
         "Golden Fragment; Golden Dragon Helmet; Golden Dragon Chestplate; Golden Dragon Leggings; Golden Dragon Boots; Golden Egg; Golden Droplet; Midas Jewel; Recombobulator 3000; Golden Hot Potato Book; Crystal Fragment; Frozen Fragment; Frozen Core; Porier's Present"
      );
      String late = "Draconic Talisman; Swallowed Pickaxe; Ancestral Scale; Hot Potato Book; Superior Dragon Fragment; Null Ovoid; Summoning Eye";
      dragon("Arcane", late + "; [Lvl 1] Sheep; Magical Wool Coat; Arcane Heart");
      dragon("Chaotic", late + "; [Lvl 1] Enderman; Enderman Cortex Rewriter; Chaotic Stinger");
      dragon("Berserk", late + "; [Lvl 1] Tiger; Canned Cat Food; Berserk Fang");
      String zealot = "Summoning Eye; Null Ovoid; [Lvl 1] Enderman; Spicy Wart; Warped Stone; InfiniEye™; Porier's Present";
      put("The End|Zealot", zealot);
      put("The End|Zealot Bruiser", zealot + "; [Lvl 1] Wolf");
      put("The End|Special Zealot", "Summoning Eye; Golden Eye; Warden Catalyst; Rift Pass; Divine Golden Eye; Lustrous Orb");
      put("The End|Enderman", "[Lvl 1] Enderman");
      put("The End|Obsidian Defender", "Combat XP Boost");
      put("The End|Voidling Fanatic", "Null Atom");
      put("The End|Voidling Extremist", "Null Atom");
      put("Crypts|Crypt Ghoul", "Zombie Talisman; [Lvl 1] Wolf");
      put("Crypts|Golden Ghoul", "Golden Ghoul Talisman; [Lvl 1] Wolf");
      put("Rift|Goop", "Goop; Rift Goo; Gelatinous Glob; Gooey Talisman; Gelatinous Heart; [Lvl 1] Goop");
      put(
         "Rift|The Disturbed",
         "Rift Goo; Gelatinous Membrane; Porier's Present; Goop; Spicy Wart; Training Weights; Rift Shard; Primordial Ooze; Heart of the Disturbed; Rift Hourglass; Corrupted Core; The Art of War; Implosion Scroll; Necron's Handle"
      );
      put("VoidBound|Duskfang Stalker", "Rift Coagulant; Cystblob");
      put("VoidBound|Voidscale Reaper", "Rift Coagulant; End Sludgestone");
      put("VoidBound|Abyssborn Devourer", "Rift Coagulant; Worldshard");
   }
}

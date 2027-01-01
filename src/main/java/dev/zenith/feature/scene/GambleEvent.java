package dev.zenith.feature.scene;

import dev.zenith.feature.price.DropTable;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

enum GambleEvent {
   WORMHOLE("Wormhole Cores", "What a Wormhole Core gives you when you open it.", 10112255, mob -> false, name -> false),
   DRAGON("Dragons", "Your loot on the ground after a dragon.", 12602623, mob -> mob.endsWith("_dragon"), name -> name.endsWith(" Dragon")),
   WARDEN("Warden", "What the Warden gives you.", 1620164, mob -> mob.equals("warden"), name -> name.equals("Warden")),
   PROTECTOR(
      "Endstone Protector",
      "What the Endstone Protector gives you.",
      14267482,
      mob -> mob.equals("endstone_protector"),
      name -> name.equals("Endstone Protector")
   ),
   DISTURBED("The Disturbed", "What the Disturbed drops.", 5032266, mob -> mob.equals("the_disturbed"), name -> name.contains("Disturbed")),
   SLAYER(
      "Slayer bosses",
      "Revenants, Seraphs, Sven, Fenrir and the Rift's slayers.",
      14689852,
      GambleEvent::slayer,
      GambleEvent::slayer
   ),
   ZEALOT(
      "Special Zealots", "The eye, or whatever else a Special Zealot drops.", 14699728, mob -> mob.contains("special_zealot"), name -> name.equals("Special Zealot")
   ),
   ORION("Orion's bosses", "Talos and up, Ophion included.", 3963135, GambleEvent::starfall, name -> false);

   private static final Set<String> SLAYERS = Set.of(
      "revenant horror",
      "atoned horror",
      "voidgloom seraph",
      "riftborn seraph",
      "endermauler",
      "nihil",
      "umbral wyrmling",
      "dreadfang drake",
      "abyssal harbinger",
      "sven packmaster",
      "fenrir"
   );
   /** What each of Orion's bosses drops, from its page in the server's /starfall menu; Ophion's, from its own drop messages. The server isn't steady about capitals. */
   private static final Map<String, List<String>> STARFALL = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);

   static {
      STARFALL.putAll(Map.of(
      "Talos, the Bronze Sentinel", List.of("Talos Ichor", "Stardust", "Talos' Nail", "Medea's Phial", "Bronze Dye"),
      "The Nemean Lion", List.of("Nemean Pelt", "Stardust", "Nemean Claw", "Tyche's Clover", "Lionheart Dye"),
      "Asterion, the Starborn Minotaur", List.of("Ariadne's Thread", "Stardust", "Daedalus Blade", "Labrys of Knossos", "Labyrinth Dye"),
      "Scorpius, Bane of Orion", List.of("Scorpius Stinger", "Stardust", "Antares", "Venom of Scorpius", "Antares Dye"),
      "The Lernaean Hydra", List.of("Lernaean Scale", "Stardust", "Immortal Head", "Fang of Lerna", "Hydra Dye"),
      "The Chimera", List.of("Chimeric Flame", "Stardust", "Chimera I", "Pegasus Feather", "Chimera Dye"),
      "Python of Delphi", List.of("Pythian Laurel", "Stardust", "Ultimate Wise I", "Delphic Tribute", "Oracle Dye"),
      "Typhon, Father of Monsters", List.of("Storm Core", "Stardust", "Eye of Typhon", "Thunderbolt of Zeus", "Nebula Dye"),
      "Draco, the Starbound Wyrm", List.of("Heart of Draco", "Stardust", "Hesperian Apple", "Bough of the Hesperides", "Nebula Dye"),
      "Ophion, the World Serpent", List.of("Eye of Typhon", "Chimera I", "Ultimate Wise I", "Hesperian Apple", "Heart of Draco")
      ));
   }

   private static final List<String> CORE = List.of(
      "Refined End Stone",
      "Void Fragment",
      "Refined Obsidian",
      "Soul of the Void",
      "Refined Crying Obsidian",
      "Flawless Amethyst",
      "Refined End Stone",
      "Gemstone Core",
      "Refined Obsidian",
      "Wormhole Cell",
      "Refined Crying Obsidian",
      "Void Core"
   );
   private static final Map<String, Double> CHANCES = Map.of(
      "Soul of the Void",
      0.1,
      "Void Core",
      0.5,
      "Gemstone Core",
      2.0,
      "Flawless Amethyst",
      24.0,
      "Wormhole Cell",
      24.0,
      "Void Fragment",
      24.0,
      "Refined Crying Obsidian",
      70.0
   );
   final String title;
   final String about;
   final int accent;
   private final Predicate<String> tables;
   private final Predicate<String> mobs;

   private GambleEvent(String title, String about, int accent, Predicate<String> mobs, Predicate<String> tables) {
      this.title = title;
      this.about = about;
      this.accent = accent;
      this.mobs = mobs;
      this.tables = tables;
   }

   private static boolean slayer(String mob) {
      return SLAYERS.contains(label(mob));
   }

   private static boolean starfall(String mob) {
      return STARFALL.containsKey(mob);
   }

   /** What a boss is called in the drop table: lower case, no level, no "_mob", no tier or number ("revenant_horror_mob" and "Revenant Horror IV" are both "revenant horror"). */
   static String label(String text) {
      if (text == null) {
         return "";
      }

      if (DropTable.nihil(text)) return "nihil";
      String s = text.replaceFirst("^\\[Lvl \\d+]\\s*", "").trim().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
      s = s.replaceFirst("\\s+mob$", "");
      return s.replaceFirst("(\\s+(i|ii|iii|iv|v|vi|\\d+))+$", "").trim();
   }

   /** A name as the tables write it, tier and all: "sven_packmaster_iv" and "Sven Packmaster IV" are both "sven packmaster iv". */
   private static String exact(String text) {
      if (DropTable.nihil(text)) return "nihil";
      String s = text.replaceFirst("^\\[Lvl \\d+]\\s*", "").trim().toLowerCase(java.util.Locale.ROOT).replace('_', ' ').replaceFirst("\\s+mob$", "");
      return s.equals("revenant horror v") ? "atoned horror" : s.equals("voidgloom seraph v") ? "riftborn seraph" : s;
   }

   private static List<String> table(String boss) {
      return DropTable.of(name -> exact(name).equals(exact(boss)));
   }

   /**
    * The boss that died, as exactly as it can be told. The server names some with their tier and some without; the
    * quest you're on settles the ones without.
    */
   static String boss(String mob, String name, String quest) {
      if (STARFALL.containsKey(name)) return name;
      for (String s : new String[]{name, mob}) if (!s.isBlank() && !table(s).isEmpty()) return s;
      String known = name.isBlank() ? mob : name;
      return !quest.isBlank() && label(quest).equals(label(known)) ? quest : known;
   }

   /**
    * Only what this very boss drops, tier included. Without its tier, what any tier of it does. A dragon nobody named
    * shows what most dragons share. Empty when there's nothing certain to show: never another boss's drops.
    */
   List<String> pool(String boss) {
      if (this == WORMHOLE) return CORE;
      if (this == ORION) return STARFALL.getOrDefault(boss, List.of());
      if (!boss.isBlank()) {
         List<String> own = table(boss);
         return own.isEmpty() ? DropTable.of(table -> this.tables.test(table) && label(table).equals(label(boss))) : own;
      }
      List<String> mine = DropTable.all().keySet().stream().map(key -> key.substring(key.indexOf('|') + 1)).filter(this.tables).toList();
      if (mine.size() == 1) return table(mine.getFirst());
      if (this != DRAGON) return List.of();
      List<List<String>> each = mine.stream().map(GambleEvent::table).toList();
      return DropTable.of(this.tables).stream().filter(item -> each.stream().filter(t -> t.contains(item)).count() * 2 > each.size()).toList();
   }

   /** Whether a drop came from some other mob than the boss being spun for, like an Old Wolf killed beside Sven. */
   boolean other(String boss, String mob) {
      if (mob == null || mob.isBlank()) return false;
      GambleEvent from = of(mob, "");
      if (from == null && table(mob).isEmpty()) return false;
      if (this == ZEALOT) return !label(mob).contains("zealot");
      return boss.isBlank() ? from != this : !label(mob).equals(label(boss)) && !exact(mob).equals(exact(boss));
   }

   /** One of this event's bosses, for a try-out from the menu. */
   String any(java.util.Random random) {
      if (this == WORMHOLE) return "";
      List<String> mine = (this == ORION ? STARFALL.keySet().stream() : DropTable.all().keySet().stream().map(key -> key.substring(key.indexOf('|') + 1)).filter(this.tables))
         .filter(name -> this.pool(name).size() >= 3).sorted().toList();
      return mine.isEmpty() ? "" : mine.get(random.nextInt(mine.size()));
   }

   List<String> pool() {
      return this == WORMHOLE ? CORE : DropTable.of(this.tables);
   }

   double chance(String item) {
      return this == WORMHOLE ? CHANCES.getOrDefault(item, CORE.contains(item) ? 100.0 : 1000.0) : 100.0;
   }

   static GambleEvent of(String mob, String name) {
      if (DropTable.nihil(mob) || DropTable.nihil(name)) return SLAYER;
      for (GambleEvent event : values()) {
         if (event.mobs.test(mob) || event.mobs.test(name)) {
            return event;
         }
      }

      return null;
   }
}

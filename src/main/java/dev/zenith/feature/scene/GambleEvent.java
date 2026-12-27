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
      "Revenants, Seraphs and the Rift's slayers.",
      14689852,
      GambleEvent::slayer,
      name -> name.contains("Horror") || name.contains("Seraph") || DropTable.nihil(name) || slayer(label(name).replace(' ', '_'))
   ),
   ZEALOT(
      "Special Zealots", "The eye, or whatever else a Special Zealot drops.", 14699728, mob -> mob.contains("special_zealot"), name -> name.contains("Zealot")
   ),
   ORION("Orion's bosses", "Talos and up, Ophion included.", 3963135, GambleEvent::starfall, name -> false);

   private static final Set<String> SLAYERS = Set.of(
      "revenant_horror_mob",
      "revenant_horror",
      "atoned_horror",
      "voidgloom_seraph_mob",
      "voidgloom_seraph",
      "riftborn_seraph",
      "endermauler",
      "nihil",
      "umbral_wyrmling",
      "dreadfang_drake",
      "abyssal_harbinger"
   );
   private static final Set<String> BOSSES = Set.of(
      "Talos, the Bronze Sentinel",
      "The Nemean Lion",
      "Asterion, the Starborn Minotaur",
      "Scorpius, Bane of Orion",
      "The Lernaean Hydra",
      "The Chimera",
      "Python of Delphi",
      "Typhon, Father of Monsters",
      "Draco, the Starbound Wyrm",
      "Ophion, the World Serpent"
   );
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
   private static final List<String> STARS = List.of(
      "Talos Ichor", "Nemean Pelt", "Storm Core", "Heart of Draco", "Pythian Laurel", "Stardust", "Daedalus Blade", "Antares", "Immortal Head", "Eye of Typhon"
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
      return SLAYERS.contains(mob);
   }

   private static boolean starfall(String mob) {
      return BOSSES.contains(mob);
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

   /** Only what this boss drops, from the table; the event's whole pool when the boss is not known or not in the table. */
   List<String> pool(String boss) {
      String want = label(boss);
      if (want.isEmpty() || this == WORMHOLE || this == ORION) {
         return this.pool();
      }

      List<String> own = DropTable.of(table -> label(table).equals(want));
      return own.size() >= 3 ? own : this.pool();
   }

   List<String> pool() {
      return this == WORMHOLE ? CORE : (this == ORION ? STARS : DropTable.of(this.tables));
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

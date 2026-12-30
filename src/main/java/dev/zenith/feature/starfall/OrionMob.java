package dev.zenith.feature.starfall;

import java.util.List;
import java.util.Locale;

/** Menu order, using the creature badge rather than the Ladon tier needed to wake it. */
public record OrionMob(String name, Tier tier, String material) {
	public enum Tier {
		CREATURE("Starfall Creature", 0xFF72E888),
		LESSER("Lesser Starfall Boss", 0xFF8499FF),
		EPIC("Epic Starfall Boss", 0xFFD97AFF),
		LEGENDARY("Legendary Starfall Boss", 0xFFFFBB49),
		MYTHIC("Mythic Starfall Boss", 0xFFFF62E6),
		WORLD("World Boss", 0xFF6CF6FF);

		public final String label;
		public final int color;
		Tier(String label, int color) { this.label = label; this.color = color; }
	}

	public static final List<OrionMob> ALL = List.of(
			new OrionMob("Spartoi Hoplite", Tier.CREATURE, "Dragon's Tooth"),
			new OrionMob("Hound of Orion", Tier.CREATURE, "Starhound Fang"),
			new OrionMob("Khalkotauros", Tier.CREATURE, "Bronze Horn"),
			new OrionMob("Gegenes Earthborn", Tier.CREATURE, "Earthborn Sinew"),
			new OrionMob("Talos, the Bronze Sentinel", Tier.LESSER, "Talos Ichor"),
			new OrionMob("The Nemean Lion", Tier.LESSER, "Nemean Pelt"),
			new OrionMob("Asterion, the Starborn Minotaur", Tier.EPIC, "Ariadne's Thread"),
			new OrionMob("Scorpius, Bane of Orion", Tier.EPIC, "Scorpius Stinger"),
			new OrionMob("The Lernaean Hydra", Tier.LEGENDARY, "Lernaean Scale"),
			new OrionMob("The Chimera", Tier.LEGENDARY, "Chimeric Flame"),
			new OrionMob("Python of Delphi", Tier.LEGENDARY, "Pythian Laurel"),
			new OrionMob("Typhon, Father of Monsters", Tier.MYTHIC, "Storm Core"),
			new OrionMob("Draco, the Starbound Wyrm", Tier.MYTHIC, "Heart of Draco"),
			new OrionMob("Ophion, the World Serpent", Tier.WORLD, ""));

	public static final List<String> COMMON = java.util.stream.Stream.concat(
			ALL.stream().map(OrionMob::material).filter(s -> !s.isEmpty()), java.util.stream.Stream.of("Stardust", "Fallen Star")).toList();

	public String title() { return name.toUpperCase(Locale.ROOT); }
	public static OrionMob find(String title) {
		for (var mob : ALL) if (mob.name.equalsIgnoreCase(title)) return mob;
		return null;
	}
}

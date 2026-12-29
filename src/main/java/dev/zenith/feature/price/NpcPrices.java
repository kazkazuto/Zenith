package dev.zenith.feature.price;

import dev.zenith.core.Text;

import java.util.HashMap;
import java.util.Map;

/**
 * What an NPC pays for the dragon, slayer and dungeon drops, from DragSim's NPC sell price update. It is used over
 * the catalog's older number, since the catalog can be behind a price change. Keyed by the item's name.
 */
public final class NpcPrices {
	private static final Map<String, Long> BY_NAME = new HashMap<>();
	/** When this list was last checked against the server. Anything seen in play since then wins over it. */
	private static final long CHECKED = java.time.Instant.parse("2026-12-28T05:00:00Z").toEpochMilli();

	private NpcPrices() {
	}

	private static void put(String name, long price) {
		BY_NAME.put(Text.lower(name), price);
	}

	static {
		put("Precursor Gear", 1_000_000_000L);
		put("Dragon Horn", 50_000_000L);
		put("Necromancer's Brooch", 50_000_000L);
		put("Heroic Stone", 35_000_000L);
		put("Midas Jewel", 150_000_000L);
		put("Spirit Stone", 100_000_000L);
		put("Optical Lens", 100_000_000L);
		put("Rapid Cannon", 45_000_000L);
		put("Fierce Feather", 40_000_000L);
		put("Pure Seeds", 40_000_000L);
		put("Suspicious Vial", 100_000_000L);
		put("Dragon Claw", 7_000_000L);
		put("Dragon Scale", 2_000_000L);
		put("Recombobulator 3000", 300_000_000L);
		put("Hot Potato Book", 10_000_000L);
		put("Dwarf Turtle Shelmet", 50_000_000L);
		put("Mysterious Handle", 100_000_000L);
		put("Revenant Catalyst", 20_000_000L);
		put("Undead Catalyst", 5_000_000L);
		put("Rose of Lies", 30_000_000L);
		put("Beheaded Horror", 50_000_000L);
		put("Shard of the Shredded", 250_000_000L);
		put("Scythe Blade", 500_000_000L);
		put("Flesh Fang", 100_000_000L);
		put("Voidgloom Fragment", 25_000_000L);
		put("Null Atom", 2_000_000L);
		put("Etherwarp Conduit", 75_000_000L);
		put("Void Fang", 150_000_000L);
		put("Transmission Tuner", 50_000_000L);
		put("Soulflow Pile", 50_000_000L);
		put("Whetstone", 75_000_000L);
		put("Seraph's Halo", 100_000_000L);
		put("Black Hole Fragment", 100_000_000L);
		put("Seraph Quill", 250_000_000L);
		put("Magical Scroll", 100_000_000L);
		put("The Art of War", 100_000_000L);
		put("Hardened Clay", 5_510_000_000L);
		put("Wither Core", 2_190_000_000L);
		put("Arcane Blood", 1_090_000_000L);
		put("Auto Recombobulator", 266_000_000L);
		put("Wither Cloak Sword", 123_000_000L);
		put("Withered Orb", 123_000_000L);
		put("Wither Artifact", 69_100_000L);
		put("Dawnbreaker", 62_800_000L);
		put("First Dungeon Star", 47_700_000L);
		put("Oathguard Chestplate", 23_100_000L);
		put("Wither Catalyst", 21_300_000L);
		put("Excavator's Heart", 19_900_000L);
		put("Oathguard Leggings", 19_900_000L);
		put("Catacombs Expert Ring", 19_400_000L);
		put("Oathguard Boots", 18_800_000L);
		put("Oathguard Helmet", 18_800_000L);
		put("Warrior Rune", 8_420_000L);
		put("Cartographer's Charm", 7_890_000L);
		put("Reinforced Plating", 7_510_000L);
		put("Dungeon Sack", 7_460_000L);
		put("Recall Totem", 7_400_000L);
		put("Cryptguard Boots", 5_210_000L);
		put("Cryptguard Chestplate", 5_210_000L);
		put("Cryptguard Helmet", 5_210_000L);
		put("Cryptguard Leggings", 5_210_000L);
		put("Nightfall", 5_520_000_000L);
		put("Shadow Core", 3_380_000_000L);
		put("Mask of the False King", 2_660_000_000L);
		put("Puppeteer's Grimoire", 1_240_000_000L);
		put("Shadow Fury", 1_240_000_000L);
		put("Commander's Focus", 855_000_000L);
		put("Eye of the Livid", 709_000_000L);
		put("Shadow Assassin Chestplate", 587_000_000L);
		put("Mirror of Deception", 495_000_000L);
		put("Livid's Prism", 442_000_000L);
		put("Shadow Assassin Boots", 320_000_000L);
		put("Shadow Assassin Helmet", 320_000_000L);
		put("Shadow Assassin Leggings", 320_000_000L);
		put("Shadow Ribbon", 320_000_000L);
		put("Bound Soul", 255_000_000L);
		put("Cape of the Night", 213_000_000L);
		put("Ring of the Forgotten", 213_000_000L);
		put("Puppeteer's Thread", 73_700_000L);
		put("Shattered Reflection", 68_400_000L);
		put("Soul Amplifier", 59_800_000L);
		put("Gravekeeper's Locket", 56_600_000L);
		put("Livid Fragment", 54_500_000L);
		put("Mage Rune", 21_200_000L);
		put("Scarf's Studies", 20_100_000L);
	}

	/** The NPC price for an item of this name: as last seen in play, else from the update; -1 when neither knows it. */
	public static long of(String name) {
		if (name == null) return -1;
		String key = Text.itemKey(name);
		Long v = BY_NAME.get(key);
		long seen = NpcBook.of(key, v == null ? 0 : CHECKED);
		return seen > 0 ? seen : v == null ? -1 : v;
	}
}

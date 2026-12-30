package dev.zenith.feature.party;

import dev.zenith.core.Slurs;
import java.util.*;

/** The tags a party can carry: Zenith's, by id, and players' own, written "Words#rrggbb". */
public final class PartyTags {
	public static final int MOST = 8;

	public enum Kind {
		REGION("Region", "⚑"), ROLE("Looking for", "⚔"), GOAL("Going for", "◆"), GEAR("Bring", "✦"), RULE("Rules", "⚠"), PACE("Pace", "⌚"), VIBE("Vibe", "♫");

		public final String title, icon;

		Kind(String title, String icon) {
			this.title = title;
			this.icon = icon;
		}
	}

	/** {@code types} is empty when it suits every party. */
	public record Tag(String id, String label, int color, Kind kind, Set<PartyType> types) {
		public String icon() {
			return kind == null ? "★" : kind.icon;
		}
	}

	private static final Map<String, Tag> ALL = new LinkedHashMap<>();
	private static final PartyType[] ANY = {}, DRAGS = {PartyType.DRAGONS, PartyType.GOLDEN, PartyType.ANCIENT},
		FIGHTS = {PartyType.DRAGONS, PartyType.GOLDEN, PartyType.ANCIENT, PartyType.WARDEN, PartyType.DISTURBED},
		HOLES = {PartyType.WORMHOLE, PartyType.CORE}, HOLE = {PartyType.WORMHOLE}, CORE = {PartyType.CORE},
		WARDEN = {PartyType.WARDEN}, DISTURBED = {PartyType.DISTURBED}, DRAGON = {PartyType.DRAGONS}, GOLD = {PartyType.GOLDEN},
		ORION = {PartyType.ORION};

	private static void tag(Kind kind, int color, PartyType[] types, String... labels) {
		for (String label : labels) {
			String id = label.toLowerCase(Locale.ROOT).replace("+", "plus").replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
			ALL.put(id, new Tag(id, label, 0xFF000000 | color, kind, Set.of(types)));
		}
	}

	static {
		tag(Kind.REGION, 0x8FB8FF, ANY, "NA", "EU", "ASIA", "AU");

		tag(Kind.ROLE, 0xFF5C6C, ANY, "DPS", "Carry");
		tag(Kind.ROLE, 0xFF8A5C, FIGHTS, "Last Hitter");
		tag(Kind.ROLE, 0xFFA04D, DRAGS, "Eye Placer", "Stacker", "Crystal Breaker");
		tag(Kind.ROLE, 0x3FE0D0, WARDEN, "Warden Spawner", "Defender Killer", "Heart Buyer");
		tag(Kind.ROLE, 0xFF6FA5, DISTURBED, "Goop Placer", "Mob Clearer");
		tag(Kind.ROLE, 0x7AA2FF, HOLES, "Pleader", "Miner", "Warper", "Navigator");
		tag(Kind.ROLE, 0xE58CFF, CORE, "Core Breaker", "Portal Holder");
		tag(Kind.ROLE, 0x7FA8FF, ORION, "Star Reader", "Boss Caller", "Ophion Hunter");
		tag(Kind.ROLE, 0x9FB4D8, ANY, "Leechers OK", "Extra Hands");

		tag(Kind.GOAL, 0xFFD24D, ANY, "Profit", "XP", "Bestiary", "RNG Drop", "Quest", "Magic Find");
		tag(Kind.GOAL, 0xC58CFF, DRAGS, "Dragon Pet", "Fragments", "Dragon Armor", "Leaderboard");
		tag(Kind.GOAL, 0xB06CFF, DRAGON, "Superior", "Necron's Handle", "Summoning Eyes", "Zealots");
		tag(Kind.GOAL, 0xFFC53D, GOLD, "Golden Droplet", "Golden Armor", "Trivia");
		tag(Kind.GOAL, 0x2FD6C8, WARDEN, "Warden Heart", "Warden Catalyst", "Warden Core", "Warden Pet");
		tag(Kind.GOAL, 0xFF5C8A, DISTURBED, "Crypt Cache", "Handle Hunt");
		tag(Kind.GOAL, 0x6C8CFF, HOLE, "Mining", "Slayers", "Corpses", "Treasure Maps", "Rift Powder", "Gemstones", "Obsidian", "End Stone", "Exploring", "Soul of the Void");
		tag(Kind.GOAL, 0xE36CFF, CORE, "Core Rush", "Core Only", "Wormhole Residue", "Split Cores");

		tag(Kind.GOAL, 0x7FA8FF, ORION, "Ophion", "Draco", "Typhon", "Chimera", "Hydra", "Python", "Scorpius", "Minotaur", "Nemean Lion", "Talos",
			"Constellations", "Dragonfall", "Eye of Typhon", "Heart of Draco", "Storm Core", "Ladon Materials");

		// Ophion can't be hurt below a Legendary Ladon; the rest are what a host might ask for.
		tag(Kind.GEAR, 0xFFFF62E6, ORION, "Need Mythic Ladon");
		tag(Kind.GEAR, 0xFFFFBB49, ORION, "Need Legendary Ladon");
		tag(Kind.GEAR, 0xFFD97AFF, ORION, "Need Epic Ladon");
		tag(Kind.GEAR, 0xFF6C8CFF, ORION, "Need Rare Ladon");
		tag(Kind.GEAR, 0xFF6BE58A, ORION, "Need Uncommon Ladon");
		tag(Kind.GEAR, 0xFFE8E8F0, ORION, "Need Common Ladon", "Any Ladon");
		tag(Kind.GEAR, 0x5BD3FF, ANY, "Max Gear", "Mid Gear", "Any Gear", "Booster Active", "Zenith User");
		tag(Kind.GEAR, 0x4DB8FF, FIGHTS, "Terminator", "Hyperion", "Golden Dragon Pet");
		tag(Kind.GEAR, 0x59C2A8, HOLES, "Wormhole Drill", "Wormhole Opener", "High Fortune", "Mining Speed", "Mining Spread", "Mole Pet");

		tag(Kind.RULE, 0xFFB347, ANY, "FFA Loot", "Split Loot", "Leader Keeps Loot", "Own Drops", "No Leechers", "No AFK", "Listen to Leader", "Know the Fight", "Must Be Warped", "Ready Now", "Staff Party", "Ironman");
		tag(Kind.RULE, 0x9CC4FF, ORION, "Share Hoard Spawns", "Caller Keeps Star", "Warp To Stars");
		tag(Kind.RULE, 0xFF9F5C, DRAGS, "Eyes Split", "Bring Own Eyes", "Eyes Provided", "Host Buys Eyes");
		tag(Kind.RULE, 0xFFA8E0, CORE, "Everyone Leaves After", "Stay Close", "One Core Each", "Host Gets Core", "Core Sold");
		tag(Kind.RULE, 0xA8B8FF, HOLE, "Stay Together", "Free Roam", "Share the Map");

		tag(Kind.PACE, 0x7BE495, ANY, "One Run", "A Few Runs", "Long Session", "Fast", "Relaxed", "Grind", "Late Night", "Back to Back");

		tag(Kind.VIBE, 0xFF8FD0, ANY, "Chill", "Beginners Welcome", "Experienced", "Friends", "Guild", "Voice Chat", "No Mic", "Talkative", "Quiet", "Teaching", "Tryhard", "English", "Español", "Português", "German", "Français", "Polski", "Türkçe");
	}

	private PartyTags() {
	}

	public static Collection<Tag> all() {
		return ALL.values();
	}

	static boolean valid(String t) {
		return t != null && (ALL.containsKey(t) || t.matches("[^#§]{1,18}#[0-9a-fA-F]{6}") && !Slurs.in(t.substring(0, t.length() - 7)));
	}

	/** A tag as it was sent; null when this Zenith doesn't know it. */
	public static Tag of(String t) {
		Tag known = ALL.get(t);
		if (known != null || !valid(t)) return known;
		int cut = t.lastIndexOf('#');
		return new Tag(t, Listing.words(t.substring(0, cut), 18), 0xFF000000 | Integer.parseInt(t.substring(cut + 1), 16), null, Set.of());
	}

	/** A player's own tag, or null when there are no usable words or they are a slur. */
	public static String own(String words, int color) {
		String w = Listing.words(words.replace("#", ""), 18);
		return w.isEmpty() || Slurs.in(w) ? null : w + "#" + String.format("%06x", color & 0xFFFFFF);
	}

	public static boolean fits(String t, PartyType type) {
		Tag tag = of(t);
		return tag != null && (type == null || tag.types.isEmpty() || tag.types.contains(type));
	}
}

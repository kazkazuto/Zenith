package dev.zenith.profile;

import java.util.Locale;
import java.util.Map;

/** DragSim ranks as the game colors them, for a profile's rank chip. */
public final class Ranks {
	private static final Map<String, Character> CODES = Map.of("OWNER", '9', "ADMIN", 'c', "MANAGER", '4', "MOD", '2', "MODERATOR", '2', "HELPER", 'b',
			"DEV", '1', "DEVELOPER", '1');

	private Ranks() {
	}

	/** A rank as written ("§6[MVP_PLUS]", "Mod") in one spelling: "MVP+", "MOD". */
	public static String key(String rank) {
		return rank == null ? "" : rank.replaceAll("§.", "").replaceAll("[\\[\\]]", "").trim().toUpperCase(Locale.ROOT).replace("_PLUS", "+").replace(" PLUS", "+");
	}

	/** The § colour code of a staff rank, or 0 when it isn't one. */
	public static char code(String rank) {
		Character c = CODES.get(key(rank));
		return c == null ? 0 : c;
	}

	/** The rank as a coloured tag, "§cADMIN", or null when it isn't a staff rank. */
	public static String tag(String rank) {
		char c = code(rank);
		return c == 0 ? null : "§" + c + key(rank);
	}
}

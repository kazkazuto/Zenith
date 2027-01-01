package dev.zenith.core;

import dev.zenith.Config;
import java.util.Locale;
import java.util.Map;

/** Saved item choices cycle from neutral to show, hide, and neutral. */
public final class ChatPicks {
	private ChatPicks() {}
	private static final java.util.regex.Pattern LEVEL = java.util.regex.Pattern.compile("(?i)^\\[Lvl\\s+\\d+]\\s*");
	/** Goop is both a material and a pet, so only the pet keeps a distinct selector. */
	public static String dropName(String text) {
		String name = LEVEL.matcher(text).replaceFirst("");
		// Runes are written "◆ Howl Rune I" on some lines and without the mark on others.
		if (name.startsWith("◆ ")) name = name.substring(2);
		// The Most Wanted mayor's extra roll gives the same item.
		if (name.regionMatches(true, 0, "MOST WANTED ", 0, 12)) name = name.substring(12);
		return !name.equals(text) && name.equalsIgnoreCase("Goop") ? "Goop Pet" : name;
	}

	/** Names turn into keys all the time (every drop chip, every frame the menu is open), so each is worked out once. */
	private static final Map<String, String> KEYS = new java.util.concurrent.ConcurrentHashMap<>();

	public static String key(String item) {
		if (item == null) return "";
		String known = KEYS.get(item);
		if (known != null) return known;
		String made = dropName(Text.plain(item)).toLowerCase(Locale.ROOT);
		if (KEYS.size() > 8000) KEYS.clear();
		KEYS.put(item, made);
		return made;
	}
	/** Roll tables, misses, Bits from an advent calendar and lines about somebody's drop: what the chat names that isn't a drop. */
	private static final java.util.regex.Pattern NOT_A_DROP = java.util.regex.Pattern.compile("(?i)^(?:DragonLootDrop|Special Zealot|miss|nothing|.+ miss|[\\d,.]+[KMB]? Bits|\\w{1,16} (?:has )?(?:found|obtained|unlocked) .+ from .+)$");

	/** A drop's own name, without the notes a roll line puts on it ("Summoning Eye; MF not applied"), or null when it names no drop. */
	public static String tidy(String item) {
		if (item == null) return null;
		int note = item.indexOf(';');
		String name = Text.plain(note < 0 ? item : item.substring(0, note)).replaceFirst("(?i)^MOST WANTED ", "").strip();
		return name.isEmpty() || NOT_A_DROP.matcher(name).matches() ? null : name;
	}

	/** Saved choices under tidy names: one already made for the drop itself wins. */
	public static <T> void tidy(Map<String, T> picks) {
		for (String name : java.util.List.copyOf(picks.keySet())) {
			String tidy = tidy(name);
			if (name.equals(tidy)) continue;
			T value = picks.remove(name);
			if (tidy != null) picks.putIfAbsent(key(tidy), value);
		}
	}

	public static Boolean get(Map<String, Boolean> picks, String item) {
		String key = key(item);
		if (picks.containsKey(key)) return picks.get(key);
		for (var entry : picks.entrySet()) if (key(entry.getKey()).equals(key)) return entry.getValue();
		return null;
	}
	public static void cycle(Map<String, Boolean> picks, String item) {
		String key = key(item);
		Boolean value = get(picks, item);
		picks.keySet().removeIf(name -> key(name).equals(key));
		if (!Boolean.FALSE.equals(value)) picks.put(key, value == null);
		Config.save();
	}
}

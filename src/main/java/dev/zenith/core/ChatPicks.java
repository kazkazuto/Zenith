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

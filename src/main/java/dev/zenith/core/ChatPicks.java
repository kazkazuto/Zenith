package dev.zenith.core;

import dev.zenith.Config;
import java.util.Locale;
import java.util.Map;

/** Saved item choices cycle from neutral to show, hide, and neutral. */
public final class ChatPicks {
	private ChatPicks() {}
	public static String key(String item) {
		return Text.plain(item).replaceFirst("(?i)^\\[Lvl\\s+\\d+]\\s*", "").toLowerCase(Locale.ROOT);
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

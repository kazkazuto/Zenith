package dev.zenith.core;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Player names to suggest when a command asks for one: everyone in the tab list, plus anyone seen lately in chat
 * (talking, messaging, staff alerts, /checkalts), plus your friends. Newest first.
 */
public final class Names {
	private static final int KEEP = 400;
	/** Lower-case name → name as written, oldest first (re-seen names move to the end). */
	private static final LinkedHashMap<String, String> RECENT = new LinkedHashMap<>(64, 0.75f, true);
	private static final Pattern NAME = Pattern.compile("(?<![\\w])([A-Za-z0-9_]{3,16})(?![\\w])");
	/** Words that look like names in chat but are never players. */
	private static final java.util.Set<String> NOT = java.util.Set.of("staff", "from", "to", "you", "the", "and", "has", "was", "with", "for", "your", "page",
			"next", "online", "offline", "banned", "account", "linked", "scanning", "all", "known", "players", "matching", "groups", "scanned", "mvp", "vip");

	private Names() {
	}

	public static void init() {
		Chat.listen(line -> {
			var s = Chat.speaker(line.text());
			if (s != null) remember(s.name());
			String t = line.text();
			// Private messages, and lines that are mostly names (alt checks, staff lists).
			Matcher m = Pattern.compile("^(?:From|To) (?:\\[[^\\]]+\\] )?(\\w{3,16}):").matcher(t);
			if (m.find()) remember(m.group(1));
			// A line that is only names and commas (alt checks, staff lists).
			if (t.indexOf(',') > 0 && t.length() < 400 && t.matches("\\w{3,16}(\\s*,\\s*\\w{3,16})+")) {
				Matcher n = NAME.matcher(t);
				int found = 0;
				while (n.find() && found < 40) {
					String w = n.group(1);
					if (!NOT.contains(w.toLowerCase(Locale.ROOT)) && !w.chars().allMatch(Character::isDigit)) {
						remember(w);
						found++;
					}
				}
			}
		});
	}

	public static synchronized void remember(String name) {
		if (name == null || !name.matches("\\w{3,16}")) return;
		RECENT.put(name.toLowerCase(Locale.ROOT), name);
		if (RECENT.size() > KEEP) {
			var it = RECENT.entrySet().iterator();
			it.next();
			it.remove();
		}
	}

	/** Every name worth suggesting, those online here first, then the newest seen. */
	public static synchronized List<String> all() {
		Map<String, String> out = new LinkedHashMap<>();
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() != null)
			for (PlayerInfo i : mc.getConnection().getOnlinePlayers()) {
				String n = i.getProfile().name();
				if (n != null && n.matches("\\w{1,16}")) out.putIfAbsent(n.toLowerCase(Locale.ROOT), n);
			}
		List<String> recent = new ArrayList<>(RECENT.values());
		for (int i = recent.size() - 1; i >= 0; i--) out.putIfAbsent(recent.get(i).toLowerCase(Locale.ROOT), recent.get(i));
		try {
			for (var f : dev.zenith.feature.Friends.all()) out.putIfAbsent(f.name().toLowerCase(Locale.ROOT), f.name());
		} catch (RuntimeException ignored) {
			// no friends list yet
		}
		return new ArrayList<>(out.values());
	}
}

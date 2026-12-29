package dev.zenith.feature.party;

import com.google.gson.*;
import dev.zenith.profile.*;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import java.util.*;

/** Players' skill and slayer levels from dragsim.co's public profiles, so a requirement is checked rather than trusted. */
public final class Levels {
	private static final long KEEP = 5 * 60_000, AGAIN = 30_000;

	/** {@code levels} is empty while it's being read, and null when it couldn't be. */
	private record Known(Map<String, Integer> levels, long at) {
	}

	private static final Map<String, Known> KNOWN = new HashMap<>();

	private Levels() {
	}

	/** -1 while it's being read, -2 when it can't be. Reads it in the background when it's needed. */
	public static int of(String name, String need) {
		if (need.isEmpty()) return 0;
		String key = name.toLowerCase(Locale.ROOT);
		Known k = KNOWN.get(key);
		long now = Util.getMillis();
		if (k == null || now - k.at > (k.levels == null ? AGAIN : KEEP)) {
			Map<String, Integer> before = k == null || k.levels == null ? Map.of() : k.levels;
			KNOWN.put(key, new Known(before, now));
			if (KNOWN.size() > 300) KNOWN.values().removeIf(v -> now - v.at > KEEP);
			Http.json("/api/player/" + Http.encode(name) + "?mode=main").whenComplete((json, error) -> Minecraft.getInstance().execute(() ->
				KNOWN.put(key, new Known(error != null || json == null ? before.isEmpty() ? null : before : read(json), Util.getMillis()))));
			return before.getOrDefault(need, before.isEmpty() ? -1 : 0);
		}
		return k.levels == null ? -2 : k.levels.isEmpty() ? -1 : k.levels.getOrDefault(need, 0);
	}

	/** Whether they meet it; null when that isn't known. */
	public static Boolean meets(String name, Listing l) {
		if (l.need.isEmpty()) return true;
		int level = of(name, l.need);
		return level < 0 ? null : level >= l.level;
	}

	static void set(String name, Map<String, Integer> levels) {
		KNOWN.put(name.toLowerCase(Locale.ROOT), new Known(levels, Util.getMillis() + 24 * 60 * 60_000L));
	}

	static Map<String, Integer> read(JsonElement json) {
		try {
			JsonObject profile = json.getAsJsonObject().getAsJsonObject("profile");
			Map<String, Integer> out = new HashMap<>();
			JsonObject slayer = part(profile, "slayer"), skills = part(profile, "skills");
			for (var e : slayer.entrySet()) if (e.getKey().endsWith("_level")) out.put("slayer:" + e.getKey().replace("_level", ""), e.getValue().getAsInt());
			int combat = 50 + Math.clamp(out.getOrDefault("slayer:zombie", 0) - 4, 0, 5) + Math.clamp(out.getOrDefault("slayer:enderman", 0) - 4, 0, 5);
			for (var e : skills.entrySet()) {
				double[] curve = Catalog.curve(e.getKey());
				// Without the XP table no level can be told.
				if (curve.length == 0) return null;
				int level = 0, most = Math.min(curve.length, e.getKey().equals("combat") ? combat : 50);
				while (level < most && e.getValue().getAsDouble() >= curve[level]) level++;
				out.put("skill:" + e.getKey(), level);
			}
			return out.isEmpty() ? null : out;
		} catch (RuntimeException e) {
			return null;
		}
	}

	private static JsonObject part(JsonObject o, String key) {
		return o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : new JsonObject();
	}
}
